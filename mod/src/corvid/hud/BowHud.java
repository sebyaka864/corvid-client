package corvid.hud;

import corvid.Setting;
import corvid.TextHud;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

public final class BowHud extends TextHud {
    private final Setting arrows = add(Setting.bool("arrows", "Arrows left", true));

    public BowHud() {
        super("bow", "Bow Charge", "How far the bow is drawn while you pull it", false, 0.5f, 0.62f);
    }

    @Override
    protected String text(boolean editing) {
        ItemStack using = mc.thePlayer == null ? null : mc.thePlayer.getItemInUse();
        if (using == null || using.getItem() != Items.bow) {
            return editing ? "Bow 100%  64 arrows" : null;
        }
        float f = mc.thePlayer.getItemInUseDuration() / 20f;
        f = Math.min(1, (f * f + f * 2) / 3);
        String text = "Bow " + Math.round(f * 100) + "%";
        if (arrows.on()) {
            int count = 0;
            for (ItemStack stack : mc.thePlayer.inventory.mainInventory) {
                if (stack != null && stack.getItem() == Items.arrow) {
                    count += stack.stackSize;
                }
            }
            text += "  " + count + " arrows";
        }
        return text;
    }
}
