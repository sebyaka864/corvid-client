package corvid.feature;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Field;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.client.renderer.ChunkRenderContainer;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.VertexBuffer;
import net.minecraft.util.EnumWorldBlockLayer;
import net.minecraft.util.Vec3;

/**
 * A chunk section's quads grouped by the side they face, so the sides facing away from the camera are not sent to the
 * graphics card, which throws them away only after working out their corners. Bare terrain waits for the card.
 */
public final class FaceOrder {
    /** Off: every side is drawn (to measure). */
    public static volatile boolean enabled = true;
    /** Sections built and not uploaded yet, by the builder that holds their vertices (OptiFine has a fixed few). */
    private static final ConcurrentHashMap<WorldRenderer, FaceOrder> BUILT = new ConcurrentHashMap<WorldRenderer, FaceOrder>();
    /** The block the game's camera is in for this layer: what is drawn holds for all of it, so the draws are kept inside it. */
    static int cameraX, cameraY, cameraZ;
    /** West, north, up, any other direction, east, south, down: mostly one or two pieces are left to draw. */
    static final int GROUPS = 7, OTHER = 3;
    private static final int[] AXIS = {0, 2, 1, -1, 0, 2, 1};
    private static final boolean[] POSITIVE = {false, false, true, false, true, true, false};
    /** The camera is known to within the near plane; view bobbing and mods stay well inside a block. */
    private static final float MARGIN = 1;

    /** Hidden vertices drawn anyway between two pieces: another draw costs the card more than this many. */
    private static final int GAP = 512;

    /** Where each group ends, in vertices. */
    final int[] ends = new int[GROUPS];
    /** For each group, the plane of its quads that is seen from the most places, in the vertices' own coordinates. */
    final float[] planes = new float[GROUPS];

    private FaceOrder() {
    }

    /** RenderChunk.postRenderBlocks, once the layer's vertices are finished (on the threads that build sections). */
    public static void built(WorldRenderer w, EnumWorldBlockLayer layer) {
        BUILT.remove(w);
        // Translucent quads are sorted by distance; shader packs have longer vertices and draw from the sun too.
        if (layer == EnumWorldBlockLayer.TRANSLUCENT || w.getVertexFormat().getNextOffset() != 28 || w.getVertexCount() == 0 || !H.OK
                || !ChunkSearch.direct()) {
            return;
        }
        BUILT.put(w, sort(w.getByteBuffer().asIntBuffer(), w.getVertexCount(), 7));
    }

    /** ChunkRenderDispatcher.uploadVertexBuffer: the section's buffer gets these vertices, and how they are grouped. */
    public static void uploaded(WorldRenderer w, VertexBuffer buffer) {
        FaceOrder f = BUILT.remove(w);
        if (H.OK) {
            try {
                H.FACES.invokeExact(buffer, (Object) f);
            } catch (Throwable t) {
                throw new IllegalStateException(t);
            }
        }
    }

    /** How the vertices in a section's buffer are grouped, or null when they are not. */
    static FaceOrder of(VertexBuffer buffer, int vertices) throws Throwable {
        FaceOrder f = H.OK ? (FaceOrder) (Object) H.KEPT.invokeExact(buffer) : null;
        return f != null && f.ends[GROUPS - 1] == vertices ? f : null;
    }

    /** Reads where the camera is: the point the terrain is drawn around, and the eye's place from it. False: draw all sides. */
    static boolean camera(ChunkRenderContainer list) throws Throwable {
        if (!enabled || !H.OK) {
            return false;
        }
        // A camera without perspective (an isometric view of some mod) has no one place to look from.
        FloatBuffer p = (FloatBuffer) H.PROJECTION.invokeExact();
        Vec3 eye = (Vec3) H.EYE.invokeExact();
        if (p.get(15) != 0 || p.get(11) == 0) {
            return false;
        }
        cameraX = net.minecraft.util.MathHelper.floor_double((double) H.X.invokeExact(list) + eye.xCoord);
        cameraY = net.minecraft.util.MathHelper.floor_double((double) H.Y.invokeExact(list) + eye.yCoord);
        cameraZ = net.minecraft.util.MathHelper.floor_double((double) H.Z.invokeExact(list) + eye.zCoord);
        return true;
    }

    /** The pieces to draw of a section in the region at regionX, regionZ. */
    int pieces(int first, int regionX, int regionZ, int[] firsts, int[] sizes, int n) {
        return pieces(first, cameraX - regionX, cameraY, cameraZ - regionZ, firsts, sizes, n);
    }

