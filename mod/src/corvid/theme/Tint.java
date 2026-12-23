package corvid.theme;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import corvid.Modules;
import org.lwjgl.opengl.GL11;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.ResourceLocation;

/**
 * Corvid's art (panorama, menu background, emblem, wordmark, window icon) in the theme's accent colour. The art is
 * drawn in the default accent's red; each pixel's hue turns by the accent's difference from it, and its saturation and
 * (in proportion to how coloured it is) brightness follow the accent's, so greys, black and white stay as they are.
 * Pictures are recoloured on a background thread and swapped in when ready; with the default accent, or the theme off,
 * the art is used as it is.
 */
public final class Tint {
    /** The colour the art is drawn in: the theme's default accent (hue 355, saturation 85%, brightness 100%). */
    private static final float BASE_HUE = 355 / 360f, BASE_SATURATION = 0.85f;
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Corvid art colour");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });
    private static final Map<ResourceLocation, Entry> ENTRIES = new HashMap<ResourceLocation, Entry>();
    private static int iconsFor = -1, iconJobFor = -1;
    /** The window icons as drawn, by size, read once: with an animated accent they are recoloured every tick. */
    private static final Map<Integer, int[]> ICONS = new java.util.concurrent.ConcurrentHashMap<Integer, int[]>();
    /** The art as drawn, read once: with an animated accent it is recoloured every tick, and decoding was most of that. */
    /** Self-test: pictures decoded, and recoloured. */
    public static volatile int decoded, recoloured;
    private static final Map<String, Picture> ART = new java.util.concurrent.ConcurrentHashMap<String, Picture>();
    private static Future<ByteBuffer[]> iconJob;

    private Tint() {
    }

    private static final class Entry {
        final ResourceLocation source, tinted;
        DynamicTexture texture;
        int applied = -1, pendingFor = -1;
        Future<Picture> pending;
        boolean failed;

        Entry(ResourceLocation source) {
            this.source = source;
            this.tinted = new ResourceLocation("corvid", "tinted/" + source.getResourcePath());
        }
    }

    private static final class Picture {
        final int width, height;
        final int[] argb;

        Picture(int width, int height, int[] argb) {
            this.width = width;
            this.height = height;
            this.argb = argb;
        }
    }

    /** The accent the art should be in now, as RGB, or -1 for the art as drawn. */
    private static int target() {
        if (!Menus.ready) {
            return -1;
        }
        try {
            Theme theme = Modules.theme;
            int rgb = theme.accent() & 0xFFFFFF;
            return !theme.enabled() || rgb == ((int) (long) theme.accentColor.defaultValue & 0xFFFFFF) ? -1 : rgb;
        } catch (RuntimeException | LinkageError e) {
            return -1;
        }
    }

    /** The texture to bind for one of Corvid's pictures: recoloured, or the picture itself until that is ready. */
    public static ResourceLocation of(ResourceLocation source) {
        int want = target();
        if (want < 0) {
            return source;
        }
        Entry e = ENTRIES.get(source);
        if (e == null) {
            e = new Entry(source);
            ENTRIES.put(source, e);
        }
        if (e.applied == want) {
            return e.tinted;
        }
        if (e.pending != null && e.pending.isDone()) {
            try {
                upload(e, e.pending.get());
                e.applied = e.pendingFor;
            } catch (Exception | LinkageError ex) {
                e.failed = true;
                System.out.println("[corvid] " + source + " keeps its color: " + ex);
            }
            e.pending = null;
            if (e.applied == want) {
                return e.tinted;
            }
        }
        submit(e, source, want);
        if (e.applied < 0 && e.pending != null) {
            // Never in the accent yet (the game just started, a world is loading): wait for it rather than show the red art.
            try {
                upload(e, e.pending.get(3, java.util.concurrent.TimeUnit.SECONDS));
                e.applied = e.pendingFor;
                e.pending = null;
                waited++;
            } catch (java.util.concurrent.TimeoutException ex) {
                return source;
            } catch (Exception | LinkageError ex) {
                e.failed = true;
                e.pending = null;
                System.out.println("[corvid] " + source + " keeps its color: " + ex);
            }
        }
        // While the new colour is worked out, the last one stays: dragging the colour picker does not flash red.
        return e.applied >= 0 ? e.tinted : source;
    }

