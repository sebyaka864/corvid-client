package corvid.feature;

import org.lwjgl.opengl.GL11;

import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;

/**
 * Minecraft's font draws every letter on its own: glBegin, four texture coordinates and vertices, glEnd, about ten
 * OpenGL calls a letter, and AMD's driver pays for each when the frame is sent. While FontRenderer.renderString runs,
 * those calls are taken here instead and the letters drawn at once: the same vertices, texture coordinates and colour
 * (each strip of four becomes a quad, which covers the same pixels). They are drawn before anything that could change
 * how they look: another texture, any other GlStateManager call in the string (underline, strikethrough), the end of
 * the string, or Corvid's own font drawing letters of the same string.
 */
public final class FontBatch {
    /** Off only to measure the difference (self-test). */
    public static volatile boolean enabled = true;
    public static long letters, draws;
    private static final Tessellator BATCH = new Tessellator(0x40000);
    private static final float[] U = new float[4], V = new float[4], X = new float[4], Y = new float[4], Z = new float[4];
    private static boolean active, pending, direct;
    private static int vertex, color;
    /** A triangle strip's corners in the order of a quad. */
    private static final int[] ORDER = {0, 1, 3, 2};
    private static float u, v;
    private static Object texture;

    /** Off only to measure: every string laid out letter by letter each time. */
    public static volatile boolean replay = true;
    public static long replays, stored;
    /**
     * Strings drawn before, by what decides how they look (renderer, text, position, colour, shadow, unicode): their
     * letters' vertices, textures and the colour left set. A name tag or HUD line is the same every frame, and laying
     * it out again (FontRenderer's per letter work) was a seventh of a lobby frame.
     */
    private static final java.util.LinkedHashMap<Key, Laid> LAID = new java.util.LinkedHashMap<Key, Laid>(256, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(java.util.Map.Entry<Key, Laid> eldest) {
            return size() > 2048;
        }
    };
    private static final Key PROBE = new Key();
    private static Key recording;
    private static boolean recordValid;
    private static float[] recVerts = new float[20 * 64];
    private static int[] recColors = new int[64];
    private static Object[] recTextures = new Object[64];
    private static int recQuads;
    /** The string recorded is in Corvid's font: its letters as HdFont hands them to WorldRenderer. */
    private static boolean recSmooth;
    private static int[] recData = new int[24 * 64];

    private static final class Key {
        Object renderer;
        String text;
        float x, y;
        int color;
        boolean shadow, unicode;

        @Override
        public boolean equals(Object o) {
            Key k = (Key) o;
            return k.renderer == renderer && k.x == x && k.y == y && k.color == color && k.shadow == shadow && k.unicode == unicode
                    && k.text.equals(text);
        }

        @Override
        public int hashCode() {
            return ((text.hashCode() * 31 + Float.floatToIntBits(x)) * 31 + Float.floatToIntBits(y)) * 31 + color + (shadow ? 1 : 0)
                    + (unicode ? 2 : 0);
        }
    }

    /** Self-test: false puts kept strings down vertex by vertex, as before. */
    public static boolean bulk = true;

    private static final class Laid {
        float[] verts;
        int[] colors;
        Object[] textures;
        int quads, finalColor, returned;
        /** The letters of a string in Corvid's font, instead of all the above but the colour and result. */
        int[] smooth;
        /** Each run of quads on one texture as POSITION_TEX_COLOR vertex data, ready for addVertexData. */
        int[][] runs;
    }

    /** The vertex data of each texture run, made once: positions, texture and colour never change for a kept string. */
    private static int[][] runs(Laid laid) {
        java.util.List<int[]> list = new java.util.ArrayList<int[]>();
        for (int q = 0; q < laid.quads;) {
            int start = q;
            while (q < laid.quads && laid.textures[q] == laid.textures[start]) {
                q++;
            }
            int[] data = new int[(q - start) * 24];
            for (int i = start, d = 0; i < q; i++) {
                int c = laid.colors[i], abgr = (c >>> 24) << 24 | (c & 0xFF) << 16 | (c >> 8 & 0xFF) << 8 | (c >> 16 & 0xFF);
                for (int v = 0, o = i * 20; v < 4; v++, o += 5) {
                    data[d++] = Float.floatToRawIntBits(laid.verts[o]);
                    data[d++] = Float.floatToRawIntBits(laid.verts[o + 1]);
                    data[d++] = Float.floatToRawIntBits(laid.verts[o + 2]);
                    data[d++] = Float.floatToRawIntBits(laid.verts[o + 3]);
                    data[d++] = Float.floatToRawIntBits(laid.verts[o + 4]);
                    data[d++] = abgr;
                }
            }
            list.add(data);
        }
        return list.toArray(new int[0][]);
    }

    /** Resources reloaded: the font's pictures and widths may differ. */
    public static void clear() {
        LAID.clear();
    }

