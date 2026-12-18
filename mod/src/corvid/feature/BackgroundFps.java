package corvid.feature;

import corvid.Module;
import corvid.Setting;
import org.lwjgl.opengl.Display;

/**
 * While the game window is in the background, a low frame rate leaves the computer to what you are doing. It waits at
 * the end of each frame and leaves the game's own frame rate setting alone, so options.txt never keeps the low limit.
 */
public final class BackgroundFps extends Module {
    private final Setting limit = add(Setting.number("limit", "Frames per second", 15, 5, 60, 5));
    private long next;
    // Self-test windows run in the background; their frame rate checks need full speed.
    private static final boolean SELF_TEST = Boolean.getBoolean("corvid.selftest");
    public static boolean testBackground;

    public BackgroundFps() {
        super("backgroundfps", "Background FPS", "Lower frame rate while the game is not the active window", true);
        category = "Utility";
    }

    /** After every frame (RenderTickEvent END). */
    public void frame() {
        if (!enabled() || (Display.isActive() || SELF_TEST) && !testBackground) {
            next = 0;
            return;
        }
        long now = System.nanoTime();
        if (next == 0) {
            next = now;
        }
        long wait = next - now;
        if (wait > 0) {
            try {
                Thread.sleep(wait / 1000000L, (int) (wait % 1000000L));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        next = Math.max(next + 1000000000L / (long) limit.get(), System.nanoTime());
    }
}
