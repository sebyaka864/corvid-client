package corvid.feature;

import org.lwjgl.opengl.GL11;

import corvid.Events;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;

/**
 * Batched Name Tags: Render.renderLivingLabel draws each name tag (holograms, players' names, the score under them)
 * with its own background and two passes of text, a handful of draw calls and state changes per tag. Here the same
 * quads, turned to face the camera on the CPU, are collected and drawn when RenderGlobal.renderEntities ends: all
 * backgrounds, all see-through text, then all solid text, three draws in all. Only text the Custom Font draws
 * entirely is collected (its letters come through HdFont); anything else, sneaking players' tags (vanilla draws those
 * elsewhere) and shaders stay vanilla.
 */
public final class NameTags {
    private static final Tessellator BACK = new Tessellator(0x20000), SEE = new Tessellator(0x100000), SOLID = new Tessellator(0x100000);
    private static final Minecraft mc = Minecraft.getMinecraft();
    /** Where HdFont puts the letters it is asked for, while a tag's text is collected. */
    static WorldRenderer target;
    private static boolean collecting;
    private static long frame;
    private static double ox, oy, oz, ux, uy, uz, vx, vy, vz;
    private static java.lang.invoke.MethodHandle isShaders;
    private static boolean shadersLooked;
    /** Each tag's letters, as the font laid them out, so a tag seen again skips the font (see Letters). */
    private static final java.util.HashMap<String, Tag> CACHE = new java.util.HashMap<String, Tag>();
    private static String cacheFont;
    private static long cacheTime;
    private static Letters recording;
    /** Tags in the last batch, for the self-test. */
    public static int lastTags;
    private static int tags;

    private NameTags() {
    }

    /** Render.renderLivingLabel: true when the tag was collected (or is too far to draw), false to let vanilla draw it. */
    public static boolean label(Entity entity, String text, double x, double y, double z, int maxDistance) {
        RenderManager rm = mc.getRenderManager();
        if (rm.livingPlayer == null || shaders()) {
            return false;
        }
        String font = HdFont.usable();
        if (font == null) {
            return false;
        }
        long now = System.currentTimeMillis();
        // Cleared now and then too: colours can change with a resource pack, and tags come and go.
        if (!font.equals(cacheFont) || now - cacheTime > 5000 || CACHE.size() > 512) {
            CACHE.clear();
            cacheFont = font;
            cacheTime = now;
        }
        Tag cached = CACHE.get(text);
        if (cached == null && !HdFont.covers(text)) {
            return false;
        }
        if (entity.getDistanceSqToEntity(rm.livingPlayer) > maxDistance * maxDistance) {
            return true;
        }
        if (collecting && frame != Events.renderFrames) {
            // Collected outside renderEntities last frame and never drawn.
            stop();
        }
        if (!collecting) {
            BACK.getWorldRenderer().begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
            SEE.getWorldRenderer().begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
            SOLID.getWorldRenderer().begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
            collecting = true;
            frame = Events.renderFrames;
            tags = 0;
        }
        tags++;
        // Vanilla's translate, rotate by the view and scale by -1/60 * 1.6, worked out once for the tag's plane.
        float scale = 0.016666668f * 1.6f;
        double yaw = Math.toRadians(-rm.playerViewY), pitch = Math.toRadians(rm.playerViewX);
        ox = x;
        oy = y + entity.height + 0.5;
        oz = z;
        ux = -scale * Math.cos(yaw);
        uy = 0;
        uz = scale * Math.sin(yaw);
        vx = -scale * Math.sin(pitch) * Math.sin(yaw);
        vy = -scale * Math.cos(pitch);
        vz = -scale * Math.sin(pitch) * Math.cos(yaw);
        FontRenderer fr = mc.fontRendererObj;
        int shift = text.equals("deadmau5") ? -10 : 0;
        int half = cached != null ? cached.half : fr.getStringWidth(text) / 2;
        WorldRenderer back = BACK.getWorldRenderer();
        vertex(back, -half - 1, -1 + shift).color(0, 0, 0, 0.25f).endVertex();
        vertex(back, -half - 1, 8 + shift).color(0, 0, 0, 0.25f).endVertex();
        vertex(back, half + 1, 8 + shift).color(0, 0, 0, 0.25f).endVertex();
        vertex(back, half + 1, -1 + shift).color(0, 0, 0, 0.25f).endVertex();
        if (cached != null && cached.see.fits(SEE.getWorldRenderer()) && cached.solid.fits(SOLID.getWorldRenderer())) {
            cached.see.emit(SEE.getWorldRenderer());
            cached.solid.emit(SOLID.getWorldRenderer());
            return true;
        }
        Letters see = new Letters(), solid = new Letters();
        try {
            target = SEE.getWorldRenderer();
            recording = see;
            fr.drawString(text, -half, shift, 553648127);
            target = SOLID.getWorldRenderer();
            recording = solid;
            fr.drawString(text, -half, shift, -1);
        } finally {
            target = null;
            recording = null;
        }
        if (cached == null && !obfuscated(text)) {
            CACHE.put(text, new Tag(half, see, solid));
        }
        GlStateManager.color(1, 1, 1, 1);
        return true;
    }

