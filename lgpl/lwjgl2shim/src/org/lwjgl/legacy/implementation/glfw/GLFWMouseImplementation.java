package org.lwjgl.legacy.implementation.glfw;

import org.lwjgl.glfw.*;
import org.lwjgl.legacy.implementation.input.MouseImplementation;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.EventQueue;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;

/**
 * @author Zarzelcow
 * @created 28/09/2022 - 8:58 PM
 */
public class GLFWMouseImplementation implements MouseImplementation {
    private static final boolean RAW_INPUT = org.lwjgl.legacy.Modern189Config.get("rawMouseInput", true)
            && !Mouse.getPrivilegedBoolean("org.lwjgl.input.Mouse.disableRawInput");
    private GLFWMouseButtonCallback buttonCallback;
    private GLFWCursorPosCallback posCallback;
    private GLFWScrollCallback scrollCallback;
    private GLFWCursorEnterCallback cursorEnterCallback;
    private long windowHandle;
    private boolean grabbed;
    private boolean isInsideWindow;

    private final EventQueue event_queue = new EventQueue(Mouse.EVENT_SIZE);

    private final ByteBuffer tmp_event = ByteBuffer.allocate(Mouse.EVENT_SIZE);

    private int last_x;
    /** From the top of the window, as GLFW counts: from the bottom, a change of its height (F11) would be a motion. */
    private int last_y;
    private int accum_dx;
    private int accum_dy;
    private int accum_dz;
    /** Part of a notch turned by a smooth wheel or a touchpad and not given to the game yet, in {@link #NOTCH}s. */
    private int wheel;
    /** What LWJGL 2 gave for a notch of the wheel: some mods divide by it. */
    private static final int NOTCH = 120;
    private byte[] button_states = new byte[this.getButtonCount()];
    private long last_event_nanos;

    @Override
    public void createMouse() {
        this.windowHandle = Display.getHandle();
        if (RAW_INPUT && GLFW.glfwRawMouseMotionSupported()) {
            // Mouse movement straight from the device while grabbed, without the system's pointer acceleration (like
            // 1.15+). Once: a mod with a switch for it (Corvid) was overruled at every grab.
            GLFW.glfwSetInputMode(this.windowHandle, GLFW.GLFW_RAW_MOUSE_MOTION, GLFW.GLFW_TRUE);
        }

        this.buttonCallback = GLFWMouseButtonCallback.create((window, button, action, mods) -> {
            byte state = action == GLFW.GLFW_PRESS ? (byte)1 : (byte)0;
            putMouseEvent((byte) button, state, 0, System.nanoTime());
            if (button < button_states.length)
                button_states[button] = state;
        });
        this.posCallback = GLFWCursorPosCallback.create((window, xpos, ypos) -> {
            int x = (int) xpos;
            int y = (int) ypos;
            int dx = x - last_x;
            int dy = last_y - y;
            if (dx != 0 || dy != 0) {
                accum_dx += dx;
                accum_dy += dy;
                last_x = x;
                last_y = y;
                long nanos = System.nanoTime();
                if (grabbed) {
                    putMotion(dx, dy, true, nanos);
                } else {
                    putMotion(x, fromBottom(y), false, nanos);
                }
            }
        });
        this.scrollCallback = GLFWScrollCallback.create((window, xoffset, yoffset) -> {
            int turned = (int) Math.round(yoffset * NOTCH);
            wheel = (wheel ^ turned) < 0 ? turned : wheel + turned;
            // Whole notches only: the game takes any event for one, however small.
            int notches = wheel / NOTCH * NOTCH;
            if (notches != 0) {
                wheel -= notches;
                accum_dz += notches;
                putMouseEvent((byte)-1, (byte)0, notches, System.nanoTime());
            }
        });
        this.cursorEnterCallback = GLFWCursorEnterCallback.create((window, entered) -> this.isInsideWindow = entered);

        GLFW.glfwSetMouseButtonCallback(this.windowHandle, this.buttonCallback);
        GLFW.glfwSetCursorPosCallback(this.windowHandle, this.posCallback);
        GLFW.glfwSetScrollCallback(this.windowHandle, this.scrollCallback);
        GLFW.glfwSetCursorEnterCallback(this.windowHandle, this.cursorEnterCallback);
    }

