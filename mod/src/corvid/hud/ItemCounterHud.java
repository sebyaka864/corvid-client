package corvid.hud;

import java.util.List;

import corvid.Setting;
import corvid.TextHud;
import net.minecraft.init.Items;
import net.minecraft.item.ItemPotion;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;

public final class ItemCounterHud extends TextHud {
    private final Setting pots = add(Setting.bool("pots", "Healing splash potions", true));
    private final Setting gaps = add(Setting.bool("gaps", "Golden apples", true));
    private final Setting pearls = add(Setting.bool("pearls", "Ender pearls", true));
    private final Setting arrows = add(Setting.bool("arrows", "Arrows", true));

    public ItemCounterHud() {
        super("items", "Item Counter", "Healing potions, golden apples, pearls and arrows you carry", false, 0.5f, 0.80f);
    }

    private static boolean healing(ItemStack stack) {
        if (!ItemPotion.isSplash(stack.getMetadata())) {
            return false;
        }
        List<PotionEffect> effects = Items.potionitem.getEffects(stack);
        if (effects != null) {
            for (PotionEffect effect : effects) {
                if (effect.getPotionID() == Potion.heal.id) {
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    protected String text(boolean editing) {
        if (mc.thePlayer == null) {
            return editing ? "Pots 12  Gaps 4  Pearls 3" : null;
        }
        int pot = 0, gap = 0, pearl = 0, arrow = 0;
        for (ItemStack stack : mc.thePlayer.inventory.mainInventory) {
            if (stack == null) {
                continue;
            }
            if (stack.getItem() == Items.potionitem && healing(stack)) {
                pot += stack.stackSize;
            } else if (stack.getItem() == Items.golden_apple) {
                gap += stack.stackSize;
            } else if (stack.getItem() == Items.ender_pearl) {
                pearl += stack.stackSize;
            } else if (stack.getItem() == Items.arrow) {
                arrow += stack.stackSize;
            }
        }
        StringBuilder text = new StringBuilder();
        append(text, pots.on(), "Pots", pot);
        append(text, gaps.on(), "Gaps", gap);
        append(text, pearls.on(), "Pearls", pearl);
        append(text, arrows.on(), "Arrows", arrow);
        return text.length() == 0 ? (editing ? "Pots 12  Gaps 4  Pearls 3" : null) : text.toString();
    }

    private static void append(StringBuilder text, boolean on, String name, int count) {
        if (on && count > 0) {
            text.append(text.length() == 0 ? "" : "  ").append(name).append(' ').append(count);
        }
    }
}
