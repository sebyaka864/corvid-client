package corvid.feature;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.client.model.ModelBox;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.model.PositionTextureVertex;
import net.minecraft.client.model.TexturedQuad;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.util.Vec3;

import org.lwjgl.opengl.GL11;

/**
 * Entity models in one draw: while an entity is drawn, each ModelRenderer.render puts its boxes, already turned and moved
 * on the CPU, into one buffer instead of a push, translate, rotate, display list and pop per part. The buffer is drawn
 * before anything else touches OpenGL (every GlStateManager and OpenGlHelper call, Tessellator and the vertex uploader
 * flush it first), so it is drawn under the same matrix, texture, colour and state the parts would have had.
 */
public final class ModelBatch {
    public static volatile boolean enabled = true;
    public static int depth;
    public static long draws, parts;

    private static final int FLOATS = 8;
    private static ByteBuffer bytes = ByteBuffer.allocateDirect(1 << 20).order(ByteOrder.nativeOrder());
    private static FloatBuffer buffer = bytes.asFloatBuffer();
    private static int vertices;
    private static final Map<ModelRenderer, Mesh> OLD_MESHES = new WeakHashMap<ModelRenderer, Mesh>();
    /**
     * Meshes by part. A WeakHashMap cleared its dead keys on every lookup (a seventieth of a lobby frame); parts live as
     * long as their renderer, and renderers are made again only on a resource reload, which empties this.
     */
    private static final Map<ModelRenderer, Mesh> MESHES = new java.util.IdentityHashMap<ModelRenderer, Mesh>();
    /** Off only to measure: meshes in the WeakHashMap and each corner's normal turned on its own, as before. */
    public static volatile boolean fast = true;

    /** Resources reloaded: models may be made again. */
    public static void clear() {
        MESHES.clear();
    }

    private ModelBatch() {
    }

    /** RenderManager.doRenderEntity, first. */
    public static void enter() {
        depth++;
    }

    /** RenderManager.doRenderEntity, before it returns. */
    public static void exit() {
        flush();
        if (depth > 0) {
            depth--;
        }
    }

    /** Off only to measure: chests, skulls, banners and signs drawn part by part. */
    public static volatile boolean tiles = true;
    private static boolean tileEntered;

    /** TileEntityRendererDispatcher.renderTileEntityAt, first: its model parts go into the batch as an entity's do. */
    public static void enterTile() {
        tileEntered = tiles;
        if (tileEntered) {
            depth++;
        }
    }

    /** TileEntityRendererDispatcher.renderTileEntityAt, before it returns. */
    public static void exitTile() {
        flush();
        if (tileEntered && depth > 0) {
            depth--;
        }
        tileEntered = false;
    }

    /** Self-test: false renders each glint's model again and pushes the matrix for every biped, as before. */
    public static volatile boolean again = true;
    public static long reused;
    private static long flushes, refused, emitted;
    private static net.minecraft.client.model.ModelBase worn;
    private static int wornFrom, wornCount;
    private static long wornAt;
    private static boolean still;

    /**
     * ModelBiped's and ModelPlayer's pushMatrix. Unless the model is a child's or sneaks nothing moves until the pop, so
     * both are left out and the parts drawn before and after stay in one batch.
     */
    public static void push(net.minecraft.client.model.ModelBase model, net.minecraft.entity.Entity entity) {
        still = again && depth > 0 && !model.isChild && entity != null && !entity.isSneaking();
        if (!still) {
            net.minecraft.client.renderer.GlStateManager.pushMatrix();
        }
    }

    public static void pop() {
        if (!still) {
            net.minecraft.client.renderer.GlStateManager.popMatrix();
        }
    }

    /** LayerArmorBase.renderLayer's model.render: remembers where the piece is in the buffer, for its glint. */
    public static void armor(net.minecraft.client.model.ModelBase model, net.minecraft.entity.Entity entity, float a, float b, float c, float d,
            float e, float scale) {
        long f = flushes, r = refused;
        wornFrom = vertices;
        model.render(entity, a, b, c, d, e, scale);
        // Anything that reached OpenGL meanwhile (a sneaking player's shift, another mod's model) would be missing from it.
        worn = again && f == flushes && r == refused && vertices > wornFrom ? model : null;
        wornCount = vertices - wornFrom;
        wornAt = emitted;
    }

