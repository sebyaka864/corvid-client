package corvid.hud;

import corvid.Combat;
import corvid.TextHud;

public final class ComboHud extends TextHud {
    public ComboHud() {
        super("combo", "Combo Counter", "Hits landed in a row without being hit", false, 0.0f, 0.44f);
    }

    @Override
    protected String text(boolean editing) {
        if (Combat.combo == 0) {
            return editing ? "3 Combo" : null;
        }
        return Combat.combo + " Combo";
    }
}