    /** Groups the quads of data in place, each group in its old order: overlays stay after what they cover. */
    static FaceOrder sort(IntBuffer data, int vertices, int stride) {
        int quads = vertices / 4, size = stride * 4;
        int[] old = new int[quads * size];
        data.get(old);
        byte[] group = new byte[quads];
        FaceOrder f = new FaceOrder();
        int[] at = new int[GROUPS];
        for (int g = 0; g < GROUPS; g++) {
            f.planes[g] = POSITIVE[g] ? Float.POSITIVE_INFINITY : Float.NEGATIVE_INFINITY;
        }
        for (int q = 0; q < quads; q++) {
            int g = group(old, q * size, stride);
            group[q] = (byte) g;
            at[g]++;
            if (g != OTHER) {
                float p = Float.intBitsToFloat(old[q * size + AXIS[g]]);
                f.planes[g] = POSITIVE[g] ? Math.min(f.planes[g], p) : Math.max(f.planes[g], p);
            }
        }
        for (int g = 0, sum = 0; g < GROUPS; g++) {
            int n = at[g];
            at[g] = sum;
            sum += n;
            f.ends[g] = sum * 4;
        }
        int[] sorted = new int[old.length];
        for (int q = 0; q < quads; q++) {
            System.arraycopy(old, q * size, sorted, at[group[q]]++ * size, size);
        }
        data.rewind();
        data.put(sorted);
        return f;
    }

    /** The side a quad faces, from its corners: a model's own word for it can be wrong. Only flat convex ones count. */
    private static int group(int[] v, int at, int stride) {
        for (int axis = 0; axis < 3; axis++) {
            float p = Float.intBitsToFloat(v[at + axis]);
            if (p != Float.intBitsToFloat(v[at + stride + axis]) || p != Float.intBitsToFloat(v[at + 2 * stride + axis])
                    || p != Float.intBitsToFloat(v[at + 3 * stride + axis])) {
                continue;
            }
            int a = (axis + 1) % 3, b = (axis + 2) % 3;
            boolean front = false, back = false;
            for (int i = 0; i < 4; i++) {
                int c = at + i * stride, n = at + (i + 1 & 3) * stride, m = at + (i + 2 & 3) * stride;
                float turn = (f(v, n + a) - f(v, c + a)) * (f(v, m + b) - f(v, n + b)) - (f(v, n + b) - f(v, c + b)) * (f(v, m + a) - f(v, n + a));
                front |= turn > 0;
                back |= turn < 0;
            }
            if (front == back) {
                return OTHER;
            }
            return axis == 0 ? front ? 4 : 0 : axis == 1 ? front ? 2 : 6 : front ? 5 : 1;
        }
        return OTHER;
    }

    private static float f(int[] v, int i) {
        return Float.intBitsToFloat(v[i]);
    }

    /** Can any quad of the group show its front to a camera in the block from x, y, z on (in the vertices' coordinates)? */
    private boolean seen(int g, double x, double y, double z) {
        if (g == OTHER) {
            return true;
        }
        double c = AXIS[g] == 0 ? x : AXIS[g] == 1 ? y : z;
        return POSITIVE[g] ? c + 1 > planes[g] - MARGIN : c < planes[g] + MARGIN;
    }

    /** The pieces to draw of a section whose vertices start at first, written from n on. Returns the new n. */
    int pieces(int first, double x, double y, double z, int[] firsts, int[] sizes, int n) {
        int from = -1, to = 0;
        for (int g = 0, start = 0; g < GROUPS; start = ends[g++]) {
            if (ends[g] == start || !seen(g, x, y, z)) {
                continue;
            }
            if (from >= 0 && start - to > GAP) {
                firsts[n] = first + from;
                sizes[n++] = to - from;
                from = -1;
            }
            if (from < 0) {
                from = start;
            }
            to = ends[g];
        }
        if (from >= 0) {
            firsts[n] = first + from;
            sizes[n++] = to - from;
        }
        return n;
    }

    private static final class H {
        static final boolean OK;
        static final MethodHandle FACES, KEPT, EYE, PROJECTION, X, Y, Z;

        static {
            boolean ok = false;
            MethodHandle faces = null, kept = null, eye = null, projection = null, x = null, y = null, z = null;
            try {
                MethodHandles.Lookup lookup = MethodHandles.lookup();
                Field f = VertexBuffer.class.getField("corvidFaces");
                faces = lookup.unreflectSetter(f);
                kept = lookup.unreflectGetter(f);
                eye = getter(lookup, ActiveRenderInfo.class, "field_178811_e", "position");
                projection = getter(lookup, ActiveRenderInfo.class, "field_178813_c", "PROJECTION");
                x = getter(lookup, ChunkRenderContainer.class, "field_178008_c", "viewEntityX");
                y = getter(lookup, ChunkRenderContainer.class, "field_178005_d", "viewEntityY");
                z = getter(lookup, ChunkRenderContainer.class, "field_178006_e", "viewEntityZ");
                ok = Boolean.getBoolean("corvid.facesBuilt") && Boolean.getBoolean("corvid.facesUploaded");
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                System.out.println("[corvid] every side of the terrain drawn: " + e);
            }
            OK = ok;
            FACES = faces;
            KEPT = kept;
            EYE = eye;
            PROJECTION = projection;
            X = x;
            Y = y;
            Z = z;
        }

        private static MethodHandle getter(MethodHandles.Lookup lookup, Class<?> owner, String srg, String name) throws ReflectiveOperationException {
            Field f;
            try {
                f = owner.getDeclaredField(srg);
            } catch (NoSuchFieldException e) {
                f = owner.getDeclaredField(name);
            }
            f.setAccessible(true);
            return lookup.unreflectGetter(f);
        }
    }
}
