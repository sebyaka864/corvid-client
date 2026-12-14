package corvid;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadInfo;

/**
 * When the game stops answering for 15 s (a freeze, not a crash: nothing is logged), every thread's stack goes to the
 * log once, so the cause can be found afterwards.
 */
public final class Watchdog {
    private static volatile long beat = System.currentTimeMillis();
    /** Self-test: how many times the stacks were written. */
    public static volatile int dumps;

    private Watchdog() {
    }

    private static boolean started;

    /** Each client tick; the first starts the watch (loading before it is slow on its own). */
    public static void beat() {
        beat = System.currentTimeMillis();
        if (!started) {
            started = true;
            start();
        }
    }

    private static void start() {
        Thread t = new Thread(() -> {
            boolean dumped = false;
            while (true) {
                try {
                    Thread.sleep(2000);
                } catch (InterruptedException e) {
                    return;
                }
                long quiet = System.currentTimeMillis() - beat;
                if (quiet > 15_000 && !dumped) {
                    dump("the game has not answered for " + quiet / 1000 + " s");
                    dumped = true;
                } else if (quiet < 15_000) {
                    dumped = false;
                }
            }
        }, "Corvid watchdog");
        t.setDaemon(true);
        t.start();
    }

    public static void dump(String why) {
        StringBuilder b = new StringBuilder("[corvid] FREEZE: " + why + "; every thread:\n");
        for (ThreadInfo info : ManagementFactory.getThreadMXBean().dumpAllThreads(true, true)) {
            b.append('"').append(info.getThreadName()).append("\" ").append(info.getThreadState());
            if (info.getLockName() != null) {
                b.append(" on ").append(info.getLockName());
            }
            if (info.getLockOwnerName() != null) {
                b.append(" held by \"").append(info.getLockOwnerName()).append('"');
            }
            b.append('\n');
            for (StackTraceElement e : info.getStackTrace()) {
                b.append("    at ").append(e).append('\n');
            }
        }
        System.out.println(b);
        dumps++;
    }
}
