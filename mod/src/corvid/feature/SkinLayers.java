package corvid.feature;

import java.nio.IntBuffer;
import java.util.LinkedHashMap;
import java.util.Map;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import corvid.Module;
import corvid.Setting;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.model.ModelPlayer;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.entity.RenderPlayer;
import net.minecraft.client.renderer.entity.layers.LayerRenderer;
import net.minecraft.client.renderer.texture.ITextureObject;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * The skin's outer layer (hat, jacket, sleeves, trousers) as one cube per pixel instead of a flat box. The flat part is
 * hidden for the player being drawn and a layer of the player renderer draws the cubes, moved with the part they belong
 * to. Only 64x64 and 64x32 skins; others keep the flat layer.
 */
public final class SkinLayers extends Module {
    private final Setting transparent = add(Setting.bool("transparent", "Transparent pixels", true));
    private final Setting others = add(Setting.bool("others", "Show others", true));
    private final Setting fancy = add(Setting.bool("fancy", "Fancy compiling", false));
    private final Setting distance = add(Setting.number("distance", "Render distance (chunks)", 4, 0.5, 16, 0.1));
    private final Setting[] parts = {add(Setting.bool("head", "Head", true).section("Parts")), add(Setting.bool("body", "Body", true)),
        add(Setting.bool("leftarm", "Left arm", true)), add(Setting.bool("rightarm", "Right arm", true)),
        add(Setting.bool("leftleg", "Left leg", true)), add(Setting.bool("rightleg", "Right leg", true))};

    /** Each part's outer layer: texture corner (u, v), then its box (x, y, z, width, height, depth); arms also as slim. */
    private static final int[][] WIDE = {{32, 0, -4, -8, -4, 8, 8, 8}, {16, 32, -4, 0, -2, 8, 12, 4}, {48, 48, -1, -2, -2, 4, 12, 4},
        {40, 32, -3, -2, -2, 4, 12, 4}, {0, 48, -2, 0, -2, 4, 12, 4}, {0, 32, -2, 0, -2, 4, 12, 4}};
    private static final int[][] SLIM = {WIDE[0], WIDE[1], {48, 48, -1, -2, -2, 3, 12, 4}, {40, 32, -2, -2, -2, 3, 12, 4}, WIDE[4], WIDE[5]};

