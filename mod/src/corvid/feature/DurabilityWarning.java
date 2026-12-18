package corvid.feature;

import java.util.HashSet;
import java.util.Set;

import corvid.Module;
import corvid.Setting;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.ResourceLocation;

/** Warns once (text above the hotbar, a sound) when armour or the held item is about to break. */
public final class DurabilityWarning extends Module {
    private final Setting below = add(Setting.number("below", "Warn below (% durability)", 10, 3, 50, 1));
    private final Setting sound = add(Setting.bool("sound", "Sound", true));
    private final Set<String> warned = new HashSet<String>();
    /** Self-test: warnings given. */
    public static int warnings;

    public DurabilityWarning() {
        super("durabilitywarn", "Durability Warning", "A warning when armour or your weapon is about to break", true);
        category = "Utility";
    }

    @Override
    public void tick() {
        if (mc.thePlayer == null) {
            return;
        }
        check(mc.thePlayer.getHeldItem(), "held");
        for (int i = 0; i < 4; i++) {
            check(mc.thePlayer.inventory.armorInventory[i], "armor" + i);
        }
    }

    private void check(ItemStack stack, String slot) {
        if (stack == null || !stack.isItemStackDamageable()) {
            warned.removeIf(k -> k.startsWith(slot + ":"));
            return;
        }
        int max = stack.getMaxDamage();
        double left = 100.0 * (max - stack.getItemDamage()) / max;
        String key = slot + ":" + stack.getUnlocalizedName();
        if (left >= below.get()) {
            warned.remove(key);
            return;
        }
        if (warned.add(key)) {
            warnings++;
            mc.ingameGUI.setRecordPlaying(EnumChatFormatting.RED + stack.getDisplayName() + " is about to break ("
                    + (max - stack.getItemDamage()) + " left)", false);
            if (sound.on()) {
                mc.getSoundHandler().playSound(PositionedSoundRecord.create(new ResourceLocation("random.anvil_land"), 1.6f));
            }
        }
    }
}
