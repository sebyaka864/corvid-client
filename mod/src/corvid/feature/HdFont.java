package corvid.feature;

import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.GlyphVector;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.nio.ByteBuffer;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL14;

import corvid.Failures;
import corvid.Module;
import corvid.Modules;
import corvid.Setting;
import corvid.theme.Menus;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.GlStateManager;

/**
 * Text everywhere Minecraft's font is used (menus, chat, HUD, nametags, signs) in a smooth font: Corvid's own
 * (Montserrat, SIL Open Font License, assets/corvid/fonts) or one of Windows'. One font for the whole game, and every
 * module that draws text can have its own (see own). Each character is drawn from a sharp picture of it, with widths that
 * match: Minecraft's own characters when the font is built, any other (\u0219, \u2764) the first time it is seen. Called from
 * FontRenderer (see corvid.core.ScreenTransformer); off, or for characters no font here has, Minecraft draws as usual.
 * Spaces keep Minecraft's width.
 */
public final class HdFont extends Module {
    /** Minecraft's font picture, character by character (FontRenderer's own list). */
    private static final String TABLE = "\u00c0\u00c1\u00c2\u00c8\u00ca\u00cb\u00cd\u00d3\u00d4\u00d5\u00da\u00df\u00e3\u00f5\u011f\u0130\u0131\u0152\u0153\u015e\u015f\u0174\u0175\u017e\u0207\u0000\u0000\u0000\u0000\u0000\u0000\u0000 !\"#$%&'()*+,-./0123456789:;<=>?@ABCDEFGHIJKLMNOPQRSTUVWXYZ[\\]^_`abcdefghijklmnopqrstuvwxyz{|}~\u0000\u00c7\u00fc\u00e9\u00e2\u00e4\u00e0\u00e5\u00e7\u00ea\u00eb\u00e8\u00ef\u00ee\u00ec\u00c4\u00c5\u00c9\u00e6\u00c6\u00f4\u00f6\u00f2\u00fb\u00f9\u00ff\u00d6\u00dc\u00f8\u00a3\u00d8\u00d7\u0192\u00e1\u00ed\u00f3\u00fa\u00f1\u00d1\u00aa\u00ba\u00bf\u00ae\u00ac\u00bd\u00bc\u00a1\u00ab\u00bb\u2591\u2592\u2593\u2502\u2524\u2561\u2562\u2556\u2555\u2563\u2551\u2557\u255d\u255c\u255b\u2510\u2514\u2534\u252c\u251c\u2500\u253c\u255e\u255f\u255a\u2554\u2569\u2566\u2560\u2550\u256c\u2567\u2568\u2564\u2565\u2559\u2558\u2552\u2553\u256b\u256a\u2518\u250c\u2588\u2584\u258c\u2590\u2580\u03b1\u03b2\u0393\u03c0\u03a3\u03c3\u03bc\u03c4\u03a6\u0398\u03a9\u03b4\u221e\u2205\u2208\u2229\u2261\u00b1\u2265\u2264\u2320\u2321\u00f7\u2248\u00b0\u2219\u00b7\u221a\u207f\u00b2\u25a0\u0000";
    private static final String CORVID = "Corvid", SYMBOLS = "Segoe UI Symbol";
    private static final String[] FONTS = {CORVID, "Segoe UI", "Arial", "Verdana", "Tahoma", "Calibri", "Consolas"};
    /** A module's own choice: 0 the game's font, 1 Minecraft's, then FONTS. */
    private static final int MINECRAFT = 1, FIRST = 2;
    /**
     * Texture pixels per Minecraft font unit (its letters are 7 units tall), per character cell, and the baseline in a
     * cell, which leaves room above for accents and below for descenders. Cells are wide enough for a bold W at the
     * largest size, which a smaller cell cut off.
     */
    private static final int UNIT = 6, CELL = 96, COLUMNS = 20, SIZE = CELL * COLUMNS, PAD = 10, BASE = 64, LEVELS = 5;
    private static final int FALLBACK = Integer.MIN_VALUE;

    private final Setting font = add(Setting.choice("font", "Font", 0, FONTS));
    private final Setting bold = add(Setting.bool("bold", "Bold", false));
    private final Setting size = add(Setting.number("size", "Size (%)", 100, 80, 120, 5));