    /** renderGlint's model.render: the same model in the same pose as the piece under it, drawn from the buffer once more. */
    public static void glint(net.minecraft.client.model.ModelBase model, net.minecraft.entity.Entity entity, float a, float b, float c, float d,
            float e, float scale) {
        if (worn != model || wornAt != emitted || depth == 0) {
            model.render(entity, a, b, c, d, e, scale);
            return;
        }
        flush();
        reused++;
        draw(bytes, wornFrom, wornCount);
    }

    /** Self-test: false draws each armour piece, and each pass of its glint, on its own. */
    public static volatile boolean together = true;
    private static final net.minecraft.util.ResourceLocation GLINT = new net.minecraft.util.ResourceLocation("textures/misc/enchanted_item_glint.png");
    private static final FloatBuffer glintBuffer = ByteBuffer.allocateDirect(1 << 17).order(ByteOrder.nativeOrder()).asFloatBuffer();
    private static float[] glow = new float[1 << 13], glowOut = new float[0];
    private static int glowSize;

    private static net.minecraft.util.ResourceLocation armorTexture;
    private static float armorR, armorG, armorB, armorA;
    /** `flushes` when the armour's texture or colour was last set: while it stays the same nothing else reached OpenGL. */
    private static long armorAt = -1;

    /** LayerArmorBase.doRenderLayer's slots 4, 3, 2, 1: the leggings, which have a texture of their own, go last. */
    public static int slot(int slot) {
        return !together || slot == 4 ? slot : slot == 1 ? 3 : slot - 1;
    }

    /** LayerArmorBase.renderLayer's bindTexture: a piece with the texture of the one before it goes into the same draw. */
    public static void armorTexture(net.minecraft.client.renderer.entity.RendererLivingEntity<?> renderer, net.minecraft.util.ResourceLocation texture) {
        if (together && vertices > 0 && armorAt == flushes && texture.equals(armorTexture)) {
            return;
        }
        renderer.bindTexture(texture);
        armorTexture = texture;
        armorR = -1;
        armorAt = flushes;
    }

    /** LayerArmorBase.renderLayer's GlStateManager.color. */
    public static void armorColor(float r, float g, float b, float a) {
        boolean bound = armorAt == flushes;
        if (bound && vertices > 0 && r == armorR && g == armorG && b == armorB && a == armorA) {
            return;
        }
        net.minecraft.client.renderer.GlStateManager.color(r, g, b, a);
        armorR = r;
        armorG = g;
        armorB = b;
        armorA = a;
        if (bound) {
            armorAt = flushes;
        }
    }

    /**
     * renderGlint, first: true when the piece's glint waits for the others. Drawn after all four pieces it lands on the
     * same pixels (only those still at the piece's depth), with one round of texture and blend changes instead of four.
     */
    public static boolean glintLater(net.minecraft.client.model.ModelBase model) {
        int more = wornCount * FLOATS;
        if (!together || worn != model || wornAt != emitted || depth == 0 || glowSize + more > glow.length) {
            return false;
        }
        buffer.position(wornFrom * FLOATS);
        buffer.get(glow, glowSize, more);
        glowSize += more;
        return true;
    }

    /** LayerArmorBase.doRenderLayer, first. */
    public static void armorStart() {
        glowSize = 0;
    }

