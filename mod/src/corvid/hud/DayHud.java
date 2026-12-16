package corvid.hud;

import corvid.Setting;
import corvid.TextHud;

public final class DayHud extends TextHud {
    public DayHud() {
        super("day", "Day Counter", "Days passed in this world", false, 0.0f, 0.60f);
    }

    private final Setting clock = add(Setting.bool("clock", "Time of day", false));

    @Override
    protected String text(boolean editing) {
        if (mc.theWorld == null) {
            return editing ? "Day 12" : null;
        }
        String day = "Day " + (mc.theWorld.getTotalWorldTime() / 24000 + 1);
        if (!clock.on()) {
            return day;
        }
        // Minecraft's day starts at 06:00 (time 0 is sunrise).
        long t = (mc.theWorld.getWorldTime() + 6000) % 24000;
        return day + String.format(" §7%02d:%02d", t / 1000, t % 1000 * 60 / 1000);
    }
}
