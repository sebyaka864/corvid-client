package corvid;

import java.util.List;

/** Self-test only: OpenGL calls per call site (see corvid.core.GlCountTransformer). */
public final class GlCount {
    public static final long[] COUNTS = new long[65536];
    private static long frames;

    private GlCount() {
    }

    public static void reset() {
        java.util.Arrays.fill(COUNTS, 0);
        frames = Events.renderFrames;
    }

    /** Logs the call sites that sent the most calls a frame since reset, and the total. */
    @SuppressWarnings("unchecked")
    public static void dump(String scene) {
        List<String> names = (List<String>) System.getProperties().get("corvid.glcount.names");
        if (names == null) {
            return;
        }
        long f = Math.max(1, Events.renderFrames - frames), total = 0;
        Integer[] order = new Integer[Math.min(names.size(), COUNTS.length)];
        for (int i = 0; i < order.length; i++) {
            order[i] = i;
            total += COUNTS[i];
        }
        java.util.Arrays.sort(order, (a, b) -> Long.compare(COUNTS[b], COUNTS[a]));
        StringBuilder s = new StringBuilder(String.format("[corvid] GL calls in %s: %.0f a frame over %d frames", scene, total / (double) f, f));
        for (int i = 0; i < 40 && i < order.length && COUNTS[order[i]] > 0; i++) {
            s.append(String.format("%n    %8.1f  %s", COUNTS[order[i]] / (double) f, names.get(order[i])));
        }
        System.out.println(s);
    }
}
