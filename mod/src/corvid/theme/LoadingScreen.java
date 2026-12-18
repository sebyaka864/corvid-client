package corvid.theme;

import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.Iterator;

import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.GL11;

import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.texture.TextureUtil;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraftforge.fml.common.ProgressManager;

/**
 * Corvid's loading screen, from the first frame to the title screen: the crow and the wordmark in the middle, a thin
 * bar with how far loading is, and what is loading now. Minecraft would show one still picture (Forge's own screen is
 * off, see ScreenTransformer); here every step of Forge's progress (ProgressManager) draws a new frame on the game's
 * own thread, at most 60 times a second, so it moves and the window keeps answering.
 */
public final class LoadingScreen {
    private static Thread thread;
    private static long last, start;
    private static int emblem = -1, wordmark = -1, text = -1, wordW, wordH, textW, textH;
    private static String textShown;
    private static boolean failed;
    private static float shownProgress;

    private LoadingScreen() {
    }

    /** Minecraft.drawSplashScreen: the first frame. */
    public static void first() {
        thread = Thread.currentThread();
        start = System.currentTimeMillis();
        draw();
    }

    /** ProgressManager, after each push, step and pop. */
    public static void update() {
        if (thread == null && org.lwjgl.opengl.Display.isCreated()) {
            try {
                if (org.lwjgl.opengl.Display.isCurrent()) {
                    thread = Thread.currentThread();
                    start = System.currentTimeMillis();
                }
            } catch (org.lwjgl.LWJGLException e) {
                return;
            }
        }
        if (thread != Thread.currentThread() || failed || System.currentTimeMillis() - last < 16) {
            return;
        }
        draw();
    }

    private static void draw() {
        try {
            frame();
        } catch (Throwable t) {
            failed = true;
            System.out.println("[corvid] loading screen off: " + t);
        }
    }

    private static void frame() throws Exception {
        last = System.currentTimeMillis();
        frames++;
        if (emblem < 0) {
            accent = savedAccent();
            emblem = upload(tinted(read("emblem.png")));
            BufferedImage atlas = tinted(read("logo.png"));
            int u = atlas.getWidth() / 256;
            BufferedImage word = new BufferedImage(274 * u, 44 * u, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = word.createGraphics();
            g.drawImage(atlas.getSubimage(0, 0, 155 * u, 44 * u), 0, 0, null);
            g.drawImage(atlas.getSubimage(0, 45 * u, 119 * u, 44 * u), 155 * u, 0, null);
            g.dispose();
            wordW = word.getWidth();
            wordH = word.getHeight();
            wordmark = upload(word);
        }
        String step = step();
        float progress = progress();
        shownProgress += (progress - shownProgress) * 0.35f;
        int w = Display.getWidth(), h = Display.getHeight();
        GlStateManager.viewport(0, 0, w, h);
        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.loadIdentity();
        GlStateManager.ortho(0, w, h, 0, 1000, 3000);
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.loadIdentity();
        GlStateManager.translate(0, 0, -2000);
        GlStateManager.disableLighting();
        GlStateManager.disableFog();
        GlStateManager.disableDepth();
        GlStateManager.disableAlpha();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.clearColor(0, 0, 0, 1);
        GlStateManager.clear(GL11.GL_COLOR_BUFFER_BIT);

        GlStateManager.disableTexture2D();
        quad(0, 0, w, h, 0xFF0B0B0F, 0xFF17151C);
        float unit = Math.min(w, h) / 480f;
        float cx = w / 2f, cy = h / 2f - 30 * unit;
        // A soft red light behind the crow, breathing slowly.
        float breathe = 0.5f + 0.5f * (float) Math.sin((System.currentTimeMillis() - start) / 700.0);
        float glow = 120 * unit;
        GlStateManager.disableCull();
        radial(cx, cy, glow * (0.9f + 0.1f * breathe), (int) (40 + 30 * breathe) << 24 | accent);

        // The crow eases in over the first half second (Apple's curve), then floats.
        float in = corvid.gui.Draw.apple(Math.min(1, (System.currentTimeMillis() - start) / 600f));
        float size = 150 * unit * (0.94f + 0.06f * in), float_ = (float) Math.sin((System.currentTimeMillis() - start) / 900.0) * 2 * unit;
        GlStateManager.enableTexture2D();
        image(emblem, cx - size / 2, cy - size / 2 + float_ + (1 - in) * 10 * unit, size, size, in);
        float ww = 180 * unit, wh = ww * wordH / wordW, wy = cy + size / 2 + 14 * unit;
        image(wordmark, cx - ww / 2, wy, ww, wh, in);

        float barW = 220 * unit, barH = Math.max(3, 4 * unit), by = wy + wh + 26 * unit;
        GlStateManager.disableTexture2D();
        quad(cx - barW / 2, by, cx + barW / 2, by + barH, 0x30FFFFFF, 0x30FFFFFF);
        quad(cx - barW / 2, by, cx - barW / 2 + barW * shownProgress, by + barH, 0xFF000000 | accent, 0xFF000000 | darker(accent));
        // A light running along the bar, as on a macOS install.
        float run = ((System.currentTimeMillis() - start) % 1600) / 1600f, rx = cx - barW / 2 + barW * shownProgress * run;
        fade(Math.max(cx - barW / 2, rx - 18 * unit), by, rx, by + barH, 0x00FFFFFF, 0x60FFFFFF);

        if (!step.equals(textShown)) {
            setText(step, Math.max(12, Math.round(13 * unit)));
        }
        GlStateManager.enableTexture2D();
        image(text, Math.round(cx - textW / 2f), Math.round(by + barH + 12 * unit), textW, textH, 0.85f * in);
        GlStateManager.disableBlend();
        GlStateManager.enableAlpha();
        GlStateManager.enableDepth();
        GlStateManager.enableCull();
        if (!captured && Boolean.getBoolean("corvid.selftest") && System.currentTimeMillis() - start > 2500) {
            capture(w, h);
        }
        Display.update();
    }

    /** Frames drawn; the self-test keeps one from loading as screenshots/corvid-loading.png. */
    public static int frames;
    private static boolean captured;

    private static void capture(int w, int h) throws Exception {
        captured = true;
        java.nio.ByteBuffer pixels = org.lwjgl.BufferUtils.createByteBuffer(w * h * 4);
        GL11.glReadPixels(0, 0, w, h, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int i = ((h - 1 - y) * w + x) * 4;
                img.setRGB(x, y, (pixels.get(i) & 0xFF) << 16 | (pixels.get(i + 1) & 0xFF) << 8 | pixels.get(i + 2) & 0xFF);
            }
        }
        java.io.File dir = new java.io.File("screenshots");
        dir.mkdirs();
        javax.imageio.ImageIO.write(img, "png", new java.io.File(dir, "corvid-loading.png"));
    }

