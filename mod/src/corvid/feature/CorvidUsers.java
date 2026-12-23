package corvid.feature;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import org.lwjgl.opengl.GL11;

import corvid.Module;
import corvid.Setting;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ResourceLocation;

/**
 * A badge next to players who use Corvid, in the tab list and on name tags, in the colour of their theme; Corvid's
 * developers get a gold one and "(dev)" after their name. There is no Corvid server: each client posts its account's
 * UUIDs (Mojang's and the offline one for its name) and its theme colour to a public ntfy.sh topic every few hours, or
 * when the colour changes, and reads the topic's last 12 hours. Developers are listed here, not taken from the topic.
 */
public final class CorvidUsers extends Module {
    static final String TOPIC_NAME = "corvid-client-users-v1";
    private static final String TOPIC = "https://ntfy.sh/" + TOPIC_NAME;
    /**
     * The launcher counts the ids posted here in the last minutes as players online. An id is random, kept in the game
     * folder: a game started again in those minutes is still counted once.
     */
    private static final String ONLINE = "https://ntfy.sh/corvid-client-online-v1";
    private static final long BEAT_MS = 10 * 60_000L;
    private static final ResourceLocation USER = new ResourceLocation("corvid", "textures/gui/badge_user.png");
    private static final ResourceLocation DEV = new ResourceLocation("corvid", "textures/gui/badge_dev.png");
    /** alonee: Mojang's UUID and the offline one (offline servers give the name's, which anyone named so gets). */
    private static final Set<UUID> DEVS = new HashSet<UUID>(java.util.Arrays.asList(UUID.fromString("3f6a0e0c-dba4-4f95-8446-4fd124e13749"),
            offline("alonee")));
    private static final long POLL_MS = 5 * 60_000L, ANNOUNCE_MS = 6 * 3_600_000L, QUICK_MS = 30_000L, STEP_MS = 2_000L,
            SETTLE_MS = 5_000L, RETRY_MS = 5 * 60_000L;
    /** The id of the newest message read, so the reads between full ones fetch only what is new. */
    private static String lastId;
    private static final int MAX_USERS = 20000, MAX_BYTES = 4 << 20;

    private final Setting tab = add(Setting.bool("tab", "Badges in the tab list", true));
    private final Setting tags = add(Setting.bool("nametags", "Badges on name tags", true));
    private final Setting announce = add(Setting.bool("announce", "Show others you use Corvid", true));
    private final Setting capes = add(Setting.bool("capes", "Capes Corvid players shared", true));
    /** Corvid's own accent, for users whose post has no colour. */
    private static final int DEFAULT_COLOR = 0xFF2640;
    private static volatile java.util.Map<UUID, Integer> users = Collections.emptyMap();
    private static Thread worker;
    /** Self-test: badges drawn, and whether a post to the test topic came back. */
    public static long tabBadges, tagBadges, devBadges;
    public static volatile Boolean roundTrip;

    public CorvidUsers() {
        super("corvidusers", "Corvid Users", "A badge on players who use Corvid (tab list and name tags), gold for developers, and the ranks they gave (dev, tester, legend, vip)", true);
        category = "Visual";
    }

    @Override
    public void tick() {
        if (capes.on()) {
            SharedCapes.tick(mc);
        }
        Ranks.tick();
        if (worker == null) {
            worker = new Thread(CorvidUsers::run, "Corvid users");
            worker.setDaemon(true);
            worker.start();
        }
    }

    private static CorvidUsers m() {
        return corvid.Modules.corvidUsers;
    }

