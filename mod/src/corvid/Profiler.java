package corvid;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;

import net.minecraft.client.Minecraft;

/**
 * Record FPS Profile: 20 seconds of Java Flight Recorder sampling (every millisecond, where the frame time goes) saved
 * to corvid/profiles in the game folder, to find what costs frames in a real game. Also sampled: where objects are
 * made (throttled, so the recording stays light) and the garbage collector's pauses and stalls, which are the stutters
 * an average FPS hides. Nothing leaves the computer.
 */
public final class Profiler {
    private static long until, startFrames, startNanos;
    private static int lowest;
    private static boolean measuring;
    /** Recordings started, for the self-test. */
    public static int started;

    private Profiler() {
    }

    public static void record() {
        if (System.currentTimeMillis() < until) {
            Toasts.show("FPS Profile", "Already recording");
            return;
        }
        File dir = new File(Minecraft.getMinecraft().mcDataDir, "corvid/profiles");
        File file = new File(dir, "profile-" + new SimpleDateFormat("yyyy-MM-dd-HH-mm-ss").format(new Date()) + ".jfr");
        try {
            dir.mkdirs();
            Class<?> recording = Class.forName("jdk.jfr.Recording"), settings = Class.forName("jdk.jfr.EventSettings");
            Object r = recording.getConstructor().newInstance();
            for (String event : new String[] {"jdk.ExecutionSample", "jdk.NativeMethodSample"}) {
                Object s = recording.getMethod("enable", String.class).invoke(r, event);
                settings.getMethod("withPeriod", java.time.Duration.class).invoke(s, java.time.Duration.ofMillis(1));
            }
            Object allocations = recording.getMethod("enable", String.class).invoke(r, "jdk.ObjectAllocationSample");
            settings.getMethod("with", String.class, String.class).invoke(allocations, "throttle", "300/s");
            settings.getMethod("withStackTrace").invoke(allocations);
            for (String event : new String[] {"jdk.GarbageCollection", "jdk.GCPhasePause", "jdk.ZAllocationStall", "jdk.ZPageAllocation",
                    "jdk.SafepointBegin"}) {
                recording.getMethod("enable", String.class).invoke(r, event);
            }
            recording.getMethod("setDestination", java.nio.file.Path.class).invoke(r, file.toPath());
            recording.getMethod("setDuration", java.time.Duration.class).invoke(r, java.time.Duration.ofSeconds(20));
            recording.getMethod("start").invoke(r);
            until = System.currentTimeMillis() + 20_000;
            startFrames = Events.renderFrames;
            startNanos = System.nanoTime();
            lowest = Integer.MAX_VALUE;
            measuring = true;
            started++;
            Toasts.show("FPS Profile", "Recording 20 seconds, keep playing");
            System.out.println("[corvid] FPS profile: " + file);
        } catch (ReflectiveOperationException | RuntimeException e) {
            Toasts.show("FPS Profile", "Not available: " + e.getClass().getSimpleName());
        }
    }

    /** Every tick: while recording, the lowest FPS of a second; when done, the average and that, in the log and a toast. */
    static void tick() {
        if (!measuring) {
            return;
        }
        long nanos = System.nanoTime() - startNanos;
        if (nanos > 1_500_000_000L) {
            lowest = Math.min(lowest, Minecraft.getDebugFPS());
        }
        if (System.currentTimeMillis() >= until) {
            measuring = false;
            String line = Math.round((Events.renderFrames - startFrames) / (nanos / 1e9)) + " FPS on average, lowest second "
                    + (lowest == Integer.MAX_VALUE ? 0 : lowest);
            System.out.println("[corvid] FPS profile done: " + line);
            Toasts.show("FPS Profile", line);
        }
    }
}
