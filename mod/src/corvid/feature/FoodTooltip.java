package corvid.feature;

import java.util.List;

import corvid.Module;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;

public final class FoodTooltip extends Module {
    public FoodTooltip() {
        super("foodtooltip", "Food Tooltip", "Hunger and saturation food gives, in its tooltip", true);
        category = "Utility";
    }

    public void add(ItemStack stack, List<String> tooltip) {
        if (stack != null && stack.getItem() instanceof ItemFood) {
            ItemFood food = (ItemFood) stack.getItem();
            int hunger = food.getHealAmount(stack);
            float saturation = hunger * food.getSaturationModifier(stack) * 2;
            tooltip.add(String.format("§7Food: §f%d §7Saturation: §f%.1f", hunger, saturation));
        }
    }
}