    /**
     * LayerArmorBase.doRenderLayer, before it returns: the waiting glints with renderGlint's state. Its passes add to
     * what is there, so they are one draw, with the scale, turn and scroll of each worked out here instead of by a
     * texture matrix.
     */
    public static void glints(net.minecraft.entity.EntityLivingBase entity, float partialTicks) {
        if (glowSize == 0) {
            return;
        }
        flush();
        net.minecraft.client.Minecraft.getMinecraft().getTextureManager().bindTexture(GLINT);
        net.minecraft.client.renderer.GlStateManager.enableBlend();
        net.minecraft.client.renderer.GlStateManager.depthFunc(GL11.GL_EQUAL);
        net.minecraft.client.renderer.GlStateManager.depthMask(false);
        net.minecraft.client.renderer.GlStateManager.disableLighting();
        net.minecraft.client.renderer.GlStateManager.blendFunc(GL11.GL_SRC_COLOR, GL11.GL_ONE);
        OldAnimations.armorGlint(0.38f, 0.19f, 0.608f, 1);
        int passes = Visuals.glintPasses(), corners = glowSize / FLOATS;
        glintCorners(entity.ticksExisted + partialTicks, passes);
        GL11.glDrawArrays(GL11.GL_QUADS, 0, corners * passes);
        draws++;
        GL11.glDisableClientState(GL11.GL_VERTEX_ARRAY);
        GL11.glDisableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
        for (int i = 0; captured != null && i < passes; i++) {
            captured.add(java.util.Arrays.copyOf(glow, glowSize));
        }
        net.minecraft.client.renderer.GlStateManager.enableLighting();
        net.minecraft.client.renderer.GlStateManager.depthMask(true);
        net.minecraft.client.renderer.GlStateManager.depthFunc(GL11.GL_LEQUAL);
        net.minecraft.client.renderer.GlStateManager.disableBlend();
    }

    /** The waiting corners once for each glint pass, u v x y z, given to OpenGL. */
    private static void glintCorners(float time, int passes) {
        int size = glowSize / FLOATS * 5 * passes, at = 0;
        if (glowOut.length < size) {
            glowOut = new float[size * 2];
        }
        float[] in = glow, out = glowOut;
        for (int i = 0; i < passes; i++) {
            double turn = Math.toRadians(30 - i * 60), c = Math.cos(turn) / 3, s = Math.sin(turn) / 3, y = time * (0.001f + i * 0.003f) * 20;
            // The texture repeats: whole turns of it only cost the corners precision.
            double du = -s * y, dv = c * y;
            du -= Math.floor(du);
            dv -= Math.floor(dv);
            for (int v = 0; v < glowSize; v += FLOATS) {
                float tu = in[v + 3], tv = in[v + 4];
                out[at++] = (float) (c * tu - s * tv + du);
                out[at++] = (float) (s * tu + c * tv + dv);
                out[at++] = in[v];
                out[at++] = in[v + 1];
                out[at++] = in[v + 2];
            }
        }
        glintBuffer.clear();
        glintBuffer.put(out, 0, size);
        glintBuffer.flip();
        OpenGlHelper.setClientActiveTexture(OpenGlHelper.defaultTexUnit);
        GL11.glInterleavedArrays(GL11.GL_T2F_V3F, 0, glintBuffer);
    }

    /** ModelRenderer.render, first: true when the part and its children went into the buffer. */
    public static boolean take(ModelRenderer part, float scale) {
        // An armour piece asks for all seven parts of the body and shows two or three; render() does nothing for the rest.
        if (part.isHidden || !part.showModel) {
            return true;
        }
        if (depth == 0 || !enabled || !R.OK || NameTags.shaders() || !plain(part)) {
            refused++;
            return false;
        }
        emit(part, scale, IDENTITY, 0);
        return true;
    }

    private static final double[] IDENTITY = {1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0};

    /** Only parts drawn the plain way: no OptiFine custom model texture, animation, sprites or scale. */
    private static boolean plain(ModelRenderer part) {
        try {
            if (R.TEXTURE != null && ((Object) R.TEXTURE.invokeExact(part) != null || (Object) R.UPDATER.invokeExact(part) != null
                    || !((List<?>) R.SPRITES.invokeExact(part)).isEmpty() || (float) R.SCALE_X.invokeExact(part) != 1
                    || (float) R.SCALE_Y.invokeExact(part) != 1 || (float) R.SCALE_Z.invokeExact(part) != 1)) {
                return false;
            }
        } catch (Throwable e) {
            return false;
        }
        if (part.childModels != null) {
            for (ModelRenderer child : part.childModels) {
                if (!plain(child)) {
                    return false;
                }
            }
        }
        return true;
    }

    /** ModelRenderer.render's transforms in order: offset, rotation point, then Z, Y, X turns; children inherit them. */
    /** A matrix per nesting level, used again for every part: one made per part was the most a fight's frames allocated here. */
    private static double[][] levels = new double[8][12];

