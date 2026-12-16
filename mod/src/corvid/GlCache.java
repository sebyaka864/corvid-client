package corvid;

import java.lang.reflect.Field;

import net.minecraft.client.renderer.GlStateManager;

/**
 * What GlStateManager remembers it last set (blending, alpha test, colour), read without asking OpenGL: a glGet
 * waits for the graphics card to finish everything queued, which costs frames when done for every piece of text.
 * Null when the fields cannot be read; callers then ask OpenGL.
 */
public final class GlCache {
    /** The unit OpenGlHelper.setClientActiveTexture last chose (-1: unknown); a call for the same unit is skipped. */
    public static int clientTexture = -1;
    public static long clientTextureSkipped;

    private static Field blendState, alphaState, colorState, blend, src, dst, srcAlpha, dstAlpha, alphaTest, func, ref, on,
            red, green, blue, alpha;
    private static boolean failed;

    private GlCache() {
    }

    private static Field field(Class<?> owner, String srg, String name) throws NoSuchFieldException {
        Field f;
        try {
            f = owner.getDeclaredField(srg);
        } catch (NoSuchFieldException e) {
            f = owner.getDeclaredField(name);
        }
        f.setAccessible(true);
        return f;
    }

    private static boolean ready() {
        if (blendState != null) {
            return true;
        }
        if (failed) {
            return false;
        }
        try {
            blendState = field(GlStateManager.class, "field_179157_e", "blendState");
            alphaState = field(GlStateManager.class, "field_179160_a", "alphaState");
            colorState = field(GlStateManager.class, "field_179170_t", "colorState");
            Class<?> b = blendState.getType(), a = alphaState.getType(), c = colorState.getType();
            blend = field(b, "field_179213_a", "blend");
            src = field(b, "field_179211_b", "srcFactor");
            dst = field(b, "field_179212_c", "dstFactor");
            srcAlpha = field(b, "field_179209_d", "srcFactorAlpha");
            dstAlpha = field(b, "field_179210_e", "dstFactorAlpha");
            alphaTest = field(a, "field_179208_a", "alphaTest");
            func = field(a, "field_179206_b", "func");
            ref = field(a, "field_179207_c", "ref");
            on = field(blend.getType(), "field_179201_b", "currentState");
            red = field(c, "field_179195_a", "red");
            green = field(c, "field_179193_b", "green");
            blue = field(c, "field_179194_c", "blue");
            alpha = field(c, "field_179192_d", "alpha");
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            System.out.println("[corvid] GlStateManager's state is not readable, asking OpenGL: " + e);
            blendState = null;
            failed = true;
            return false;
        }
    }

    /** {blend on (0/1), src rgb, dst rgb, src alpha, dst alpha, alpha test on (0/1), alpha func}, and the alpha ref. */
    public static int[] blendAndAlpha(float[] alphaRef) {
        if (!ready()) {
            return null;
        }
        try {
            Object b = blendState.get(null), a = alphaState.get(null);
            alphaRef[0] = ref.getFloat(a);
            return new int[] {on.getBoolean(blend.get(b)) ? 1 : 0, src.getInt(b), dst.getInt(b), srcAlpha.getInt(b), dstAlpha.getInt(b),
                on.getBoolean(alphaTest.get(a)) ? 1 : 0, func.getInt(a)};
        } catch (ReflectiveOperationException | RuntimeException e) {
            failed = true;
            blendState = null;
            return null;
        }
    }

    /** The colour's getters as constants, so the JIT reads the fields directly; all null if they cannot be read. */
    private static final class Color {
        static final Object STATE;
        static final java.lang.invoke.MethodHandle R, G, B, A;

        static {
            Object state = null;
            java.lang.invoke.MethodHandle r = null, g = null, b = null, a = null;
            try {
                if (ready()) {
                    java.lang.invoke.MethodHandles.Lookup lookup = java.lang.invoke.MethodHandles.lookup();
                    java.lang.invoke.MethodType type = java.lang.invoke.MethodType.methodType(float.class, Object.class);
                    r = lookup.unreflectGetter(red).asType(type);
                    g = lookup.unreflectGetter(green).asType(type);
                    b = lookup.unreflectGetter(blue).asType(type);
                    a = lookup.unreflectGetter(alpha).asType(type);
                    state = colorState.get(null);
                }
            } catch (ReflectiveOperationException | RuntimeException e) {
                state = null;
            }
            STATE = state;
            R = r;
            G = g;
            B = b;
            A = a;
        }
    }