    /** §k letters change every frame. */
    private static boolean obfuscated(String text) {
        for (int i = text.indexOf('\u00a7'); i >= 0 && i + 1 < text.length(); i = text.indexOf('\u00a7', i + 1)) {
            if (Character.toLowerCase(text.charAt(i + 1)) == 'k') {
                return true;
            }
        }
        return false;
    }

    private static final class Tag {
        final int half;
        final Letters see, solid;

        Tag(int half, Letters see, Letters solid) {
            this.half = half;
            this.see = see;
            this.solid = solid;
        }
    }

    /** One pass of a tag's letters, in font units: left, top, side, skew, u, v, t, then the colour as WorldRenderer stores it. */
    private static final class Letters {
        float[] at = new float[7 * 16];
        int[] color = new int[16];
        int count;
        int[] data;

        void add(float left, float top, float side, float skew, float u, float v, float t, int argb) {
            if (count == color.length) {
                at = java.util.Arrays.copyOf(at, at.length * 2);
                color = java.util.Arrays.copyOf(color, color.length * 2);
            }
            int o = count * 7;
            at[o] = left;
            at[o + 1] = top;
            at[o + 2] = side;
            at[o + 3] = skew;
            at[o + 4] = u;
            at[o + 5] = v;
            at[o + 6] = t;
            // WorldRenderer.color writes red, green, blue, alpha bytes in the buffer's native order: this int either way.
            color[count++] = (argb >>> 24) << 24 | (argb & 0xFF) << 16 | (argb >> 8 & 0xFF) << 8 | (argb >> 16 & 0xFF);
        }

        /** Room in the buffer for these quads without it having to grow. */
        boolean fits(WorldRenderer w) {
            return (w.getVertexCount() + count * 4) * 6 <= w.getByteBuffer().capacity() / 4;
        }

        /** The letters' quads, as letter() would put them, in one copy. */
        void emit(WorldRenderer w) {
            if (count == 0) {
                return;
            }
            if (data == null) {
                data = new int[count * 24];
            }
            for (int i = 0, o = 0, d = 0; i < count; i++, o += 7) {
                float left = at[o], top = at[o + 1], side = at[o + 2], skew = at[o + 3], u = at[o + 4], v = at[o + 5], t = at[o + 6];
                int c = color[i];
                d = put(d, left + skew, top, u, v, c);
                d = put(d, left - skew, top + side, u, v + t, c);
                d = put(d, left + side - skew, top + side, u + t, v + t, c);
                d = put(d, left + side + skew, top, u + t, v, c);
            }
            w.addVertexData(data);
        }