    /**
     * FontRenderer.renderString, first: a string laid out before is drawn from what was kept and its result returned;
     * otherwise Integer.MIN_VALUE, and this call is recorded if it can be.
     */
    public static int cached(net.minecraft.client.gui.FontRenderer renderer, String text, float x, float y, int color, boolean shadow) {
        boolean smooth = HdFont.wraps(renderer);
        // A tag's letters in Corvid's font go to NameTags.target: recorded here, the string would be kept empty.
        if (!enabled || !replay || text == null || recording != null || NameTags.capturing || NameTags.target != null || text.indexOf('\u00a7') >= 0
                && (text.indexOf("\u00a7k") >= 0 || text.indexOf("\u00a7K") >= 0)) {
            if (recording != null) {
                recordValid = false;
            }
            return Integer.MIN_VALUE;
        }
        PROBE.unicode = renderer.getUnicodeFlag();
        Object face = null;
        if (smooth) {
            color = HdFont.beginEarly(renderer, color);
            face = HdFont.face(renderer, PROBE.unicode);
            if (face == null) {
                return Integer.MIN_VALUE;
            }
        }
        PROBE.renderer = smooth ? face : renderer;
        PROBE.text = text;
        PROBE.x = x;
        PROBE.y = y;
        PROBE.color = color;
        PROBE.shadow = shadow;
        Laid laid = LAID.get(PROBE);
        if (laid == null) {
            Key k = new Key();
            k.renderer = PROBE.renderer;
            k.text = text;
            k.x = x;
            k.y = y;
            k.color = color;
            k.shadow = shadow;
            k.unicode = PROBE.unicode;
            recording = k;
            recordValid = true;
            recSmooth = smooth;
            recQuads = 0;
            return Integer.MIN_VALUE;
        }
        if (smooth) {
            HdFont.replay(face, laid.smooth);
            int c = laid.finalColor;
            GlStateManager.color((c >> 16 & 0xFF) / 255f, (c >> 8 & 0xFF) / 255f, (c & 0xFF) / 255f, (c >>> 24) / 255f);
            replays++;
            return laid.returned;
        }
        HdFont.flushLetters();
        net.minecraft.client.renderer.texture.TextureManager textures = net.minecraft.client.Minecraft.getMinecraft().getTextureManager();
        WorldRenderer w = BATCH.getWorldRenderer();
        // Shaders add their own per-vertex data in endVertex, so they keep the vertex-by-vertex path.
        if (bulk && !NameTags.shaders() && java.nio.ByteOrder.nativeOrder() == java.nio.ByteOrder.LITTLE_ENDIAN) {
            if (laid.runs == null) {
                laid.runs = runs(laid);
            }
            for (int r = 0, q = 0; r < laid.runs.length; r++) {
                textures.bindTexture((net.minecraft.util.ResourceLocation) laid.textures[q]);
                w.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
                if (w.getVertexFormat().getNextOffset() != 24) {
                    w.finishDrawing();
                    laid.runs = null;
                    return Integer.MIN_VALUE;
                }
                w.addVertexData(laid.runs[r]);
                q += laid.runs[r].length / 24;
                BATCH.draw();
                draws++;
            }
            int c = laid.finalColor;
            GlStateManager.color((c >> 16 & 0xFF) / 255f, (c >> 8 & 0xFF) / 255f, (c & 0xFF) / 255f, (c >>> 24) / 255f);
            letters += laid.quads;
            replays++;
            return laid.returned;
        }
        for (int q = 0; q < laid.quads;) {
            Object tex = laid.textures[q];
            textures.bindTexture((net.minecraft.util.ResourceLocation) tex);
            w.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
            for (; q < laid.quads && laid.textures[q] == tex; q++) {
                int c = laid.colors[q], r = c >> 16 & 0xFF, g = c >> 8 & 0xFF, b = c & 0xFF, a = c >>> 24;
                for (int i = 0, o = q * 20; i < 4; i++, o += 5) {
                    w.pos(laid.verts[o], laid.verts[o + 1], laid.verts[o + 2]).tex(laid.verts[o + 3], laid.verts[o + 4]).color(r, g, b, a).endVertex();
                }
            }
            BATCH.draw();
            draws++;
        }
        int c = laid.finalColor;
        GlStateManager.color((c >> 16 & 0xFF) / 255f, (c >> 8 & 0xFF) / 255f, (c & 0xFF) / 255f, (c >>> 24) / 255f);
        letters += laid.quads;
        replays++;
        return laid.returned;
    }

    /** FontRenderer.renderString, at each return with its result: a recorded string is kept. */
    public static void store(int returned) {
        Key k = recording;
        recording = null;
        if (k == null || !recordValid || !corvid.GlCache.knowsColor()) {
            return;
        }
        Laid laid = new Laid();
        if (recSmooth) {
            laid.smooth = java.util.Arrays.copyOf(recData, recQuads * 24);
        } else {
            laid.quads = recQuads;
            laid.verts = java.util.Arrays.copyOf(recVerts, recQuads * 20);
            laid.colors = java.util.Arrays.copyOf(recColors, recQuads);
            laid.textures = java.util.Arrays.copyOf(recTextures, recQuads);
        }
        laid.finalColor = corvid.GlCache.color();
        laid.returned = returned;
        LAID.put(k, laid);
        stored++;
    }