    private static void run() {
        long announced = 0, fullRead = 0, quickRead = 0, changedAt = 0, beat = 0, postAfter = 0;
        int announcedColor = -1, lastColor = -1;
        boolean logged = false;
        while (true) {
            try {
                if (m().enabled()) {
                    int color = ownColor();
                    long now = System.currentTimeMillis();
                    if (color != lastColor) {
                        lastColor = color;
                        changedAt = now;
                    }
                    // A colour being dragged in the picker is announced once it settles, not at every step.
                    boolean settled = color != announcedColor && now - changedAt >= SETTLE_MS;
                    if (m().announce.on() && now >= postAfter && (now - announced > ANNOUNCE_MS || settled)) {
                        // Until it goes through: a refused post is tried again in five minutes, not at every step.
                        postAfter = now + RETRY_MS;
                        post(TOPIC, own() + String.format(" #%06x", color));
                        postAfter = 0;
                        announced = now;
                        announcedColor = color;
                    }
                    if (m().announce.on() && now - beat > BEAT_MS && !Boolean.getBoolean("corvid.selftest")) {
                        beat = now;
                        post(ONLINE, onlineId());
                    }
                    if (now - fullRead > (lastId == null ? QUICK_MS : POLL_MS)) {
                        // Before the read: one that fails (offline, too many requests) waits too, not asks at every step.
                        fullRead = quickRead = now;
                        users = read(TOPIC, "12h");
                    } else if (lastId != null && now - quickRead > QUICK_MS && !FriendInvites.polling()) {
                        quickRead = now;
                        java.util.Map<UUID, Integer> added = read(TOPIC, lastId);
                        if (!added.isEmpty()) {
                            java.util.Map<UUID, Integer> all = new java.util.HashMap<UUID, Integer>(users);
                            all.putAll(added);
                            users = all;
                        }
                    }
                }
            } catch (Exception e) {
                if (!logged) {
                    System.out.println("[corvid] Corvid users not reached: " + e);
                    logged = true;
                }
            }
            try {
                Thread.sleep(STEP_MS);
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    private static String onlineId() throws java.io.IOException {
        java.nio.file.Path file = new java.io.File(mc.mcDataDir, "config/corvid-online-id").toPath();
        if (java.nio.file.Files.isRegularFile(file)) {
            String id = new String(java.nio.file.Files.readAllBytes(file), StandardCharsets.UTF_8).trim();
            if (!id.isEmpty()) {
                return id;
            }
        }
        String id = UUID.randomUUID().toString();
        java.nio.file.Files.write(file, id.getBytes(StandardCharsets.UTF_8));
        return id;
    }

    private static String own() {
        com.mojang.authlib.GameProfile profile = mc.getSession().getProfile();
        return (profile.getId() == null ? "" : profile.getId() + " ") + offline(profile.getName());
    }

    private static int ownColor() {
        return corvid.Modules.theme.accentColor.argb() & 0xFFFFFF;
    }

    static UUID offline(String name) {
        return UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8));
    }

    private static HttpURLConnection open(String url) throws java.io.IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10_000);
        c.setReadTimeout(15_000);
        c.setRequestProperty("User-Agent", "Corvid");
        return c;
    }

    private static void post(String topic, String body) throws java.io.IOException {
        HttpURLConnection c = open(topic);
        c.setRequestMethod("POST");
        c.setDoOutput(true);
        try (OutputStream out = c.getOutputStream()) {
            out.write(body.getBytes(StandardCharsets.UTF_8));
        }
        if (c.getResponseCode() != 200) {
            throw new java.io.IOException("post answered " + c.getResponseCode());
        }
        c.disconnect();
    }

    /** The UUIDs posted to the topic in the last 12 hours, with their colour (the newest post's); anything else is ignored. */
    private static java.util.Map<UUID, Integer> read(String topic) throws java.io.IOException {
        return read(topic, "12h");
    }

    private static java.util.Map<UUID, Integer> read(String topic, String since) throws java.io.IOException {
        HttpURLConnection c = open(topic + "/json?poll=1&since=" + since);
        byte[] data;
        try (InputStream in = c.getInputStream()) {
            java.io.ByteArrayOutputStream buffer = new java.io.ByteArrayOutputStream();
            byte[] chunk = new byte[8192];
            for (int n; (n = in.read(chunk)) > 0 && buffer.size() < MAX_BYTES;) {
                buffer.write(chunk, 0, n);
            }
            data = buffer.toByteArray();
        }
        java.util.Map<UUID, Integer> found = new java.util.HashMap<UUID, Integer>();
        for (String line : new String(data, StandardCharsets.UTF_8).split("\n")) {
            try {
                com.google.gson.JsonObject event = new com.google.gson.JsonParser().parse(line).getAsJsonObject();
                if (!event.has("message") || !"message".equals(event.get("event").getAsString())) {
                    continue;
                }
                if (topic.equals(TOPIC) && event.has("id")) {
                    lastId = event.get("id").getAsString();
                }
                words(event.get("message").getAsString(), found);
            } catch (RuntimeException e) {
            }
        }
        return found;
    }

    private static void words(String message, java.util.Map<UUID, Integer> found) {
        String[] words = message.split(" ", 4);
        int color = DEFAULT_COLOR;
        for (String word : words) {
            if (word.length() == 7 && word.charAt(0) == '#') {
                color = Integer.parseInt(word.substring(1), 16);
            }
        }
        for (String word : words) {
            if (found.size() < MAX_USERS && word.length() == 36) {
                found.put(UUID.fromString(word), color);
            }
        }
    }

    /** An announcement read by the friends round (which polls this topic with the others, in one request). */
    static void heard(String message) {
        java.util.Map<UUID, Integer> all = new java.util.HashMap<UUID, Integer>(users);
        try {
            words(message, all);
        } catch (RuntimeException e) {
            return;
        }
        users = all;
    }

    /** Self-test: posts a made-up UUID to a test topic and looks for it there. */
    public static void testRoundTrip() {
        Thread t = new Thread(() -> {
            try {
                String topic = "https://ntfy.sh/corvid-client-selftest-v1";
                UUID probe = UUID.randomUUID();
                post(topic, probe + " #3355ff");
                boolean found = false;
                for (int i = 0; i < 5 && !found; i++) {
                    Thread.sleep(1000);
                    found = Integer.valueOf(0x3355ff).equals(read(topic).get(probe));
                }
                roundTrip = found;
            } catch (Exception e) {
                System.out.println("[corvid] Corvid users test topic not reached: " + e);
                roundTrip = false;
            }
        }, "Corvid users test");
        t.setDaemon(true);
        t.start();
    }

    /** Self-test: counts the player as a Corvid user with this theme colour. */
    public static void addForTest(UUID id, int color) {
        java.util.Map<UUID, Integer> s = new java.util.HashMap<UUID, Integer>(users);
        s.put(id, color);
        users = s;
    }

    public static boolean isDev(UUID id) {
        return "dev".equals(rank(id));
    }

    /** dev, tester, legend, vip or null. */
    public static String rank(UUID id) {
        return id == null ? null : DEVS.contains(id) ? "dev" : Ranks.of(id);
    }

    /** The badge's colour: the player's theme (yours for you), white for the gold developer badge. */
    private static int color(UUID id) {
        if (isDev(id)) {
            return 0xFFFFFF;
        }
        if (mc.thePlayer != null && id.equals(mc.thePlayer.getUniqueID())) {
            return ownColor();
        }
        Integer c = users.get(id);
        return c == null ? DEFAULT_COLOR : c;
    }

    private static void tint(int rgb) {
        GlStateManager.color((rgb >> 16 & 0xFF) / 255f, (rgb >> 8 & 0xFF) / 255f, (rgb & 0xFF) / 255f, 1);
    }

    /** TabList: " (dev)" or another rank after the name, or nothing. */
    public static String tabSuffix(UUID id) {
        String rank = m().enabled() && m().tab.on() ? rank(id) : null;
        return rank == null ? "" : " " + Ranks.code(rank) + "(" + rank + ")";
    }

    /** The badge for this player, or null: gold for a developer, Corvid's for a user (and for you). */
    public static ResourceLocation badge(UUID id) {
        if (id == null) {
            return null;
        }
        String rank = rank(id);
        if (rank != null) {
            return rank.equals("dev") ? DEV : USER;
        }
        boolean self = mc.thePlayer != null && id.equals(mc.thePlayer.getUniqueID());
        return self || users.containsKey(id) ? USER : null;
    }

    /** TabList: the badge to draw in front of this player's name, or null (also when this is off). */
    public static ResourceLocation tabBadge(UUID id) {
        return m().enabled() && m().tab.on() ? badge(id) : null;
    }

    /** TabList: the player's 8 pixel badge at x, y. */
    public static void drawTab(ResourceLocation badge, UUID id, int x, int y) {
        corvid.theme.Tint.bind(badge);
        tint(color(id));
        Gui.drawModalRectWithCustomSizedTexture(x, y, 0, 0, 8, 8, 8, 8);
        GlStateManager.color(1, 1, 1, 1);
        tabBadges++;
        if (badge == DEV) {
            devBadges++;
        }
    }

    /**
     * Render.renderLivingLabel, for every name tag: a player's own tag (the one with their name) gets the badge left of
     * its background, and a rank such as "(dev)" right of it, in the tag's plane as vanilla lays it out.
     */
    public static void tag(Entity entity, String text, double x, double y, double z, int maxDistance) {
        if (!(entity instanceof EntityPlayer) || !m().enabled() || !m().tags.on() || !text.contains(entity.getName())) {
            return;
        }
        ResourceLocation badge = badge(entity.getUniqueID());
        RenderManager rm = mc.getRenderManager();
        if (badge == null || rm.livingPlayer == null || entity.getDistanceSqToEntity(rm.livingPlayer) > maxDistance * maxDistance) {
            return;
        }
        int half = mc.fontRendererObj.getStringWidth(text) / 2, left = -half - 11;
        float s = 0.016666668f * 1.6f;
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y + entity.height + 0.5, z);
        GL11.glNormal3f(0, 1, 0);
        GlStateManager.rotate(-rm.playerViewY, 0, 1, 0);
        GlStateManager.rotate(rm.playerViewX, 1, 0, 0);
        GlStateManager.scale(-s, -s, s);
        GlStateManager.disableLighting();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.enableTexture2D();
        tint(color(entity.getUniqueID()));
        corvid.theme.Tint.bind(badge);
        WorldRenderer w = Tessellator.getInstance().getWorldRenderer();
        w.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
        w.pos(left, -1, 0).tex(0, 0).endVertex();
        w.pos(left, 8, 0).tex(0, 1).endVertex();
        w.pos(left + 9, 8, 0).tex(1, 1).endVertex();
        w.pos(left + 9, -1, 0).tex(1, 0).endVertex();
        Tessellator.getInstance().draw();
        GlStateManager.color(1, 1, 1, 1);
        String rank = rank(entity.getUniqueID());
        if (rank != null) {
            String word = "(" + rank + ")";
            int x0 = half + 2, x1 = x0 + mc.fontRendererObj.getStringWidth(word) + 2;
            GlStateManager.depthMask(false);
            Gui.drawRect(x0, -1, x1, 8, 0x40000000);
            GlStateManager.depthMask(true);
            mc.fontRendererObj.drawString(word, x0 + 1, 0, Ranks.color(rank));
            GlStateManager.enableBlend();
        }
        GlStateManager.enableLighting();
        GlStateManager.disableBlend();
        GlStateManager.popMatrix();
        tagBadges++;
        if (badge == DEV) {
            devBadges++;
        }
    }
}
