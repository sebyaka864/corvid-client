package corvid.feature;

import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.InputStream;
import java.util.Arrays;
import java.nio.ByteBuffer;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import corvid.Failures;
import corvid.Module;
import corvid.Modules;
import corvid.Setting;
import corvid.theme.Menus;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.GlStateManager;

/**
 * Text everywhere Minecraft's font is used (menus, chat, HUD, nametags, signs) in a smooth font: Corvid's own
 * (Montserrat, SIL Open Font License, assets/corvid/fonts), one installed on the computer, or a .ttf/.otf file in
 * config/corvid/fonts. Each character of Minecraft's font is drawn from a sharp picture of it, with widths that match. Called from
 * FontRenderer (see corvid.core.ScreenTransformer); off, or for characters outside Minecraft's own font, Minecraft
 * draws as usual. Spaces keep Minecraft's width.
 */
public final class HdFont extends Module {
    /** Minecraft's font picture, character by character (FontRenderer's own list). */
    private static final String TABLE = "\u00c0\u00c1\u00c2\u00c8\u00ca\u00cb\u00cd\u00d3\u00d4\u00d5\u00da\u00df\u00e3\u00f5\u011f\u0130\u0131\u0152\u0153\u015e\u015f\u0174\u0175\u017e\u0207\u0000\u0000\u0000\u0000\u0000\u0000\u0000 !\"#$%&'()*+,-./0123456789:;<=>?@ABCDEFGHIJKLMNOPQRSTUVWXYZ[\\]^_`abcdefghijklmnopqrstuvwxyz{|}~\u0000\u00c7\u00fc\u00e9\u00e2\u00e4\u00e0\u00e5\u00e7\u00ea\u00eb\u00e8\u00ef\u00ee\u00ec\u00c4\u00c5\u00c9\u00e6\u00c6\u00f4\u00f6\u00f2\u00fb\u00f9\u00ff\u00d6\u00dc\u00f8\u00a3\u00d8\u00d7\u0192\u00e1\u00ed\u00f3\u00fa\u00f1\u00d1\u00aa\u00ba\u00bf\u00ae\u00ac\u00bd\u00bc\u00a1\u00ab\u00bb\u2591\u2592\u2593\u2502\u2524\u2561\u2562\u2556\u2555\u2563\u2551\u2557\u255d\u255c\u255b\u2510\u2514\u2534\u252c\u251c\u2500\u253c\u255e\u255f\u255a\u2554\u2569\u2566\u2560\u2550\u256c\u2567\u2568\u2564\u2565\u2559\u2558\u2552\u2553\u256b\u256a\u2518\u250c\u2588\u2584\u258c\u2590\u2580\u03b1\u03b2\u0393\u03c0\u03a3\u03c3\u03bc\u03c4\u03a6\u0398\u03a9\u03b4\u221e\u2205\u2208\u2229\u2261\u00b1\u2265\u2264\u2320\u2321\u00f7\u2248\u00b0\u2219\u00b7\u221a\u207f\u00b2\u25a0\u0000";
    private static final String CORVID = "Corvid", CUSTOM = "Custom";
    private static final String[] FONTS = {CORVID, "Segoe UI", "Arial", "Verdana", "Tahoma", "Calibri", "Consolas", CUSTOM};
    /**
     * Texture pixels per Minecraft font unit (its letters are 7 units tall), per character cell, and the baseline in a
     * cell, which leaves room above for accents and below for descenders. Cells are wide enough for a bold W at the
     * largest size, which a smaller cell cut off.
     */
    private static final int UNIT = 6, CELL = 96, SIZE = CELL * 16, PAD = 10, BASE = 64, LEVELS = 5;
    private static final int FALLBACK = Integer.MIN_VALUE;

    private final Setting font = add(Setting.choice("font", "Font", 0, FONTS));
    private final Setting custom = add(Setting.text("custom", "Custom font: a file in config/corvid/fonts or an installed font's name", ""));
    private final Setting bold = add(Setting.bool("bold", "Bold", false));
    private final Setting size = add(Setting.number("size", "Size (%)", 100, 80, 120, 5));