    /** HdFont, for each letter it collects: 24 ints of vertex data. */
    static void smooth(int[] quad) {
        if (recording == null || !recordValid) {
            return;
        }
        if (recData.length < (recQuads + 1) * 24) {
            recData = java.util.Arrays.copyOf(recData, recData.length * 2);
        }
        System.arraycopy(quad, 0, recData, recQuads++ * 24, 24);
    }

    /** The string being drawn is not kept. */
    static void unkept() {
        recordValid = false;
    }

    /** renderStringAtPos, before any other GL state change or drawing (underline, strikethrough): the string is not kept. */
    public static void stateFlush() {
        recordValid = false;
        if (NameTags.capturing) {
            NameTags.spoil();
        }
        flush();
    }

    private FontBatch() {
    }

    /** FontRenderer.renderString, at its start. */
    public static void enter() {
        active = enabled;
        texture = null;
    }

    /** FontRenderer.renderString, before it returns. */
    public static void exit() {
        flush();
        active = false;
    }

    /**
     * FontRenderer.bindTexture (and loadGlyphTexture's, for unicode letters), before it binds: letters of another picture
     * wait for nothing. Corvid's font goes first too, as it binds its own picture to draw.
     */
    public static void texture(Object location) {
        HdFont.flushLetters();
        if (location != texture) {
            flush();
            texture = location;
        }
    }

    public static void glBegin(int mode) {
        if (NameTags.capturing) {
            // Never drawn from here: a tag being laid out has no place in the world yet.
            direct = false;
            vertex = 0;
            color = corvid.GlCache.color();
            if (mode != GL11.GL_TRIANGLE_STRIP || !corvid.GlCache.knowsColor()) {
                NameTags.spoil();
            }
            return;
        }
        direct = !active || mode != GL11.GL_TRIANGLE_STRIP;
        if (direct) {
            recordValid = false;
            GL11.glBegin(mode);
            return;
        }
        HdFont.flushLetters();
        vertex = 0;
        color = corvid.GlCache.color();
        if (!corvid.GlCache.knowsColor()) {
            // The colour OpenGL has is not known here: this letter is drawn as Minecraft would.
            direct = true;
            recordValid = false;
            flush();
            GL11.glBegin(mode);
        }
    }

    public static void glTexCoord2f(float s, float t) {
        if (direct) {
            GL11.glTexCoord2f(s, t);
            return;
        }
        u = s;
        v = t;
    }

    public static void glVertex3f(float x, float y, float z) {
        if (direct) {
            GL11.glVertex3f(x, y, z);
            return;
        }
        if (vertex < 4) {
            U[vertex] = u;
            V[vertex] = v;
            X[vertex] = x;
            Y[vertex] = y;
            Z[vertex] = z;
        }
        vertex++;
    }

    public static void glEnd() {
        if (direct) {
            GL11.glEnd();
            direct = false;
            return;
        }
        if (vertex != 4) {
            recordValid = false;
            if (NameTags.capturing) {
                NameTags.spoil();
            }
            return;
        }
        if (NameTags.capturing) {
            NameTags.vanillaQuad(X, Y, U, V, ORDER, color, texture);
            letters++;
            return;
        }
        WorldRenderer w = BATCH.getWorldRenderer();
        if (!pending) {
            w.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
            pending = true;
        }
        int r = color >> 16 & 0xFF, g = color >> 8 & 0xFF, b = color & 0xFF, a = color >>> 24;
        for (int k : new int[] {0, 1, 3, 2}) {
            w.pos(X[k], Y[k], Z[k]).tex(U[k], V[k]).color(r, g, b, a).endVertex();
        }
        letters++;
        if (recording != null && recordValid) {
            if (recSmooth || !(texture instanceof net.minecraft.util.ResourceLocation)) {
                recordValid = false;
                return;
            }
            if (recQuads == recColors.length) {
                recVerts = java.util.Arrays.copyOf(recVerts, recVerts.length * 2);
                recColors = java.util.Arrays.copyOf(recColors, recColors.length * 2);
                recTextures = java.util.Arrays.copyOf(recTextures, recTextures.length * 2);
            }
            int o = recQuads * 20;
            for (int k : new int[] {0, 1, 3, 2}) {
                recVerts[o++] = X[k];
                recVerts[o++] = Y[k];
                recVerts[o++] = Z[k];
                recVerts[o++] = U[k];
                recVerts[o++] = V[k];
            }
            recColors[recQuads] = color;
            recTextures[recQuads++] = texture;
        }
    }

    /** Draws the letters collected, then sets again the colour GlStateManager had. */
    public static void flush() {
        if (!pending) {
            return;
        }
        pending = false;
        // The draw makes GlStateManager forget the colour (resetColor): taken before, set again after.
        int c = corvid.GlCache.color();
        boolean known = corvid.GlCache.knowsColor();
        BATCH.draw();
        draws++;
        if (known) {
            GlStateManager.color((c >> 16 & 0xFF) / 255f, (c >> 8 & 0xFF) / 255f, (c & 0xFF) / 255f, (c >>> 24) / 255f);
        }
    }
}
