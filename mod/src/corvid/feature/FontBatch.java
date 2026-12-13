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
    private static boolean active, open, pending, direct;
    private static int vertex, color;
    private static float u, v;
    private static Object texture;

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
        direct = !active || mode != GL11.GL_TRIANGLE_STRIP;
        if (direct) {
            GL11.glBegin(mode);
            return;
        }
        HdFont.flushLetters();
        open = true;
        vertex = 0;
        color = corvid.GlCache.color();
        if (!corvid.GlCache.knowsColor()) {
            // The colour OpenGL has is not known here: this letter is drawn as Minecraft would.
            open = false;
            direct = true;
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
        open = false;
        if (vertex != 4) {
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
