package org.lwjgl.legacy;

/**
 * Switches from config/modern189.properties. The file is read by boot.jar (Java 25), which this Java 8 jar reaches by
 * reflection; without the agent every switch keeps its default.
 */
public final class Modern189Config {
    private Modern189Config() {
    }

    public static boolean get(String key, boolean def) {
        try {
            return (Boolean) Class.forName("dev.modern189.boot.ClientTweaks").getMethod("config", String.class, boolean.class)
                    .invoke(null, key, def);
        } catch (Throwable t) {
            return def;
        }
    }

    public static int get(String key, int def) {
        try {
            return (Integer) Class.forName("dev.modern189.boot.ClientTweaks").getMethod("config", String.class, int.class)
                    .invoke(null, key, def);
        } catch (Throwable t) {
            return def;
        }
    }
}
