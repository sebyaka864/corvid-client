package corvid;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;

import net.minecraft.client.Minecraft;

/**
 * Record FPS Profile: 20 seconds of Java Flight Recorder sampling (every millisecond, where the frame time goes) saved
 * to corvid/profiles in the game folder, to find what costs frames in a real game. Nothing leaves the computer.
 */
public final class Profiler {
    private static long until;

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
            recording.getMethod("setDestination", java.nio.file.Path.class).invoke(r, file.toPath());
            recording.getMethod("setDuration", java.time.Duration.class).invoke(r, java.time.Duration.ofSeconds(20));
            recording.getMethod("start").invoke(r);
            until = System.currentTimeMillis() + 20_000;
            Toasts.show("FPS Profile", "Recording 20 seconds, keep playing");
            System.out.println("[corvid] FPS profile: " + file);
        } catch (ReflectiveOperationException | RuntimeException e) {
            Toasts.show("FPS Profile", "Not available: " + e.getClass().getSimpleName());
        }
    }
}
