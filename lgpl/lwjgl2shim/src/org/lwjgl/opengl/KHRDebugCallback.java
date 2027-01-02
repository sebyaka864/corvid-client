package org.lwjgl.opengl;

/** LWJGL 2's receiver of OpenGL debug messages; GLCompat hands it to LWJGL 3. */
public final class KHRDebugCallback {
    public interface Handler {
        void handleMessage(int source, int type, int id, int severity, String message);
    }

    private final Handler handler;

    public KHRDebugCallback() {
        this((source, type, id, severity, message) ->
                System.err.println("[LWJGL] OpenGL debug message " + id + ": " + message));
    }

    public KHRDebugCallback(Handler handler) {
        this.handler = handler;
    }

    public GLDebugMessageCallback forLwjgl3() {
        return GLDebugMessageCallback.create((source, type, id, severity, length, message, user) ->
                handler.handleMessage(source, type, id, severity, GLDebugMessageCallback.getMessage(length, message)));
    }
}