    private static void emit(ModelRenderer part, float scale, double[] parent, int level) {
        if (part.isHidden || !part.showModel) {
            return;
        }
        boolean quick = fast;
        Map<ModelRenderer, Mesh> meshes = quick ? MESHES : OLD_MESHES;
        Mesh mesh = meshes.get(part);
        if (mesh == null || mesh.scale != scale || mesh.boxes != part.cubeList.size()) {
            mesh = new Mesh(part, scale);
            if (meshes.size() > 8192) {
                meshes.clear();
            }
            meshes.put(part, mesh);
        }
        double[] m = multiply(parent, part.offsetX + part.rotationPointX * scale, part.offsetY + part.rotationPointY * scale,
                part.offsetZ + part.rotationPointZ * scale, part.rotateAngleX, part.rotateAngleY, part.rotateAngleZ, quick ? mesh : null, matrix(level));
        float[] v = mesh.data;
        int n = v.length / FLOATS;
        if (n > 0) {
            reserve(n);
            boolean once = quick && shared;
            float[] out = once ? mesh.turned : scratch(v.length);
            // The body and legs of everyone who stands still are turned the same, for every player and in every frame.
            if (once && !(keep && java.util.Arrays.equals(m, mesh.by))) {
                turn(mesh, m, out);
                System.arraycopy(m, 0, mesh.by, 0, m.length);
            }
            // A quad's four corners share one normal (TexturedQuad's): it is turned once per quad.
            for (int q = 0; quick && !once && q < v.length; q += FLOATS * 4) {
                double nx = v[q + 5], ny = v[q + 6], nz = v[q + 7];
                float tx = (float) (m[0] * nx + m[1] * ny + m[2] * nz), ty = (float) (m[4] * nx + m[5] * ny + m[6] * nz),
                        tz = (float) (m[8] * nx + m[9] * ny + m[10] * nz);
                for (int i = q, end = q + FLOATS * 4; i < end; i += FLOATS) {
                    double x = v[i], y = v[i + 1], z = v[i + 2];
                    out[i] = (float) (m[0] * x + m[1] * y + m[2] * z + m[3]);
                    out[i + 1] = (float) (m[4] * x + m[5] * y + m[6] * z + m[7]);
                    out[i + 2] = (float) (m[8] * x + m[9] * y + m[10] * z + m[11]);
                    out[i + 3] = v[i + 3];
                    out[i + 4] = v[i + 4];
                    out[i + 5] = tx;
                    out[i + 6] = ty;
                    out[i + 7] = tz;
                }
            }
            for (int i = 0; !quick && i < v.length; i += FLOATS) {
                double x = v[i], y = v[i + 1], z = v[i + 2], nx = v[i + 5], ny = v[i + 6], nz = v[i + 7];
                out[i] = (float) (m[0] * x + m[1] * y + m[2] * z + m[3]);
                out[i + 1] = (float) (m[4] * x + m[5] * y + m[6] * z + m[7]);
                out[i + 2] = (float) (m[8] * x + m[9] * y + m[10] * z + m[11]);
                out[i + 3] = v[i + 3];
                out[i + 4] = v[i + 4];
                out[i + 5] = (float) (m[0] * nx + m[1] * ny + m[2] * nz);
                out[i + 6] = (float) (m[4] * nx + m[5] * ny + m[6] * nz);
                out[i + 7] = (float) (m[8] * nx + m[9] * ny + m[10] * nz);
            }
            buffer.position(vertices * FLOATS);
            buffer.put(out, 0, v.length);
            vertices += n;
            emitted++;
        }
        parts++;
        if (part.childModels != null) {
            for (ModelRenderer child : part.childModels) {
                emit(child, scale, m, level + 1);
            }
        }
    }

