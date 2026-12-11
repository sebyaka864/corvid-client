package corvid.hud;

import corvid.TextHud;

/** Started, stopped and reset with the Stopwatch key (Controls, Corvid). */
public final class StopwatchHud extends TextHud {
    private long start, stopped = -1;
    private boolean running;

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
        long ms = running ? System.currentTimeMillis() - start : Math.max(0, stopped);
        return String.format("Stopwatch %d:%02d.%d", ms / 60000, ms / 1000 % 60, ms / 100 % 10);
    }
}
