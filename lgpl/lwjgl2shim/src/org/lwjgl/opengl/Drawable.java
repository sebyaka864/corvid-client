package org.lwjgl.opengl;

import org.lwjgl.LWJGLException;

/** LWJGL 2 Drawable: something owning a GL context that can be made current on a thread. */
public interface Drawable {
    boolean isCurrent() throws LWJGLException;

    void makeCurrent() throws LWJGLException;

    void releaseContext() throws LWJGLException;

    void destroy();

    /** GLFW window handle backing this drawable (shim-only). */
    long handle();
}
