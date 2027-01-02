package org.lwjgl.opengl;

/** LWJGL 2's receiver of OpenGL debug messages; GLCompat hands it to LWJGL 3. */
public final class ARBDebugOutputCallback {
    public interface Handler {
        void handleMessage(int source, int type, int id, int severity, String message);
    }

    private final Handler handler;

    public ARBDebugOutputCallback() {
        this((source, type, id, severity, message) ->
                System.err.println("[LWJGL] OpenGL debug message " + id + ": " + message));
    }

    public ARBDebugOutputCallback(Handler handler) {
        this.handler = handler;
    }

    public GLDebugMessageARBCallback forLwjgl3() {
        return GLDebugMessageARBCallback.create((source, type, id, severity, length, message, user) ->
                handler.handleMessage(source, type, id, severity, GLDebugMessageARBCallback.getMessage(length, message)));
    }
}