    /** A font at one weight and size: its picture, and each cell's width; cells past 256 are filled as characters come. */
    private static final class Face {
        int texture = -1;
        Font font, symbols;
        /** By cell, in font units; negative where Minecraft draws the character. */
        final float[] widths = new float[COLUMNS * COLUMNS];
        /** How far right of the middle of its advance each letter's ink is centred, in font units. */
        final float[] inkShift = new float[COLUMNS * COLUMNS];
        /** By character: 0 not seen yet, -1 Minecraft's, else its cell. */
        final short[] cells = new short[65536];
        int used = 256;
    }

    private static final Face[] FACES = new Face[FONTS.length];
    private static final boolean[] FAILED = new boolean[FONTS.length];
    private static String look;
    private static int global;
    private static long lookTime;
    /** The choice of the module drawing now (see own); 0 outside of one. */
    private static int chosen;
    /** Characters drawn so far; the self test checks the hook works. */
    public static int drawn;

    public HdFont() {
        super("hdfont", "Smooth Font", "Smooth text across all of Minecraft in the font picked under it", true);
        category = "Visual";
    }

    /** Before there was one Font setting for each module the list ended with Custom, a file of your own. */
    @Override
    protected void migrate(com.google.gson.JsonObject settings) {
        if (settings.has("font") && settings.get("font").getAsInt() >= FONTS.length) {
            settings.addProperty("font", 0);
        }
    }

    /** The setting a module that draws text gets, for a font of its own; its drawing goes between use and back. */
    public static Setting own() {
        String[] names = new String[FIRST + FONTS.length];
        names[0] = "Global";
        names[MINECRAFT] = "Minecraft";
        System.arraycopy(FONTS, 0, names, FIRST, FONTS.length);
        return Setting.choice("font", "Font", 0, names).about("Global: the font picked in Settings, General.");
    }

    /** Text is drawn and measured in this module's font until back() gets what this returned. */
    public static int use(Setting own) {
        int was = chosen;
        chosen = own == null ? 0 : own.index();
        return was;
    }

    public static void back(int was) {
        chosen = was;
    }

    /** The place in FONTS of the font text is drawn in now, or -1 for Minecraft's. */
    private static int current(FontRenderer renderer) {
        if (!Menus.ready || renderer != mc.fontRendererObj || chosen == MINECRAFT || chosen == 0 && !Modules.hdFont.enabled()) {
            return -1;
        }
        int font = chosen >= FIRST ? chosen - FIRST : Modules.hdFont.font.index();
        return FAILED[font] ? -1 : font;
    }

    private static boolean applies(FontRenderer renderer) {
        return current(renderer) >= 0;
    }

    /** True when renderString would be drawn by this font (FontBatch then does not replay it). */
    static boolean wraps(FontRenderer renderer) {
        return !wrapped && NameTags.target == null && !NameTags.capturing && applies(renderer);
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
        if (begun) {
            begun = false;
            return begunColor;
        }
        if (wrapped || NameTags.target != null || NameTags.capturing || !applies(renderer)) {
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

    private static boolean begun;
    private static int begunColor;

    /** FontBatch, just before begin: does its work and leaves it the colour, by which the string may be kept already. */
    static int beginEarly(FontRenderer renderer, int color) {
        begunColor = begin(renderer, color);
        begun = true;
        return begunColor;
    }

    /** What a kept string's letters were made with; another weight, size or font is another one. */
    static Object face(FontRenderer renderer, boolean unicode) {
        return unicode ? null : face(renderer);
    }

    /** Between beginEarly and the string's layout: its letters as they were collected last time (see FontBatch.smooth), instead of it. */
    static void replay(Object face, int[] letters) {
        begun = false;
        if (letters.length > 0) {
            FontBatch.flush();
            net.minecraft.client.renderer.WorldRenderer w = BATCH.getWorldRenderer();
            w.begin(GL11.GL_QUADS, net.minecraft.client.renderer.vertex.DefaultVertexFormats.POSITION_TEX_COLOR);
            w.addVertexData(letters);
            batchTexture = ((Face) face).texture;
            batching = true;
            drawn += letters.length / 24;
        }
        end();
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
    private static int batchTexture;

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
        GlStateManager.bindTexture(batchTexture);
        BATCH.draw();
        if (known) {
            GlStateManager.color((c >> 16 & 0xFF) / 255f, (c >> 8 & 0xFF) / 255f, (c & 0xFF) / 255f, (c >>> 24) / 255f);
        }
    }

    /**
     * True when this font draws every letter of the text (Minecraft's font, unicode off; no underline or strikethrough,
     * which Minecraft draws itself), so the letters all come through {@link #draw}. Scrambled text (code k) never counts:
     * Minecraft swaps in random letters as it draws, box lines this font does not have among them.
     */
    public static boolean covers(String text) {
        FontRenderer fr = mc.fontRendererObj;
        Face face = fr.getUnicodeFlag() ? null : face(fr);
        if (face == null) {
            return false;
        }
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\u00a7') {
                if (i + 1 < text.length()) {
                    char code = Character.toLowerCase(text.charAt(++i));
                    if (code == 'm' || code == 'n' || code == 'k') {
                        return false;
                    }
                }
            } else if (c != ' ' && cell(face, c) < 0) {
                return false;
            }
        }
        return true;
    }

