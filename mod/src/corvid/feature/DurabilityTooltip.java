package corvid.feature;

import java.util.List;

import corvid.Module;
import net.minecraft.item.ItemStack;

/** Damaged tools and armour show what is left in their tooltip, as advanced tooltips (F3+H) do. */
public final class DurabilityTooltip extends Module {
    public DurabilityTooltip() {
        super("durability", "Durability Tooltip", "Durability left in item tooltips", true);
    }

    public void add(ItemStack stack, List<String> tooltip, boolean advanced) {
        if (!advanced && stack != null && stack.isItemStackDamageable() && stack.isItemDamaged()) {
            tooltip.add("§7Durability: " + (stack.getMaxDamage() - stack.getItemDamage()) + " / " + stack.getMaxDamage());
        }
    }
}