    private void putMouseEvent(byte button, byte state, int dz, long nanos) {
        if (grabbed)
            putMouseEventWithCoords(button, state, 0, 0, dz, nanos);
        else
            putMouseEventWithCoords(button, state, last_x, fromBottom(last_y), dz, nanos);
    }

    private static int fromBottom(int y) {
        return Display.getHeight() - 1 - y;
    }

    /**
     * modern189: a motion event right after another motion event is folded into it (deltas added when
     * grabbed, position replaced otherwise). Minecraft 1.8.9 reads mouse events only 20 times a second,
     * so a 4000 Hz mouse would otherwise produce ~200 events per tick, fill the 200-slot queue and lose
     * clicks. Button and wheel events are never merged, so clicks keep their order and are never dropped.
     * Event layout: button(1) state(1) x(4) y(4) dz(4) nanos(8).
     */
    private void putMotion(final int c1, final int c2, final boolean relative, final long nanos) {
        boolean merged = event_queue.mergeLast((q, off) -> {
            if (q.get(off) != (byte) -1 || q.getInt(off + 10) != 0) {
                return false; // last event is a button or wheel event
            }
            q.putInt(off + 2, relative ? q.getInt(off + 2) + c1 : c1);
            q.putInt(off + 6, relative ? q.getInt(off + 6) + c2 : c2);
            q.putLong(off + 14, nanos);
            return true;
        });
        if (merged) {
            last_event_nanos = nanos;
        } else {
            putMouseEventWithCoords((byte) -1, (byte) 0, c1, c2, 0, nanos);
        }
    }

    private void putMouseEventWithCoords(byte button, byte state, int coord1, int coord2, int dz, long nanos) {
        tmp_event.clear();
        tmp_event.put(button).put(state).putInt(coord1).putInt(coord2).putInt(dz).putLong(nanos);
        tmp_event.flip();
        event_queue.putEvent(tmp_event);
        last_event_nanos = nanos;
    }

    @Override
    public void destroyMouse() {
        this.buttonCallback.free();
        this.posCallback.free();
        this.scrollCallback.free();
        this.cursorEnterCallback.free();
    }

    private void reset() {
        this.event_queue.clearEvents();
        accum_dx = accum_dy = 0;
    }
    @Override
    public void pollMouse(IntBuffer coord_buffer, ByteBuffer buttons_buffer) {
        if (grabbed) {
            coord_buffer.put(0, accum_dx);
            coord_buffer.put(1, accum_dy);
        } else {
            coord_buffer.put(0, last_x);
            coord_buffer.put(1, fromBottom(last_y));
        }
        coord_buffer.put(2, accum_dz);
        accum_dx = accum_dy = accum_dz = 0;
        for (int i = 0; i < button_states.length; i++)
            buttons_buffer.put(i, button_states[i]);
    }

    @Override
    public void readMouse(ByteBuffer readBuffer) {
        event_queue.copyEvents(readBuffer);
    }

    @Override
    public void setCursorPosition(int x, int y) {
        GLFW.glfwSetCursorPos(this.windowHandle, x, fromBottom(y));
        syncCursor();
    }

    /**
     * modern189: motion is measured from where GLFW's cursor is now. Switching cursor modes or moving the cursor starts
     * GLFW's cursor from the system cursor, which kept moving since the last motion callback (a fast mouse moves far in
     * one frame): measured from the old spot, the first motion after closing a screen turned the view by that much.
     */
    private void syncCursor() {
        double[] x = new double[1], y = new double[1];
        GLFW.glfwGetCursorPos(this.windowHandle, x, y);
        last_x = (int) x[0];
        last_y = (int) y[0];
    }

    @Override
    public void grabMouse(boolean grab) {
        GLFW.glfwSetInputMode(this.windowHandle, GLFW.GLFW_CURSOR, grab ? GLFW.GLFW_CURSOR_DISABLED : GLFW.GLFW_CURSOR_NORMAL);
        this.grabbed = grab;
        this.reset();
        syncCursor();
    }

    @Override
    public boolean hasWheel() {
        return true;
    }

    @Override
    public int getButtonCount() {
        return GLFW.GLFW_MOUSE_BUTTON_LAST + 1;
    }

    @Override
    public boolean isInsideWindow() {
        // A grabbed cursor cannot leave, and on a Mac the game grabs it again in every frame this says it did.
        return this.grabbed || this.isInsideWindow;
    }
}
