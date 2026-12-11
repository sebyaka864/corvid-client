package corvid.hud;

import corvid.Combat;
import corvid.TextHud;

public final class ReachHud extends TextHud {
    public ReachHud() {
        super("reach", "Reach Display", "Distance of your last hit (a display only: reach stays vanilla)", false, 0.0f, 0.50f);
    }

    @Override
    protected String text(boolean editing) {
        if (Combat.reach < 0 || System.currentTimeMillis() - Combat.reachTime > 3000) {
            return editing ? "2.95 blocks" : null;
        }
        return String.format("%.2f blocks", Combat.reach);
    }
}
