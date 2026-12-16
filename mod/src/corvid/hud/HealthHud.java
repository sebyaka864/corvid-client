package corvid.hud;

import corvid.Setting;
import corvid.TextHud;

public final class HealthHud extends TextHud {
    public HealthHud() {
        super("health", "Health", "Your health (and absorption) as a number", false, 0.5f, 0.80f);
    }

    private final Setting hearts = add(Setting.bool("hearts", "In hearts (half the points)", false));
    private final Setting max = add(Setting.bool("max", "Show the maximum", false));

    @Override
    protected String text(boolean editing) {
        if (mc.thePlayer == null) {
            return editing ? "§c❤ §f20.0" : null;
        }
        float absorb = mc.thePlayer.getAbsorptionAmount(), unit = hearts.on() ? 2 : 1;
        return "§c❤ §f" + String.format("%.1f", mc.thePlayer.getHealth() / unit)
                + (max.on() ? "§7/" + String.format("%.0f", mc.thePlayer.getMaxHealth() / unit) : "")
                + (absorb > 0 ? " §6+" + String.format(hearts.on() ? "%.1f" : "%.0f", absorb / unit) : "");
    }
}