    private static int texture = -1;
    private static String built, key;
    private static long keyTime;
    private static final int[] widths = new int[256];
    /** How far right of the middle of its advance each letter's ink is centred, in font units. */
    private static final float[] inkShift = new float[256];
    private static boolean failed;
    /** Characters drawn so far; the self test checks the hook works. */
    public static int drawn;

    public HdFont() {
        super("hdfont", "Custom Font", "Smooth text across all of Minecraft in Corvid's font, or any font you want", true);
        category = "Visual";
    }

    /** Set while something draws in one font whatever the HD Font switch says: 1 this font, 2 Minecraft's. */
    public static int override;

    private static boolean applies(FontRenderer renderer) {
        return Menus.ready && !failed && (Modules.hdFont.enabled() || override == 1) && override != 2 && renderer == mc.fontRendererObj && !NameTags.inEntities()
                && !corvid.feature.Chat.vanillaFont();
    }

    /** True when renderString would be drawn by this font (FontBatch then does not replay it). */
    static boolean wraps(FontRenderer renderer) {
        return !wrapped && NameTags.target == null && applies(renderer);
    }

    private static boolean wrapped, blendWas, alphaTestWas;
    private static int srcRgb, dstRgb, srcAlpha, dstAlpha, alphaFunc;
    private static float alphaRef;

    /**
     * FontRenderer.renderString, before: some screens draw text with blending off (the HUD after the tab list, for
     * one), which turns the soft edges of the letters into hard pixels. Blending goes on and the alpha cut-off down
     * while the string is drawn; {@link #end} puts back what was there. Returns the colour to draw with: with blending
     * off Minecraft draws any text that passes the alpha test fully opaque (the scoreboard asks for 0x20 alpha and
     * relies on that), so such text keeps full alpha here too.
     */
    public static int begin(FontRenderer renderer, int color) {
        if (wrapped || NameTags.target != null || !applies(renderer)) {
            return color;
        }
        wrapped = true;
        float[] ref = new float[1];
        int[] state = corvid.GlCache.blendAndAlpha(ref);
        if (state != null) {
            blendWas = state[0] != 0;
            srcRgb = state[1];
            dstRgb = state[2];
            srcAlpha = state[3];
            dstAlpha = state[4];
            alphaTestWas = state[5] != 0;
            alphaFunc = state[6];
            alphaRef = ref[0];
        } else {
            blendWas = GL11.glIsEnabled(GL11.GL_BLEND);
            srcRgb = GL11.glGetInteger(0x80C9);
            dstRgb = GL11.glGetInteger(0x80C8);
            srcAlpha = GL11.glGetInteger(0x80CB);
            dstAlpha = GL11.glGetInteger(0x80CA);
            alphaTestWas = GL11.glIsEnabled(GL11.GL_ALPHA_TEST);
            alphaFunc = GL11.glGetInteger(GL11.GL_ALPHA_TEST_FUNC);
            alphaRef = GL11.glGetFloat(GL11.GL_ALPHA_TEST_REF);
        }
        if (!blendWas) {
            GlStateManager.disableBlend();
        }
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
        GlStateManager.alphaFunc(GL11.GL_GREATER, 0.004f);
        if (!blendWas && (color & 0xFC000000) != 0) {
            boolean passes = !alphaTestWas || (color >>> 24) / 255f > alphaRef;
            return passes ? color | 0xFF000000 : color & 0x00FFFFFF | 0x01000000;
        }
        return color;
    }

    /** FontRenderer.renderString, after. */
    public static void end() {
        if (!wrapped) {
            return;
        }
        flush();
        wrapped = false;
        GlStateManager.alphaFunc(alphaFunc, alphaRef);
        GlStateManager.tryBlendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
        if (!blendWas) {
            GlStateManager.disableBlend();
        }
    }

    /** Off only to measure the difference (self-test). */
    public static boolean batch = true;
    private static final net.minecraft.client.renderer.Tessellator BATCH = new net.minecraft.client.renderer.Tessellator(0x40000);
    private static boolean batching;

    /** FontBatch, before it takes a letter of Minecraft's font: this font's letters of the string go first. */
    static void flushLetters() {
        flush();
    }