    /** The font's key while this font draws text in the world (see covers), else null; a new key means new letters. */
    static String usable() {
        FontRenderer fr = mc.fontRendererObj;
        if (fr.getUnicodeFlag() || face(fr) == null) {
            return null;
        }
        // Asked for every name tag: the text is only put together when one of the two changed.
        int font = current(fr);
        if (key == null || font != keyFont || look != keyLook) {
            keyFont = font;
            keyLook = look;
            key = font + look;
        }
        return key;
    }

    private static String key, keyLook;
    private static int keyFont;

    static int texture() {
        return face(mc.fontRendererObj).texture;
    }

    /** OptiFine measures text in fractions; without it widths are whole, as Minecraft adds them up. */
    private static final boolean FRACTIONS = fractions();

    private static boolean fractions() {
        for (java.lang.reflect.Method m : FontRenderer.class.getDeclaredMethods()) {
            if (m.getName().equals("getCharWidthFloat")) {
                return true;
            }
        }
        return false;
    }

    /** FontRenderer.getCharWidthFloat (OptiFine): the width in font units, or FALLBACK for Minecraft's own. */
    public static float widthFloat(FontRenderer renderer, char c, boolean unicode) {
        if (unicode || c == ' ' || c == '\u00a7' || c == 0) {
            return FALLBACK;
        }
        Face face = face(renderer);
        int cell = face == null ? -1 : cell(face, c);
        return cell < 0 ? FALLBACK : face.widths[cell];
    }

    /** FontRenderer.getCharWidth. */
    public static int width(FontRenderer renderer, char c, boolean unicode) {
        float w = widthFloat(renderer, c, unicode);
        return w == FALLBACK ? FALLBACK : Math.round(w);
    }

    /** The character's cell in the font's picture, or -1 for one Minecraft draws. */
    private static int cell(Face face, char c) {
        if (face.cells[c] == 0) {
            int index = index(c);
            face.cells[c] = (short) (index < 0 || c == 0 ? add(face, c) : face.widths[index] < 0 ? -1 : index);
        }
        return face.cells[c];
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
        Face face = text.isEmpty() ? null : face(mc.fontRendererObj);
        if (face == null) {
            return 0;
        }
        int first = cell(face, text.charAt(0)), last = cell(face, text.charAt(text.length() - 1));
        return first < 0 || last < 0 ? 0 : (face.inkShift[first] + face.inkShift[last]) / 2;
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
        if (index < 0 || index > 255 || TABLE.charAt(index) == 0) {
            return -1;
        }
        Face face = face(renderer);
        return face == null || face.widths[index] < 0 ? -1 : put(face, x, y, index, italic);
    }

    /** FontRenderer.renderUnicodeChar: a character outside Minecraft's own font; with Force Unicode on, Minecraft's letters stay. */
    public static float drawChar(FontRenderer renderer, float x, float y, char c, boolean italic) {
        Face face = renderer.getUnicodeFlag() ? null : face(renderer);
        int cell = face == null ? -1 : cell(face, c);
        return cell < 0 ? -1 : put(face, x, y, cell, italic);
    }

