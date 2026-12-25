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
 * (through HdFont) or, with it off, from Minecraft's font (through FontBatch), each of its pictures and the lines of
 * underlined and struck text in a draw of their own; anything else, sneaking players' tags (vanilla draws those elsewhere)
 * and shaders stay vanilla.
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
    /** While captured has the font lay out a tag: its letters come to vanillaQuad instead of being drawn. */
    static boolean capturing;
    private static boolean spoiled;
    private static java.util.List<Quads> into;

    /** What of the frame's tags is on one picture: Minecraft's (ResourceLocation), the Smooth Font's (Integer), or none (LINES). */
    private static final class Layer {
        final Tessellator see, solid;
        Object texture;

        Layer(Tessellator see, Tessellator solid) {
            this.see = see;
            this.solid = solid;
        }
    }

    static final Object LINES = "lines";
    private static final java.util.List<Layer> LAYERS = new java.util.ArrayList<Layer>(java.util.Arrays.asList(new Layer(SEE, SOLID)));
    // shortcut: past eight font pictures in view the rest of the tags are drawn as vanilla does; raise it if a server's names need more.
    private static final int MOST_LAYERS = 8;
    private static int layers;

    private static Layer layer(Object texture) {
        for (int i = 0; i < layers; i++) {
            if (LAYERS.get(i).texture.equals(texture)) {
                return LAYERS.get(i);
            }
        }
        if (layers == MOST_LAYERS) {
            return null;
        }
        if (layers == LAYERS.size()) {
            LAYERS.add(new Layer(new Tessellator(0x20000), new Tessellator(0x20000)));
        }
        Layer l = LAYERS.get(layers++);
        l.texture = texture;
        l.see.getWorldRenderer().begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
        l.solid.getWorldRenderer().begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
        return l;
    }

    private static void start(int from, boolean walls) {
        BACK.getWorldRenderer().begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        collecting = true;
        frame = Events.renderFrames;
        tags = 0;
        layers = 0;
        mode = from;
        seeThrough = walls;
    }

    /** A tag the batch cannot draw (see spoil), kept so it is not laid out again every frame only to be refused. */
    private static final Object[] SPOILED = new Object[0];
    private static final java.util.HashMap<String, Object[]> VANILLA_CACHE = new java.util.HashMap<String, Object[]>();

    private NameTags() {
    }

    /**
     * A tag this close in front of the camera (blocks): walking through one, its box and letters grew over two thirds of the
     * screen and were gone in the next frame, a flash.
     */
    private static final double NEAR = 0.8;

    /** The way the camera looks, for this yaw and pitch: the same for every tag of a frame. */
    private static float lookYaw = Float.NaN, lookPitch;
    private static double lookX, lookY, lookZ;

    /** Whether a tag at x, y, z from the camera is about to be walked through, for a camera turned by yaw and pitch. */
    public static boolean near(double x, double y, double z, float yaw, float pitch) {
        if (yaw != lookYaw || pitch != lookPitch) {
            lookYaw = yaw;
            lookPitch = pitch;
            double a = Math.toRadians(yaw), b = Math.toRadians(pitch);
            lookX = -Math.sin(a) * Math.cos(b);
            lookY = -Math.sin(b);
            lookZ = Math.cos(a) * Math.cos(b);
        }
        double ahead = lookX * x + lookY * y + lookZ * z;
        return ahead > 0 && ahead < NEAR;
    }

    /** RendererLivingEntity.renderName, first: a sneaking player's name, which it draws itself, is about to be walked through. */
    public static boolean sneakingNear(Entity entity, double x, double y, double z) {
        return entity.isSneaking() && near(entity, x, y, z);
    }

    /** In first person, for renderLivingLabel's tag: x, y, z are the entity's, from the viewer's feet. */
    static boolean near(Entity entity, double x, double y, double z) {
        RenderManager rm = mc.getRenderManager();
        return mc.gameSettings.thirdPersonView == 0 && rm.livingPlayer != null && entity != rm.livingPlayer
                && near(x, y + entity.height + 0.5 - rm.livingPlayer.getEyeHeight(), z, rm.playerViewY, rm.playerViewX);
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
            return captured(null, entity, text, x, y, z, maxDistance, rm);
        }
        if (collecting && frame == Events.renderFrames && (mode != 1 || !font.equals(cacheFont))) {
            return false;
        }
        long now = System.currentTimeMillis();
        // Cleared now and then too: colours can change with a resource pack, and tags come and go.
        if (!font.equals(cacheFont) || now - cacheTime > 5000 || CACHE.size() > 512 || VANILLA_CACHE.size() > 512) {
            CACHE.clear();
            VANILLA_CACHE.clear();
            cacheFont = font;
            cacheTime = now;
        }
        String key = key(text);
        Tag cached = CACHE.get(key);
        if (cached == null && !HdFont.covers(text)) {
            return captured(font, entity, text, x, y, z, maxDistance, rm);
        }
        if (entity.getDistanceSqToEntity(rm.livingPlayer) > maxDistance * maxDistance) {
            return true;
        }
        if (collecting && frame != Events.renderFrames) {
            // Collected outside renderEntities last frame and never drawn.
            stop();
        }
        if (!collecting) {
            start(1, walls);
            layer(HdFont.texture());
        }
        tags++;
        plane(entity, x, y, z, rm);
        FontRenderer fr = mc.fontRendererObj;
        int shift = text.equals("deadmau5") ? -10 : 0;
        int half = cached != null ? cached.half : fr.getStringWidth(text) / 2;
        back(half, shift);
        if (cached != null && cached.see.fits(SEE.getWorldRenderer()) && cached.solid.fits(SOLID.getWorldRenderer())) {
            cached.see.emit(SEE.getWorldRenderer(), null);
            cached.solid.emit(SOLID.getWorldRenderer(), tagShadow ? null : cached.see);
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
     * A tag in Minecraft's font (font is null), or one in the Smooth Font with lines through or under it, scrambled letters
     * or ones only Minecraft has: its two passes are laid out by the font as vanilla would (FontBatch and HdFont hand each
     * letter's quad here instead of drawing it) and kept, by the picture each letter is on.
     */
    private static boolean captured(String font, Entity entity, String text, double x, double y, double z, int maxDistance, RenderManager rm) {
        FontRenderer fr = mc.fontRendererObj;
        long now = System.currentTimeMillis();
        String key = font != null ? font : "minecraft:" + fr.getUnicodeFlag();
        int from = font != null ? 1 : 2;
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
        if (collecting && mode != from) {
            return false;
        }
        String tagKey = key(text);
        if (!collecting) {
            start(from, tagWalls);
            if (font != null) {
                layer(HdFont.texture()); // label counts on its letters being the first layer
            }
        }
        plane(entity, x, y, z, rm);
        int shift = text.equals("deadmau5") ? -10 : 0;
        Object[] kept = VANILLA_CACHE.get(tagKey);
        if (kept == SPOILED) {
            return false;
        }
        Quads[] see, solid;
        int half;
        if (kept != null) {
            half = (Integer) kept[0];
            see = (Quads[]) kept[1];
            solid = (Quads[]) kept[2];
        } else {
            half = fr.getStringWidth(text) / 2;
            java.util.List<Quads> through = new java.util.ArrayList<Quads>(), last = new java.util.ArrayList<Quads>();
            capturing = true;
            spoiled = false;
            try {
                into = through;
                fr.drawString(text, -half, shift, tagInk & 0xFFFFFF | 0x20000000);
                into = last;
                fr.drawString(text, -half, shift, tagInk, tagShadow);
            } finally {
                capturing = false;
                into = null;
            }
            // Drawn picture by picture, one's shadow would come over another's letters.
            if (spoiled || tagShadow && last.size() > 1) {
                if (!obfuscated(text)) {
                    VANILLA_CACHE.put(tagKey, SPOILED);
                }
                return false;
            }
            see = through.toArray(new Quads[0]);
            solid = last.toArray(new Quads[0]);
            if (!obfuscated(text)) {
                VANILLA_CACHE.put(tagKey, new Object[] {half, see, solid});
            }
        }
        for (Quads q : see) {
            Layer l = layer(q.texture);
            if (l == null || !q.fits(l.see.getWorldRenderer())) {
                return false;
            }
        }
        for (Quads q : solid) {
            Layer l = layer(q.texture);
            if (l == null || !q.fits(l.solid.getWorldRenderer())) {
                return false;
            }
        }
        tags++;
        back(half, shift);
        for (Quads q : see) {
            q.emit(layer(q.texture).see.getWorldRenderer());
        }
        for (Quads q : solid) {
            q.emit(layer(q.texture).solid.getWorldRenderer());
        }
        GlStateManager.color(1, 1, 1, 1);
        return true;
    }

    /** FontBatch, for each letter of a tag being laid out: its quad (corners in drawing order), colour and picture. */
    static void vanillaQuad(float[] x, float[] y, float[] u, float[] v, int[] order, int argb, Object texture) {
        if (spoiled) {
            return;
        }
        if (texture != LINES && !(texture instanceof Integer) && !(texture instanceof net.minecraft.util.ResourceLocation)) {
            spoiled = true;
            return;
        }
        for (Quads q : into) {
            if (q.texture.equals(texture)) {
                q.add(x, y, u, v, order, argb);
                return;
            }
        }
        Quads q = new Quads(texture);
        q.add(x, y, u, v, order, argb);
        into.add(q);
    }

    private static final float[] NONE = new float[4];
    private static final int[] AROUND = {0, 1, 2, 3};

    /**
     * FontRenderer.doDraw, after each letter: true when the letter's lines (struck, underlined; the same rectangles it
     * draws one by one) went to the tag being laid out.
     */
    public static boolean lines(float x, float y, float width, boolean struck, boolean underlined, int height) {
        if (!capturing || !struck && !underlined) {
            return false;
        }
        if (!corvid.GlCache.knowsColor()) {
            spoiled = true;
            return true;
        }
        if (struck) {
            line(x, x + width, y + height / 2);
        }
        if (underlined) {
            line(x - 1, x + width, y + height);
        }
        return true;
    }

    private static void line(float left, float right, float bottom) {
        vanillaQuad(new float[] {left, right, right, left}, new float[] {bottom, bottom, bottom - 1, bottom - 1}, NONE, NONE, AROUND,
                corvid.GlCache.color(), LINES);
    }

    /** FontBatch: this tag's text needs something the batch cannot do (an unknown colour, a call of a mod's own). */
    static void spoil() {
        spoiled = true;
    }

    /** Letters of Minecraft's font in font units on the tag: four corners (a, b, u, v) and a colour each. */
    private static final class Quads {
        final Object texture;
        float[] q = new float[16 * 16];
        int[] color = new int[16];
        int count;
        int[] data;

        Quads(Object texture) {
            this.texture = texture;
        }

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

        /**
         * The letters' quads, as letter() would put them, in one copy. The places are the same sums, but each side of a
         * letter is worked out once, and not again for the second pass (first, null for the first one).
         */
        void emit(WorldRenderer w, Letters first) {
            if (count == 0) {
                return;
            }
            if (data == null) {
                data = new int[count * 24];
            }
            if (first != null && first.count == count && first.data != null) {
                System.arraycopy(first.data, 0, data, 0, data.length);
                for (int i = 0, d = 5; i < count; i++) {
                    for (int corner = 0; corner < 4; corner++, d += 6) {
                        data[d] = color[i];
                    }
                }
                w.addVertexData(data);
                return;
            }
            for (int i = 0, o = 0, d = 0; i < count; i++, o += 7) {
                float left = at[o], top = at[o + 1], side = at[o + 2], skew = at[o + 3], u = at[o + 4], v = at[o + 5], t = at[o + 6];
                int c = color[i];
                double b0 = top, b1 = top + side, x0 = b0 * vx, y0 = b0 * vy, z0 = b0 * vz, x1 = b1 * vx, y1 = b1 * vy, z1 = b1 * vz;
                d = put(d, left + skew, x0, y0, z0, u, v, c);
                d = put(d, left - skew, x1, y1, z1, u, v + t, c);
                d = put(d, left + side - skew, x1, y1, z1, u + t, v + t, c);
                d = put(d, left + side + skew, x0, y0, z0, u + t, v, c);
            }
            w.addVertexData(data);
        }

        private int put(int d, double a, double x, double y, double z, float u, float v, int c) {
            data[d] = Float.floatToRawIntBits((float) (ox + a * ux + x));
            data[d + 1] = Float.floatToRawIntBits((float) (oy + a * uy + y));
            data[d + 2] = Float.floatToRawIntBits((float) (oz + a * uz + z));
            data[d + 3] = Float.floatToRawIntBits(u);
            data[d + 4] = Float.floatToRawIntBits(v);
            data[d + 5] = c;
            return d + 6;
        }
    }

    /** HdFont.draw while collecting: one letter's quad, in font units on the tag. */
    static void letter(float left, float top, float side, float skew, float u, float v, float t, int color) {
        if (capturing) {
            if (!corvid.GlCache.knowsColor()) {
                spoiled = true;
            }
            vanillaQuad(new float[] {left + skew, left - skew, left + side - skew, left + side + skew}, new float[] {top, top + side, top + side, top},
                    new float[] {u, u, u + t, u + t}, new float[] {v, v + t, v + t, v}, AROUND, color, HdFont.texture());
            return;
        }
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
        lastLetters = 0;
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
        for (int i = 0; i < layers; i++) {
            Layer l = LAYERS.get(i);
            if (seeThrough) {
                draw(l, l.see);
            } else {
                l.see.getWorldRenderer().finishDrawing();
            }
        }
        GlStateManager.enableDepth();
        GlStateManager.depthMask(true);
        for (int i = 0; i < layers; i++) {
            Layer l = LAYERS.get(i);
            lastLetters += l.solid.getWorldRenderer().getVertexCount() / 4;
            draw(l, l.solid);
        }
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

    private static void draw(Layer l, Tessellator quads) {
        if (l.texture == LINES) {
            GlStateManager.disableTexture2D();
        } else if (l.texture instanceof Integer) {
            GlStateManager.bindTexture((Integer) l.texture);
        } else {
            mc.getTextureManager().bindTexture((net.minecraft.util.ResourceLocation) l.texture);
        }
        quads.draw();
        if (l.texture == LINES) {
            GlStateManager.enableTexture2D();
        }
    }

    private static void stop() {
        BACK.getWorldRenderer().finishDrawing();
        for (int i = 0; i < layers; i++) {
            LAYERS.get(i).see.getWorldRenderer().finishDrawing();
            LAYERS.get(i).solid.getWorldRenderer().finishDrawing();
        }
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
