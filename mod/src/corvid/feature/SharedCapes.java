package corvid.feature;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import javax.imageio.ImageIO;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.client.Minecraft;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.ResourceLocation;

/**
 * Capes Corvid players shared from the launcher. The market workflow (tools/capes.py) keeps only posts signed with the
 * account's own Mojang key on the market branch: capes/index.json maps each UUID to its file's SHA-256, and each file
 * is checked against it here before it is shown.
 */
public final class SharedCapes {
    private static final String BASE = ProfileMarket.MARKET + "capes/";
    private static final long REFRESH_MS = 10 * 60_000L;
    private static final int MAX_INDEX = 2 << 20, MAX_CAPE = 64 * 1024;
    private static volatile Map<String, String> index = Collections.emptyMap();
    private static final Map<String, ResourceLocation> textures = new HashMap<>();
    private static final Map<String, BufferedImage> ready = new ConcurrentHashMap<>();
    private static final Set<String> asked = ConcurrentHashMap.newKeySet();
    private static long fetched;
    /** Self-test: capes put on players. */
    public static int applied;

    private SharedCapes() {
    }

    public static void tick(Minecraft mc) {
        long now = System.currentTimeMillis();
        if (now - fetched > REFRESH_MS) {
            fetched = now;
            start(SharedCapes::loadIndex);
        }
        if (mc.getNetHandler() == null || index.isEmpty()) {
            return;
        }
        boolean own = corvid.Modules.get("cape").enabled();
        for (NetworkPlayerInfo info : mc.getNetHandler().getPlayerInfoMap()) {
            if (info.getGameProfile().getId() == null) {
                continue;
            }
            String id = info.getGameProfile().getId().toString().replace("-", "");
            String sha = index.get(id);
            if (sha == null || own && mc.thePlayer != null && info.getGameProfile().getId().equals(mc.thePlayer.getUniqueID())) {
                continue;
            }
            ResourceLocation texture = textures.get(sha);
            if (texture == null) {
                BufferedImage image = ready.remove(sha);
                if (image == null) {
                    if (asked.add(sha)) {
                        start(() -> download(id, sha));
                    }
                    continue;
                }
                texture = mc.getTextureManager().getDynamicTextureLocation("corvid_cape_" + sha.substring(0, 12), new DynamicTexture(image));
                textures.put(sha, texture);
            }
            try {
                Field field = Cape.field();
                if (field.get(info) != texture) {
                    field.set(info, texture);
                    applied++;
                }
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    /** Self-test: a cape for a UUID as if it came from the market branch. */
    public static void offer(String uuid, String sha, BufferedImage image) {
        Map<String, String> next = new HashMap<>(index);
        next.put(uuid.replace("-", ""), sha);
        index = next;
        ready.put(sha, image);
        asked.add(sha);
        fetched = System.currentTimeMillis();
    }

    private static void start(Runnable work) {
        Thread t = new Thread(work, "Corvid capes");
        t.setDaemon(true);
        t.start();
    }

    private static void loadIndex() {
        try {
            JsonObject json = new JsonParser().parse(new String(get(BASE + "index.json", MAX_INDEX), "UTF-8")).getAsJsonObject();
            Map<String, String> next = new HashMap<>();
            for (Map.Entry<String, JsonElement> e : json.entrySet()) {
                String sha = e.getValue().getAsJsonObject().get("sha").getAsString();
                if (e.getKey().matches("[0-9a-f]{32}") && sha.matches("[0-9a-f]{64}")) {
                    next.put(e.getKey(), sha);
                }
            }
            index = next;
        } catch (Exception e) {
            System.out.println("[corvid] capes: " + e);
        }
    }

    private static void download(String uuid, String sha) {
        try {
            byte[] data = get(BASE + uuid + ".png", MAX_CAPE);
            StringBuilder hex = new StringBuilder();
            for (byte b : MessageDigest.getInstance("SHA-256").digest(data)) {
                hex.append(String.format("%02x", b));
            }
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(data));
            if (!hex.toString().equals(sha) || image == null || image.getWidth() != 2 * image.getHeight() || image.getWidth() > 1024) {
                return;
            }
            ready.put(sha, image);
        } catch (Exception e) {
            asked.remove(sha);
            System.out.println("[corvid] cape " + uuid + ": " + e);
        }
    }

    private static byte[] get(String url, int limit) throws java.io.IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10_000);
        c.setReadTimeout(15_000);
        c.setRequestProperty("User-Agent", "Corvid");
        if (c.getResponseCode() == 404) {
            return "{}".getBytes("UTF-8");
        }
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0;) {
                out.write(buf, 0, n);
                if (out.size() > limit) {
                    throw new java.io.IOException("too big");
                }
            }
            return out.toByteArray();
        }
    }
}
