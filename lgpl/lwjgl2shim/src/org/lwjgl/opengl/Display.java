package org.lwjgl.opengl;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.LinkedHashSet;
import java.util.Set;

import org.lwjgl.BufferUtils;
import org.lwjgl.LWJGLException;
import org.lwjgl.LWJGLUtil;
import org.lwjgl.PointerBuffer;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWErrorCallback;
import org.lwjgl.glfw.GLFWImage;
import org.lwjgl.glfw.GLFWNativeWin32;
import org.lwjgl.glfw.GLFWVidMode;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.system.MemoryStack;

/**
 * LWJGL 2 Display API implemented on GLFW (LWJGL 3).
 * Ported from legacy-lwjgl3's Display.kt (Zarzelcow, after gudenau's MC-LWJGL3) and extended with
 * what Minecraft 1.8.9 and Forge use (drawables for the splash screen, fullscreen, framebuffer size).
 */
public final class Display {
    private Display() {}

    private static long handle;
    private static String title = "";
    private static DisplayMode mode = new DisplayMode(640, 480);
    private static boolean resizable, fullscreen, vsync, resized;
    private static int width, height;          // framebuffer size (what GL renders to)
    private static int x = -1, y = -1;         // requested window position
    private static ByteBuffer[] cachedIcons;
    private static GLCapabilities caps;
    private static final Drawable DRAWABLE = new MainDrawable();
    // Mods read the Windows handle through this private field of LWJGL 2.
    private static final WindowsDisplay display_impl = new WindowsDisplay();

    // ---------------- creation ----------------

    public static void create() throws LWJGLException {
        create(new PixelFormat());
    }

    public static void create(PixelFormat format) throws LWJGLException {
        create(format, (Drawable) null);
    }

    public static void create(PixelFormat format, Drawable shared) throws LWJGLException {
        create(format, shared, null);
    }

    public static void create(PixelFormat format, ContextAttribs attribs) throws LWJGLException {
        create(format, null, attribs);
    }