    /** What is loading now: the deepest bar's title and message. */
    private static String step() {
        String title = "Starting", message = "";
        for (Iterator<ProgressManager.ProgressBar> it = ProgressManager.barIterator(); it.hasNext();) {
            ProgressManager.ProgressBar bar = it.next();
            title = bar.getTitle();
            message = bar.getMessage() == null ? "" : bar.getMessage();
        }
        String s = message.isEmpty() ? title : title + ": " + message;
        return s.length() > 70 ? s.substring(0, 67) + "..." : s;
    }

    /** How far loading is: the outer bar's steps, with the next bar's share of the current one. */
    private static float progress() {
        Iterator<ProgressManager.ProgressBar> it = ProgressManager.barIterator();
        if (!it.hasNext()) {
            return shownProgress;
        }
        ProgressManager.ProgressBar outer = it.next();
        float p = outer.getStep() / (float) Math.max(1, outer.getSteps());
        if (it.hasNext()) {
            ProgressManager.ProgressBar inner = it.next();
            p += inner.getStep() / (float) Math.max(1, inner.getSteps()) / Math.max(1, outer.getSteps());
        }
        return Math.max(shownProgress, Math.min(1, p));
    }

    private static void setText(String s, int px) {
        Font font = new Font("SansSerif", Font.PLAIN, px);
        BufferedImage probe = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        Graphics2D pg = probe.createGraphics();
        FontMetrics fm = pg.getFontMetrics(font);
        pg.dispose();
        int width = Math.max(1, fm.stringWidth(s) + 4), height = fm.getHeight() + 2;
        BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setFont(font);
        g.setColor(new java.awt.Color(0x9A9AA4));
        g.drawString(s, 2, fm.getAscent() + 1);
        g.dispose();
        if (text >= 0) {
            TextureUtil.deleteTexture(text);
        }
        text = upload(img);
        textW = width;
        textH = height;
        textShown = s;
    }

    private static final int RED = 0xE5263C;
    /** The theme's accent saved in config/corvid.json (the config is read later, when the mod loads), as RGB. */
    private static int accent = RED;

