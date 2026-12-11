package corvid.hud;

import corvid.TextHud;

public final class DayHud extends TextHud {
    public DayHud() {
        super("day", "Day Counter", "Days passed in this world", false, 0.0f, 0.60f);
    }

    @Override
    protected String text(boolean editing) {
        if (mc.theWorld == null) {
            return editing ? "Day 12" : null;
        }
        return "Day " + (mc.theWorld.getTotalWorldTime() / 24000 + 1);
    }
}