    private static boolean restore;
    private static float red0, green0, blue0, alpha0;

    /**
     * Before a Tessellator draw (WorldVertexBufferUploader.draw): OpenGL's colour is undefined after a draw with vertex
     * colours, and NVIDIA leaves the last vertex's (an enchantment glint's purple) while GlStateManager still remembers
     * the colour set before. Code that draws without setting a colour (the hearts, hunger and XP bar) then came out
     * tinted. The remembered colour is kept here and given back to OpenGL in {@link #afterDraw}.
     */
    /** Dev: -Dcorvid.emulateNvidia=true leaves OpenGL on the last vertex's colour after each such draw, as NVIDIA does. */
    private static final boolean EMULATE = Boolean.getBoolean("corvid.emulateNvidia");
    private static int lastVertexColour;

    public static void beforeDraw(net.minecraft.client.renderer.WorldRenderer w) {
        restore = false;
        if (EMULATE && w.getVertexCount() > 0 && w.getVertexFormat().hasColor()) {
            net.minecraft.client.renderer.vertex.VertexFormat f = w.getVertexFormat();
            lastVertexColour = w.getByteBuffer().getInt((w.getVertexCount() - 1) * f.getNextOffset() + f.getColorOffset());
            restore = true;
            return;
        }
        Object c = Color.STATE;
        if (c == null || w.getVertexCount() == 0 || !w.getVertexFormat().hasColor()) {
            return;
        }
        try {
            red0 = (float) Color.R.invokeExact(c);
            green0 = (float) Color.G.invokeExact(c);
            blue0 = (float) Color.B.invokeExact(c);
            alpha0 = (float) Color.A.invokeExact(c);
            restore = red0 >= 0 && green0 >= 0 && blue0 >= 0 && alpha0 >= 0;
        } catch (Throwable e) {
            restore = false;
        }
    }

    public static void afterDraw() {
        // While an item model is compiled into a display list, glColor would be compiled too and replayed every time.
        if (EMULATE && restore) {
            restore = false;
            int c = lastVertexColour;
            org.lwjgl.opengl.GL11.glColor4ub((byte) c, (byte) (c >> 8), (byte) (c >> 16), (byte) (c >> 24));
            return;
        }
        if (restore && !corvid.feature.ItemModelCache.compiling() && !corvid.feature.BlockModelCache.compiling()) {
            restore = false;
            org.lwjgl.opengl.GL11.glColor4f(red0, green0, blue0, alpha0);
        }
        restore = false;
    }

    /** After a display list with vertex colours: OpenGL gets back the colour GlStateManager remembers, if it knows one. */
    public static void restoreColor() {
        Object c = Color.STATE;
        if (c == null) {
            return;
        }
        try {
            float r = (float) Color.R.invokeExact(c), g = (float) Color.G.invokeExact(c), b = (float) Color.B.invokeExact(c), a = (float) Color.A.invokeExact(c);
            if (r >= 0 && g >= 0 && b >= 0 && a >= 0) {
                org.lwjgl.opengl.GL11.glColor4f(r, g, b, a);
            }
        } catch (Throwable e) {
            return;
        }
    }

    /** Whether color() is the colour OpenGL has (not forgotten by GlStateManager.resetColor, and readable). */
    public static boolean knowsColor() {
        Object c = Color.STATE;
        try {
            return c != null && (float) Color.R.invokeExact(c) >= 0 && (float) Color.A.invokeExact(c) >= 0;
        } catch (Throwable e) {
            return false;
        }
    }

    /**
     * The colour last set, as ARGB; -1 (white) if unreadable or forgotten (GlStateManager.resetColor). Called for every
     * letter, so it avoids plain reflection.
     */
    public static int color() {
        Object c = Color.STATE;
        if (c == null) {
            return -1;
        }
        try {
            if ((float) Color.R.invokeExact(c) < 0 || (float) Color.A.invokeExact(c) < 0) {
                return -1;
            }
            return Math.round((float) Color.A.invokeExact(c) * 255) << 24 | Math.round((float) Color.R.invokeExact(c) * 255) << 16
                    | Math.round((float) Color.G.invokeExact(c) * 255) << 8 | Math.round((float) Color.B.invokeExact(c) * 255);
        } catch (Throwable e) {
            return -1;
        }
    }
}
