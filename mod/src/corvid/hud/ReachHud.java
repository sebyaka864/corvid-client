package corvid.hud;

import corvid.Combat;
import corvid.Setting;
import corvid.TextHud;

public final class ReachHud extends TextHud {
    public ReachHud() {
        super("reach", "Reach Display", "Distance of your last hit (a display only: reach stays vanilla)", false, 0.0f, 0.50f);
    }

    private final Setting decimals = add(Setting.number("decimals", "Decimals", 2, 1, 3, 1));
    private final Setting seconds = add(Setting.number("seconds", "Shown for (seconds)", 3, 1, 10, 1));

    @Override
    protected String text(boolean editing) {
        String format = "%." + (int) decimals.get() + "f blocks";
        if (Combat.reach < 0 || System.currentTimeMillis() - Combat.reachTime > seconds.get() * 1000) {
            return editing ? String.format(format, 2.95) : null;
        }
        return String.format(format, Combat.reach);
    }
}