    // shortcut: only the debug bit of attribs is used, the version and profile when a 1.8.9 mod needs another than the game's.
    public static void create(PixelFormat format, Drawable shared, ContextAttribs attribs) throws LWJGLException {
        if (handle != 0) {
            throw new IllegalStateException("Display is already created");
        }
        GLFWErrorCallback.createPrint(System.err).set();
        if (!GLFW.glfwInit()) {
            throw new LWJGLException("Unable to initialize GLFW");
        }
        if (format == null) {
            format = new PixelFormat();
        }
        GLFW.glfwDefaultWindowHints();
        GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE);
        GLFW.glfwWindowHint(GLFW.GLFW_RESIZABLE, resizable ? GLFW.GLFW_TRUE : GLFW.GLFW_FALSE);
        GLFW.glfwWindowHint(GLFW.GLFW_DEPTH_BITS, Math.max(format.getDepthBits(), 24));
        GLFW.glfwWindowHint(GLFW.GLFW_STENCIL_BITS, Math.max(format.getStencilBits(), 8));
        GLFW.glfwWindowHint(GLFW.GLFW_ALPHA_BITS, format.getAlphaBits());
        // One pixel for each of the mouse's steps, as in LWJGL 2: on Retina and scaled Wayland screens they would differ.
        GLFW.glfwWindowHint(GLFW.GLFW_SCALE_FRAMEBUFFER, GLFW.GLFW_FALSE);
        if (format.getSamples() > 0) {
            GLFW.glfwWindowHint(GLFW.GLFW_SAMPLES, format.getSamples());
        }
        if (attribs != null && attribs.isDebug()) {
            GLFW.glfwWindowHint(GLFW.GLFW_OPENGL_DEBUG_CONTEXT, GLFW.GLFW_TRUE);
        }
        long share = shared != null ? shared.handle() : 0L;
        handle = GLFW.glfwCreateWindow(mode.getWidth(), mode.getHeight(), title, 0L, share);
        if (handle == 0) {
            throw new LWJGLException("Could not create the GLFW window");
        }
        if (LWJGLUtil.getPlatform() == LWJGLUtil.PLATFORM_WINDOWS) {
            display_impl.hwnd = GLFWNativeWin32.glfwGetWin32Window(handle);
        }
        GLFW.glfwSetWindowSizeLimits(handle, 1, 1, GLFW.GLFW_DONT_CARE, GLFW.GLFW_DONT_CARE);
        center();
        GLFW.glfwSetFramebufferSizeCallback(handle, (w, fw, fh) -> {
            if (fw > 0 && fh > 0 && (fw != width || fh != height)) {
                width = fw;
                height = fh;
                resized = true;
            }
        });
        readFramebufferSize();
        int[] placement = REMEMBER_WINDOW ? readPlacement() : null;
        if (placement != null) {
            GLFW.glfwSetWindowSize(handle, placement[2], placement[3]);
            GLFW.glfwSetWindowPos(handle, placement[0], placement[1]);
            readFramebufferSize();
            resized = true;
            normalX = placement[0];
            normalY = placement[1];
            normalW = placement[2];
            normalH = placement[3];
        }
        trackPlacement();
        GLFW.glfwMakeContextCurrent(handle);
        caps = GL.createCapabilities();
        GLFW.glfwSwapInterval(vsync ? 1 : 0);
        Mouse.create();
        Keyboard.create();
        if (cachedIcons != null) {
            applyIcons();
        }
        applyWindowTheme();
        // the Windows theme can change while the game runs: re-apply whenever the window gets focus
        GLFW.glfwSetWindowFocusCallback(handle, (w, focused) -> {
            if (focused) {
                applyWindowTheme();
            }
        });
        // A black first frame: until the game draws, a new window shows white.
        GL11C.glClearColor(0, 0, 0, 1);
        GL11C.glClear(GL11C.GL_COLOR_BUFFER_BIT);
        GLFW.glfwSwapBuffers(handle);
        GLFW.glfwShowWindow(handle);
        if (placement != null && placement[4] != 0) {
            if (fullscreen) {
                maximizeAfterFullscreen = true;
            } else {
                GLFW.glfwMaximizeWindow(handle);
            }
        }
        GLFW.glfwFocusWindow(handle);
        if (fullscreen) {
            applyFullscreen();
        }
    }

    private static java.lang.reflect.Method windowTheme;
    private static boolean windowThemeMissing;

    /**
     * Light or dark title bar following the Windows app theme (like Cleanroom). The Win32 calls live in
     * boot.jar (dev.modern189.boot.WindowTheme, Java 25 FFM); this jar is Java 8 bytecode, so we reach it
     * by reflection. Does nothing on other systems or without the agent.
     */
    private static void applyWindowTheme() {
        if (windowThemeMissing || display_impl.hwnd == 0) {
            return;
        }
        try {
            if (windowTheme == null) {
                windowTheme = Class.forName("dev.modern189.boot.WindowTheme").getMethod("apply", long.class);
            }
            windowTheme.invoke(null, display_impl.hwnd);
        } catch (Throwable t) {
            windowThemeMissing = true;
            System.err.println("[modern189] window theme unavailable: " + t);
        }
    }

    private static void center() {
        GLFWVidMode vm = GLFW.glfwGetVideoMode(GLFW.glfwGetPrimaryMonitor());
        int px = x, py = y;
        if ((px < 0 || py < 0) && vm != null) {
            px = (vm.width() - mode.getWidth()) / 2;
            py = (vm.height() - mode.getHeight()) / 2;
        }
        GLFW.glfwSetWindowPos(handle, Math.max(px, 0), Math.max(py, 30));
    }

    // ---------------- window placement between starts ----------------

    private static final boolean REMEMBER_WINDOW = org.lwjgl.legacy.Modern189Config.get("rememberWindow", true);
    private static final java.io.File PLACEMENT = new java.io.File("config", "modern189-window.properties");
    /**
     * The last windowed (not fullscreen, minimized or maximized) position and size, and whether it was maximized: what
     * leaving fullscreen goes back to, and what is saved. No size when the game started in fullscreen.
     */
    private static int normalX, normalY, normalW, normalH;
    private static boolean normalMaximized, maximizeAfterFullscreen;
    /** Until the next frame: Minecraft makes the window as large as the monitor right before it asks for fullscreen. */
    private static boolean beforeFullscreen;

    private static void trackPlacement() {
        rememberNormal();
        GLFW.glfwSetWindowPosCallback(handle, (w, px, py) -> rememberNormal());
        GLFW.glfwSetWindowSizeCallback(handle, (w, sw, sh) -> rememberNormal());
        GLFW.glfwSetWindowMaximizeCallback(handle, (w, maximized) -> {
            if (!fullscreen) {
                normalMaximized = maximized;
            }
        });
    }

    private static void rememberNormal() {
        if (fullscreen || beforeFullscreen || GLFW.glfwGetWindowAttrib(handle, GLFW.GLFW_ICONIFIED) == GLFW.GLFW_TRUE
                || GLFW.glfwGetWindowAttrib(handle, GLFW.GLFW_MAXIMIZED) == GLFW.GLFW_TRUE) {
            return;
        }
        try (MemoryStack s = MemoryStack.stackPush()) {
            IntBuffer a = s.mallocInt(1), b = s.mallocInt(1);
            GLFW.glfwGetWindowPos(handle, a, b);
            normalX = a.get(0);
            normalY = b.get(0);
            GLFW.glfwGetWindowSize(handle, a, b);
            normalW = a.get(0);
            normalH = b.get(0);
        }
    }

    static void savePlacement() {
        if (normalW <= 0 || normalH <= 0) {
            return;
        }
        java.util.Properties p = new java.util.Properties();
        p.setProperty("x", String.valueOf(normalX));
        p.setProperty("y", String.valueOf(normalY));
        p.setProperty("width", String.valueOf(normalW));
        p.setProperty("height", String.valueOf(normalH));
        // Fullscreen restores a maximized window first.
        p.setProperty("maximized", String.valueOf(normalMaximized || maximizeAfterFullscreen));
        try {
            PLACEMENT.getParentFile().mkdirs();
            java.io.OutputStream out = new java.io.FileOutputStream(PLACEMENT);
            try {
                p.store(out, "modern189: the game window's last position and size (rememberWindow in modern189.properties)");
            } finally {
                out.close();
            }
        } catch (java.io.IOException e) {
            System.err.println("[modern189] window placement not saved: " + e);
        }
    }

    /** {x, y, width, height, maximized} saved at the last exit, or null if missing or no longer on any monitor. */
    static int[] readPlacement() {
        if (!PLACEMENT.isFile()) {
            return null;
        }
        java.util.Properties p = new java.util.Properties();
        try {
            java.io.InputStream in = new java.io.FileInputStream(PLACEMENT);
            try {
                p.load(in);
            } finally {
                in.close();
            }
            int[] r = {Integer.parseInt(p.getProperty("x").trim()), Integer.parseInt(p.getProperty("y").trim()),
                    Integer.parseInt(p.getProperty("width").trim()), Integer.parseInt(p.getProperty("height").trim()),
                    Boolean.parseBoolean(p.getProperty("maximized", "false").trim()) ? 1 : 0};
            int[] monitor = monitorOf(r);
            if (r[2] < 320 || r[3] < 240 || monitor == null) {
                return null;
            }
            if (r[2] >= monitor[2] && r[3] >= monitor[3] - 40 && r[4] == 0) {
                // As large as the monitor: what F11 left behind before 1.0.17. Maximized looks the same and can be made smaller.
                r = new int[] {monitor[0] + (monitor[2] - 854) / 2, monitor[1] + Math.max(30, (monitor[3] - 480) / 2), 854, 480, 1};
            }
            return r;
        } catch (java.io.IOException | RuntimeException e) {
            return null;
        }
    }

    /** {x, y, width, height} of the monitor that the middle of the title bar lies on, or null: it must be reachable. */
    private static int[] monitorOf(int[] r) {
        PointerBuffer monitors = GLFW.glfwGetMonitors();
        if (monitors == null) {
            return null;
        }
        try (MemoryStack s = MemoryStack.stackPush()) {
            IntBuffer mx = s.mallocInt(1), my = s.mallocInt(1);
            for (int i = 0; i < monitors.limit(); i++) {
                GLFWVidMode vm = GLFW.glfwGetVideoMode(monitors.get(i));
                GLFW.glfwGetMonitorPos(monitors.get(i), mx, my);
                int cx = r[0] + r[2] / 2, cy = r[1] + 10;
                if (vm != null && cx >= mx.get(0) && cx < mx.get(0) + vm.width() && cy >= my.get(0)
                        && cy < my.get(0) + vm.height()) {
                    return new int[] {mx.get(0), my.get(0), vm.width(), vm.height()};
                }
            }
        }
        return null;
    }

    private static void readFramebufferSize() {
        try (MemoryStack s = MemoryStack.stackPush()) {
            IntBuffer w = s.mallocInt(1), h = s.mallocInt(1);
            GLFW.glfwGetFramebufferSize(handle, w, h);
            width = Math.max(1, w.get(0));
            height = Math.max(1, h.get(0));
        }
    }

    public static boolean isCreated() {
        return handle != 0;
    }

    public static void destroy() {
        if (handle == 0) {
            return;
        }
        if (REMEMBER_WINDOW) {
            savePlacement();
        }
        Mouse.destroy();
        Keyboard.destroy();
        GLFW.glfwDestroyWindow(handle);
        handle = 0;
        display_impl.hwnd = 0;
        GLFW.glfwTerminate();
        GLFWErrorCallback cb = GLFW.glfwSetErrorCallback(null);
        if (cb != null) {
            cb.free();
        }
    }

    /** Native GLFW window handle (used by the input implementations). */
    public static long getHandle() {
        return handle;
    }

    // ---------------- per frame ----------------

    public static void update() {
        update(true);
    }

    public static void update(boolean processMessages) {
        swapBuffers();
        if (processMessages) {
            processMessages();
        }
    }

    public static void processMessages() {
        if (beforeFullscreen) {
            beforeFullscreen = false;
            rememberNormal();
        }
        GLFW.glfwPollEvents();
        if (Mouse.isCreated()) {
            Mouse.poll();
        }
        if (Keyboard.isCreated()) {
            Keyboard.poll();
        }
    }

    public static void swapBuffers() {
        if (handle != 0) {
            GLFW.glfwSwapBuffers(handle);
        }
    }

    public static void sync(int fps) {
        Sync.sync(fps);
    }

    public static boolean wasResized() {
        boolean r = resized;
        resized = false;
        return r;
    }

    public static boolean isCloseRequested() {
        return handle != 0 && GLFW.glfwWindowShouldClose(handle);
    }

    public static boolean isActive() {
        return handle != 0 && GLFW.glfwGetWindowAttrib(handle, GLFW.GLFW_FOCUSED) == GLFW.GLFW_TRUE;
    }

    public static boolean isVisible() {
        return handle != 0 && GLFW.glfwGetWindowAttrib(handle, GLFW.GLFW_ICONIFIED) == GLFW.GLFW_FALSE;
    }

    public static boolean isDirty() {
        return false;
    }

    // ---------------- window properties ----------------

    public static String getTitle() {
        return title;
    }

    public static void setTitle(String newTitle) {
        title = newTitle == null ? "" : newTitle;
        if (handle != 0) {
            GLFW.glfwSetWindowTitle(handle, title);
        }
    }

    public static int getWidth() {
        return handle != 0 ? width : mode.getWidth();
    }

    public static int getHeight() {
        return handle != 0 ? height : mode.getHeight();
    }

    public static int getX() {
        if (handle == 0) return x;
        try (MemoryStack s = MemoryStack.stackPush()) {
            IntBuffer px = s.mallocInt(1), py = s.mallocInt(1);
            GLFW.glfwGetWindowPos(handle, px, py);
            return px.get(0);
        }
    }

    public static int getY() {
        if (handle == 0) return y;
        try (MemoryStack s = MemoryStack.stackPush()) {
            IntBuffer px = s.mallocInt(1), py = s.mallocInt(1);
            GLFW.glfwGetWindowPos(handle, px, py);
            return py.get(0);
        }
    }

    public static void setLocation(int newX, int newY) {
        x = newX;
        y = newY;
        if (handle != 0 && !fullscreen) {
            GLFW.glfwSetWindowPos(handle, newX, newY);
        }
    }

    public static boolean isResizable() {
        return resizable;
    }

    public static void setResizable(boolean value) {
        resizable = value;
        if (handle != 0) {
            GLFW.glfwSetWindowAttrib(handle, GLFW.GLFW_RESIZABLE, value ? GLFW.GLFW_TRUE : GLFW.GLFW_FALSE);
        }
    }

    public static void setVSyncEnabled(boolean enabled) {
        vsync = enabled;
        if (handle != 0) {
            GLFW.glfwSwapInterval(enabled ? 1 : 0);
        }
    }

    public static void setSwapInterval(int interval) {
        if (handle != 0) {
            GLFW.glfwSwapInterval(interval);
        }
    }

    public static void setInitialBackground(float red, float green, float blue) {
        // GLFW clears with the first frame; nothing to do.
    }

    public static float getPixelScaleFactor() {
        return 1f;
    }

    public static String getAdapter() {
        return null;
    }

    public static String getVersion() {
        return null;
    }

    // ---------------- display modes / fullscreen ----------------

    public static DisplayMode getDisplayMode() {
        return mode;
    }

    public static void setDisplayMode(DisplayMode newMode) throws LWJGLException {
        if (newMode == null) {
            throw new NullPointerException("mode must be non-null");
        }
        mode = newMode;
        if (handle == 0) {
            return;
        }
        if (fullscreen && newMode.isFullscreenCapable()) {
            applyFullscreen();
        } else if (!fullscreen) {
            beforeFullscreen = newMode.isFullscreenCapable();
            GLFW.glfwSetWindowSize(handle, newMode.getWidth(), newMode.getHeight());
        }
    }

    public static DisplayMode getDesktopDisplayMode() {
        boolean init = handle != 0 || GLFW.glfwInit();
        // The monitor fullscreen will be on: with the primary's size a window on another one missed its resolution.
        GLFWVidMode vm = init ? GLFW.glfwGetVideoMode(handle != 0 ? currentMonitor() : GLFW.glfwGetPrimaryMonitor()) : null;
        if (vm == null) {
            return new DisplayMode(640, 480, 24, 60);
        }
        return new DisplayMode(vm.width(), vm.height(), vm.redBits() + vm.greenBits() + vm.blueBits(), vm.refreshRate());
    }

    public static DisplayMode[] getAvailableDisplayModes() throws LWJGLException {
        if (handle == 0 && !GLFW.glfwInit()) {
            throw new LWJGLException("Unable to initialize GLFW");
        }
        long monitor = handle != 0 ? currentMonitor() : GLFW.glfwGetPrimaryMonitor();
        GLFWVidMode.Buffer modes = monitor == 0 ? null : GLFW.glfwGetVideoModes(monitor);
        if (modes == null) {
            return new DisplayMode[0];
        }
        Set<DisplayMode> out = new LinkedHashSet<>();
        for (int i = 0; i < modes.limit(); i++) {
            GLFWVidMode m = modes.get(i);
            out.add(new DisplayMode(m.width(), m.height(), m.redBits() + m.greenBits() + m.blueBits(), m.refreshRate()));
        }
        return out.toArray(new DisplayMode[0]);
    }

    public static boolean isFullscreen() {
        return fullscreen;
    }

    public static void setFullscreen(boolean value) throws LWJGLException {
        if (fullscreen == value) {
            return;
        }
        if (handle == 0) {
            if (value && !mode.isFullscreenCapable()) {
                mode = getDesktopDisplayMode(); // what LWJGL 2 starts with
            }
            fullscreen = value;
            return;
        }
        if (value) {
            // A maximized window made borderless keeps Windows' maximized frame, larger than the monitor: restore it
            // first, and maximize it again when fullscreen ends.
            maximizeAfterFullscreen = GLFW.glfwGetWindowAttrib(handle, GLFW.GLFW_MAXIMIZED) == GLFW.GLFW_TRUE;
            if (maximizeAfterFullscreen) {
                GLFW.glfwRestoreWindow(handle);
            }
            fullscreen = true;
            applyFullscreen();
        } else {
            GLFW.glfwSetWindowAttrib(handle, GLFW.GLFW_DECORATED, GLFW.GLFW_TRUE);
            borderless = false;
            int w = normalW, h = normalH;
            if (w == 0 || mode.isFullscreenCapable()) { // no window to go back to, or none asked for
                w = Math.max(w, mode.getWidth());
                h = Math.max(h, mode.getHeight());
            }
            GLFW.glfwSetWindowMonitor(handle, 0L, normalX, normalY, w, h, GLFW.GLFW_DONT_CARE);
            if (normalW == 0) {
                center();
            }
            fullscreen = false; // only now: the changes above are not the player's
            rememberNormal();
            if (maximizeAfterFullscreen) {
                GLFW.glfwMaximizeWindow(handle);
                maximizeAfterFullscreen = false;
            }
        }
        readFramebufferSize();
        resized = true;
    }

    public static void setDisplayModeAndFullscreen(DisplayMode newMode) throws LWJGLException {
        mode = newMode;
        setFullscreen(true);
        if (handle != 0) {
            applyFullscreen();
        }
    }

    private static final boolean BORDERLESS = org.lwjgl.legacy.Modern189Config.get("borderlessFullscreen", true);
    private static boolean borderless;

    public static boolean isBorderless() {
        return fullscreen && borderless;
    }

    /**
     * At the desktop resolution, fullscreen is a borderless window covering the monitor the window is on: alt-tab and
     * a second screen work without a mode switch or a black flash. Another resolution, picked in the video settings,
     * still needs exclusive fullscreen.
     */
    private static void applyFullscreen() {
        long monitor = currentMonitor();
        GLFWVidMode vm = GLFW.glfwGetVideoMode(monitor);
        int w = mode.getWidth() > 0 ? mode.getWidth() : vm.width();
        int h = mode.getHeight() > 0 ? mode.getHeight() : vm.height();
        int hz = mode.getFrequency() > 0 ? mode.getFrequency() : vm.refreshRate();
        borderless = BORDERLESS && w == vm.width() && h == vm.height();
        if (borderless) {
            try (MemoryStack s = MemoryStack.stackPush()) {
                IntBuffer mx = s.mallocInt(1), my = s.mallocInt(1);
                GLFW.glfwGetMonitorPos(monitor, mx, my);
                GLFW.glfwSetWindowAttrib(handle, GLFW.GLFW_DECORATED, GLFW.GLFW_FALSE);
                GLFW.glfwSetWindowMonitor(handle, 0L, mx.get(0), my.get(0), w, h, GLFW.GLFW_DONT_CARE);
            }
        } else {
            GLFW.glfwSetWindowMonitor(handle, monitor, 0, 0, w, h, hz);
        }
        GLFW.glfwSwapInterval(vsync ? 1 : 0);
    }

    /** The monitor holding the window's center, or the primary one. */
    private static long currentMonitor() {
        long primary = GLFW.glfwGetPrimaryMonitor();
        PointerBuffer monitors = GLFW.glfwGetMonitors();
        if (monitors == null) {
            return primary;
        }
        try (MemoryStack s = MemoryStack.stackPush()) {
            IntBuffer a = s.mallocInt(1), b = s.mallocInt(1);
            GLFW.glfwGetWindowPos(handle, a, b);
            int cx = a.get(0), cy = b.get(0);
            GLFW.glfwGetWindowSize(handle, a, b);
            cx += a.get(0) / 2;
            cy += b.get(0) / 2;
            for (int i = 0; i < monitors.limit(); i++) {
                long m = monitors.get(i);
                GLFWVidMode vm = GLFW.glfwGetVideoMode(m);
                GLFW.glfwGetMonitorPos(m, a, b);
                if (vm != null && cx >= a.get(0) && cx < a.get(0) + vm.width() && cy >= b.get(0) && cy < b.get(0) + vm.height()) {
                    return m;
                }
            }
        }
        return primary;
    }

    // ---------------- icons ----------------

    public static int setIcon(ByteBuffer[] icons) {
        if (icons == null || icons.length == 0) {
            return 0;
        }
        // LWJGL 2 accepted icons before creation and heap buffers; keep direct copies.
        cachedIcons = new ByteBuffer[icons.length];
        for (int i = 0; i < icons.length; i++) {
            ByteBuffer src = icons[i].duplicate();
            src.rewind();
            ByteBuffer copy = BufferUtils.createByteBuffer(src.remaining());
            copy.put(src).flip();
            cachedIcons[i] = copy;
        }
        if (handle == 0) {
            return 0;
        }
        applyIcons();
        return 1;
    }

    private static void applyIcons() {
        int platform = GLFW.glfwGetPlatform();
        if (platform == GLFW.GLFW_PLATFORM_WAYLAND || platform == GLFW.GLFW_PLATFORM_COCOA) {
            return; // They take a window's icon from its program, and GLFW would only report an error.
        }
        try (GLFWImage.Buffer images = GLFWImage.malloc(cachedIcons.length)) {
            for (int i = 0; i < cachedIcons.length; i++) {
                int dim = (int) Math.sqrt(cachedIcons[i].remaining() / 4.0);
                images.position(i);
                images.width(dim).height(dim).pixels(cachedIcons[i]);
            }
            images.position(0);
            GLFW.glfwSetWindowIcon(handle, images);
        }
    }

    // ---------------- contexts (Forge splash screen) ----------------

    public static Drawable getDrawable() {
        return DRAWABLE;
    }

    public static boolean isCurrent() throws LWJGLException {
        return DRAWABLE.isCurrent();
    }

    public static void makeCurrent() throws LWJGLException {
        DRAWABLE.makeCurrent();
    }

    public static void releaseContext() throws LWJGLException {
        DRAWABLE.releaseContext();
    }

    static GLCapabilities capabilities() {
        return caps;
    }

    private static final class MainDrawable implements Drawable {
        @Override
        public boolean isCurrent() {
            return handle != 0 && GLFW.glfwGetCurrentContext() == handle;
        }

        @Override
        public void makeCurrent() throws LWJGLException {
            if (handle == 0) {
                throw new LWJGLException("No window");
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
            Display.destroy();
        }

        @Override
        public long handle() {
            return handle;
        }
    }
}