        private int put(int d, double a, double b, float u, float v, int c) {
            data[d] = Float.floatToRawIntBits((float) (ox + a * ux + b * vx));
            data[d + 1] = Float.floatToRawIntBits((float) (oy + a * uy + b * vy));
            data[d + 2] = Float.floatToRawIntBits((float) (oz + a * uz + b * vz));
            data[d + 3] = Float.floatToRawIntBits(u);
            data[d + 4] = Float.floatToRawIntBits(v);
            data[d + 5] = c;
            return d + 6;
        }
    }

    /** HdFont.draw while collecting: one letter's quad, in font units on the tag. */
    static void letter(float left, float top, float side, float skew, float u, float v, float t, int color) {
        if (recording != null) {
            recording.add(left, top, side, skew, u, v, t, color);
        }
        int r = color >> 16 & 0xFF, g = color >> 8 & 0xFF, b = color & 0xFF, a = color >>> 24;
        WorldRenderer w = target;
        vertex(w, left + skew, top).tex(u, v).color(r, g, b, a).endVertex();
        vertex(w, left - skew, top + side).tex(u, v + t).color(r, g, b, a).endVertex();
        vertex(w, left + side - skew, top + side).tex(u + t, v + t).color(r, g, b, a).endVertex();
        vertex(w, left + side + skew, top).tex(u + t, v).color(r, g, b, a).endVertex();
    }

    private static WorldRenderer vertex(WorldRenderer w, double a, double b) {
        return w.pos(ox + a * ux + b * vx, oy + a * uy + b * vy, oz + a * uz + b * vz);
    }

    /** Time spent drawing entities (RenderGlobal.renderEntities, tags included), for the self-test. */
    public static long entityNanos, entityFrames;
    private static long entitiesStarted;

    public static void entitiesStart() {
        entitiesStarted = System.nanoTime();
    }

    /** RenderGlobal.renderEntities, before it returns: draws what was collected, as vanilla's tags would have been. */
    public static void flush() {
        try {
            draw();
        } finally {
            entityNanos += System.nanoTime() - entitiesStarted;
            entityFrames++;
        }
    }

    private static void draw() {
        if (!collecting) {
            return;
        }
        collecting = false;
        lastTags = tags;
        boolean lighting = GL11.glIsEnabled(GL11.GL_LIGHTING), blend = GL11.glIsEnabled(GL11.GL_BLEND), depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        GlStateManager.depthMask(false);
        GlStateManager.disableDepth();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.disableTexture2D();
        BACK.draw();
        GlStateManager.enableTexture2D();
        GlStateManager.alphaFunc(GL11.GL_GREATER, 0.004f);
        HdFont.bindTexture();
        SEE.draw();
        GlStateManager.enableDepth();
        GlStateManager.depthMask(true);
        SOLID.draw();
        GlStateManager.alphaFunc(GL11.GL_GREATER, 0.1f);
        GlStateManager.enableCull();
        GlStateManager.color(1, 1, 1, 1);
        if (!depth) {
            GlStateManager.disableDepth();
        }
        if (!blend) {
            GlStateManager.disableBlend();
        }
        if (lighting) {
            GlStateManager.enableLighting();
        }
    }

    private static void stop() {
        BACK.getWorldRenderer().finishDrawing();
        SEE.getWorldRenderer().finishDrawing();
        SOLID.getWorldRenderer().finishDrawing();
        collecting = false;
    }

    /** OptiFine's shaders draw tags in their own passes: those stay vanilla. */
    private static boolean shaders() {
        if (!shadersLooked) {
            shadersLooked = true;
            try {
                isShaders = java.lang.invoke.MethodHandles.publicLookup().findStatic(Class.forName("Config"), "isShaders",
                        java.lang.invoke.MethodType.methodType(boolean.class));
            } catch (ReflectiveOperationException | RuntimeException e) {
                isShaders = null;
            }
        }
        try {
            return isShaders != null && (boolean) isShaders.invokeExact();
        } catch (Throwable e) {
            return true;
        }
    }
}