    /** Draws the letters collected for the string, then gives OpenGL back the colour GlStateManager thinks is set. */
    private static void flush() {
        if (!batching) {
            return;
        }
        batching = false;
        // The draw makes GlStateManager forget the colour (resetColor): taken before, set again after.
        int c = corvid.GlCache.color();
        boolean known = corvid.GlCache.knowsColor();
        GlStateManager.bindTexture(texture);
        BATCH.draw();
        if (known) {
            GlStateManager.color((c >> 16 & 0xFF) / 255f, (c >> 8 & 0xFF) / 255f, (c & 0xFF) / 255f, (c >>> 24) / 255f);
        }
    }

    /**
     * True when this font draws every letter of the text (Minecraft's font, unicode off; no underline or strikethrough,
     * which Minecraft draws itself), so the letters all come through {@link #draw}.
     */
    public static boolean covers(String text) {
        FontRenderer fr = mc.fontRendererObj;
        if (!applies(fr) || fr.getUnicodeFlag() || !ensure()) {
            return false;
        }
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\u00a7') {
                if (i + 1 < text.length()) {
                    char code = Character.toLowerCase(text.charAt(++i));
                    if (code == 'm' || code == 'n') {
                        return false;
                    }
                }
            } else if (c != ' ' && (c == 0 || index(c) < 0)) {
                return false;
            }
        }
        return true;
    }

    /** The built font's key while this font draws text in the world (see covers), else null; a new key means new letters. */
    static String usable() {
        FontRenderer fr = mc.fontRendererObj;
        return applies(fr) && !fr.getUnicodeFlag() && ensure() ? built : null;
    }

    static void bindTexture() {
        GlStateManager.bindTexture(texture);
    }

    /** FontRenderer.getCharWidth: the width in font units, or FALLBACK for Minecraft's own. */
    public static int width(FontRenderer renderer, char c, boolean unicode) {
        if (unicode || c == ' ' || c == '\u00a7' || c == 0 || !applies(renderer)) {
            return FALLBACK;
        }
        int index = index(c);
        if (index < 0 || !ensure()) {
            return FALLBACK;
        }
        return widths[index];
    }

    /** TABLE.indexOf(c): printable ASCII sits at its own code there, and those are most of what is drawn. */
    public static int index(char c) {
        return c >= 32 && c < 127 ? c : TABLE.indexOf(c);
    }

    /** Self-test: characters whose index differs from TABLE.indexOf. */
    public static int indexMismatches() {
        int wrong = 0;
        for (int c = 0; c < 65536; c++) {
            if (index((char) c) != TABLE.indexOf(c)) {
                wrong++;
            }
        }
        return wrong;
    }

    /**
     * How far right of the middle of its width a text's letters are drawn (letters such as W reach past their width),
     * so a caller can centre what is seen: 0 with Minecraft's own font.
     */
    public static float inkShift(String text) {
        if (text.isEmpty() || !applies(mc.fontRendererObj) || !ensure()) {
            return 0;
        }
        int first = index(text.charAt(0)), last = index(text.charAt(text.length() - 1));
        return first < 0 || last < 0 ? 0 : (inkShift[first] + inkShift[last]) / 2;
    }

    private static final int[] QUAD = new int[24];

    private static int quadVertex(int p, float x, float y, float u, float v, int color) {
        QUAD[p] = Float.floatToRawIntBits(x);
        QUAD[p + 1] = Float.floatToRawIntBits(y);
        QUAD[p + 2] = 0;
        QUAD[p + 3] = Float.floatToRawIntBits(u);
        QUAD[p + 4] = Float.floatToRawIntBits(v);
        QUAD[p + 5] = color;
        return p + 6;
    }

    /** FontRenderer.renderDefaultChar: draws character index at x, y and returns its width, or -1 for Minecraft's. */
    public static float draw(FontRenderer renderer, float x, float y, int index, boolean italic) {
        if (index < 0 || index > 255 || TABLE.charAt(index) == 0 || !applies(renderer) || !ensure()) {
            return -1;
        }
        drawn++;
        float u = (index % 16) * CELL / (float) SIZE, v = (index / 16) * CELL / (float) SIZE, t = CELL / (float) SIZE;
        float left = x - PAD / (float) UNIT, side = CELL / (float) UNIT, skew = italic ? 1 : 0;
        y -= (BASE - 7 * UNIT) / (float) UNIT;
        if (NameTags.target != null) {
            NameTags.letter(left, y, side, skew, u, v, t, corvid.GlCache.color());
            return widths[index];
        }
        FontBatch.flush();
        if (wrapped && batch) {
            // Inside a string the letters are collected and drawn at once when it ends (see flush).
            net.minecraft.client.renderer.WorldRenderer w = BATCH.getWorldRenderer();
            if (!batching) {
                w.begin(GL11.GL_QUADS, net.minecraft.client.renderer.vertex.DefaultVertexFormats.POSITION_TEX_COLOR);
                batching = true;
            }
            int c = corvid.GlCache.color(), r = c >> 16 & 0xFF, g = c >> 8 & 0xFF, b = c & 0xFF, a = c >>> 24;
            if ((w.getVertexCount() + 4) * 6 <= w.getByteBuffer().capacity() / 4) {
                // The same bytes as the four vertices below (see NameTags.Letters), in one copy.
                int packed = a << 24 | b << 16 | g << 8 | r, p = 0;
                p = quadVertex(p, left + skew, y, u, v, packed);
                p = quadVertex(p, left - skew, y + side, u, v + t, packed);
                p = quadVertex(p, left + side - skew, y + side, u + t, v + t, packed);
                quadVertex(p, left + side + skew, y, u + t, v, packed);
                w.addVertexData(QUAD);
                return widths[index];
            }
            w.pos(left + skew, y, 0).tex(u, v).color(r, g, b, a).endVertex();
            w.pos(left - skew, y + side, 0).tex(u, v + t).color(r, g, b, a).endVertex();
            w.pos(left + side - skew, y + side, 0).tex(u + t, v + t).color(r, g, b, a).endVertex();
            w.pos(left + side + skew, y, 0).tex(u + t, v).color(r, g, b, a).endVertex();
            return widths[index];
        }
        GlStateManager.bindTexture(texture);
        GL11.glBegin(GL11.GL_TRIANGLE_STRIP);
        GL11.glTexCoord2f(u, v);
        GL11.glVertex3f(left + skew, y, 0);
        GL11.glTexCoord2f(u, v + t);
        GL11.glVertex3f(left - skew, y + side, 0);
        GL11.glTexCoord2f(u + t, v);
        GL11.glVertex3f(left + side + skew, y, 0);
        GL11.glTexCoord2f(u + t, v + t);
        GL11.glVertex3f(left + side - skew, y + side, 0);
        GL11.glEnd();
        return widths[index];
    }

    /** Builds the characters' picture for the chosen font when it changed; false if that failed. */
    private static boolean ensure() {
        HdFont m = Modules.hdFont;
        long now = System.currentTimeMillis();
        if (key == null || now - keyTime > 250) {
            key = FONTS[m.font.index()] + "/" + m.custom.text().trim() + "/" + m.bold.on() + "/" + m.size.get();
            keyTime = now;
        }
        if (key.equals(built) && texture >= 0) {
            return true;
        }
        try {
            upload(render(key));
            boolean changed = built != null;
            built = key;
            if (changed) {
                rewrapChat();
            }
            return true;
        } catch (Exception | LinkageError e) {
            failed = true;
            Failures.report(m, e);
            return false;
        }
    }

    /** The chosen font at size 100: Custom falls back to Corvid's when the file or font is not there. */
    private static Font base() throws Exception {
        HdFont m = Modules.hdFont;
        String name = FONTS[m.font.index()];
        int style = m.bold.on() ? Font.BOLD : Font.PLAIN;
        if (name.equals(CUSTOM)) {
            File folder = new File(mc.mcDataDir, "config/corvid/fonts");
            String wanted = m.custom.text().trim();
            File[] files = folder.listFiles((dir, n) -> n.toLowerCase().endsWith(".ttf") || n.toLowerCase().endsWith(".otf"));
            if (files != null) {
                Arrays.sort(files);
                for (File file : files) {
                    String n = file.getName();
                    if (wanted.isEmpty() || n.equalsIgnoreCase(wanted) || n.substring(0, n.length() - 4).equalsIgnoreCase(wanted)) {
                        return Font.createFont(Font.TRUETYPE_FONT, file).deriveFont(style, 100f);
                    }
                }
            }
            if (!wanted.isEmpty() && Arrays.asList(GraphicsEnvironment.getLocalGraphicsEnvironment()
                    .getAvailableFontFamilyNames()).stream().anyMatch(wanted::equalsIgnoreCase)) {
                return new Font(wanted, style, 100);
            }
            name = CORVID;
        }
        if (name.equals(CORVID)) {
            String file = m.bold.on() ? "Montserrat-Bold.ttf" : "Montserrat-Medium.ttf";
            try (InputStream in = HdFont.class.getResourceAsStream("/assets/corvid/fonts/" + file)) {
                return Font.createFont(Font.TRUETYPE_FONT, in).deriveFont(100f);
            }
        }
        return new Font(name, style, 100);
    }

    /** Chat lines were split to fit the chat with the old letter widths: split them again with the new ones. */
    private static void rewrapChat() {
        if (mc.ingameGUI != null) {
            mc.ingameGUI.getChatGUI().refreshChat();
        }
    }

    @Override
    protected void onEnable() {
        rewrapChat();
    }

    @Override
    protected void onDisable() {
        rewrapChat();
    }

    /** The folder for your own fonts, made at start so it is easy to find. */
    public static void makeFolder() {
        new File(mc.mcDataDir, "config/corvid/fonts").mkdirs();
    }

    private static BufferedImage render(String key) throws Exception {
        HdFont m = Modules.hdFont;
        BufferedImage image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        FontRenderContext context = g.getFontRenderContext();
        Font base = base();
        double cap = base.createGlyphVector(context, "H").getVisualBounds().getHeight();
        Font font = base.deriveFont((float) (100 * 7 * UNIT / cap * m.size.get() / 100));
        g.setFont(font);
        g.setColor(java.awt.Color.WHITE);
        for (int i = 0; i < 256; i++) {
            char c = TABLE.charAt(i);
            if (c == 0) {
                widths[i] = 0;
                continue;
            }
            String s = String.valueOf(c);
            GlyphVector glyph = font.createGlyphVector(context, s);
            float advance = glyph.getGlyphMetrics(0).getAdvance();
            widths[i] = Math.max(1, Math.round(advance / UNIT + 0.4f));
            java.awt.geom.Rectangle2D ink = glyph.getGlyphVisualBounds(0).getBounds2D();
            inkShift[i] = ink.isEmpty() ? 0 : (float) ((ink.getCenterX() - widths[i] * UNIT / 2.0) / UNIT);
            g.setClip((i % 16) * CELL, (i / 16) * CELL, CELL, CELL);
            g.drawString(s, (i % 16) * CELL + PAD, (i / 16) * CELL + BASE);
        }
        g.dispose();
        return image;
    }

    /** Uploads the picture with smaller copies (mipmaps), so text stays smooth at every GUI scale. */
    private static void upload(BufferedImage image) {
        if (texture < 0) {
            texture = GL11.glGenTextures();
        }
        GlStateManager.bindTexture(texture);
        int[] alpha = new int[SIZE * SIZE];
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                alpha[y * SIZE + x] = image.getRGB(x, y) >>> 24;
            }
        }
        int size = SIZE;
        for (int level = 0; level < LEVELS; level++) {
            ByteBuffer pixels = BufferUtils.createByteBuffer(size * size * 4);
            for (int a : alpha) {
                pixels.put((byte) 255).put((byte) 255).put((byte) 255).put((byte) a);
            }
            pixels.flip();
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, level, GL11.GL_RGBA, size, size, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
            int half = size / 2;
            int[] next = new int[half * half];
            for (int y = 0; y < half; y++) {
                for (int x = 0; x < half; x++) {
                    int i = 2 * y * size + 2 * x;
                    next[y * half + x] = (alpha[i] + alpha[i + 1] + alpha[i + size] + alpha[i + size + 1] + 2) / 4;
                }
            }
            alpha = next;
            size = half;
        }
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, LEVELS - 1);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
    }
}
