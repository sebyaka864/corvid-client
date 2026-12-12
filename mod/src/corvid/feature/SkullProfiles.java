package corvid.feature;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import net.minecraft.client.Minecraft;

/**
 * Minecraft 1.8.9 looks up a player head's skin (TileEntitySkull.updateGameProfile: name to profile to textures, two
 * requests to Mojang) on whatever thread asks, and heads worn by entities or placed in the world ask on the client
 * thread while it draws: the game freezes until Mojang answers. On the client thread the lookup goes to a thread of
 * its own here; the head shows the default skin until the answer comes, then its own (SkinManager asks for a head's
 * textures by profile, and gets the looked-up one). Profiles are plain Objects: authlib is not in the compile stubs.
 */
public final class SkullProfiles {
    private static final Map<String, Object> found = new ConcurrentHashMap<String, Object>();
    private static final Set<String> asked = ConcurrentHashMap.newKeySet();
    private static final ExecutorService lookups = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Corvid skull lookup");
        t.setDaemon(true);
        return t;
    });
    private static MethodHandle name, properties, containsKey, updateGameProfile;
    private static boolean ready, failed;

    private SkullProfiles() {
    }

    /** TileEntitySkull.updateGameProfile: the answer for the client thread, or null to let the method look it up here. */
    public static Object update(final Object input) {
        if (input == null || !ready() || !Minecraft.getMinecraft().isCallingFromMinecraftThread()) {
            return null;
        }
        final String key = key(input);
        if (key == null || textured(input)) {
            return null;
        }
        Object known = found.get(key);
        if (known != null) {
            return known;
        }
        if (asked.add(key)) {
            lookups.execute(() -> {
                try {
                    Object result = updateGameProfile.invoke(input);
                    if (result != null && textured(result)) {
                        found.put(key, result);
                    }
                } catch (Throwable e) {
                    System.out.println("[corvid] skull lookup for " + key + " failed: " + e);
                }
            });
        }
        return input;
    }

    /** Names asked for and skins found, for the self-test. */
    public static String counts() {
        return asked.size() + " asked, " + found.size() + " found";
    }

    /** SkinManager.loadSkinFromCache: a head's profile without textures becomes the looked-up one, once there is one. */
    public static Object complete(Object profile) {
        if (profile == null || found.isEmpty() || !ready()) {
            return profile;
        }
        String key = key(profile);
        if (key == null || textured(profile)) {
            return profile;
        }
        Object known = found.get(key);
        return known != null ? known : profile;
    }

    private static String key(Object profile) {
        try {
            String n = (String) name.invoke(profile);
            return n == null || n.isEmpty() ? null : n.toLowerCase(Locale.ROOT);
        } catch (Throwable e) {
            return null;
        }
    }

    private static boolean textured(Object profile) {
        try {
            return (boolean) containsKey.invoke(properties.invoke(profile), (Object) "textures");
        } catch (Throwable e) {
            return true;
        }
    }

    private static boolean ready() {
        if (!ready) {
            ready = true;
            try {
                Class<?> gameProfile = Class.forName("com.mojang.authlib.GameProfile");
                MethodHandles.Lookup lookup = MethodHandles.publicLookup();
                name = lookup.findVirtual(gameProfile, "getName", MethodType.methodType(String.class));
                Method props = gameProfile.getMethod("getProperties");
                properties = lookup.unreflect(props);
                containsKey = lookup.findVirtual(Class.forName("com.google.common.collect.Multimap"), "containsKey",
                        MethodType.methodType(boolean.class, Object.class));
                Method update;
                try {
                    update = net.minecraft.tileentity.TileEntitySkull.class.getMethod("func_174884_b", gameProfile);
                } catch (NoSuchMethodException e) {
                    update = net.minecraft.tileentity.TileEntitySkull.class.getMethod("updateGameProfile", gameProfile);
                }
                updateGameProfile = lookup.unreflect(update);
            } catch (ReflectiveOperationException | RuntimeException e) {
                System.out.println("[corvid] skull lookups stay vanilla: " + e);
                failed = true;
            }
        }
        return !failed;
    }
}
