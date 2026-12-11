package corvid.feature;

import corvid.Module;
import corvid.Setting;

/** The sky at a time of your choice, on your screen only; the server's time is unchanged. */
public final class TimeChanger extends Module {
    private final Setting hour = add(Setting.number("hour", "Time of day (hour)", 12, 0, 24, 0.25));

    public TimeChanger() {
        super("time", "Time Changer", "Pick the time of day with a slider, on your screen only", false);
    }

    public void apply() {
        if (mc.theWorld != null) {
            mc.theWorld.setWorldTime(ticks(hour.get()));
        }
    }

    /** Minecraft's day starts at 6:00: hour 6 is tick 0, noon is 6000, midnight 18000. */
    static long ticks(double hour) {
        return Math.round(((hour - 6 + 24) % 24) * 1000);
    }
}
