package corvid.feature;

/**
 * GlStateManager.translate by 0, scale by 1 and rotate by 0 degrees change nothing but still cost an OpenGL call (each
 * model part moves by its offset before and after it is drawn, almost always 0): those return at once.
 */
public final class SkipIdentity {
    /** Off only to measure the difference (self-test). */
    public static volatile boolean enabled = true;
    public static long skipped;

    private SkipIdentity() {
    }
}
