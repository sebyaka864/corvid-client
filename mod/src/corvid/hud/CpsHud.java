package corvid.hud;

import corvid.Combat;
import corvid.Setting;
import corvid.TextHud;

public final class CpsHud extends TextHud {
    private final Setting rightClicks = add(Setting.bool("right", "Right clicks too", true));

    public CpsHud() {
        super("cps", "CPS", "Clicks per second", true, 0.0f, 0.055f);
    }

    @Override
    protected String text(boolean editing) {
        return rightClicks.on() ? Combat.cps(0) + " | " + Combat.cps(1) + " CPS" : Combat.cps(0) + " CPS";
    }
}
