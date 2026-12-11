package corvid.feature;

import corvid.Module;
import corvid.Setting;

/** The sky at a time of your choice, on your screen only; the server's time is unchanged. */
public final class TimeChanger extends Module {
    private static final long[] TIMES = {1000, 6000, 12500, 18000, 23000};
    private final Setting time = add(Setting.choice("time", "Time", 1, "Morning", "Noon", "Sunset", "Night", "Sunrise"));

    public TimeChanger() {
        super("time", "Time Changer", "Always day (or night) on your screen", false);
    }

    public void apply() {
        if (mc.theWorld != null) {
            mc.theWorld.setWorldTime(TIMES[time.index()]);
        }
    }
}
