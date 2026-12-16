package corvid.hud;

import corvid.Setting;
import corvid.TextHud;
import net.minecraft.util.FoodStats;

public final class SaturationHud extends TextHud {
    public SaturationHud() {
        super("saturation", "Hunger", "Food level and saturation: how long before you stop healing", false, 0.0f, 0.90f);
    }

    private final Setting show = add(Setting.choice("show", "Show", 0, "Food and saturation", "Saturation", "Food"));

    @Override
    protected String text(boolean editing) {
        if (mc.thePlayer == null) {
            return editing ? "Food 20  Saturation 5.0" : null;
        }
        FoodStats food = mc.thePlayer.getFoodStats();
        switch (show.index()) {
            case 1:
                return String.format("Saturation %.1f", food.getSaturationLevel());
            case 2:
                return "Food " + food.getFoodLevel();
            default:
                return String.format("Food %d  Saturation %.1f", food.getFoodLevel(), food.getSaturationLevel());
        }
    }
}