    /**
     * The mesh turned by m into out. Floats, and the matrix in locals: OpenGL gets floats anyway, and a conversion per
     * value and a bounds check per matrix read were most of the work.
     */
    private static void turn(Mesh mesh, double[] m, float[] out) {
        float a = (float) m[0], b = (float) m[1], c = (float) m[2], d = (float) m[3], e = (float) m[4], f = (float) m[5], g = (float) m[6],
                h = (float) m[7], i = (float) m[8], j = (float) m[9], k = (float) m[10], l = (float) m[11];
        float[] from = mesh.corners, turned = cornerScratch(from.length), v = mesh.data;
        for (int n = 0; n + 2 < from.length; n += 3) {
            float x = from[n], y = from[n + 1], z = from[n + 2];
            turned[n] = a * x + b * y + c * z + d;
            turned[n + 1] = e * x + f * y + g * z + h;
            turned[n + 2] = i * x + j * y + k * z + l;
        }
        int[] of = mesh.cornerOf;
        for (int q = 0, vtx = 0; q < v.length; q += FLOATS * 4) {
            float nx = v[q + 5], ny = v[q + 6], nz = v[q + 7];
            float tx = a * nx + b * ny + c * nz, ty = e * nx + f * ny + g * nz, tz = i * nx + j * ny + k * nz;
            for (int o = q, end = q + FLOATS * 4; o < end; o += FLOATS, vtx++) {
                int at = of[vtx] * 3;
                out[o] = turned[at];
                out[o + 1] = turned[at + 1];
                out[o + 2] = turned[at + 2];
                out[o + 3] = v[o + 3];
                out[o + 4] = v[o + 4];
                out[o + 5] = tx;
                out[o + 6] = ty;
                out[o + 7] = tz;
            }
        }
    }

    /** parent × translate(t) × rotZ × rotY × rotX, as 3×4 row-major. */
    private static double[] matrix(int level) {
        if (level >= levels.length) {
            double[][] more = java.util.Arrays.copyOf(levels, level * 2);
            for (int i = levels.length; i < more.length; i++) {
                more[i] = new double[12];
            }
            levels = more;
        }
        return levels[level];
    }

    private static double[] multiply(double[] p, double tx, double ty, double tz, float ax, float ay, float az, Mesh turns, double[] m) {
        // Most angles stay the same from frame to frame (a squid's tentacles only swing on one axis): their sine and
        // cosine are kept with the part, by the angle's exact bits, so the result is the same to the last bit.
        if (turns == null) {
            turns = SCRATCH_TURNS;
            turns.ax = turns.ay = turns.az = -1;
        }
        if (Float.floatToRawIntBits(ax) != turns.ax) {
            turns.ax = Float.floatToRawIntBits(ax);
            turns.cx = Math.cos(ax);
            turns.sx = Math.sin(ax);
        }
        if (Float.floatToRawIntBits(ay) != turns.ay) {
            turns.ay = Float.floatToRawIntBits(ay);
            turns.cy = Math.cos(ay);
            turns.sy = Math.sin(ay);
        }
        if (Float.floatToRawIntBits(az) != turns.az) {
            turns.az = Float.floatToRawIntBits(az);
            turns.cz = Math.cos(az);
            turns.sz = Math.sin(az);
        }
        double cx = turns.cx, sx = turns.sx, cy = turns.cy, sy = turns.sy, cz = turns.cz, sz = turns.sz;
        // Rz·Ry·Rx
        double r00 = cz * cy, r01 = cz * sy * sx - sz * cx, r02 = cz * sy * cx + sz * sx;
        double r10 = sz * cy, r11 = sz * sy * sx + cz * cx, r12 = sz * sy * cx - cz * sx;
        double r20 = -sy, r21 = cy * sx, r22 = cy * cx;
        for (int row = 0; row < 3; row++) {
            double a = p[row * 4], b = p[row * 4 + 1], c = p[row * 4 + 2];
            m[row * 4] = a * r00 + b * r10 + c * r20;
            m[row * 4 + 1] = a * r01 + b * r11 + c * r21;
            m[row * 4 + 2] = a * r02 + b * r12 + c * r22;
            m[row * 4 + 3] = a * tx + b * ty + c * tz + p[row * 4 + 3];
        }
        return m;
    }

    private static float[] scratch = new float[1024], cornerScratch = new float[256];
    /** Self-test: false turns every vertex, as before (each box's corners 3 times). */
    public static volatile boolean shared = true;
    /** Off only to measure: every part turned again. */
    public static boolean keep = true;

