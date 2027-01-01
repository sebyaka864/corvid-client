package org.lwjgl;

import java.util.Locale;

/** LWJGL 2 LWJGLUtil: platform detection and property helpers used by Minecraft, Forge and mods. */
public final class LWJGLUtil {
    private LWJGLUtil() {}

    public static final int PLATFORM_LINUX = 1;
    public static final int PLATFORM_MACOSX = 2;
    public static final int PLATFORM_WINDOWS = 3;
    public static final String PLATFORM_LINUX_NAME = "linux";
    public static final String PLATFORM_MACOSX_NAME = "macosx";
    public static final String PLATFORM_WINDOWS_NAME = "windows";

    public static final boolean DEBUG = Boolean.getBoolean("org.lwjgl.util.Debug");
    public static final boolean CHECKS = !Boolean.getBoolean("org.lwjgl.util.NoChecks");

    private static final int PLATFORM;

    static {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (os.startsWith("windows")) {
            PLATFORM = PLATFORM_WINDOWS;
        } else if (os.startsWith("mac") || os.startsWith("darwin")) {
            PLATFORM = PLATFORM_MACOSX;
        } else {
            PLATFORM = PLATFORM_LINUX;
        }
    }

    public static int getPlatform() {
        return PLATFORM;
    }

    public static String getPlatformName() {
        switch (PLATFORM) {
            case PLATFORM_WINDOWS: return PLATFORM_WINDOWS_NAME;
            case PLATFORM_MACOSX: return PLATFORM_MACOSX_NAME;
            default: return PLATFORM_LINUX_NAME;
        }
    }

    public static boolean isMacOSXEqualsOrBetterThan(int major, int minor) {
        if (PLATFORM != PLATFORM_MACOSX) {
            return false;
        }
        String[] v = System.getProperty("os.version", "0.0").split("\\.");
        try {
            int ma = Integer.parseInt(v[0]);
            int mi = v.length > 1 ? Integer.parseInt(v[1]) : 0;
            return ma > major || (ma == major && mi >= minor);
        } catch (NumberFormatException e) {
            return false;
        }
    }

    public static String getPrivilegedProperty(String name) {
        return System.getProperty(name);
    }

    public static boolean getPrivilegedBoolean(String name) {
        return Boolean.getBoolean(name);
    }

    public static Integer getPrivilegedInteger(String name) {
        return Integer.getInteger(name);
    }

    public static Integer getPrivilegedInteger(String name, int def) {
        return Integer.getInteger(name, def);
    }

    public static void log(CharSequence msg) {
        if (DEBUG) {
            System.err.println("[LWJGL] " + msg);
        }
    }
}
