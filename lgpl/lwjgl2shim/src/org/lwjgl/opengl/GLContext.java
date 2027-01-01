package org.lwjgl.opengl;

import org.lwjgl.LWJGLException;

/**
 * LWJGL 2 GLContext: per-thread ContextCapabilities built from the LWJGL 3 GLCapabilities.
 * After gudenau's MC-LWJGL3 / legacy-lwjgl3.
 */
public final class GLContext {
    private GLContext() {}

    private static final ThreadLocal<ContextCapabilities> CURRENT = new ThreadLocal<>();

    public static ContextCapabilities getCapabilities() {
        ContextCapabilities caps = CURRENT.get();
        if (caps == null) {
            try {
                caps = new ContextCapabilities(false);
            } catch (LWJGLException e) {
                throw new RuntimeException("No OpenGL context found in the current thread", e);
            }
            CURRENT.set(caps);
        }
        return caps;
    }

    static void setCapabilities(ContextCapabilities capabilities) {
        CURRENT.set(capabilities);
    }

    public static long getFunctionAddress(String function) {
        return GL.getFunctionProvider() == null ? 0L : GL.getFunctionProvider().getFunctionAddress(function);
    }
}