    private static float[] cornerScratch(int n) {
        if (cornerScratch.length < n) {
            cornerScratch = new float[n * 2];
        }
        return cornerScratch;
    }

    private static float[] scratch(int n) {
        if (scratch.length < n) {
            scratch = new float[n * 2];
        }
        return scratch;
    }

    private static void reserve(int more) {
        int need = (vertices + more) * FLOATS;
        if (need > buffer.capacity()) {
            ByteBuffer bigger = ByteBuffer.allocateDirect(need * 8).order(ByteOrder.nativeOrder());
            FloatBuffer floats = bigger.asFloatBuffer();
            buffer.position(0).limit(vertices * FLOATS);
            floats.put(buffer);
            bytes = bigger;
            buffer = floats;
            buffer.limit(buffer.capacity());
        }
    }

    /** Self-test: when set, every draw's vertices are added here. */
    public static java.util.List<float[]> captured;

    /** Draws what is in the buffer, the way WorldVertexBufferUploader draws position, texture and normal vertices. */
    public static void flush() {
        flushes++;
        int n = vertices;
        if (n == 0) {
            return;
        }
        vertices = 0;
        draw(bytes, 0, n);
    }

    private static void draw(ByteBuffer bytes, int from, int n) {
        draws++;
        if (captured != null) {
            float[] all = new float[n * FLOATS];
            bytes.position(from * FLOATS * 4);
            bytes.slice().order(ByteOrder.nativeOrder()).asFloatBuffer().get(all);
            captured.add(all);
        }
        int stride = FLOATS * 4;
        bytes.position(0);
        GL11.glVertexPointer(3, GL11.GL_FLOAT, stride, bytes);
        GL11.glEnableClientState(GL11.GL_VERTEX_ARRAY);
        OpenGlHelper.setClientActiveTexture(OpenGlHelper.defaultTexUnit);
        bytes.position(12);
        GL11.glTexCoordPointer(2, GL11.GL_FLOAT, stride, bytes);
        GL11.glEnableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
        bytes.position(20);
        GL11.glNormalPointer(GL11.GL_FLOAT, stride, bytes);
        GL11.glEnableClientState(GL11.GL_NORMAL_ARRAY);
        GL11.glDrawArrays(GL11.GL_QUADS, from, n);
        GL11.glDisableClientState(GL11.GL_VERTEX_ARRAY);
        GL11.glDisableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
        GL11.glDisableClientState(GL11.GL_NORMAL_ARRAY);
        bytes.position(0);
    }

    /** A part's boxes at a scale, before its own turn: x y z u v and the normal TexturedQuad.draw works out, per corner. */
    private static final Mesh SCRATCH_TURNS = new Mesh();

    private static final class Mesh {
        final float scale;
        final int boxes;
        final float[] data;
        /** The last angles' bits (-1 is a NaN no angle has here) and their cosines and sines. */
        int ax = -1, ay = -1, az = -1;
        double cx, sx, cy, sy, cz, sz;
        /** The vertices as they were last turned, and the matrix that did it. */
        final float[] turned;
        final double[] by = new double[12];