    private static float put(Face face, float x, float y, int index, boolean italic) {
        drawn++;
        float u = (index % COLUMNS) / (float) COLUMNS, v = (index / COLUMNS) / (float) COLUMNS, t = 1f / COLUMNS;
        float left = x - PAD / (float) UNIT, side = CELL / (float) UNIT, skew = italic ? 1 : 0;
        y -= (BASE - 7 * UNIT) / (float) UNIT;
        if (NameTags.target != null || NameTags.capturing) {
            NameTags.letter(left, y, side, skew, u, v, t, corvid.GlCache.color());
            return face.widths[index];
        }
        FontBatch.flush();
        if (wrapped && batch) {
            // Inside a string the letters are collected and drawn at once when it ends (see flush).
            net.minecraft.client.renderer.WorldRenderer w = BATCH.getWorldRenderer();
            batchTexture = face.texture;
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
                FontBatch.smooth(QUAD);
                return face.widths[index];
            }
            FontBatch.unkept();
            w.pos(left + skew, y, 0).tex(u, v).color(r, g, b, a).endVertex();
            w.pos(left - skew, y + side, 0).tex(u, v + t).color(r, g, b, a).endVertex();
            w.pos(left + side - skew, y + side, 0).tex(u + t, v + t).color(r, g, b, a).endVertex();
            w.pos(left + side + skew, y, 0).tex(u + t, v).color(r, g, b, a).endVertex();
            return face.widths[index];
        }
        GlStateManager.bindTexture(face.texture);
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
        return face.widths[index];
    }

    /** The font text is drawn in now, built when it is first needed or its weight or size changed; null for Minecraft's. */
    private static Face face(FontRenderer renderer) {
        int font = current(renderer);
        if (font < 0) {
            return null;
        }
        HdFont m = Modules.hdFont;
        long now = System.currentTimeMillis();
        if ((look == null || now - lookTime > 250) && mc.isCallingFromMinecraftThread()) {
            lookTime = now;
            String wanted = "/" + m.bold.on() + "/" + m.size.get();
            boolean changed = look != null && (!look.equals(wanted) || global != m.font.index());
            if (!wanted.equals(look)) {
                flush();
                for (int i = 0; i < FACES.length; i++) {
                    if (FACES[i] != null) {
                        GlStateManager.deleteTexture(FACES[i].texture);
                        FACES[i] = null;
                    }
                }
                look = wanted;
            }
            global = m.font.index();
            if (changed) {
                rewrapChat();
            }
        }
        if (FACES[font] == null) {
            if (!mc.isCallingFromMinecraftThread()) {
                return null;
            }
            try {
                FACES[font] = build(FONTS[font]);
            } catch (Exception | LinkageError e) {
                FAILED[font] = true;
                Failures.report(m, e);
            }
        }
        return FACES[font];
    }

    /** The font at size 100. */
    private static Font base(String name) throws Exception {
        boolean bold = Modules.hdFont.bold.on();
        if (name.equals(CORVID)) {
            try (InputStream in = HdFont.class.getResourceAsStream("/assets/corvid/fonts/" + (bold ? "Montserrat-Bold.ttf" : "Montserrat-Medium.ttf"))) {
                return Font.createFont(Font.TRUETYPE_FONT, in).deriveFont(100f);
            }
        }
        return new Font(name, bold ? Font.BOLD : Font.PLAIN, 100);
    }

    /** Chat lines were split to fit the chat with the old letter widths: split them again with the new ones. */
    static void rewrapChat() {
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

    private static Graphics2D graphics(BufferedImage image) {
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setColor(java.awt.Color.WHITE);
        return g;
    }

    private static Face build(String name) throws Exception {
        Face face = new Face();
        BufferedImage image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = graphics(image);
        Font base = base(name);
        double cap = base.createGlyphVector(g.getFontRenderContext(), "H").getVisualBounds().getHeight();
        face.font = base.deriveFont((float) (100 * 7 * UNIT / cap * Modules.hdFont.size.get() / 100));
        face.symbols = new Font(SYMBOLS, Font.PLAIN, 100).deriveFont(face.font.getSize2D());
        for (int i = 0; i < 256; i++) {
            if (TABLE.charAt(i) != 0 && !glyph(face, g, TABLE.charAt(i), i, (i % COLUMNS) * CELL, (i / COLUMNS) * CELL)) {
                face.widths[i] = -1;
            }
        }
        g.dispose();
        face.texture = GL11.glGenTextures();
        upload(face.texture, image, 0, 0, true);
        return face;
    }

    /**
     * Draws a character into its cell at x, y and measures it; false for one neither the font nor Windows' symbols have,
     * and for blocks and box lines, which must touch each other as Minecraft's do.
     */
    private static boolean glyph(Face face, Graphics2D g, char c, int cell, int x, int y) {
        Font font = c >= '\u2500' && c <= '\u259f' ? null : face.font.canDisplay(c) ? face.font : face.symbols.canDisplay(c) ? face.symbols : null;
        if (font == null) {
            return false;
        }
        String s = String.valueOf(c);
        GlyphVector glyph = font.createGlyphVector(g.getFontRenderContext(), s);
        java.awt.geom.Rectangle2D ink = glyph.getGlyphVisualBounds(0).getBounds2D();
        if (font == face.symbols && ink.getMaxX() > CELL - PAD) {
            return false;
        }
        float advance = glyph.getGlyphMetrics(0).getAdvance() / UNIT + 0.4f;
        face.widths[cell] = Math.max(1, FRACTIONS ? advance : Math.round(advance));
        face.inkShift[cell] = ink.isEmpty() ? 0 : (float) (ink.getCenterX() / UNIT - face.widths[cell] / 2);
        g.setFont(font);
        g.setClip(x, y, CELL, CELL);
        g.drawString(s, x + PAD, y + BASE);
        return true;
    }

    private static java.lang.reflect.Field glyphWidth;

    /**
     * Characters Minecraft's font has no picture of are not drawn and take no room there. Servers rely on it: Hypixel
     * tells sidebar lines apart by a hidden \u26bd in the middle of them.
     */
    private static boolean hidden(char c) {
        try {
            if (glyphWidth == null) {
                glyphWidth = corvid.theme.ThemedButtons.field(FontRenderer.class, new String[] {"field_78287_e", "glyphWidth"});
            }
            return ((byte[]) glyphWidth.get(mc.fontRendererObj))[c] == 0;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }

    /** Gives a character outside Minecraft's font a cell; -1 when Minecraft draws it or hides it, 0 to ask again (not the game's thread). */
    private static int add(Face face, char c) {
        if (!mc.isCallingFromMinecraftThread()) {
            return 0;
        }
        int type = Character.getType(c);
        if (face.used == face.widths.length || type == Character.PRIVATE_USE || type == Character.SURROGATE || type == Character.CONTROL
                || type == Character.FORMAT || type == Character.NON_SPACING_MARK || type == Character.UNASSIGNED || Character.isSpaceChar(c) || hidden(c)) {
            return -1;
        }
        BufferedImage image = new BufferedImage(CELL, CELL, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = graphics(image);
        int cell = face.used;
        boolean known = glyph(face, g, c, cell, 0, 0);
        g.dispose();
        if (!known) {
            return -1;
        }
        face.used++;
        upload(face.texture, image, (cell % COLUMNS) * CELL, (cell / COLUMNS) * CELL, false);
        return cell;
    }

    /** Uploads a picture (the whole texture, or a cell at x, y) with smaller copies, so text stays smooth at every GUI scale. */
    private static void upload(int texture, BufferedImage image, int x, int y, boolean whole) {
        // Text is measured in the middle of other drawing: what was collected goes first, and its texture is put back.
        flush();
        FontBatch.flush();
        int was = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GlStateManager.bindTexture(texture);
        int size = image.getWidth();
        int[] alpha = ((java.awt.image.DataBufferInt) image.getRaster().getDataBuffer()).getData().clone();
        for (int i = 0; i < alpha.length; i++) {
            alpha[i] >>>= 24;
        }
        for (int level = 0; level < LEVELS; level++) {
            ByteBuffer pixels = BufferUtils.createByteBuffer(size * size * 4);
            for (int a : alpha) {
                pixels.put((byte) 255).put((byte) 255).put((byte) 255).put((byte) a);
            }
            pixels.flip();
            if (whole) {
                GL11.glTexImage2D(GL11.GL_TEXTURE_2D, level, GL11.GL_RGBA, size, size, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
            } else {
                GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, level, x >> level, y >> level, size, size, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
            }
            int half = size / 2;
            int[] next = new int[half * half];
            for (int row = 0; row < half; row++) {
                for (int column = 0; column < half; column++) {
                    int i = 2 * row * size + 2 * column;
                    next[row * half + column] = (alpha[i] + alpha[i + 1] + alpha[i + size] + alpha[i + size + 1] + 2) / 4;
                }
            }
            alpha = next;
            size = half;
        }
        if (whole) {
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, LEVELS - 1);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            // A half level sharper: at GUI scale 2 and 3 the two copies mixed left the letters soft.
            GL11.glTexParameterf(GL11.GL_TEXTURE_2D, GL14.GL_TEXTURE_LOD_BIAS, -0.5f);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        }
        GlStateManager.bindTexture(was);
    }
}