    private final Listener listener = new Listener();
    private final java.util.Set<RenderPlayer> withLayer = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<RenderPlayer, Boolean>());
    /** Display lists by skin and options, six parts each (0 when the part has no pixels); the oldest are deleted. */
    private final Map<Object, int[]> lists = new LinkedHashMap<Object, int[]>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Object, int[]> eldest) {
            if (size() <= 128) {
                return false;
            }
            for (int list : eldest.getValue()) {
                if (list != 0) {
                    GL11.glDeleteLists(list, 1);
                }
            }
            return true;
        }
    };
    private AbstractClientPlayer drawing;
    private ModelPlayer model;
    private int[] drawingLists;
    private int hidden;
    /** Players drawn with cubes; tests read it. */
    public static int drawn;

    public SkinLayers() {
        super("skinlayers", "3D Skin", "Your skin's outer layer in 3D", false);
        category = "Visual";
    }

    @Override
    protected void onEnable() {
        MinecraftForge.EVENT_BUS.register(listener);
    }

    @Override
    protected void onDisable() {
        // Off the bus while off, so OptiFineCalls.unheard keeps skipping the event for every entity.
        MinecraftForge.EVENT_BUS.unregister(listener);
    }

    /** RendererLivingEntity.addLayer is protected: the layer goes into its only List field, the layers. */
    @SuppressWarnings("unchecked")
    private void addLayer(RenderPlayer renderer) {
        for (java.lang.reflect.Field f : net.minecraft.client.renderer.entity.RendererLivingEntity.class.getDeclaredFields()) {
            if (f.getType() == java.util.List.class) {
                try {
                    f.setAccessible(true);
                    ((java.util.List<Object>) f.get(renderer)).add(new Layer());
                } catch (ReflectiveOperationException e) {
                    corvid.Failures.report(this, new RuntimeException(e));
                }
                return;
            }
        }
    }

    private static boolean onScreen;

    /**
     * Around the player drawn in an inventory. What drew before may have left the depth test off (the far side of the
     * body then shows through the near one), and over a resource pack's clear inventory half clear pixels show the
     * world, so there they are solid, as Minecraft draws them.
     */
    public static void onScreen(boolean now) {
        onScreen = now;
        if (now) {
            GlStateManager.enableDepth();
            GlStateManager.depthMask(true);
            GlStateManager.depthFunc(GL11.GL_LEQUAL);
            GlStateManager.disableBlend();
            GlStateManager.color(1, 1, 1, 1);
        }
    }

    private static ModelRenderer[] base(ModelPlayer m) {
        return new ModelRenderer[] {m.bipedHead, m.bipedBody, m.bipedLeftArm, m.bipedRightArm, m.bipedLeftLeg, m.bipedRightLeg};
    }

    private static ModelRenderer[] wear(ModelPlayer m) {
        return new ModelRenderer[] {m.bipedHeadwear, m.bipedBodyWear, m.bipedLeftArmwear, m.bipedRightArmwear, m.bipedLeftLegwear, m.bipedRightLegwear};
    }

    public final class Listener {
        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void pre(RenderLivingEvent.Pre<net.minecraft.entity.EntityLivingBase> event) {
            drawing = null;
            if (!(event.entity instanceof AbstractClientPlayer) || !((Object) event.renderer instanceof RenderPlayer) || event.entity.isInvisible()
                    || event.entity != mc.thePlayer && !others.on()) {
                return;
            }
            double far = distance.get() * 16;
            if (event.x * event.x + event.y * event.y + event.z * event.z > far * far) {
                return;
            }
            RenderPlayer renderer = (RenderPlayer) (Object) event.renderer;
            if (withLayer.add(renderer)) {
                addLayer(renderer);
            }
            AbstractClientPlayer player = (AbstractClientPlayer) event.entity;
            int[] built = lists(player.getLocationSkin(), "slim".equals(player.getSkinType()));
            if (built == null) {
                return;
            }
            ModelRenderer[] flat = wear(renderer.getMainModel());
            hidden = 0;
            for (int i = 0; i < 6; i++) {
                if (parts[i].on() && flat[i].showModel && built[i] != 0) {
                    flat[i].showModel = false;
                    hidden |= 1 << i;
                }
            }
            if (hidden != 0) {
                drawing = player;
                model = renderer.getMainModel();
                drawingLists = built;
            }
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void post(RenderLivingEvent.Post<net.minecraft.entity.EntityLivingBase> event) {
            if (event.entity == drawing && drawing != null) {
                ModelRenderer[] flat = wear(model);
                for (int i = 0; i < 6; i++) {
                    if ((hidden & 1 << i) != 0) {
                        flat[i].showModel = true;
                    }
                }
                drawing = null;
            }
        }
    }

    private static final java.nio.FloatBuffer matrix = BufferUtils.createFloatBuffer(16);

    /**
     * Whether the camera is less than 2.5 pixels from a part's box, m being the part's matrix: from there one side of its
     * cubes was a plain grey strip across the whole screen.
     */
    public static boolean touching(java.nio.FloatBuffer m, int[] part) {
        for (int i = 0; i < 3; i++) {
            float x = m.get(i * 4), y = m.get(i * 4 + 1), z = m.get(i * 4 + 2);
            float at = -(x * m.get(12) + y * m.get(13) + z * m.get(14)) / (x * x + y * y + z * z) * 16;
            if (at < part[2 + i] - 2.5f || at > part[2 + i] + part[5 + i] + 2.5f) {
                return false;
            }
        }
        return true;
    }

    private final class Layer implements LayerRenderer<AbstractClientPlayer> {
        @Override
        public void doRenderLayer(AbstractClientPlayer player, float limbSwing, float limbSwingAmount, float partialTicks, float ageInTicks,
                float netHeadYaw, float headPitch, float scale) {
            if (player != drawing || !enabled()) {
                return;
            }
            ModelBatch.flush();
            mc.getTextureManager().bindTexture(player.getLocationSkin());
            boolean blend = transparent.on() && !onScreen;
            if (blend) {
                GlStateManager.enableBlend();
                GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
            }
            ModelRenderer[] parts = base(model);
            // Arms reach 0.6 out of the player's box.
            boolean near = Culling.around(player, 0.6);
            // The cubes' lists were never made for culling, which Visuals.cullModel may have turned on.
            GlStateManager.disableCull();
            for (int i = 0; i < 6; i++) {
                if ((hidden & 1 << i) != 0) {
                    GlStateManager.pushMatrix();
                    if (player.isSneaking()) {
                        GlStateManager.translate(0, 0.2F, 0);
                    }
                    parts[i].postRender(scale);
                    if (near) {
                        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, matrix);
                    }
                    if (!near || !touching(matrix, WIDE[i])) {
                        GL11.glCallList(drawingLists[i]);
                    }
                    GlStateManager.popMatrix();
                }
            }
            Visuals.cullModel(player);
            if (blend) {
                GlStateManager.disableBlend();
            }
            drawn++;
        }

        @Override
        public boolean shouldCombineTextures() {
            // Takes the red hurt tint like the skin under it.
            return true;
        }
    }

    /** The six parts' display lists for a skin, built the first time; null for a skin size this does not model. */
    private int[] lists(ResourceLocation skin, boolean slim) {
        ITextureObject texture = mc.getTextureManager().getTexture(skin);
        if (texture == null) {
            mc.getTextureManager().bindTexture(skin);
            texture = mc.getTextureManager().getTexture(skin);
            if (texture == null) {
                return null;
            }
        }
        int id = texture.getGlTextureId();
        // Asked for every player in every frame: a list, as putting a string together showed up in profiles.
        Object key = java.util.Arrays.asList(skin, id, slim, transparent.on(), fancy.on());
        if (lists.containsKey(key)) {
            return lists.get(key);
        }
        GlStateManager.bindTexture(id);
        int w = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH), h = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
        int[] built = null;
        if (w == 64 && (h == 64 || h == 32)) {
            IntBuffer buffer = BufferUtils.createIntBuffer(w * h);
            GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, GL12.GL_BGRA, GL12.GL_UNSIGNED_INT_8_8_8_8_REV, buffer);
            int[] pixels = new int[w * h];
            buffer.get(pixels);
            built = new int[6];
            for (int i = 0; i < 6; i++) {
                built[i] = compile(pixels, h, (slim ? SLIM : WIDE)[i], transparent.on(), fancy.on());
            }
        }
        lists.put(key, built);
        return built;
    }

    private static int compile(int[] pixels, int h, int[] part, boolean transparent, boolean fancy) {
        WorldRenderer wr = Tessellator.getInstance().getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.OLDMODEL_POSITION_TEX_NORMAL);
        int quads = mesh(pixels, h, part, transparent, fancy, wr);
        if (quads == 0) {
            wr.finishDrawing();
            return 0;
        }
        int list = GL11.glGenLists(1);
        GL11.glNewList(list, GL11.GL_COMPILE);
        Tessellator.getInstance().draw();
        GL11.glEndList();
        return list;
    }

    /**
     * Puts a part's cubes into wr (when not null) and gives the number of faces. Each pixel of the part's outer layer is a
     * cube half a pixel deep standing on the face of the part's box it is drawn on, found the way vanilla's ModelBox maps
     * that face. Fast leaves out the face against the skin and the sides between two cubes; fancy draws every face.
     */
    /** Pixels the outer layer stands off the skin; a whole pixel looked blocky. */
    private static final float DEPTH = 0.5f;

    public static int mesh(int[] pixels, int h, int[] part, boolean transparent, boolean fancy, WorldRenderer wr) {
        int u = part[0], v = part[1];
        float x = part[2], y = part[3], z = part[4], x2 = x + part[5], y2 = y + part[6], z2 = z + part[7];
        int w = part[5], hh = part[6], d = part[7];
        float[][] c = {{x, y, z}, {x2, y, z}, {x2, y2, z}, {x, y2, z}, {x, y, z2}, {x2, y, z2}, {x2, y2, z2}, {x, y2, z2}};
        // Vanilla's six faces: corners (v4, v, v1, v5 and so on as ModelBox names them) and texture rectangle u1, v1, u2, v2.
        int[][] corners = {{5, 1, 2, 6}, {0, 4, 7, 3}, {5, 4, 0, 1}, {2, 3, 7, 6}, {1, 0, 3, 2}, {4, 5, 6, 7}};
        int[][] rects = {{u + d + w, v + d, u + d + w + d, v + d + hh}, {u, v + d, u + d, v + d + hh}, {u + d, v, u + d + w, v + d},
            {u + d + w, v + d, u + d + w + w, v}, {u + d, v + d, u + d + w, v + d + hh}, {u + d + w + d, v + d, u + d + w + d + w, v + d + hh}};
        float[][] normals = {{1, 0, 0}, {-1, 0, 0}, {0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}};
        int quads = 0;
        for (int f = 0; f < 6; f++) {
            int[] r = rects[f];
            float[] p0 = c[corners[f][0]], p1 = c[corners[f][1]], p2 = c[corners[f][2]], n = normals[f];
            int su = Math.min(r[0], r[2]), eu = Math.max(r[0], r[2]), sv = Math.min(r[1], r[3]), ev = Math.max(r[1], r[3]);
            for (int t = sv; t < ev; t++) {
                for (int s = su; s < eu; s++) {
                    if (!solid(pixels, h, s, t, transparent)) {
                        continue;
                    }
                    float tu = (s + 0.5f) / 64, tv = (t + 0.5f) / h;
                    float[][] square = {at(p0, p1, p2, r, s, t), at(p0, p1, p2, r, s + 1, t), at(p0, p1, p2, r, s + 1, t + 1), at(p0, p1, p2, r, s, t + 1)};
                    float[][] low = new float[4][], high = new float[4][];
                    for (int k = 0; k < 4; k++) {
                        // A hair off the skin, so the cube's inner face does not flicker against it.
                        low[k] = plus(square[k], n, 0.02f);
                        high[k] = plus(square[k], n, DEPTH);
                    }
                    quads += quad(wr, high[0], high[1], high[2], high[3], n, tu, tv);
                    if (fancy) {
                        quads += quad(wr, low[3], low[2], low[1], low[0], new float[] {-n[0], -n[1], -n[2]}, tu, tv);
                    }
                    int[][] next = {{s, t - 1}, {s + 1, t}, {s, t + 1}, {s - 1, t}};
                    for (int k = 0; k < 4; k++) {
                        int ns = next[k][0], nt = next[k][1];
                        boolean inside = ns >= su && ns < eu && nt >= sv && nt < ev;
                        if (!fancy && inside && solid(pixels, h, ns, nt, transparent)) {
                            continue;
                        }
                        float[] a = low[k], b = low[(k + 1) % 4];
                        float[] side = minus(at(p0, p1, p2, r, ns + 0.5f, nt + 0.5f), at(p0, p1, p2, r, s + 0.5f, t + 0.5f));
                        quads += quad(wr, a, b, high[(k + 1) % 4], high[k], side, tu, tv);
                    }
                }
            }
        }
        return quads;
    }

    private static boolean solid(int[] pixels, int h, int s, int t, boolean transparent) {
        if (s < 0 || s >= 64 || t < 0 || t >= h) {
            return false;
        }
        int alpha = pixels[t * 64 + s] >>> 24;
        return alpha == 255 || transparent && alpha > 0;
    }

    /** The point of a face at texture position (s, t): vanilla puts u2, v1 at the first corner, u1, v1 at the second, u1, v2 at the third. */
    private static float[] at(float[] p0, float[] p1, float[] p2, int[] r, float s, float t) {
        float a = (s - r[0]) / (r[2] - r[0]), b = (t - r[1]) / (r[3] - r[1]);
        return new float[] {p1[0] + a * (p0[0] - p1[0]) + b * (p2[0] - p1[0]), p1[1] + a * (p0[1] - p1[1]) + b * (p2[1] - p1[1]),
            p1[2] + a * (p0[2] - p1[2]) + b * (p2[2] - p1[2])};
    }

    private static float[] plus(float[] p, float[] n, float k) {
        return new float[] {p[0] + n[0] * k, p[1] + n[1] * k, p[2] + n[2] * k};
    }

    private static float[] minus(float[] a, float[] b) {
        float x = a[0] - b[0], y = a[1] - b[1], z = a[2] - b[2], l = (float) Math.sqrt(x * x + y * y + z * z);
        return new float[] {x / l, y / l, z / l};
    }

    private static int quad(WorldRenderer wr, float[] a, float[] b, float[] c, float[] d, float[] n, float u, float v) {
        if (wr != null) {
            for (float[] p : new float[][] {a, b, c, d}) {
                wr.pos(p[0] * 0.0625f, p[1] * 0.0625f, p[2] * 0.0625f).tex(u, v).normal(n[0], n[1], n[2]).endVertex();
            }
        }
        return 1;
    }
}