        Mesh() {
            scale = 0;
            boxes = 0;
            data = turned = new float[0];
        }
        Mesh(ModelRenderer part, float scale) {
            this.scale = scale;
            this.boxes = part.cubeList.size();
            java.util.ArrayList<Float> out = new java.util.ArrayList<Float>();
            try {
                for (ModelBox box : part.cubeList) {
                    TexturedQuad[] quads = (TexturedQuad[]) R.QUADS.get(box);
                    if (quads == null) {
                        continue;
                    }
                    for (TexturedQuad quad : quads) {
                        if (quad == null) {
                            continue;
                        }
                        PositionTextureVertex[] p = quad.vertexPositions;
                        Vec3 a = p[1].vector3D.subtractReverse(p[0].vector3D), b = p[1].vector3D.subtractReverse(p[2].vector3D);
                        Vec3 normal = b.crossProduct(a).normalize();
                        float nx = (float) normal.xCoord, ny = (float) normal.yCoord, nz = (float) normal.zCoord;
                        if (R.INVERT.getBoolean(quad)) {
                            nx = -nx;
                            ny = -ny;
                            nz = -nz;
                        }
                        for (int i = 0; i < 4; i++) {
                            PositionTextureVertex c = p[i];
                            out.add((float) (c.vector3D.xCoord * scale));
                            out.add((float) (c.vector3D.yCoord * scale));
                            out.add((float) (c.vector3D.zCoord * scale));
                            out.add(c.texturePositionX);
                            out.add(c.texturePositionY);
                            out.add(nx);
                            out.add(ny);
                            out.add(nz);
                        }
                    }
                }
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
            data = new float[out.size()];
            turned = new float[data.length];
            for (int i = 0; i < data.length; i++) {
                data[i] = out.get(i);
            }
            java.util.HashMap<java.util.List<Integer>, Integer> seen = new java.util.HashMap<java.util.List<Integer>, Integer>();
            cornerOf = new int[data.length / FLOATS];
            float[] at = new float[data.length / FLOATS * 3];
            for (int i = 0; i < cornerOf.length; i++) {
                int o = i * FLOATS;
                java.util.List<Integer> key = java.util.Arrays.asList(Float.floatToRawIntBits(data[o]), Float.floatToRawIntBits(data[o + 1]),
                        Float.floatToRawIntBits(data[o + 2]));
                Integer c = seen.get(key);
                if (c == null) {
                    c = seen.size();
                    seen.put(key, c);
                    at[c * 3] = data[o];
                    at[c * 3 + 1] = data[o + 1];
                    at[c * 3 + 2] = data[o + 2];
                }
                cornerOf[i] = c;
            }
            corners = java.util.Arrays.copyOf(at, seen.size() * 3);
        }

        /** A box's 24 vertices are its 8 corners: each corner turned once (corners), and the corner of each vertex. */
        float[] corners = new float[0];
        int[] cornerOf = new int[0];
    }

    /** ModelBox's quads, TexturedQuad's flip and OptiFine's extra part fields. */
    private static final class R {
        static final boolean OK;
        static final Field QUADS, INVERT;
        /** Asked for every part drawn: a constant handle is a plain field read there. */
        static final MethodHandle TEXTURE, UPDATER, SPRITES, SCALE_X, SCALE_Y, SCALE_Z;

        static {
            Field quads = null, invert = null;
            MethodHandle texture = null, updater = null, sprites = null, sx = null, sy = null, sz = null;
            boolean ok = false;
            try {
                quads = field(ModelBox.class, "field_78254_i", "quadList");
                invert = field(TexturedQuad.class, "field_78238_c", "invertNormal");
                try {
                    texture = getter("textureLocation", Object.class);
                    updater = getter("modelUpdater", Object.class);
                    sprites = getter("spriteList", List.class);
                    sx = getter("scaleX", float.class);
                    sy = getter("scaleY", float.class);
                    sz = getter("scaleZ", float.class);
                } catch (NoSuchFieldException e) {
                    texture = null;
                }
                ok = Boolean.getBoolean("corvid.modelBatchHooked");
            } catch (ReflectiveOperationException | RuntimeException e) {
                System.out.println("[corvid] entity models drawn part by part: " + e);
            }
            OK = ok;
            QUADS = quads;
            INVERT = invert;
            TEXTURE = texture;
            UPDATER = updater;
            SPRITES = sprites;
            SCALE_X = sx;
            SCALE_Y = sy;
            SCALE_Z = sz;
        }

        private static MethodHandle getter(String name, Class<?> type) throws ReflectiveOperationException {
            return MethodHandles.lookup().unreflectGetter(field(ModelRenderer.class, name)).asType(MethodType.methodType(type, ModelRenderer.class));
        }

        private static Field field(Class<?> owner, String... names) throws NoSuchFieldException {
            for (String name : names) {
                try {
                    Field f = owner.getDeclaredField(name);
                    f.setAccessible(true);
                    return f;
                } catch (NoSuchFieldException e) {
                    continue;
                }
            }
            throw new NoSuchFieldException(owner.getName() + "." + names[0]);
        }
    }
}
