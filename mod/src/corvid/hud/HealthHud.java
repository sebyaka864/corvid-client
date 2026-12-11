package corvid.hud;

import corvid.TextHud;

public final class HealthHud extends TextHud {
    public HealthHud() {
        super("health", "Health", "Your health (and absorption) as a number", false, 0.5f, 0.80f);
    }

    @Override
    protected String text(boolean editing) {
        if (mc.thePlayer == null) {
            return editing ? "§c❤ §f20.0" : null;
        }
        float absorb = mc.thePlayer.getAbsorptionAmount();
        return "§c❤ §f" + String.format("%.1f", mc.thePlayer.getHealth())
                + (absorb > 0 ? " §6+" + String.format("%.0f", absorb) : "");
    }
}
