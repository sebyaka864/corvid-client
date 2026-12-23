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
 * backgrounds, all see-through text, then all solid text, three draws in all. The letters come from the Custom Font
 * (through HdFont) or, with it off, from Minecraft's font (through FontBatch) when all of a tag's letters are on one
 * font picture; anything else, sneaking players' tags (vanilla draws those elsewhere) and shaders stay vanilla.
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
    /** The tag being collected: Nametags' style, or vanilla's. */
    private static double tagSize, tagLift;
    private static int tagBg, tagInk;
    private static boolean tagShadow, tagWalls, seeThrough;

    /** The cache key: the text, and the text colour and shadow when they are not vanilla's. */
    private static String key(String text) {
        return tagInk == -1 && !tagShadow ? text : text + '\u0000' + tagInk + tagShadow;
    }

    /** Tags in the last batch and their letters, for the self-test. */
    public static int lastTags, lastLetters;
    private static int tags;
    /** The frame's tags come from: 1 the Smooth Font, 2 Minecraft's font. */
    private static int mode;
    private static int fontTexture;
    /** While Minecraft's font lays out a tag: its letters come to vanillaQuad instead of being drawn. */
    static boolean capturing;
    private static boolean spoiled;
    private static Quads into;
    private static Object captureTexture, vanillaTexture;
    /** A tag the batch cannot draw (see spoil), kept so it is not laid out again every frame only to be refused. */
    private static final Object[] SPOILED = new Object[0];
    private static final java.util.HashMap<String, Object[]> VANILLA_CACHE = new java.util.HashMap<String, Object[]>();

    private NameTags() {
    }

    /** Render.renderLivingLabel: true when the tag was collected (or is too far to draw), false to let vanilla draw it. */
    public static boolean label(Entity entity, String text, double x, double y, double z, int maxDistance) {
        return label(entity, text, x, y, z, maxDistance, 1, 0, 0x3F000000, 0, -1, false, true);
    }

    /** As label, in Nametags' style: size, lift in blocks, background and its corners, text colour, shadow and whether tags show through walls. */
    public static boolean label(Entity entity, String text, double x, double y, double z, int maxDistance, double size, double lift,
            int bg, float corner, int ink, boolean shadow, boolean walls) {
        RenderManager rm = mc.getRenderManager();
        if (rm.livingPlayer == null || shaders() || collecting && frame == Events.renderFrames && seeThrough != walls) {
            return false;
        }
        tagSize = size;
        tagLift = lift;
        tagBg = bg;
        tagCorner = corner;
        tagInk = ink;
        tagShadow = shadow;
        tagWalls = walls;
        String font = HdFont.usable();
        if (font == null) {
            return vanillaLabel(entity, text, x, y, z, maxDistance, rm);
        }
        if (collecting && frame == Events.renderFrames && (mode != 1 || !font.equals(cacheFont))) {
            return false;
        }
        long now = System.currentTimeMillis();
        // Cleared now and then too: colours can change with a resource pack, and tags come and go.
        if (!font.equals(cacheFont) || now - cacheTime > 5000 || CACHE.size() > 512) {
            CACHE.clear();
            cacheFont = font;
            cacheTime = now;
        }
        String key = key(text);
        Tag cached = CACHE.get(key);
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
            mode = 1;
            fontTexture = HdFont.texture();
            seeThrough = walls;
        }
        tags++;
        plane(entity, x, y, z, rm);
        FontRenderer fr = mc.fontRendererObj;
        int shift = text.equals("deadmau5") ? -10 : 0;
        int half = cached != null ? cached.half : fr.getStringWidth(text) / 2;
        back(half, shift);
        if (cached != null && cached.see.fits(SEE.getWorldRenderer()) && cached.solid.fits(SOLID.getWorldRenderer())) {
            cached.see.emit(SEE.getWorldRenderer());
            cached.solid.emit(SOLID.getWorldRenderer());
            return true;
        }
        Letters see = new Letters(), solid = new Letters();
        try {
            target = SEE.getWorldRenderer();
            recording = see;
            fr.drawString(text, -half, shift, tagInk & 0xFFFFFF | 0x20000000);
            target = SOLID.getWorldRenderer();
            recording = solid;
            fr.drawString(text, -half, shift, tagInk, tagShadow);
        } finally {
            target = null;
            recording = null;
        }
        if (cached == null && !obfuscated(text)) {
            CACHE.put(key, new Tag(half, see, solid));
        }
        GlStateManager.color(1, 1, 1, 1);
        return true;
    }

    private static final int ARC = 6;
    private static float tagCorner;

    /** The tag's background: a rectangle, or the quads of a rounded one's outline from its first point. */
    private static void back(int half, int shift) {
        int bg = tagBg, r = bg >> 16 & 0xFF, g = bg >> 8 & 0xFF, b = bg & 0xFF, a = bg >>> 24;
        if (a == 0) {
            return;
        }
        WorldRenderer w = BACK.getWorldRenderer();
        float round = Math.min(tagCorner, Math.min(half + 1, 4.5f));
        int each = round > 0 ? ARC + 1 : 1, points = 4 * each;
        for (int i = 1; i + 2 < points; i += 2) {
            for (int k = 0; k < 4; k++) {
                int p = k == 0 ? 0 : i + k - 1, corner = p / each;
                double x = corner == 1 || corner == 2 ? -half - 1 + round : half + 1 - round, y = corner < 2 ? -1 + round : 8 - round;
                if (round > 0) {
                    x += RIM[p * 2] * round;
                    y -= RIM[p * 2 + 1] * round;
                }
                vertex(w, x, y + shift).color(r, g, b, a).endVertex();
            }
        }
    }

    /** Cosine and sine of each point of a rounded outline, corner by corner. */
    private static final double[] RIM = new double[4 * (ARC + 1) * 2];

    static {
        for (int p = 0; p < RIM.length / 2; p++) {
            double angle = Math.PI / 2 * (p / (ARC + 1)) + Math.PI / 2 * (p % (ARC + 1)) / ARC;
            RIM[p * 2] = Math.cos(angle);
            RIM[p * 2 + 1] = Math.sin(angle);
        }
    }

    /** Vanilla's translate, rotate by the view and scale by -1/60 * 1.6, worked out once for the tag's plane. */
    private static void plane(Entity entity, double x, double y, double z, RenderManager rm) {
        float scale = 0.016666668f * 1.6f * (float) tagSize;
        double yaw = Math.toRadians(-rm.playerViewY), pitch = Math.toRadians(rm.playerViewX);
        ox = x;
        oy = y + entity.height + 0.5 + (float) tagLift;
        oz = z;
        ux = -scale * Math.cos(yaw);
        uy = 0;
        uz = scale * Math.sin(yaw);
        vx = -scale * Math.sin(pitch) * Math.sin(yaw);
        vy = -scale * Math.cos(pitch);
        vz = -scale * Math.sin(pitch) * Math.cos(yaw);
    }

    /**
     * A tag in Minecraft's font: its two passes are laid out by the font as vanilla would (FontBatch hands each letter's
     * quad here instead of drawing it), and kept only when every letter came from one font picture, the same for all the
     * frame's tags; otherwise vanilla draws the tag.
     */
    private static boolean vanillaLabel(Entity entity, String text, double x, double y, double z, int maxDistance, RenderManager rm) {
        FontRenderer fr = mc.fontRendererObj;
        long now = System.currentTimeMillis();
        String key = "minecraft:" + fr.getUnicodeFlag();
        if (!key.equals(cacheFont) || now - cacheTime > 5000 || VANILLA_CACHE.size() > 512) {
            VANILLA_CACHE.clear();
            CACHE.clear();
            cacheFont = key;
            cacheTime = now;
        }
        if (entity.getDistanceSqToEntity(rm.livingPlayer) > maxDistance * maxDistance) {
            return true;
        }
        if (collecting && frame != Events.renderFrames) {
            stop();
        }
        if (collecting && mode != 2) {
            return false;
        }
        String tagKey = key(text);
        if (!collecting) {
            BACK.getWorldRenderer().begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
            SEE.getWorldRenderer().begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
            SOLID.getWorldRenderer().begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
            collecting = true;
            frame = Events.renderFrames;
            tags = 0;
            mode = 2;
            vanillaTexture = null;
            seeThrough = tagWalls;
        }
        plane(entity, x, y, z, rm);
        int shift = text.equals("deadmau5") ? -10 : 0;
        Object[] kept = VANILLA_CACHE.get(tagKey);
        if (kept == SPOILED) {
            return false;
        }
        Quads see, solid;
        int half;
        Object texture;
        if (kept != null) {
            half = (Integer) kept[0];
            see = (Quads) kept[1];
            solid = (Quads) kept[2];
            texture = kept[3];
        } else {
            half = fr.getStringWidth(text) / 2;
            see = new Quads();
            solid = new Quads();
            capturing = true;
            spoiled = false;
            captureTexture = null;
            try {
                into = see;
                fr.drawString(text, -half, shift, tagInk & 0xFFFFFF | 0x20000000);
                into = solid;
                fr.drawString(text, -half, shift, tagInk, tagShadow);
            } finally {
                capturing = false;
                into = null;
            }
            if (spoiled) {
                if (!obfuscated(text)) {
                    VANILLA_CACHE.put(tagKey, SPOILED);
                }
                return false;
            }
            texture = captureTexture;
            if (!obfuscated(text)) {
                VANILLA_CACHE.put(tagKey, new Object[] {half, see, solid, texture});
            }
        }
        if (texture != null && vanillaTexture != null && texture != vanillaTexture || !see.fits(SEE.getWorldRenderer())
                || !solid.fits(SOLID.getWorldRenderer())) {
            return false;
        }
        if (texture != null) {
            vanillaTexture = texture;
        }
        tags++;
        back(half, shift);
        see.emit(SEE.getWorldRenderer());
        solid.emit(SOLID.getWorldRenderer());
        GlStateManager.color(1, 1, 1, 1);
        return true;
    }

    /** FontBatch, for each letter of a tag being laid out: its quad (corners in drawing order), colour and picture. */
    static void vanillaQuad(float[] x, float[] y, float[] u, float[] v, int[] order, int argb, Object texture) {
        if (spoiled) {
            return;
        }
        if (captureTexture == null) {
            captureTexture = texture;
        } else if (texture != captureTexture) {
            spoiled = true;
            return;
        }
        into.add(x, y, u, v, order, argb);
    }

    /** FontBatch: this tag's text needs something the batch cannot do (another picture, a line, an unknown colour). */
    static void spoil() {
        spoiled = true;
    }

    /** Letters of Minecraft's font in font units on the tag: four corners (a, b, u, v) and a colour each. */
    private static final class Quads {
        float[] q = new float[16 * 16];
        int[] color = new int[16];
        int count;
        int[] data;

        void add(float[] x, float[] y, float[] u, float[] v, int[] order, int argb) {
            if (count == color.length) {
                q = java.util.Arrays.copyOf(q, q.length * 2);
                color = java.util.Arrays.copyOf(color, color.length * 2);
            }
            int o = count * 16;
            for (int k : order) {
                q[o++] = x[k];
                q[o++] = y[k];
                q[o++] = u[k];
                q[o++] = v[k];
            }
            color[count++] = (argb >>> 24) << 24 | (argb & 0xFF) << 16 | (argb >> 8 & 0xFF) << 8 | (argb >> 16 & 0xFF);
        }

        boolean fits(WorldRenderer w) {
            return (w.getVertexCount() + count * 4) * 6 <= w.getByteBuffer().capacity() / 4;
        }

        void emit(WorldRenderer w) {
            if (count == 0) {
                return;
            }
            if (data == null) {
                data = new int[count * 24];
            }
            for (int i = 0, o = 0, d = 0; i < count; i++) {
                for (int corner = 0; corner < 4; corner++, o += 4) {
                    double a = q[o], b = q[o + 1];
                    data[d++] = Float.floatToRawIntBits((float) (ox + a * ux + b * vx));
                    data[d++] = Float.floatToRawIntBits((float) (oy + a * uy + b * vy));
                    data[d++] = Float.floatToRawIntBits((float) (oz + a * uz + b * vz));
                    data[d++] = Float.floatToRawIntBits(q[o + 2]);
                    data[d++] = Float.floatToRawIntBits(q[o + 3]);
                    data[d++] = color[i];
                }
            }
            w.addVertexData(data);
        }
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
        lastLetters = SOLID.getWorldRenderer().getVertexCount() / 4;
        boolean lighting = GL11.glIsEnabled(GL11.GL_LIGHTING), blend = GL11.glIsEnabled(GL11.GL_BLEND), depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        GlStateManager.depthMask(false);
        if (seeThrough) {
            GlStateManager.disableDepth();
        } else {
            GlStateManager.enableDepth();
        }
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.disableTexture2D();
        BACK.draw();
        GlStateManager.enableTexture2D();
        GlStateManager.alphaFunc(GL11.GL_GREATER, 0.004f);
        if (mode == 2) {
            if (vanillaTexture instanceof net.minecraft.util.ResourceLocation) {
                mc.getTextureManager().bindTexture((net.minecraft.util.ResourceLocation) vanillaTexture);
            }
        } else {
            GlStateManager.bindTexture(fontTexture);
        }
        if (seeThrough) {
            SEE.draw();
        } else {
            SEE.getWorldRenderer().finishDrawing();
        }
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
    static boolean shaders() {
        if (shadersFrame == corvid.Events.renderFrames) {
            return shadersOn;
        }
        shadersFrame = corvid.Events.renderFrames;
        shadersOn = shadersNow();
        return shadersOn;
    }

    private static long shadersFrame = -1;
    private static boolean shadersOn;

    private static boolean shadersNow() {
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
