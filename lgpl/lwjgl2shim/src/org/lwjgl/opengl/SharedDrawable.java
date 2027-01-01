package org.lwjgl.opengl;

import org.lwjgl.LWJGLException;
import org.lwjgl.glfw.GLFW;

/**
 * LWJGL 2 SharedDrawable: a context sharing objects with another drawable, usable from another
 * thread. Backed by a hidden 1x1 GLFW window created with the other window as share target.
 */
public final class SharedDrawable implements Drawable {
    private long handle;
    private GLCapabilities caps;

    public SharedDrawable(Drawable drawable) throws LWJGLException {
        long share = drawable == null ? 0L : drawable.handle();
        long previous = GLFW.glfwGetCurrentContext();
        GLFW.glfwDefaultWindowHints();
        GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE);
        handle = GLFW.glfwCreateWindow(1, 1, "", 0L, share);
        if (handle == 0) {
            throw new LWJGLException("Could not create shared context");
        }
        GLFW.glfwMakeContextCurrent(handle);
        caps = GL.createCapabilities();
        GLFW.glfwMakeContextCurrent(previous);
        GL.setCapabilities(previous == 0 ? null : Display.capabilities());
    }

    @Override
    public boolean isCurrent() {
        return handle != 0 && GLFW.glfwGetCurrentContext() == handle;
    }

    @Override
    public void makeCurrent() throws LWJGLException {
        if (handle == 0) {
            throw new LWJGLException("Destroyed");
        }
        GLFW.glfwMakeContextCurrent(handle);
        GL.setCapabilities(caps);
    }

    @Override
    public void releaseContext() {
        if (isCurrent()) {
            GLFW.glfwMakeContextCurrent(0L);
            GL.setCapabilities(null);
        }
    }

    @Override
    public void destroy() {
        if (handle != 0) {
            releaseContext();
            GLFW.glfwDestroyWindow(handle);
            handle = 0;
        }
    }

    @Override
    public long handle() {
        return handle;
    }
}