    private static int savedAccent() {
        java.io.File file = new java.io.File(net.minecraft.client.Minecraft.getMinecraft().mcDataDir, "config/corvid.json");
        try (java.io.Reader in = new java.io.InputStreamReader(new java.io.FileInputStream(file), "UTF-8")) {
            com.google.gson.JsonObject theme = new com.google.gson.JsonParser().parse(in).getAsJsonObject().getAsJsonObject("theme");
            if (theme == null || theme.has("enabled") && !theme.get("enabled").getAsBoolean()) {
                return RED;
            }
            com.google.gson.JsonObject settings = theme.getAsJsonObject("settings");
            if (settings == null || !settings.has("accent")) {
                return RED;
            }
            int rgb = (int) (settings.get("accent").getAsLong() & 0xFFFFFF);
            return rgb == (java.awt.Color.HSBtoRGB(355 / 360f, 0.85f, 1) & 0xFFFFFF) ? RED : rgb;
        } catch (java.io.IOException | RuntimeException e) {
            return RED;
        }
    }

    /** Art drawn in red, turned into the accent (Tint's recolouring), or as it is for the default accent. */
    private static BufferedImage tinted(BufferedImage image) {
        if (accent == RED) {
            return image;
        }
        int w = image.getWidth(), h = image.getHeight();
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        int[] argb = image.getRGB(0, 0, w, h, null, 0, w);
        Tint.recolour(argb, accent);
        out.setRGB(0, 0, w, h, argb, 0, w);
        return out;
    }

    private static int darker(int rgb) {
        return (rgb >> 16 & 0xFF) * 4 / 5 << 16 | (rgb >> 8 & 0xFF) * 4 / 5 << 8 | (rgb & 0xFF) * 4 / 5;
    }

    private static BufferedImage read(String name) throws Exception {
        try (InputStream in = LoadingScreen.class.getResourceAsStream("/assets/corvid/textures/gui/" + name)) {
            return javax.imageio.ImageIO.read(in);
        }
    }

    private static int upload(BufferedImage image) {
        int id = TextureUtil.glGenTextures();
        TextureUtil.uploadTextureImageAllocate(id, image, true, true);
        return id;
    }

    private static void image(int texture, float x, float y, float w, float h, float alpha) {
        GlStateManager.bindTexture(texture);
        GlStateManager.color(1, 1, 1, alpha);
        Tessellator t = Tessellator.getInstance();
        WorldRenderer r = t.getWorldRenderer();
        r.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
        r.pos(x, y + h, 0).tex(0, 1).endVertex();
        r.pos(x + w, y + h, 0).tex(1, 1).endVertex();
        r.pos(x + w, y, 0).tex(1, 0).endVertex();
        r.pos(x, y, 0).tex(0, 0).endVertex();
        t.draw();
        GlStateManager.color(1, 1, 1, 1);
    }

    private static void quad(float x1, float y1, float x2, float y2, int top, int bottom) {
        if ((top | bottom) >>> 24 == 0) {
            return;
        }
        Tessellator t = Tessellator.getInstance();
        WorldRenderer r = t.getWorldRenderer();
        r.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        color(r.pos(x1, y2, 0), bottom);
        color(r.pos(x2, y2, 0), bottom);
        color(r.pos(x2, y1, 0), top);
        color(r.pos(x1, y1, 0), top);
        t.draw();
    }

    /** A horizontal fade: `left` at x1 to `right` at x2. */
    private static void fade(float x1, float y1, float x2, float y2, int left, int right) {
        if (x2 <= x1) {
            return;
        }
        Tessellator t = Tessellator.getInstance();
        WorldRenderer r = t.getWorldRenderer();
        r.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        color(r.pos(x1, y2, 0), left);
        color(r.pos(x2, y2, 0), right);
        color(r.pos(x2, y1, 0), right);
        color(r.pos(x1, y1, 0), left);
        t.draw();
    }

    /** A round light: `color` in the middle fading to nothing at `radius`. */
    private static void radial(float cx, float cy, float radius, int color) {
        Tessellator t = Tessellator.getInstance();
        WorldRenderer r = t.getWorldRenderer();
        r.begin(GL11.GL_TRIANGLE_FAN, DefaultVertexFormats.POSITION_COLOR);
        color(r.pos(cx, cy, 0), color);
        for (int i = 0; i <= 48; i++) {
            double a = Math.PI * 2 * i / 48;
            color(r.pos(cx + Math.cos(a) * radius, cy + Math.sin(a) * radius, 0), color & 0xFFFFFF);
        }
        t.draw();
    }

    private static void color(WorldRenderer r, int c) {
        r.color(c >> 16 & 0xFF, c >> 8 & 0xFF, c & 0xFF, c >>> 24).endVertex();
    }
}
