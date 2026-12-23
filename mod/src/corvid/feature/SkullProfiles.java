package corvid.feature;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.util.Locale;
import java.util.Map;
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
    private static final Map<String, Long> asked = new ConcurrentHashMap<String, Long>();
    private static final long RETRY_MS = 5 * 60_000L;
    private static final ExecutorService lookups = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Corvid skull lookup");
        t.setDaemon(true);
        return t;
    });
    private static MethodHandle name, properties, containsKey, updateGameProfile;
    private static boolean ready, failed;

    private SkullProfiles() {
    }

    /** True the first time, and again five minutes after a lookup that found nothing (offline, too many requests to Mojang). */
    private static boolean ask(String key) {
        long now = System.currentTimeMillis();
        Long last = asked.get(key);
        if (last != null && now - last < RETRY_MS) {
            return false;
        }
        asked.put(key, now);
        return true;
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
        if (ask(key)) {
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

    private static MethodHandle newProfile, fromCache, loadSkin;
    private static Object skinType;
    private static boolean skinsReady, skinsFailed;

    /**
     * The skin of the player with this name, looked up the way a head's is (the old skins.minecraft.net address that
     * AbstractClientPlayer.getDownloadImageSkin uses is gone); null until Mojang answers, and for unknown names.
     */
    public static net.minecraft.util.ResourceLocation skin(final String playerName) {
        if (playerName == null || playerName.isEmpty() || !ready() || !skinsReady()) {
            return null;
        }
        final String key = playerName.toLowerCase(Locale.ROOT);
        Object profile = found.get(key);
        if (profile == null) {
            if (ask(key)) {
                lookups.execute(() -> {
                    try {
                        Object result = updateGameProfile.invoke(newProfile.invoke((java.util.UUID) null, playerName));
                        if (result != null && textured(result)) {
                            found.put(key, result);
                        }
                    } catch (Throwable e) {
                        System.out.println("[corvid] skin lookup for " + key + " failed: " + e);
                    }
                });
            }
            return null;
        }
        try {
            Object skins = Minecraft.getMinecraft().getSkinManager();
            Object texture = ((Map<?, ?>) fromCache.invoke(skins, profile)).get(skinType);
            return texture == null ? null : (net.minecraft.util.ResourceLocation) loadSkin.invoke(skins, texture, skinType);
        } catch (Throwable e) {
            return null;
        }
    }

    private static volatile Object own;
    private static volatile long ownAsked;
    private static String ownFor;

    /**
     * The signed-in account's skin, by the session's UUID from Mojang's session server: a lookup by name needs a running
     * server's profile cache, which the title screen has not. Null until it comes (and for offline names); asked again
     * each minute while it does not.
     */
    public static net.minecraft.util.ResourceLocation ownSkin() {
        net.minecraft.util.Session session = Minecraft.getMinecraft().getSession();
        return skinById(session.getPlayerID(), session.getUsername());
    }

    /** ownSkin for any UUID without dashes (the self-test asks for a well-known player's). */
    public static net.minecraft.util.ResourceLocation skinById(final String id, final String player) {
        if (id == null || id.length() != 32 || !ready() || !skinsReady()) {
            return null;
        }
        if (!id.equals(ownFor)) {
            ownFor = id;
            own = null;
            ownAsked = 0;
        }
        Object profile = own;
        if (profile == null) {
            long now = System.currentTimeMillis();
            if (now - ownAsked > 60_000) {
                ownAsked = now;
                lookups.execute(() -> {
                    try {
                        java.util.UUID uuid = new java.util.UUID(Long.parseUnsignedLong(id.substring(0, 16), 16), Long.parseUnsignedLong(id.substring(16), 16));
                        Minecraft mc = Minecraft.getMinecraft();
                        Object service = method(Minecraft.class, "func_152347_ac", "getSessionService").invoke(mc);
                        Object asked = newProfile.invoke(uuid, player);
                        Object filled = service.getClass().getMethod("fillProfileProperties", newProfile.type().returnType(), boolean.class)
                                .invoke(service, asked, false);
                        if (filled != null && textured(filled) && id.equals(ownFor)) {
                            own = filled;
                        }
                    } catch (Throwable e) {
                        System.out.println("[corvid] own skin not found: " + e);
                    }
                });
            }
            return null;
        }
        try {
            Object skins = Minecraft.getMinecraft().getSkinManager();
            Object texture = ((Map<?, ?>) fromCache.invoke(skins, profile)).get(skinType);
            return texture == null ? null : (net.minecraft.util.ResourceLocation) loadSkin.invoke(skins, texture, skinType);
        } catch (Throwable e) {
            return null;
        }
    }

    private static boolean skinsReady() {
        if (!skinsReady) {
            skinsReady = true;
            try {
                Class<?> gameProfile = Class.forName("com.mojang.authlib.GameProfile");
                Class<?> texture = Class.forName("com.mojang.authlib.minecraft.MinecraftProfileTexture");
                Class<?> type = Class.forName("com.mojang.authlib.minecraft.MinecraftProfileTexture$Type");
                MethodHandles.Lookup lookup = MethodHandles.publicLookup();
                newProfile = lookup.findConstructor(gameProfile, MethodType.methodType(void.class, java.util.UUID.class, String.class));
                Class<?> manager = net.minecraft.client.resources.SkinManager.class;
                fromCache = lookup.unreflect(method(manager, "func_152788_a", "loadSkinFromCache", gameProfile));
                loadSkin = lookup.unreflect(method(manager, "func_152792_a", "loadSkin", texture, type));
                skinType = type.getField("SKIN").get(null);
            } catch (ReflectiveOperationException | RuntimeException e) {
                System.out.println("[corvid] skins by name stay default: " + e);
                skinsFailed = true;
            }
        }
        return !skinsFailed;
    }

    private static Method method(Class<?> owner, String srg, String mcp, Class<?>... parameters) throws NoSuchMethodException {
        try {
            return owner.getMethod(srg, parameters);
        } catch (NoSuchMethodException e) {
            return owner.getMethod(mcp, parameters);
        }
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