    /** Self-test: pictures whose first recolouring was waited for. */
    public static int waited;

    /** At start: the big pictures recoloured ahead, so the first menu and the first world load do not wait. */
    public static void warm(ResourceLocation... sources) {
        int want = target();
        if (want < 0) {
            return;
        }
        for (ResourceLocation source : sources) {
            Entry e = ENTRIES.get(source);
            if (e == null) {
                e = new Entry(source);
                ENTRIES.put(source, e);
            }
            submit(e, source, want);
        }
    }

    private static void submit(Entry e, ResourceLocation source, int want) {
        if (e.pending == null && !e.failed && e.applied != want) {
            final String path = "/assets/" + source.getResourceDomain() + "/" + source.getResourcePath();
            final int rgb = want;
            e.pendingFor = want;
            e.pending = WORKER.submit(() -> {
                Picture art = ART.get(path);
                if (art == null) {
                    BufferedImage image = read(path);
                    int w = image.getWidth(), h = image.getHeight();
                    art = new Picture(w, h, image.getRGB(0, 0, w, h, null, 0, w));
                    ART.put(path, art);
                    decoded++;
                }
                int[] argb = art.argb.clone();
                recolour(argb, rgb);
                recoloured++;
                return new Picture(art.width, art.height, argb);
            });
        }
    }

    private static void upload(Entry e, Picture p) {
        if (e.texture == null || e.texture.getTextureData().length != p.argb.length) {
            e.texture = new DynamicTexture(p.width, p.height);
            Minecraft.getMinecraft().getTextureManager().loadTexture(e.tinted, e.texture);
        }
        System.arraycopy(p.argb, 0, e.texture.getTextureData(), 0, p.argb.length);
        e.texture.updateDynamicTexture();
        MIPPED.remove(e.tinted);
    }

    /** Textures with mipmaps, so a big picture drawn small stays smooth; made again after a new upload. */
    private static final java.util.Set<ResourceLocation> MIPPED = new java.util.HashSet<ResourceLocation>();

