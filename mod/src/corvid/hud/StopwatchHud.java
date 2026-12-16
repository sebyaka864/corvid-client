package corvid.hud;

import corvid.Setting;
import corvid.TextHud;

/** Started, stopped and reset with the Stopwatch key (Controls, Corvid). */
public final class StopwatchHud extends TextHud {
    private long start, stopped = -1;
    private boolean running;
    private final Setting hundredths = add(Setting.bool("hundredths", "Hundredths of a second", false));
    private final Setting hide = add(Setting.bool("hide", "Hide when reset", false));

    public StopwatchHud() {
        super("stopwatch", "Stopwatch", "The Stopwatch key starts, stops, then resets it", false, 1.0f, 0.58f);
    }

    /** One press of the key: start, stop, reset. */
    public void press() {
        long now = System.currentTimeMillis();
        if (running) {
            running = false;
            stopped = now - start;
        } else if (stopped >= 0) {
            stopped = -1;
        } else {
            running = true;
            start = now;
        }
    }

    @Override
    protected String text(boolean editing) {
        if (hide.on() && !running && stopped < 0 && !editing) {
            return null;
        }
        long ms = running ? System.currentTimeMillis() - start : Math.max(0, stopped);
        return hundredths.on() ? String.format("Stopwatch %d:%02d.%02d", ms / 60000, ms / 1000 % 60, ms / 10 % 100)
                : String.format("Stopwatch %d:%02d.%d", ms / 60000, ms / 1000 % 60, ms / 100 % 10);
    }
}