    /** Binds a picture (of(...) for one in the accent), ready to be drawn at any size. */
    public static void bind(ResourceLocation shown) {
        Minecraft.getMinecraft().getTextureManager().bindTexture(shown);
        if (MIPPED.add(shown)) {
            // Minecraft allocates its textures with no level but the first allowed: the smaller ones would never be made or used.
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, org.lwjgl.opengl.GL12.GL_TEXTURE_MAX_LEVEL, 1000);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, org.lwjgl.opengl.GL12.GL_TEXTURE_MAX_LOD, 1000);
            org.lwjgl.opengl.GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        }
    }

    /** Resources reloaded: every texture is uploaded again, without mipmaps. */
    public static void reloaded() {
        MIPPED.clear();
    }

    private static BufferedImage read(String path) throws java.io.IOException {
        try (InputStream in = Tint.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new java.io.FileNotFoundException(path);
            }
            return javax.imageio.ImageIO.read(in);
        }
    }

    /** Turns art drawn in the default accent into the accent `rgb`, in place. */
    public static void recolour(int[] argb, int rgb) {
        float[] accent = Color.RGBtoHSB(rgb >> 16 & 0xFF, rgb >> 8 & 0xFF, rgb & 0xFF, null);
        float turn = accent[0] - BASE_HUE, saturation = accent[1] / BASE_SATURATION, brightness = accent[2];
        float[] hsb = new float[3];
        // Pictures repeat few colours: each one's result is kept by its low bits, so most pixels skip the conversion.
        int[] from = new int[1 << 14], to = new int[1 << 14];
        for (int i = 0; i < argb.length; i++) {
            int c = argb[i];
            if (c >>> 24 == 0) {
                continue;
            }
            int slot = (c * 0x9E3779B1) >>> 18;
            if (from[slot] == c) {
                argb[i] = to[slot];
                continue;
            }
            from[slot] = to[slot] = c;
            Color.RGBtoHSB(c >> 16 & 0xFF, c >> 8 & 0xFF, c & 0xFF, hsb);
            float s = hsb[1];
            if (s == 0) {
                continue;
            }
            float v = hsb[2] * (1 - s + s * brightness);
            argb[i] = to[slot] = c & 0xFF000000 | Color.HSBtoRGB(hsb[0] + turn, Math.min(1, s * saturation), v) & 0xFFFFFF;
        }
    }

    /**
     * Every client tick: the window icon follows the accent as the menus draw it, animation included. Not while playing:
     * Windows takes about half a millisecond for a new icon, a dropped frame on every tick with the accent's animation on.
     */
    public static void tick() {
        if (Minecraft.getMinecraft().currentScreen == null) {
            return;
        }
        int want = target();
        if (iconJob == null && want != iconsFor) {
            final int rgb = want;
            iconJobFor = want;
            iconJob = WORKER.submit(() -> icons(rgb));
        }
        if (iconJob != null && iconJob.isDone()) {
            try {
                ByteBuffer[] icons = iconJob.get();
                if (icons.length > 0) {
                    org.lwjgl.opengl.Display.setIcon(icons);
                }
            } catch (Exception | LinkageError e) {
                System.out.println("[corvid] window icon keeps its color: " + e);
            }
            iconsFor = iconJobFor;
            iconJob = null;
        }
    }

    /** At start, in the accent at once: made on the worker after the menu art, the red crow showed for seconds. */
    public static void windowIcon() {
        int want = target();
        ByteBuffer[] icons = icons(want);
        if (icons.length > 0) {
            org.lwjgl.opengl.Display.setIcon(icons);
        }
        iconsFor = iconJobFor = want;
        startIcon = want;
    }

    /** Self-test: the accent the window icon was set in at start (-1: as drawn). */
    public static int startIcon = -2;

    /** The window icons (16, 32 and 64 pixels) in the accent `rgb`, or as drawn for -1, as LWJGL wants them. */
    static ByteBuffer[] icons(int rgb) {
        java.util.List<ByteBuffer> icons = new java.util.ArrayList<ByteBuffer>();
        for (int size : new int[] {16, 32, 64}) {
            try {
                int[] drawn = ICONS.get(size);
                if (drawn == null) {
                    BufferedImage image = read("/assets/corvid/textures/gui/icon_" + size + ".png");
                    ICONS.put(size, drawn = image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth()));
                }
                int w = (int) Math.sqrt(drawn.length), h = w;
                int[] argb = drawn.clone();
                if (rgb >= 0) {
                    recolour(argb, rgb);
                }
                ByteBuffer pixels = ByteBuffer.allocateDirect(w * h * 4);
                for (int c : argb) {
                    pixels.put((byte) (c >> 16)).put((byte) (c >> 8)).put((byte) c).put((byte) (c >>> 24));
                }
                pixels.flip();
                icons.add(pixels);
            } catch (java.io.IOException e) {
                System.out.println("[corvid] icon " + size + ": " + e);
            }
        }
        return icons.toArray(new ByteBuffer[0]);
    }
    /** Self-test: the arrows as the pack draws them. */
    public static boolean arrowsOff;

    /** ResourcePackListEntry.drawEntry, once the arrows' texture is bound: they are drawn in the accent. */
    public static void packArrows() {
        if (Menus.ready && Modules.theme.enabled() && !arrowsOff) {
            int want = Modules.theme.accent();
            net.minecraft.client.renderer.GlStateManager.color((want >> 16 & 0xFF) / 255f, (want >> 8 & 0xFF) / 255f, (want & 0xFF) / 255f, 1);
        }
    }

    /** ResourcePackListEntry.drawEntry, before it returns. */
    public static void packArrowsDone() {
        net.minecraft.client.renderer.GlStateManager.color(1, 1, 1, 1);
    }
}
