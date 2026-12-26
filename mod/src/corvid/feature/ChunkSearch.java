package corvid.feature;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.List;

import net.minecraft.client.renderer.ViewFrustum;
import net.minecraft.client.renderer.chunk.CompiledChunk;
import net.minecraft.client.renderer.chunk.RenderChunk;
import net.minecraft.client.renderer.culling.ICamera;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;

/**
 * OptiFine's search for the sections to draw (RenderGlobal.setupTerrain) walks out from the camera's section through
 * open sides, keeping only sections in view, and runs again on every frame the view turns: in a fight, every frame. The
 * sections it reaches hang only on where the camera is, not where it looks, as long as the search does not stop at the
 * edge of the view. So here the walk is done once per camera section without the view, through every way a section can
 * be entered (which reaches every section OptiFine's walk can reach, from any view), and each frame only keeps those in
 * view, in the order the walk found them, with OptiFine's own tests. Whenever a section moves or is rebuilt with other
 * open sides the walk is done again, at once when nothing had changed for a few frames, otherwise OptiFine searches as before until
 * nothing has. Hooked in at the start of OptiFine's loop (see ScreenTransformer#chunkSearch), which then finds the queue
 * empty.
 */
public final class ChunkSearch {
    /** Off: OptiFine's search on every frame (for the self-test's comparison). */
    public static volatile boolean enabled = true;
    /** Self-test: also run OptiFine's walk on frames drawn from here, and count sections it would draw that are missing. */
    public static volatile boolean check;
    public static volatile long checkedFrames, missing, walks, filtered, quick, grown;
    /** Bumped whenever a section is moved (see ScreenTransformer#compiledHook). */
    private static volatile int version;
    /** Sections rebuilt with other open sides since the last frame: the walk goes on from them instead of starting over. */
    private static final java.util.concurrent.ConcurrentLinkedQueue<RenderChunk> REBUILT = new java.util.concurrent.ConcurrentLinkedQueue<RenderChunk>();
    private static final int STABLE_FRAMES = 3;
    private static final EnumFacing[] FACINGS = EnumFacing.values();

    private static boolean failed;

    private static Object keyFrustum, keySeed;
    private static int keySx, keySy, keySz, keyRsq, keyMaxY, keyVersion, stable;
    private static boolean keyFlag, keyFog, cacheValid;
    private static RenderChunk[] chunks = new RenderChunk[0];
    private static int[] posX = new int[0], posY = new int[0], posZ = new int[0], colOf = new int[0];
    private static int count;
    private static net.minecraft.world.chunk.Chunk[] chunkOf = new net.minecraft.world.chunk.Chunk[0];
    /** Per column: which chunk (x, z) chunkOf holds. */
    private static long[] chunkKey = new long[0];
    /**
     * Columns whose chunk the server has not sent (Bed Wars at render distance 16 against a smaller server view) are
     * skipped whole: nothing is in them to draw, and their sections come back once the chunk does. Off only to measure.
     */
    public static volatile boolean skipUnloaded = true;
    public static long unloadedColumns;

    /**
     * Per column, the tick its loaded state was read and that state: chunks load and unload only in the tick (their
     * packets run there), and reading isLoaded from each column's chunk on every frame was a cache miss per column.
     */
    private static int[] loadedAt = new int[0];
    private static boolean[] loadedThen = new boolean[0];
    /** Self-test: false reads each column's chunk on every frame, as before. */
    public static boolean loadedPerTick = true;

    private static boolean loaded(int col, int k) throws Throwable {
        long key = (long) (posX[k] >> 4) << 32 | (posZ[k] >> 4) & 0xFFFFFFFFL;
        int tick = Culling.ticks;
        if (loadedPerTick && loadedAt[col] == tick && chunkKey[col] == key && chunkOf[col] != null) {
            return loadedThen[col];
        }
        net.minecraft.world.chunk.Chunk chunk = chunkOf[col];
        if (chunk == null || chunkKey[col] != key || !chunk.isLoaded()) {
            chunk = (net.minecraft.world.chunk.Chunk) H.CHUNK.invokeExact(chunks[k]);
            chunkOf[col] = chunk;
            chunkKey[col] = key;
            chunkLookups++;
        }
        boolean loaded = chunk.isLoaded();
        loadedAt[col] = tick;
        loadedThen[col] = loaded;
        return loaded;
    }

    /**
     * Per found section: its render info and compiled chunk, read again only after a rebuild or a new walk. Reading them
     * from each section's own object on every frame was a cache miss per section, a twentieth of the frame.
     */
    private static Object[] infoOf = new Object[0];
    private static CompiledChunk[] compiledNow = new CompiledChunk[0];
    private static volatile boolean snapshotStale = true, compiledStale = true;
    /** Self-test: off reads each section's object on every frame, as before. */
    public static boolean snapshot = true;
    /**
     * The sections with something for OptiFine's lists (blocks, tile entities, a rebuild waiting), as bits and per column
     * (wantKs, from colStart[col] to wantEnd[col]): most of a Bed Wars view is empty air, which only the entity list
     * asks about (see inFill), and testing and listing it was most of the search.
     */
    private static long[] filled = new long[0];
    private static int[] wantKs = new int[0], wantEnd = new int[0], regionOf = new int[0];
    private static volatile boolean updatesStale = true;
    /** The sections marked for a rebuild when last read, and those of them in the list the last fill made (see waiting). */
    private static long[] marked = new long[0];
    private static final java.util.ArrayList<Object> WAITING = new java.util.ArrayList<Object>();
    private static List<?> waitingOwner;
    private static int waitingSize;
    /** What the last fill looked at, for inFill. */
    private static final float[][] LAST = new float[6][4];
    private static boolean lastFog, lastAll;
    private static double lastX, lastY, lastZ;
    private static int lastBx, lastBz, lastRsq;
    /**
     * OptiFine's entity list gets only the sections that hold
     * entities now, worked out again every tick: OptiFine walks it every frame, and it had every section of a chunk with
     * entities (16 to a column, nearly all empty), an eighth of the frame. A section an entity moves into, or a chunk it
     * walks into, is in the list by the next tick though the camera stays still.
     */
    private static List entityList;
    private static Object entityWorld;
    private static int entityListSize = -1;
    /** Self-test: sections given to OptiFine's entity list by the last pass. */
    public static int entitySections;
    public static final long[] snapNanos = new long[2], snapFills = new long[2];
    /**
     * Per place in the grid: what keep reads from the compiled chunk there (empty, tile entities, the layers it has), by the one it
     * came from: a compiled chunk does not change once set, so while the section holds the same one the answer is the
     * same, and that compiled chunk is not read from memory again each frame.
     */
    private static Object[] compiledOf = new Object[0];
    private static int[] compiledBits = new int[0];
    /** Self-test: false reads the compiled chunk every frame, as before. */
    public static boolean keepBits = true;
    public static final long[] bitsNanos = new long[2], bitsFills = new long[2];
    /**
     * Self-test: true marks each kept section with the frame, as before. The mark is only read by OptiFine's own walk
     * (RenderChunk.setFrameIndex, its private field has no other reader), and frames only count up, so an old mark never
     * stops that walk; writing it touched every section in view each frame.
     */
    public static boolean markFrames;
    public static final long[] markNanos = new long[2], markFills = new long[2];
    /**
     * The sections by column (colKs, from colStart[col] to colStart[col + 1], in their own order): fill tests a column
     * once and skips it whole when it is out of view.
     */
    /** Off only to measure: a column wholly in view still has its sections tested one by one. */
    public static volatile boolean whole = true;
    public static volatile long wholeColumns;
    /** Per column: the lowest and highest block its sections in wantKs cover. */
    private static int[] colLow = new int[0], colHigh = new int[0];
    public static final long[] fillNanos = new long[2], fills = new long[2];
    private static int[] colStart = new int[0], colAt = new int[0], colKs = new int[0];
    private static long[] pass = new long[0];
    private static boolean sorted;

    /**
     * The sections found this frame that have something in each block layer, by region and then as the walk found them:
     * RenderGlobal.renderBlockLayer goes over these instead of every section once per layer (see layerInfos).
     */
    private static final int[][] LAYERS = new int[4][0];
    private static final int[] LAYER_COUNT = new int[4];
    private static final net.minecraft.util.EnumWorldBlockLayer[] LAYER_VALUES = net.minecraft.util.EnumWorldBlockLayer.values();
    private static List<?> layerOwner;
    private static int layerSize;
    /** A section was rebuilt after the lists were made (chunk uploads come after the search in a frame). */
    private static volatile boolean layersStale = true;
    public static volatile long layersServed, layerMismatch;
    /** Each entry's OptiFine render region (256 blocks square) and the buffer it is in, per layer list. */
    private static int[][] layerRegion = new int[4][0];
    /** Self-test: off to measure the draws without grouping. */
    public static volatile boolean regions = true;
    /** Off only to measure: sections grouped by region alone. */
    public static volatile boolean buffers = true;
    /** Self-test: off to let OptiFine add the sections one by one. */
    public static volatile boolean bulk = true;
    /** Off only to measure: translucent sections still go in one by one (OptiFine adds them far to near, from the end). */
    public static volatile boolean translucentBulk = true;
    public static long bulkServed;
    /** Bumped by every layered fill, so each layer's sections are taken out of their infos once per fill. */
    private static int layerVersion;
    private static final int[] chunksVersion = new int[4];
    private static final boolean[] bulkPending = new boolean[4];
    @SuppressWarnings("unchecked")
    private static final java.util.ArrayList<RenderChunk>[] CHUNKS = new java.util.ArrayList[] {new java.util.ArrayList<RenderChunk>(),
        new java.util.ArrayList<RenderChunk>(), new java.util.ArrayList<RenderChunk>(), new java.util.ArrayList<RenderChunk>()};
    private static final java.util.BitSet[] SPRITES = new java.util.BitSet[4];
    /**
     * Smart Animations: the animated sprites of each layer's sections, added in keep only when a section shows a compiled
     * chunk not seen before, so each frame does not read every section's sprite set again. Cleared every second, so
     * sprites that left the view stop animating within a second.
     */
    private static final java.util.BitSet[] SEEN = {new java.util.BitSet(), new java.util.BitSet(), new java.util.BitSet(), new java.util.BitSet()};
    private static long seenSince;
    private static int[] groupTo = new int[0], groupTemp = new int[0];
    private static int[] groupKey = new int[256], groupStart = new int[257];

    private static Object indexedFrustum;
    private static int countX, countY, countZ;
    private static byte[] seen = new byte[0];
    private static int[] queue = new int[0];

    private ChunkSearch() {
    }

    /** Self-test: frames left to OptiFine by reason (queue, off, seed elsewhere, new seed, version, other key, settling), then served. */
    public static final long[] BAILS = new long[8];

    public static void changed() {
        version++;
    }

    /** RenderChunk.setNeedsUpdate: an empty section waiting for a rebuild goes in OptiFine's list. */
    public static void marked(RenderChunk c, boolean needsUpdate) {
        touch(c);
        if (needsUpdate) {
            updatesStale = true;
        }
    }

    /** The sections marked or rebuilt since refresh last ran, or everything when they are many (or nothing takes them). */
    private static final java.util.concurrent.ConcurrentLinkedQueue<RenderChunk> TOUCHED = new java.util.concurrent.ConcurrentLinkedQueue<RenderChunk>();
    private static final java.util.concurrent.atomic.AtomicInteger TOUCHES = new java.util.concurrent.atomic.AtomicInteger();
    private static volatile boolean allTouched;
    /** Off only to measure: every section read again after any change. */
    public static boolean byColumn = true;

    private static void touch(RenderChunk c) {
        if (allTouched) {
            return;
        }
        if (TOUCHES.incrementAndGet() > 512) {
            allTouched = true;
        } else {
            TOUCHED.add(c);
        }
    }

    /**
     * RenderChunk.setCompiledChunk, first: the walk only reads which sides of a section see which, so a rebuild that keeps
     * those (a block placed or broken inside) changes nothing; otherwise the walk goes on from the section. Told in built,
     * once the section has it: workers call this too, and the client thread would read the old one.
     */
    public static void compiled(RenderChunk c, CompiledChunk next) {
        CompiledChunk old = c.compiledChunk;
        if (old == next) {
            return;
        }
        CHANGING.put(c, old == null || next == null || !sameSides(old, next));
    }

    /** The sections between compiled and built, and whether their open sides change. */
    private static final java.util.concurrent.ConcurrentHashMap<RenderChunk, Boolean> CHANGING = new java.util.concurrent.ConcurrentHashMap<RenderChunk, Boolean>();

    private static boolean sameSides(CompiledChunk old, CompiledChunk next) {
        for (EnumFacing a : FACINGS) {
            for (EnumFacing b : FACINGS) {
                if (old.isVisible(a, b) != next.isVisible(a, b)) {
                    return false;
                }
            }
        }
        return true;
    }

    /** RenderChunk.setCompiledChunk, before it returns. */
    public static void built(RenderChunk c) {
        Boolean sides = CHANGING.remove(c);
        if (sides == null) {
            return;
        }
        if (sides) {
            REBUILT.add(c);
        }
        touch(c);
        layersStale = true;
        // A section keeps its render info for life; only the compiled chunks are read again.
        compiledStale = true;
    }

    /** Self-test: the search has not given up and left the work to OptiFine. */
    public static boolean working() {
        return ready();
    }

    private static boolean ready() {
        return !failed && H.OK;
    }

    /** OptiFine's methods and the frustum's fields, as constants so the JIT calls them directly; OK false if missing. */
    private static final class H {
        static final boolean OK;
        static final MethodHandle NEIGHBOUR, IN_FRUSTUM, RENDER_INFO, CHUNK, HAS_ENTITIES, INFO_CHUNK, NOT_OPPOSITE;
        static final java.lang.reflect.Field HELPER, X, Y, Z, PLANES, DISABLED;

        static {
            boolean ok = false;
            MethodHandle neighbour = null, inFrustum = null, renderInfo = null, chunk = null, hasEntities = null, infoChunk = null,
                    notOpposite = null;
            java.lang.reflect.Field helperField = null, x = null, y = null, z = null, planes = null, disabled = null;
            try {
                MethodHandles.Lookup lookup = MethodHandles.lookup();
                Class<?> rc = RenderChunk.class, chunkClass = net.minecraft.world.chunk.Chunk.class;
                neighbour = lookup.findVirtual(rc, "getRenderChunkNeighbour", MethodType.methodType(rc, EnumFacing.class));
                inFrustum = lookup.findVirtual(rc, "isBoundingBoxInFrustum", MethodType.methodType(boolean.class, ICamera.class, int.class));
                chunk = lookup.findVirtual(rc, "getChunk", MethodType.methodType(chunkClass));
                Class<?> info = Class.forName("net.minecraft.client.renderer.RenderGlobal$ContainerLocalRenderInformation");
                renderInfo = lookup.findVirtual(rc, "getRenderInfo", MethodType.methodType(info))
                        .asType(MethodType.methodType(Object.class, rc));
                hasEntities = lookup.findStatic(Class.forName("net.optifine.util.ChunkUtils"), "hasEntities",
                        MethodType.methodType(boolean.class, chunkClass));
                notOpposite = lookup.findStatic(Class.forName("net.optifine.render.ChunkVisibility"), "getFacingsNotOpposite",
                        MethodType.methodType(EnumFacing[].class, int.class));
                infoChunk = lookup.unreflectGetter(field(info, "field_178036_a", "renderChunk"))
                        .asType(MethodType.methodType(RenderChunk.class, Object.class));
                Class<?> frustum = net.minecraft.client.renderer.culling.Frustum.class;
                helperField = field(frustum, "field_78552_a", "clippingHelper");
                x = field(frustum, "field_78550_b", "xPosition");
                y = field(frustum, "field_78551_c", "yPosition");
                z = field(frustum, "field_78549_d", "zPosition");
                Class<?> helper = net.minecraft.client.renderer.culling.ClippingHelper.class;
                planes = field(helper, "field_78557_a", "frustum");
                try {
                    disabled = helper.getDeclaredField("disabled");
                    disabled.setAccessible(true);
                } catch (NoSuchFieldException e) {
                    disabled = null;
                }
                ok = true;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                System.out.println("[corvid] section search left to OptiFine: " + e);
            }
            OK = ok;
            NEIGHBOUR = neighbour;
            IN_FRUSTUM = inFrustum;
            RENDER_INFO = renderInfo;
            CHUNK = chunk;
            HAS_ENTITIES = hasEntities;
            INFO_CHUNK = infoChunk;
            NOT_OPPOSITE = notOpposite;
            HELPER = helperField;
            X = x;
            Y = y;
            Z = z;
            PLANES = planes;
            DISABLED = disabled;
        }
    }

    private static java.lang.reflect.Field field(Class<?> owner, String srg, String name) throws NoSuchFieldException {
        java.lang.reflect.Field f;
        try {
            f = owner.getDeclaredField(srg);
        } catch (NoSuchFieldException e) {
            f = owner.getDeclaredField(name);
        }
        f.setAccessible(true);
        return f;
    }

    /**
     * Called where OptiFine's loop starts, with its queue holding the camera's section. When the sections are found
     * here, the lists are filled as OptiFine's loop would and the queue emptied; otherwise nothing is touched.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void search(List infos, List entities, List tiles, ViewFrustum viewFrustum, int renderDistanceSq, Deque queue,
            BlockPos camera, ICamera view, int frame, boolean occlusion, boolean fog, int maxY) {
        try {
            layerOwner = null;
            waitingOwner = null;
            entityList = null;
            if (!enabled || queue.size() != 1 || !ready()) {
                BAILS[queue.size() != 1 ? 0 : 1]++;
                stable = 0;
                cacheValid = false;
                REBUILT.clear();
                return;
            }
            RenderChunk seed = (RenderChunk) H.INFO_CHUNK.invokeExact(queue.peek());
            int sx = camera.getX() >> 4, sy = camera.getY() >> 4, sz = camera.getZ() >> 4, v = version;
            BlockPos at = seed.getPosition();
            if (at.getX() >> 4 != sx || at.getY() >> 4 != sy || at.getZ() >> 4 != sz) {
                // Seeded from somewhere else (the camera above or below the world): OptiFine's search.
                BAILS[2]++;
                stable = 0;
                cacheValid = false;
                REBUILT.clear();
                return;
            }
            boolean same = seed == keySeed && viewFrustum == keyFrustum && sx == keySx && sy == keySy && sz == keySz
                    && renderDistanceSq == keyRsq && maxY == keyMaxY && occlusion == keyFlag && fog == keyFog && v == keyVersion;
            int why = same ? 6 : seed != keySeed ? 3 : v != keyVersion ? 4 : 5;
            boolean leave = settling(same, viewFrustum == keyFrustum);
            if (!same) {
                keySeed = seed;
                keyFrustum = viewFrustum;
                keySx = sx;
                keySy = sy;
                keySz = sz;
                keyRsq = renderDistanceSq;
                keyMaxY = maxY;
                keyFlag = occlusion;
                keyFog = fog;
                keyVersion = v;
            }
            if (leave) {
                BAILS[why]++;
                REBUILT.clear();
                return;
            }
            if (!cacheValid) {
                REBUILT.clear();
                walk(viewFrustum, seed, sx, sz, renderDistanceSq, occlusion, fog, maxY);
                cacheValid = true;
                walks++;
            } else if (!REBUILT.isEmpty()) {
                grow();
            }
            int way = whole ? 1 : 0;
            long start = System.nanoTime();
            boolean layeredFill = fill(infos, entities, tiles, camera, view, frame, renderDistanceSq, fog);
            long took = System.nanoTime() - start;
            fillNanos[way] += took;
            bitsNanos[keepBits ? 1 : 0] += took;
            bitsFills[keepBits ? 1 : 0]++;
            markNanos[markFrames ? 1 : 0] += took;
            markFills[markFrames ? 1 : 0]++;
            hoistNanos[hoist ? 1 : 0] += took;
            hoistFills[hoist ? 1 : 0]++;
            snapNanos[snapshot ? 1 : 0] += took;
            snapFills[snapshot ? 1 : 0]++;
            fills[way]++;
            filtered++;
            BAILS[7]++;
            if (layeredFill) {
                layerOwner = infos;
                layerSize = infos.size();
                layersStale = false;
            }
            if (check) {
                compare(infos, seed, camera, view, frame, occlusion, fog, maxY, renderDistanceSq);
            }
            queue.clear();
        } catch (Throwable t) {
            failed = true;
            System.out.println("[corvid] section search left to OptiFine: " + t);
        }
    }

    /** Is this frame left to OptiFine? Yes while changes come so close together that a walk for each would be thrown away. */
    private static boolean settling(boolean same, boolean sameFrustum) {
        boolean settled = stable >= STABLE_FRAMES && sameFrustum;
        cacheValid &= same;
        stable = same ? Math.min(stable + 1, STABLE_FRAMES) : 0;
        return !settled && !cacheValid && stable < STABLE_FRAMES;
    }

    /** Every section reachable from the seed, through any side it can be entered by, in the order first reached. */
    private static void walk(ViewFrustum viewFrustum, RenderChunk seed, int sx, int sz, int renderDistanceSq, boolean occlusion,
            boolean fog, int maxY) throws Throwable {
        RenderChunk[] all = viewFrustum.renderChunks;
        if (indexedFrustum != viewFrustum) {
            Class<?> c = ViewFrustum.class;
            countX = field(c, "field_178165_d", "countChunksX").getInt(viewFrustum);
            countY = field(c, "field_178168_c", "countChunksY").getInt(viewFrustum);
            countZ = field(c, "field_178166_e", "countChunksZ").getInt(viewFrustum);
            indexedFrustum = viewFrustum;
            entityList = null;
            chunkOf = new net.minecraft.world.chunk.Chunk[countX * countZ];
            chunkKey = new long[countX * countZ];
            loadedAt = new int[countX * countZ];
            java.util.Arrays.fill(loadedAt, Integer.MIN_VALUE);
            loadedThen = new boolean[countX * countZ];
            columnX = new int[countX * countZ];
            columnZ = new int[countX * countZ];
            sides = new long[all.length];
            sidesFor = new Object[all.length];
            compiledOf = new Object[all.length];
            compiledBits = new int[all.length];
            atSlot = new int[all.length];
            sectionAt = new RenderChunk[all.length];
            infoAt = new Object[all.length];
            for (int i = 0; i < all.length; i++) {
                sectionAt[(i % countX + i / countX / countY * countX) * countY + i / countX % countY] = all[i];
            }
            columns(true);
        } else {
            columns(false);
        }
        if (seen.length != all.length) {
            seen = new byte[all.length];
            queue = new int[all.length * 7];
        } else {
            java.util.Arrays.fill(seen, (byte) 0);
        }
        if (chunks.length < all.length) {
            chunks = new RenderChunk[all.length];
            posX = new int[all.length];
            posY = new int[all.length];
            posZ = new int[all.length];
            colOf = new int[all.length];
        }
        // The camera may be anywhere in its section: distances are taken from the section's middle, with room to spare.
        double reach = Math.sqrt(renderDistanceSq) + 12;
        double reachSq = reach * reach;
        int cx = sx * 16 + 8, cz = sz * 16 + 8;
        count = 0;
        sorted = false;
        layout++;
        int seedIndex = indexOf(seed);
        if (seedIndex < 0) {
            throw new IllegalStateException("camera section not in the view frustum");
        }
        BlockPos origin = seed.getPosition();
        ox = origin.getX();
        oy = origin.getY();
        oz = origin.getZ();
        wOcclusion = occlusion;
        wFog = fog;
        wMaxY = maxY;
        wCx = cx;
        wCz = cz;
        wReachSq = reachSq;
        seen[seedIndex] = (byte) 0x40;
        add(seed, ox, oy, oz, Math.floorMod(ox >> 4, countX) + Math.floorMod(oz >> 4, countZ) * countX);
        queue[0] = seedIndex << 3 | 6;
        expand(1);
    }

    private static boolean wOcclusion, wFog;
    private static int ox, oy, oz, wMaxY, wCx, wCz;
    private static double wReachSq;

    /**
     * Sections rebuilt with other open sides: the walk goes on from every way each was entered. A side that closed
     * leaves what it led to in the list (drawn behind other blocks, as if seen) until the next walk.
     */
    private static void grow() throws Throwable {
        int before = count, tail = 0;
        RenderChunk c;
        while ((c = REBUILT.poll()) != null) {
            int i = indexOf(c);
            int was = i < 0 ? 0 : seen[i];
            if (was == 0 || (was & 0x80) != 0) {
                continue;
            }
            seen[i] = (byte) (was | 0x80);
            for (int side = 0; side < 7; side++) {
                if ((was & 1 << side) != 0) {
                    queue[tail++] = i << 3 | side;
                }
            }
        }
        for (int k = 0; k < tail; k++) {
            seen[queue[k] >>> 3] &= 0x7F;
        }
        if (tail == 0) {
            return;
        }
        grown++;
        expand(tail);
        if (count > before) {
            byDistance();
        }
    }

    /** The walk's queue, the first tail entries waiting, run until empty. */
    private static void expand(int tail) {
        boolean occlusion = wOcclusion, fog = wFog;
        int maxY = wMaxY, cx = wCx, cz = wCz;
        double reachSq = wReachSq;
        int head = 0;
        while (head < tail) {
            int state = queue[head++], at = state >>> 3, entered = state & 7, col = at / countY, gz = col / countX, gx = col - gz * countX, y = (at - col * countY) * 16;
            int x = columnX[col], z = columnZ[col], ways = 0x3F;
            if (occlusion) {
                // OptiFine never steps back against a way already taken, so a path keeps each axis one way, and the
                // ways taken are the signs of the section's offset from the camera's.
                ways = away(x, y, z);
                if (entered != 6) {
                    ways &= (int) (sidesOf(at, sectionAt[at].compiledChunk) >>> 6 * entered);
                }
            }
            for (; ways != 0; ways &= ways - 1) {
                int side = Integer.numberOfTrailingZeros(ways), i = beside(at, side, gx, y, gz);
                if (i < 0) {
                    continue;
                }
                int to = side < 2 ? col : i / countY, px = columnX[to], pz = columnZ[to], ny = side == 0 ? y - 16 : side == 1 ? y + 16 : y;
                // The other end of the grid holds sections from the other end of the view.
                if (ny > maxY || side > 1 && Math.abs(px - x) + Math.abs(pz - z) != 16) {
                    continue;
                }
                if (fog) {
                    double dx = cx - px, dz = cz - pz;
                    if (dx * dx + dz * dz > reachSq) {
                        continue;
                    }
                }
                int bit = 1 << side, was = seen[i];
                if ((was & bit) != 0) {
                    continue;
                }
                seen[i] = (byte) (was | bit);
                if (was == 0) {
                    add(sectionAt[i], px, ny, pz, to);
                }
                queue[tail++] = i << 3 | side;
            }
        }
    }

    /** The place in the grid beside one on a side (as EnumFacing's order), round its end; -1 above and below it. */
    private static int beside(int at, int side, int gx, int y, int gz) {
        switch (side) {
            case 0:
                return y == 0 ? -1 : at - 1;
            case 1:
                return y == (countY - 1) * 16 ? -1 : at + 1;
            case 2:
                return at + (gz == 0 ? countZ - 1 : -1) * countX * countY;
            case 3:
                return at + (gz == countZ - 1 ? 1 - countZ : 1) * countX * countY;
            case 4:
                return at + (gx == 0 ? countX - 1 : -1) * countY;
            default:
                return at + (gx == countX - 1 ? 1 - countX : 1) * countY;
        }
    }

    /** The sides that lead away from the camera's section, or along it, as bits. */
    private static int away(int x, int y, int z) {
        return 0x3F & ~((y < oy ? 2 : y > oy ? 1 : 0) | (z < oz ? 8 : z > oz ? 4 : 0) | (x < ox ? 32 : x > ox ? 16 : 0));
    }

    /**
     * ViewFrustum's grid, a column's sections next to each other: the section at each place, its render info (kept for
     * life), and the x and z its column is at now. Reading those from thousands of objects held up the frame in which the
     * camera came into another section.
     */
    private static RenderChunk[] sectionAt = new RenderChunk[0];
    private static Object[] infoAt = new Object[0];
    private static int[] columnX = new int[0], columnZ = new int[0];

    /** Where ViewFrustum has moved the grid's columns to; the first time every section is checked to be laid out as it does. */
    private static void columns(boolean every) {
        for (int x = 0; x < countX; x++) {
            int at = sectionAt[x * countY].getPosition().getX();
            for (int z = 0; z < countZ; z++) {
                columnX[x + z * countX] = at;
            }
        }
        for (int z = 0; z < countZ; z++) {
            java.util.Arrays.fill(columnZ, z * countX, (z + 1) * countX, sectionAt[z * countX * countY].getPosition().getZ());
        }
        for (int i = 0; every && i < sectionAt.length; i++) {
            if (indexOf(sectionAt[i]) != i || sectionAt[i].getPosition().getX() != columnX[i / countY]
                    || sectionAt[i].getPosition().getZ() != columnZ[i / countY]) {
                throw new IllegalStateException("sections laid out otherwise");
            }
        }
    }

    /** The place in the grid of the found section k. */
    private static int place(int k) {
        return colOf[k] * countY + (posY[k] >> 4);
    }

    /** Per place in the grid: which found section is there, or -1. */
    private static int[] atSlot = new int[0];
    private static int slotLayout = -1;

    private static void slots() {
        if (slotLayout != layout) {
            slotLayout = layout;
            java.util.Arrays.fill(atSlot, -1);
            for (int k = 0; k < count; k++) {
                atSlot[place(k)] = k;
            }
        }
    }

    /**
     * Back in the walk's order: a walk only steps away from the camera's section, so it reaches sections in order of
     * their distance in steps (which the draw order of see-through blocks needs); sections added later are sorted in.
     */
    /** byDistance's work arrays, kept: made new on every walk they were a tenth of what a fight's frames allocate. */
    private static int[] sortD = new int[0], sortStart = new int[0], sortX = new int[0], sortY = new int[0], sortZ = new int[0], sortCol = new int[0];
    private static RenderChunk[] sortC = new RenderChunk[0];

    private static void byDistance() {
        int max = 0;
        if (sortD.length < count) {
            int n = count + count / 4;
            sortD = new int[n];
            sortX = new int[n];
            sortY = new int[n];
            sortZ = new int[n];
            sortCol = new int[n];
            sortC = new RenderChunk[n];
        }
        int[] d = sortD;
        for (int k = 0; k < count; k++) {
            d[k] = (Math.abs(posX[k] - ox) + Math.abs(posY[k] - oy) + Math.abs(posZ[k] - oz)) >> 4;
            max = Math.max(max, d[k]);
        }
        if (sortStart.length < max + 2) {
            sortStart = new int[max + 2 + 16];
        }
        int[] start = sortStart;
        java.util.Arrays.fill(start, 0, max + 2, 0);
        for (int k = 0; k < count; k++) {
            start[d[k] + 1]++;
        }
        for (int i = 1; i < max + 2; i++) {
            start[i] += start[i - 1];
        }
        RenderChunk[] c = sortC;
        int[] x = sortX, y = sortY, z = sortZ, col = sortCol;
        for (int k = 0; k < count; k++) {
            int to = start[d[k]]++;
            c[to] = chunks[k];
            x[to] = posX[k];
            y[to] = posY[k];
            z[to] = posZ[k];
            col[to] = colOf[k];
        }
        System.arraycopy(c, 0, chunks, 0, count);
        System.arraycopy(x, 0, posX, 0, count);
        System.arraycopy(y, 0, posY, 0, count);
        System.arraycopy(z, 0, posZ, 0, count);
        System.arraycopy(col, 0, colOf, 0, count);
        java.util.Arrays.fill(c, 0, count, null);
    }

    /** The section's place in the grid by its position, or -1 when it is not the one there. */
    private static int indexOf(RenderChunk c) {
        BlockPos p = c.getPosition();
        int y = p.getY() >> 4;
        if (y < 0 || y >= countY) {
            return -1;
        }
        int i = (Math.floorMod(p.getX() >> 4, countX) + Math.floorMod(p.getZ() >> 4, countZ) * countX) * countY + y;
        return sectionAt[i] == c ? i : -1;
    }

    private static void add(RenderChunk c, int x, int y, int z, int col) {
        chunks[count] = c;
        posX[count] = x;
        posY[count] = y;
        posZ[count] = z;
        colOf[count] = col;
        count++;
        sorted = false;
        layout++;
        snapshotStale = true;
    }

    private static void sortByColumn() {
        int cols = chunkOf.length;
        if (colStart.length != cols + 1) {
            colStart = new int[cols + 1];
            colAt = new int[cols];
        } else {
            java.util.Arrays.fill(colStart, 0);
        }
        if (colKs.length < count) {
            colKs = new int[chunks.length];
        }
        for (int k = 0; k < count; k++) {
            colStart[colOf[k] + 1]++;
        }
        for (int c = 0; c < cols; c++) {
            colStart[c + 1] += colStart[c];
            colAt[c] = colStart[c];
        }
        for (int k = 0; k < count; k++) {
            colKs[colAt[colOf[k]]++] = k;
        }
        sorted = true;
    }

    /** The found sections in view this frame, put in OptiFine's lists as its loop does; the first is the camera's own. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static boolean fill(List infos, List entities, List tiles, BlockPos camera, ICamera view, int frame, int renderDistanceSq,
            boolean fog) throws Throwable {
        float[][] p = planes(view);
        if (p != null && again(p, infos, entities, tiles, camera, view, renderDistanceSq, fog)) {
            return true;
        }
        wide = reuse && marks && p != null && few && !markFrames && !check;
        if (wide) {
            for (int i = 0; i < 6; i++) {
                System.arraycopy(p[i], 0, WIDE[i], 0, 4);
                WIDE[i][3] += WIDER;
            }
            p = WIDE;
        }
        boolean layered = infos.isEmpty() && LAYER_VALUES.length == LAYERS.length;
        boolean alone = infos.isEmpty();
        java.util.Arrays.fill(LAYER_COUNT, 0);
        WAITING.clear();
        double vx = 0, vy = 0, vz = 0;
        if (p != null) {
            vx = H.X.getDouble(view);
            vy = H.Y.getDouble(view);
            vz = H.Z.getDouble(view);
        }
        int bx = camera.getX(), bz = camera.getZ();
        reachedValid &= p != null && vx == lastX && vy == lastY && vz == lastZ;
        for (int i = 0; p != null && i < 6; i++) {
            for (int j = 0; j < 4; j++) {
                reachedValid &= p[i][j] == LAST[i][j];
            }
            System.arraycopy(p[i], 0, LAST[i], 0, 4);
        }
        lastAll = p == null;
        lastFog = fog;
        lastX = vx;
        lastY = vy;
        lastZ = vz;
        lastBx = bx;
        lastBz = bz;
        lastRsq = renderDistanceSq;
        if (!sorted) {
            sortByColumn();
        }
        refresh();
        long time = System.nanoTime();
        if (time - seenSince > 1_000_000_000L) {
            seenSince = time;
            for (java.util.BitSet seen : SEEN) {
                seen.clear();
            }
            java.util.Arrays.fill(compiledOf, null);
        }
        int words = count + 63 >> 6;
        if (pass.length < words) {
            pass = new long[Math.max(words, chunks.length + 63 >> 6)];
        }
        java.util.Arrays.fill(pass, 0, words, 0L);
        if (count > 0) {
            pass[0] = 1L;
        }
        for (int col = 0; col < colAt.length; col++) {
            // Without planes to ask again later (inFill), every section is looked at.
            int[] ks = p == null ? colKs : wantKs;
            int from = colStart[col], to = p == null ? colStart[col + 1] : wantEnd[col];
            if (from == to) {
                continue;
            }
            int k0 = ks[from];
            if (fog) {
                int dx = bx - posX[k0], dz = bz - posZ[k0];
                if (dx * dx + dz * dz > renderDistanceSq) {
                    continue;
                }
            }
            if (p != null && outside(p, posX[k0] - vx, colLow[col] - vy, posZ[k0] - vz, colHigh[col] - colLow[col])) {
                continue;
            }
            if (skipUnloaded && !loaded(col, k0)) {
                unloadedColumns++;
                continue;
            }
            if (whole && p != null && whollyIn(p, posX[k0] - vx, colLow[col] - vy, posZ[k0] - vz, colHigh[col] - colLow[col])) {
                for (int i = from; i < to; i++) {
                    int k = ks[i];
                    pass[k >> 6] |= 1L << k;
                }
                wholeColumns++;
                continue;
            }
            if (hoist && p != null) {
                columnPlanes(p, posX[k0] - vx, posZ[k0] - vz);
            }
            for (int i = from; i < to; i++) {
                int k = ks[i];
                if (k == 0) {
                    continue;
                }
                if (hoist && p != null) {
                    double y = posY[k] - vy;
                    if (outsideY(p, y)) {
                        continue;
                    }
                    if (inViewY(p, y)) {
                        quick++;
                    } else if (!sectionIn(p, k, vx, vy, vz)) {
                        continue;
                    }
                } else if (p != null) {
                    double x = posX[k] - vx, y = posY[k] - vy, z = posZ[k] - vz;
                    if (outside(p, x, y, z, 16)) {
                        continue;
                    }
                    if (inView(p, x, y, z)) {
                        quick++;
                    } else if (!sectionIn(p, k, vx, vy, vz)) {
                        continue;
                    }
                } else if (!(boolean) H.IN_FRUSTUM.invokeExact(chunks[k], view, frame)) {
                    continue;
                }
                pass[k >> 6] |= 1L << k;
            }
        }
        if (p != null) {
            int in = 0;
            for (int w = 0; w < words; w++) {
                in += Long.bitCount(pass[w]);
            }
            boolean many = in >= HIDE_FROM && hide && wOcclusion;
            if (many && wide) {
                // What is hidden depends on the exact view, so this many sections are looked for in it.
                few = false;
                return fill(infos, entities, tiles, camera, view, frame, renderDistanceSq, fog);
            }
            few = in < HIDE_FROM * 7 / 8 || !hide || !wOcclusion;
            if (many) {
                hide(p, vx, vy, vz, words);
            }
        }
        for (int w = 0; w < words; w++) {
            for (long bits = pass[w]; bits != 0; bits &= bits - 1) {
                keep(w << 6 | Long.numberOfTrailingZeros(bits), infos, tiles, frame, layered);
            }
        }
        if (alone && marks) {
            waitingOwner = infos;
            waitingSize = infos.size();
        }
        entityList = entities;
        entityWorld = net.minecraft.client.Minecraft.getMinecraft().theWorld;
        entities(true);
        if (layered && regions) {
            // Solid and cutout: OptiFine draws once each time the next section is in another region, so sections of one
            // region go together (depth decides what is seen there, not order). Translucent keeps the far-to-near order.
            for (int l = 0; l < LAYERS.length; l++) {
                int n = LAYER_COUNT[l];
                if (LAYER_VALUES[l] != net.minecraft.util.EnumWorldBlockLayer.TRANSLUCENT && group(layerRegion[l], n)) {
                    for (int i = 0; i < n; i++) {
                        groupTemp[groupTo[i]] = LAYERS[l][i];
                    }
                    System.arraycopy(groupTemp, 0, LAYERS[l], 0, n);
                }
            }
        }
        if (layered) {
            layerVersion++;
        }
        wide &= layered;
        if (wide) {
            keptTick = Culling.ticks;
            keptLayout = layout;
            keptCount = count;
            keep(KEPT, infos);
            keep(KEPT_TILES, tiles);
        }
        return layered;
    }

    /** Off only to measure: the sections are looked for again whenever the camera moves at all. */
    public static volatile boolean reuse = true;
    public static long reused;
    /**
     * With few sections in view (islands, a lobby) they are looked for in a view this many blocks wider on every side, and
     * the lists stay for the next frames whose view is inside it, a tick at most: at 3000 FPS a turning camera moves a
     * twentieth of a degree a frame.
     */
    private static final float WIDER = 2;
    private static final float[][] WIDE = new float[6][4];
    /** The last fill was for the wider view; the last one found few enough sections for the next to be. */
    private static boolean wide, few;
    private static int keptTick, keptLayout, keptCount;
    private static final java.util.ArrayList<Object> KEPT = new java.util.ArrayList<Object>(), KEPT_TILES = new java.util.ArrayList<Object>(),
        KEPT_ENTITIES = new java.util.ArrayList<Object>();

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void keep(java.util.ArrayList<Object> kept, List list) {
        kept.clear();
        kept.addAll(list);
    }

    /** The last fill's lists once more, when nothing they were made from changed and this view is inside the one they are for. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static boolean again(float[][] p, List infos, List entities, List tiles, BlockPos camera, ICamera view, int renderDistanceSq,
            boolean fog) throws IllegalAccessException {
        if (!wide || !reuse || check || keptTick != Culling.ticks || keptLayout != layout || keptCount != count || snapshotStale || compiledStale
                || updatesStale || layersStale || camera.getX() != lastBx || camera.getZ() != lastBz || renderDistanceSq != lastRsq || fog != lastFog
                || entityWorld != net.minecraft.client.Minecraft.getMinecraft().theWorld
                || !infos.isEmpty() || !entities.isEmpty() || !tiles.isEmpty()
                || !inside(p, H.X.getDouble(view), H.Y.getDouble(view), H.Z.getDouble(view), Math.sqrt(renderDistanceSq) + 40)) {
            return false;
        }
        infos.addAll(KEPT);
        tiles.addAll(KEPT_TILES);
        entities.addAll(KEPT_ENTITIES);
        waitingOwner = infos;
        waitingSize = infos.size();
        entityList = entities;
        entityListSize = entities.size();
        reused++;
        return true;
    }

    /**
     * Is all that the planes p let through from x, y, z also let through by LAST, for blocks no further than reach to the
     * sides? Plane by plane, at the corner of those blocks where the two differ most.
     */
    private static boolean inside(float[][] p, double x, double y, double z, double reach) {
        double dx = x - lastX, dy = y - lastY, dz = z - lastZ, low = -y, high = countY * 16 - y;
        for (int i = 0; i < 6; i++) {
            float[] q = p[i], w = LAST[i];
            double a = w[0] - q[0], b = w[1] - q[1], c = w[2] - q[2];
            double least = Math.min(b * low, b * high) - (Math.abs(a) + Math.abs(c)) * reach + w[0] * dx + w[1] * dy + w[2] * dz + w[3] - q[3];
            // The tests are in floats: a hundredth of a block is far more than they are off by.
            if (!(least > 0.01)) {
                return false;
            }
        }
        return true;
    }

    /** Off only to measure: sections OptiFine's walk would not come to are drawn too. */
    public static volatile boolean hide = true;
    // shortcut: with fewer sections in view (islands, a lobby) next to nothing is hidden and looking for it costs more; lower it if maps like that turn out to hide much.
    private static final int HIDE_FROM = 512;
    private static int linkLayout = -1;
    private static boolean linked;
    /** Above every section with something in it: a way that goes up there never comes back down. */
    private static int top;
    /** Per found section: the one after it on each side, where `goes` has that side's bit; its place in the grid. */
    private static int[] ways = new int[0], links = new int[0];
    /** Per place in the grid: for each side it is entered by, the sides that way goes on through (6 bits each), and for which compiled chunk. */
    private static long[] sides = new long[0];
    /** In sides: the section has blocks or tile entities. */
    private static final long SOMETHING = 1L << 62;
    private static Object[] sidesFor = new Object[0];
    /** Per column: 1 out of view, 2 wholly in it, 3 in part. */
    private static byte[] goes = new byte[0], colView = new byte[0];

    /**
     * The walk is made once for every direction and follows every way into a section, so it finds more than OptiFine's walk
     * for this view does: a quarter more sections on normal terrain, caves mostly, all of them drawn. What OptiFine would
     * not come to is taken out of `pass`, so the picture is the one it would draw.
     */
    private static void hide(float[][] p, double vx, double vy, double vz, int words) {
        if (linkLayout != layout) {
            linkLayout = layout;
            linked = link();
            reachedValid = false;
        }
        if (!linked) {
            return;
        }
        if (!reachedValid) {
            reach(p, vx, vy, vz, words);
            reachedValid = true;
        }
        for (int w = 0; w < words; w++) {
            pass[w] &= reached[w];
        }
    }

    /** OptiFine's walk over the links: each section is entered once, by the first way to it, and only gone on from when in view. */
    private static void reach(float[][] p, double vx, double vy, double vz, int words) {
        java.util.Arrays.fill(colView, (byte) 0);
        java.util.Arrays.fill(reached, 0, words, 0L);
        reached[0] = 1L;
        int[] q = ways;
        int tail = 1;
        q[0] = 6;
        for (int head = 0; head < tail; head++) {
            int k = q[head] >>> 3, by = q[head] & 7, out = goes[k];
            if (by != 6) {
                out &= (int) (sidesOf(place(k), compiledNow[k]) >>> 6 * by);
            }
            for (; out != 0; out &= out - 1) {
                int side = Integer.numberOfTrailingZeros(out), next = links[k * 6 + side], w = next >> 6;
                if ((reached[w] & 1L << next) == 0) {
                    reached[w] |= 1L << next;
                    if ((pass[w] & 1L << next) != 0 || posY[next] < top && in(p, next, vx, vy, vz)) {
                        q[tail++] = next << 3 | side;
                    }
                }
            }
        }
    }

    /** The sections the walk came to; still right while the camera and the sections stay as they were. */
    private static long[] reached = new long[0];
    private static boolean reachedValid;
    private static boolean in(float[][] p, int k, double vx, double vy, double vz) {
        int col = colOf[k];
        if (colView[col] == 0) {
            double x = posX[k] - vx, z = posZ[k] - vz;
            int height = countY * 16;
            colView[col] = (byte) (outside(p, x, -vy, z, height) ? 1 : whollyIn(p, x, -vy, z, height) ? 2 : 3);
        }
        return colView[col] == 2 || colView[col] == 3 && !outside(p, posX[k] - vx, posY[k] - vy, posZ[k] - vz, 16)
                && sectionIn(p, k, vx, vy, vz);
    }

    private static long sidesOf(int at, CompiledChunk compiled) {
        if (sidesFor[at] != compiled) {
            long s = 0;
            for (EnumFacing way : FACINGS) {
                for (EnumFacing side : FACINGS) {
                    if (compiled.isVisible(way.getOpposite(), side)) {
                        s |= 1L << way.ordinal() * 6 + side.ordinal();
                    }
                }
            }
            if (!compiled.isEmpty() || compiled.getTileEntities().size() > 0) {
                s |= SOMETHING;
            }
            sides[at] = s;
            sidesFor[at] = compiled;
        }
        return sides[at];
    }

    /** Links between the found sections; false when they are not laid out as expected (then nothing is hidden). */
    private static boolean link() {
        if (colView.length != countX * countZ) {
            colView = new byte[countX * countZ];
        }
        if (goes.length < count) {
            links = new int[chunks.length * 6];
            ways = new int[chunks.length];
            goes = new byte[chunks.length];
            reached = new long[chunks.length + 63 >> 6];
        }
        slots();
        for (int k = 0; k < count; k++) {
            int col = colOf[k], at = place(k), x = posX[k], y = posY[k], z = posZ[k], to = 0;
            for (int out = away(x, y, z); out != 0; out &= out - 1) {
                int side = Integer.numberOfTrailingZeros(out), i = beside(at, side, col % countX, y, col / countX), next = i < 0 ? -1 : atSlot[i];
                if (next < 0 || side > 1 && Math.abs(posX[next] - x) + Math.abs(posZ[next] - z) != 16) {
                    continue;
                }
                if (next <= k) {
                    return false;
                }
                links[k * 6 + side] = next;
                to |= 1 << side;
            }
            goes[k] = (byte) to;
        }
        return true;
    }

    /** What is read from the sections' own objects, brought up to date after a rebuild, a mark or a new walk. */
    private static void refresh() throws Throwable {
        if (!snapshotStale && !compiledStale && !updatesStale && infoOf.length >= count) {
            return;
        }
        boolean moved = snapshotStale || infoOf.length < count;
        reachedValid = false;
        snapshotStale = false;
        // Down before the sections are read: one marked meanwhile puts them up again.
        compiledStale = false;
        updatesStale = false;
        if (infoOf.length < chunks.length) {
            infoOf = new Object[chunks.length];
            compiledNow = new CompiledChunk[chunks.length];
            filled = new long[chunks.length + 63 >> 6];
            marked = new long[filled.length];
            wantKs = new int[chunks.length];
            regionOf = new int[chunks.length];
        }
        if (wantEnd.length != colAt.length) {
            wantEnd = new int[colAt.length];
            colLow = new int[colAt.length];
            colHigh = new int[colAt.length];
        }
        TOUCHES.set(0);
        boolean all = moved || !marks || !byColumn || allTouched;
        allTouched = false;
        if (moved) {
            rangeVersion++;
            pieceVersion++;
        }
        for (int k = 0; moved && k < count; k++) {
            int at = place(k);
            if (infoAt[at] == null) {
                infoAt[at] = H.RENDER_INFO.invokeExact(chunks[k]);
            }
            infoOf[k] = infoAt[at];
            // OptiFine never moves a section to another region's buffer: it stays in that of its place in the grid, and
            // away from where the world was joined a region's sections are in up to four buffers, a draw at each change.
            regionOf[k] = (posX[k] >> 8 & 0xFFF) << 20 | (posZ[k] >> 8 & 0xFFF) << 8 | colOf[k] / countX >> 4 << 4 | colOf[k] % countX >> 4;
        }
        DIRTY.clear();
        // Taken before any is read: one marked again meanwhile is in the queue for the next time.
        for (RenderChunk c; (c = TOUCHED.poll()) != null;) {
            BlockPos p = c.getPosition();
            DIRTY.set(Math.floorMod(p.getX() >> 4, countX) + Math.floorMod(p.getZ() >> 4, countZ) * countX);
        }
        for (int col = all ? 0 : DIRTY.nextSetBit(0); col >= 0 && col < colAt.length; col = all ? col + 1 : DIRTY.nextSetBit(col + 1)) {
            int end = colStart[col], low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
            for (int i = end; i < colStart[col + 1]; i++) {
                int k = colKs[i];
                RenderChunk c = chunks[k];
                CompiledChunk compiled = c.compiledChunk;
                if (moved || compiledNow[k] != compiled) {
                    compiledNow[k] = compiled;
                    if ((sidesOf(place(k), compiled) & SOMETHING) != 0) {
                        filled[k >> 6] |= 1L << k;
                    } else {
                        filled[k >> 6] &= ~(1L << k);
                    }
                }
                boolean waits = c.isNeedsUpdate();
                if (waits) {
                    marked[k >> 6] |= 1L << k;
                } else {
                    marked[k >> 6] &= ~(1L << k);
                }
                if ((filled[k >> 6] & 1L << k) != 0 || waits || !marks) {
                    wantKs[end++] = k;
                    low = Math.min(low, posY[k]);
                    high = Math.max(high, posY[k] + 16);
                }
            }
            wantEnd[col] = end;
            colLow[col] = low;
            colHigh[col] = high;
        }
        top = 0;
        for (int high : colHigh) {
            top = Math.max(top, high);
        }
    }

    private static final java.util.BitSet DIRTY = new java.util.BitSet();

    /** RenderChunk.setNeedsUpdate is reported here; without that every section is looked at. */
    private static final boolean marks = Boolean.getBoolean("corvid.marksHooked");

    /**
     * RenderGlobal.setupTerrain, where it goes over the frame's sections on every frame for those waiting for a rebuild:
     * only the ones marked, unless some still wait from before (it looks each up there) or one was marked since.
     */
    @SuppressWarnings("rawtypes")
    public static List waiting(List infos, java.util.Set<?> before) {
        return infos == waitingOwner && infos.size() == waitingSize && !updatesStale && before.isEmpty() ? WAITING : infos;
    }

    /** Whether the last fill had the section in view: its tests, without the shortcuts that only answer sooner. */
    private static boolean inFill(int k) throws Throwable {
        if (lastAll || k == 0) {
            return (pass[k >> 6] & 1L << k) != 0;
        }
        if (lastFog) {
            int dx = lastBx - posX[k], dz = lastBz - posZ[k];
            if (dx * dx + dz * dz > lastRsq) {
                return false;
            }
        }
        return sectionIn(LAST, k, lastX, lastY, lastZ) && (!skipUnloaded || loaded(colOf[k], k));
    }

    /**
     * OptiFine's entity list made again: the sections in view that hold entities. Each tick (ExtraEvents), and after a fill;
     * left alone once OptiFine has filled the list itself (its size is no longer the one left here).
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void entities(boolean filled) {
        held &= filled;
        List list = entityList;
        // A new world or render distance leaves the found sections pointing into the old ones until the next search.
        if (list == null || !filled && (list.size() != entityListSize
                || entityWorld != net.minecraft.client.Minecraft.getMinecraft().theWorld)) {
            entityList = null;
            return;
        }
        try {
            list.clear();
            net.minecraft.client.multiplayer.WorldClient world = net.minecraft.client.Minecraft.getMinecraft().theWorld;
            if (world != null) {
                long start = verify ? System.nanoTime() : 0;
                fromEntities(list);
                if (verify) {
                    long mid = System.nanoTime();
                    java.util.ArrayList<Object> mine = new java.util.ArrayList<Object>(list);
                    list.clear();
                    fromSections(list);
                    verifyNanos[1] += mid - start;
                    verifyNanos[0] += System.nanoTime() - mid;
                    verifyPasses++;
                    if (!mine.equals(list)) {
                        verifyMismatches++;
                    }
                }
            }
            entityListSize = list.size();
            entitySections = entityListSize;
            keep(KEPT_ENTITIES, list);
        } catch (Throwable t) {
            entityList = null;
            failed = true;
            System.out.println("[corvid] entity sections left to OptiFine: " + t);
        }
    }

    /** Self-test: both ways each pass, timed (0 sections, 1 entities) and compared. */
    public static boolean verify;
    public static long verifyPasses, verifyMismatches;
    public static final long[] verifyNanos = new long[2];
    private static int layout;
    private static int[] picked = new int[64];

    /**
     * The sections in view holding an entity, in the walk's order, as fromSections finds them: from the world's entities,
     * a few hundred against thousands of sections, each of whose entity list was a cache miss.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void fromEntities(List list) throws Throwable {
        slots();
        net.minecraft.client.multiplayer.WorldClient world = net.minecraft.client.Minecraft.getMinecraft().theWorld;
        if (!held || heldLayout != layout || heldWorld != world || heldSize != world.loadedEntityList.size()) {
            hold(world);
        }
        for (int i = 0; i < heldCount; i++) {
            if (inFill(picked[i])) {
                list.add(infoOf[picked[i]]);
            }
        }
    }

    /** An entity changes section only in the tick, so where they are is worked out once a tick, and when one appears or goes. */
    private static boolean held;
    private static Object heldWorld;
    private static int heldLayout, heldSize, heldCount;

    /** The found sections holding an entity, in the walk's order, each once, in picked. */
    private static void hold(net.minecraft.client.multiplayer.WorldClient world) {
        int found = 0;
        for (Object o : world.loadedEntityList) {
            net.minecraft.entity.Entity e = (net.minecraft.entity.Entity) o;
            if (!e.addedToChunk) {
                continue;
            }
            int x = e.chunkCoordX, y = e.chunkCoordY, z = e.chunkCoordZ;
            int k = y < 0 || y >= countY ? -1 : atSlot[(Math.floorMod(x, countX) + Math.floorMod(z, countZ) * countX) * countY + y];
            if (k < 0 || posX[k] >> 4 != x || posZ[k] >> 4 != z) {
                continue;
            }
            if (found == picked.length) {
                picked = java.util.Arrays.copyOf(picked, found * 2);
            }
            picked[found++] = k;
        }
        java.util.Arrays.sort(picked, 0, found);
        heldCount = 0;
        for (int i = 0; i < found; i++) {
            if (i == 0 || picked[i] != picked[heldCount - 1]) {
                picked[heldCount++] = picked[i];
            }
        }
        held = true;
        heldWorld = world;
        heldLayout = layout;
        heldSize = world.loadedEntityList.size();
    }

    /** Self-test: the same, asking every section. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void fromSections(List list) throws Throwable {
        for (int k = 0; k < count; k++) {
            int y = posY[k] >> 4;
            if (inFill(k)) {
                net.minecraft.util.ClassInheritanceMultiMap[] lists = ((net.minecraft.world.chunk.Chunk) H.CHUNK.invokeExact(chunks[k])).getEntityLists();
                if (y >= 0 && y < lists.length && !lists[y].isEmpty()) {
                    list.add(infoOf[k]);
                }
            }
        }
    }

    /** A section in view: put in OptiFine's lists, and in the layer lists when they are built. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void keep(int k, List infos, List tiles, int frame, boolean layered) throws Throwable {
        RenderChunk c = chunks[k];
        if (markFrames) {
            c.setFrameIndex(frame);
        }
        Object info = snapshot ? infoOf[k] : H.RENDER_INFO.invokeExact(c);
        CompiledChunk compiled = snapshot ? compiledNow[k] : c.compiledChunk;
        int bits, at = place(k);
        if (keepBits && compiledOf[at] == compiled) {
            bits = compiledBits[at];
        } else {
            bits = (compiled.isEmpty() ? 1 : 0) | (compiled.getTileEntities().size() > 0 ? 2 : 0);
            for (int l = 0; l < LAYERS.length && l < 8; l++) {
                if (!compiled.isLayerEmpty(LAYER_VALUES[l])) {
                    bits |= 4 << l;
                }
            }
            if (keepBits) {
                compiledOf[at] = compiled;
                compiledBits[at] = bits;
                for (int l = 0; l < SEEN.length && l < LAYERS.length && B.SPRITES != null; l++) {
                    java.util.BitSet s = (bits & 4 << l) == 0 ? null : (java.util.BitSet) B.SPRITES.invokeExact(compiled, LAYER_VALUES[l]);
                    if (s != null) {
                        SEEN[l].or(s);
                    }
                }
            }
        }
        if ((bits & 1) == 0 || c.isNeedsUpdate()) {
            infos.add(info);
            if ((marked[k >> 6] & 1L << k) != 0) {
                WAITING.add(info);
            }
            if (layered) {
                int region = buffers ? regionOf[k] : regionOf[k] & ~0xFF;
                for (int l = 0; l < LAYERS.length; l++) {
                    if ((bits & 4 << l) != 0) {
                        int n = LAYER_COUNT[l]++;
                        if (LAYERS[l].length <= n) {
                            LAYERS[l] = java.util.Arrays.copyOf(LAYERS[l], Math.max(1024, n * 2));
                            layerRegion[l] = java.util.Arrays.copyOf(layerRegion[l], LAYERS[l].length);
                        }
                        LAYERS[l][n] = k;
                        layerRegion[l][n] = region;
                    }
                }
            }
        }
        if ((bits & 2) != 0) {
            tiles.add(info);
        }
    }

    /** The list reordered as group says (self-test). */
    public static void byRegion(java.util.ArrayList<Object> list, int[] region) {
        if (group(region, list.size())) {
            Object[] was = list.toArray();
            for (int i = 0; i < was.length; i++) {
                list.set(groupTo[i], was[i]);
            }
        }
    }

    /**
     * Where each of the n entries goes (groupTo) so entries of one region are together: regions in the order they first
     * come, entries of a region in their own order. False when they stay as they are: one region, or past 256.
     */
    private static boolean group(int[] region, int n) {
        int groups = 0;
        if (groupTo.length < n) {
            groupTo = new int[Math.max(1024, n * 2)];
            groupTemp = new int[groupTo.length];
        }
        int[] to = groupTo;
        java.util.Arrays.fill(groupStart, 0);
        // Neighbouring entries are mostly of one region, so the last group is tried first.
        int last = -1;
        for (int i = 0; i < n; i++) {
            int r = region[i], g = last;
            if (g < 0 || groupKey[g] != r) {
                g = 0;
                while (g < groups && groupKey[g] != r) {
                    g++;
                }
                if (g == groups) {
                    if (groups == groupKey.length) {
                        return false;
                    }
                    groupKey[groups++] = r;
                }
                last = g;
            }
            to[i] = g;
            groupStart[g + 1]++;
        }
        if (groups < 2) {
            return false;
        }
        for (int g = 1; g <= groups; g++) {
            groupStart[g] += groupStart[g - 1];
        }
        for (int i = 0; i < n; i++) {
            to[i] = groupStart[to[i]]++;
        }
        return true;
    }

    /** The render infos of a layer's sections. */
    private static List<Object> layerInfos(int l) {
        java.util.ArrayList<Object> infos = new java.util.ArrayList<Object>(LAYER_COUNT[l]);
        for (int i = 0; i < LAYER_COUNT[l]; i++) {
            infos.add(infoOf[LAYERS[l][i]]);
        }
        return infos;
    }

    /**
     * RenderGlobal.renderBlockLayer, where it filters the frame's sections by layer: the sections with something in this
     * layer, when the lists are this frame's and no section was rebuilt since; else the whole list, as before.
     */
    @SuppressWarnings("rawtypes")
    public static List layerInfos(List infos, net.minecraft.util.EnumWorldBlockLayer layer) {
        if (infos == layerOwner && !layersStale && infos.size() == layerSize) {
            layersServed++;
            if (bulk && B.OK && (translucentBulk || layer != net.minecraft.util.EnumWorldBlockLayer.TRANSLUCENT)) {
                bulkPending[layer.ordinal()] = true;
                return java.util.Collections.emptyList();
            }
            presize(LAYER_COUNT[layer.ordinal()]);
            return layerInfos(layer.ordinal());
        }
        return infos;
    }

    /** Self-test: how often the solid layer changes buffer or region from one section to the next, and how many there are. */
    public static int[] regionDraws() throws ReflectiveOperationException {
        java.util.Set<Object> all = new java.util.HashSet<Object>();
        Object last = null;
        int draws = 0;
        for (int i = 0; i < LAYER_COUNT[0]; i++) {
            RenderChunk c = chunks[LAYERS[0][i]];
            Object buffer = c.getVertexBufferByLayer(0);
            Object key = java.util.Arrays.asList(buffer.getClass().getMethod("getVboRegion").invoke(buffer), c.getPosition().getX() >> 8, c.getPosition().getZ() >> 8);
            all.add(key);
            draws += key.equals(last) ? 0 : 1;
            last = key;
        }
        return new int[] {draws, all.size()};
    }

    private static java.lang.reflect.Field containerField;
    private static boolean containerLooked;
    /** Self-test: chunks looked up in the world (a column's chunk is kept while it stays loaded). */
    public static long chunkLookups;

    /**
     * Where the sections are still added one by one (OptiFine's renderBlockLayer), the container's list gets its size at
     * once: it grew step by step every frame, a thirtieth of the frame in copies.
     */
    private static void presize(int n) {
        try {
            if (!containerLooked) {
                containerLooked = true;
                containerField = field(net.minecraft.client.renderer.RenderGlobal.class, "field_174996_N", "renderContainer");
            }
            if (containerField != null && B.LIST != null) {
                Object list = B.LIST.get(containerField.get(net.minecraft.client.Minecraft.getMinecraft().renderGlobal));
                if (list instanceof java.util.ArrayList) {
                    ((java.util.ArrayList<?>) list).ensureCapacity(n);
                }
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            containerField = null;
        }
    }

    /**
     * RenderGlobal.renderBlockLayer, after its loop that adds the sections one by one (which layerInfos left empty):
     * the layer's sections go into the container in one copy, with the animated sprites they show (Smart Animations).
     * Returns how many sections the layer has, which is what the loop would have counted.
     */
    public static int bulkAdd(net.minecraft.client.renderer.ChunkRenderContainer container, net.minecraft.util.EnumWorldBlockLayer layer,
            int count) throws Throwable {
        int l = layer.ordinal();
        if (!bulkPending[l]) {
            return count;
        }
        bulkPending[l] = false;
        if (keepBits && !directFailed && D.OK && container.getClass() == net.minecraft.client.renderer.VboRenderList.class && (boolean) D.REGIONS.invokeExact()
                && ((List<?>) B.LIST.get(container)).isEmpty()) {
            DIRECT[l] = true;
            animated(container, B.SPRITES == null ? null : SEEN[l]);
            bulkServed++;
            return LAYER_COUNT[l];
        }
        java.util.ArrayList<RenderChunk> chunks = CHUNKS[l];
        if (chunksVersion[l] != layerVersion) {
            chunksVersion[l] = layerVersion;
            chunks.clear();
            java.util.BitSet sprites = null;
            for (int i = 0; i < LAYER_COUNT[l]; i++) {
                RenderChunk c = ChunkSearch.chunks[LAYERS[l][i]];
                chunks.add(c);
                if (!keepBits && B.SPRITES != null) {
                    java.util.BitSet s = (java.util.BitSet) B.SPRITES.invokeExact(c.compiledChunk, layer);
                    if (s != null) {
                        if (sprites == null) {
                            sprites = new java.util.BitSet();
                        }
                        sprites.or(s);
                    }
                }
            }
            if (layer == net.minecraft.util.EnumWorldBlockLayer.TRANSLUCENT) {
                java.util.Collections.reverse(chunks);
            }
            SPRITES[l] = keepBits && B.SPRITES != null && l < SEEN.length ? SEEN[l] : sprites;
        }
        @SuppressWarnings("unchecked")
        List<RenderChunk> list = (List<RenderChunk>) B.LIST.get(container);
        // ArrayList.addAll copies the added list into a new array first: on every frame, twice.
        if (list instanceof java.util.ArrayList) {
            ((java.util.ArrayList<RenderChunk>) list).ensureCapacity(list.size() + chunks.size());
            for (int i = 0, n = chunks.size(); i < n; i++) {
                list.add(chunks.get(i));
            }
        } else {
            list.addAll(chunks);
        }
        animated(container, SPRITES[l]);
        bulkServed++;
        return chunks.size();
    }

    private static void animated(net.minecraft.client.renderer.ChunkRenderContainer container, java.util.BitSet sprites)
            throws IllegalAccessException {
        java.util.BitSet rendered = B.RENDERED == null || sprites == null ? null : (java.util.BitSet) B.RENDERED.get(container);
        if (rendered != null) {
            rendered.or(sprites);
        }
    }

    /** Layers bulkAdd left out of the container's list, for drawLayer. */
    private static final boolean[] DIRECT = new boolean[4];
    /**
     * Per layer and section, ROW numbers: where its vertices are in its region's buffer (the rangeVersion it was read at, first
     * vertex, count, draw mode), and the pieces of it that can be seen from the camera's block (the pieceVersion they were
     * worked out at, how many, and the first vertex and count of up to three). And that region. Following each section's objects to them, five deep, for every layer of every frame was
     * more than the draw calls' own time.
     */
    private static final int[][] RANGES = new int[4][0];
    private static final Object[][] RANGE_REGION = new Object[4][0];
    private static final FaceOrder[][] FACES = new FaceOrder[4][0];
    private static final int ROW = 12, PIECES = 3;
    private static int rangeVersion = 1, pieceVersion = 1, pieceX, pieceY, pieceZ;
    /** Bumped when any section's vertices were uploaded or moved. */
    private static int uploads;

    /**
     * A layer's draws, kept while they stay the same: its sections (layerVersion), where their vertices are and the block
     * the camera is in. Working them out read three objects a section, most of them far apart in memory, every frame.
     */
    private static final class Draws {
        int layer = -1, ranges, rows, sections, x, y, z;
        boolean sided;
        int[] firsts = new int[4096], sizes = new int[4096];
        /** Per multi-draw: a section of its region, and where its pieces end. */
        int[] heads = new int[64], ends = new int[64];
        int runs;
    }

    private static final Draws[] DRAWS = {new Draws(), new Draws(), new Draws(), new Draws()};

    /** VboRange.setPosition and setSize, with the row find gave it: a section's vertices were uploaded or moved (only on the thread that draws). */
    public static void ranged(int row) {
        uploads++;
        int l = row & 3, r = (row >> 2) * ROW;
        if (r < RANGES[l].length) {
            RANGES[l][r] = 0;
        }
    }

    /**
     * VboRenderList.renderChunkLayer, before its loop over the sections: the same draws, a multi-draw for each run of
     * sections of one region and buffer. False leaves the loop to OptiFine.
     */
    public static boolean drawLayer(net.minecraft.client.renderer.VboRenderList list, net.minecraft.util.EnumWorldBlockLayer layer) {
        int l = layer.ordinal();
        if (!DIRECT[l]) {
            return false;
        }
        DIRECT[l] = false;
        try {
            drawRuns(list, layer, l);
        } catch (Throwable t) {
            // The rest of this layer is missing for one frame; from the next on OptiFine draws it.
            directFailed = true;
            System.out.println("[corvid] terrain left to OptiFine's list: " + t);
            t.printStackTrace(System.out);
            for (Object region : RANGE_REGION[l]) {
                empty(region);
            }
        }
        return true;
    }

    private static boolean directFailed;
    /** VboRegion's lists of draws hold this many. */
    private static final int REGION_DRAWS = 4096;

    /** Are the sections drawn from here, with OptiFine's regions? */
    static boolean direct() {
        try {
            return enabled && !directFailed && D.OK && (boolean) D.REGIONS.invokeExact();
        } catch (Throwable t) {
            return false;
        }
    }

    /** A region's half-made list of draws dropped, so the next layer does not start with it. */
    private static void empty(Object region) {
        if (region != null) {
            try {
                ((java.nio.IntBuffer) D.INDEX.invokeExact(region)).clear();
                ((java.nio.IntBuffer) D.COUNT.invokeExact(region)).clear();
            } catch (Throwable t) {
                System.out.println("[corvid] terrain draws not cleared: " + t);
            }
        }
    }

    private static void drawRuns(net.minecraft.client.renderer.VboRenderList list, net.minecraft.util.EnumWorldBlockLayer layer, int l) throws Throwable {
        Draws d = DRAWS[l];
        boolean sided = FaceOrder.camera(list);
        if (d.layer != layerVersion || d.ranges != uploads || d.rows != rangeVersion || d.sections != LAYER_COUNT[l] || d.sided != sided
                || sided && (d.x != FaceOrder.cameraX || d.y != FaceOrder.cameraY || d.z != FaceOrder.cameraZ)) {
            d.layer = -1;
            find(d, layer, l, sided);
            d.layer = layerVersion;
            d.ranges = uploads;
            d.rows = rangeVersion;
            d.sections = LAYER_COUNT[l];
            d.sided = sided;
            d.x = FaceOrder.cameraX;
            d.y = FaceOrder.cameraY;
            d.z = FaceOrder.cameraZ;
        }
        RegionArrays.start();
        try {
            for (int i = 0, from = 0; i < d.runs; from = d.ends[i++]) {
                drawRun(list, l, d, d.heads[i], from, d.ends[i] - from);
            }
        } finally {
            RegionArrays.stop();
        }
    }

    private static void find(Draws d, net.minecraft.util.EnumWorldBlockLayer layer, int l, boolean sided) throws Throwable {
        if (sided && (pieceX != FaceOrder.cameraX || pieceY != FaceOrder.cameraY || pieceZ != FaceOrder.cameraZ)) {
            pieceVersion++;
            pieceX = FaceOrder.cameraX;
            pieceY = FaceOrder.cameraY;
            pieceZ = FaceOrder.cameraZ;
        }
        if (RANGES[l].length < chunks.length * ROW) {
            RANGES[l] = new int[chunks.length * ROW];
            RANGE_REGION[l] = new Object[chunks.length];
            FACES[l] = new FaceOrder[chunks.length];
        }
        int n = LAYER_COUNT[l], start = 0, to = 0, at = 0;
        boolean back = layer == net.minecraft.util.EnumWorldBlockLayer.TRANSLUCENT;
        int[] ks = LAYERS[l], ranges = RANGES[l];
        Object[] regions = RANGE_REGION[l];
        FaceOrder[] faces = FACES[l];
        Object region = null;
        d.runs = 0;
        for (int i = 0; i < n; i++) {
            int k = ks[back ? n - 1 - i : i], r = k * ROW;
            if (ranges[r] != rangeVersion) {
                net.minecraft.client.renderer.vertex.VertexBuffer buffer = chunks[k].getVertexBufferByLayer(l);
                Object range = (Object) D.RANGE.invokeExact(buffer);
                ranges[r] = rangeVersion;
                ranges[r + 1] = (int) D.POSITION.invokeExact(range);
                ranges[r + 2] = (int) D.SIZE.invokeExact(range);
                int mode = (int) D.BUFFER_MODE.invokeExact(buffer);
                ranges[r + 3] = mode > 0 ? mode : org.lwjgl.opengl.GL11.GL_QUADS;
                regions[k] = (Object) D.REGION.invokeExact(buffer);
                faces[k] = FaceOrder.of(buffer, ranges[r + 2]);
                ranges[r + 4] = 0;
                D.ROW_OF.invokeExact(range, k << 2 | l);
            }
            int here = regionOf[k] >>> 8;
            if (i == 0 || regions[k] != region || here != at) {
                if (d.runs == d.heads.length) {
                    d.heads = java.util.Arrays.copyOf(d.heads, d.runs * 2);
                    d.ends = java.util.Arrays.copyOf(d.ends, d.runs * 2);
                }
                region = regions[k];
                at = here;
                d.heads[d.runs++] = k;
                start = to;
            }
            if (d.firsts.length < to + FaceOrder.GROUPS) {
                d.firsts = java.util.Arrays.copyOf(d.firsts, to * 2);
                d.sizes = java.util.Arrays.copyOf(d.sizes, to * 2);
            }
            // With room left for one draw of every section still to come.
            boolean room = sided && to - start + n - i < REGION_DRAWS - FaceOrder.GROUPS;
            if (room && ranges[r + 4] == pieceVersion) {
                for (int p = r + 6, end = p + ranges[r + 5] * 2; p < end; p += 2) {
                    d.firsts[to] = ranges[p];
                    d.sizes[to++] = ranges[p + 1];
                }
            } else if (room && faces[k] != null) {
                int was = to;
                to = faces[k].pieces(ranges[r + 1], posX[k] & ~0xFF, posZ[k] & ~0xFF, d.firsts, d.sizes, to);
                if (to - was <= PIECES) {
                    ranges[r + 4] = pieceVersion;
                    ranges[r + 5] = to - was;
                    for (int p = was; p < to; p++) {
                        ranges[r + 6 + (p - was) * 2] = d.firsts[p];
                        ranges[r + 7 + (p - was) * 2] = d.sizes[p];
                    }
                }
            } else {
                d.firsts[to] = ranges[r + 1];
                d.sizes[to++] = ranges[r + 2];
            }
            d.ends[d.runs - 1] = to;
        }
    }

    private static void drawRun(net.minecraft.client.renderer.VboRenderList list, int l, Draws d, int head, int from, int pieces) throws Throwable {
        if (pieces == 0) {
            return;
        }
        Object region = RANGE_REGION[l][head];
        // As VboRegion.drawArrays does for each section, without going to the section, its buffer and its range again.
        D.MODE.invokeExact(region, RANGES[l][head * ROW + 3]);
        java.nio.IntBuffer index = (java.nio.IntBuffer) D.INDEX.invokeExact(region), count = (java.nio.IntBuffer) D.COUNT.invokeExact(region);
        index.put(d.firsts, from, pieces);
        count.put(d.sizes, from, pieces);
        D.DRAW.invokeExact(list, posX[head] & ~0xFF, posZ[head] & ~0xFF, region);
    }

    /** OptiFine's render regions, for drawLayer. */
    private static final class D {
        static final boolean OK;
        static final MethodHandle REGIONS, REGION, RANGE, POSITION, SIZE, INDEX, COUNT, DRAW, MODE, BUFFER_MODE, ROW_OF;

        static {
            boolean ok = false;
            MethodHandle regions = null, region = null, range = null, position = null, size = null, index = null, count = null, draw = null, mode = null, bufferMode = null, row = null;
            try {
                MethodHandles.Lookup lookup = MethodHandles.lookup();
                Class<?> buffer = net.minecraft.client.renderer.vertex.VertexBuffer.class, list = net.minecraft.client.renderer.VboRenderList.class;
                Class<?> regionClass = Class.forName("net.optifine.render.VboRegion"), rangeClass = Class.forName("net.optifine.render.VboRange");
                regions = lookup.findStatic(Class.forName("Config"), "isRenderRegions", MethodType.methodType(boolean.class));
                region = lookup.unreflectGetter(field(buffer, "vboRegion", "vboRegion")).asType(MethodType.methodType(Object.class, buffer));
                range = lookup.unreflectGetter(field(buffer, "vboRange", "vboRange")).asType(MethodType.methodType(Object.class, buffer));
                position = lookup.unreflect(rangeClass.getMethod("getPosition")).asType(MethodType.methodType(int.class, Object.class));
                size = lookup.unreflect(rangeClass.getMethod("getSize")).asType(MethodType.methodType(int.class, Object.class));
                MethodType ints = MethodType.methodType(java.nio.IntBuffer.class, Object.class);
                index = lookup.unreflectGetter(field(regionClass, "bufferIndexVertex", "bufferIndexVertex")).asType(ints);
                count = lookup.unreflectGetter(field(regionClass, "bufferCountVertex", "bufferCountVertex")).asType(ints);
                mode = lookup.unreflectSetter(field(regionClass, "drawMode", "drawMode")).asType(MethodType.methodType(void.class, Object.class, int.class));
                bufferMode = lookup.unreflectGetter(field(buffer, "drawMode", "drawMode"));
                java.lang.reflect.Method m = list.getDeclaredMethod("drawRegion", int.class, int.class, regionClass);
                m.setAccessible(true);
                draw = lookup.unreflect(m).asType(MethodType.methodType(void.class, list, int.class, int.class, Object.class));
                row = lookup.findSetter(rangeClass, "corvidRow", int.class).asType(MethodType.methodType(void.class, Object.class, int.class));
                ok = Boolean.getBoolean("corvid.rangesHooked") && Boolean.getBoolean("corvid.layerHooked");
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                System.out.println("[corvid] terrain drawn by OptiFine's list: " + e);
            }
            OK = ok;
            REGIONS = regions;
            REGION = region;
            RANGE = range;
            POSITION = position;
            SIZE = size;
            INDEX = index;
            COUNT = count;
            DRAW = draw;
            MODE = mode;
            BUFFER_MODE = bufferMode;
            ROW_OF = row;
        }
    }

    /** Self-test: every animated sprite of the frame's sections is in the kept sets. */
    public static boolean spritesCovered() throws Throwable {
        for (int l = 0; l < SEEN.length && l < LAYERS.length && B.SPRITES != null; l++) {
            for (Object info : layerInfos(l)) {
                java.util.BitSet s = (java.util.BitSet) B.SPRITES.invokeExact(((RenderChunk) H.INFO_CHUNK.invokeExact(info)).compiledChunk, LAYER_VALUES[l]);
                if (s != null && !s.stream().allMatch(SEEN[l]::get)) {
                    return false;
                }
            }
        }
        return true;
    }

    /** ChunkRenderContainer's list, and OptiFine's Smart Animations bits it fills as sections are added. */
    private static final class B {
        static final boolean OK;
        static final java.lang.reflect.Field LIST, RENDERED;
        static final MethodHandle SPRITES;

        static {
            boolean ok = false;
            java.lang.reflect.Field list = null, rendered = null;
            MethodHandle sprites = null;
            try {
                Class<?> container = net.minecraft.client.renderer.ChunkRenderContainer.class;
                list = field(container, "field_178009_a", "renderChunks");
                try {
                    rendered = container.getDeclaredField("animatedSpritesRendered");
                    rendered.setAccessible(true);
                    sprites = MethodHandles.lookup().findVirtual(CompiledChunk.class, "getAnimatedSprites", MethodType.methodType(
                            java.util.BitSet.class, net.minecraft.util.EnumWorldBlockLayer.class));
                } catch (NoSuchFieldException | NoSuchMethodException e) {
                    rendered = null;
                    sprites = null;
                }
                ok = H.OK && Boolean.getBoolean("corvid.bulkHooked");
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                System.out.println("[corvid] sections added one by one: " + e);
            }
            OK = ok;
            LIST = list;
            RENDERED = rendered;
            SPRITES = sprites;
        }
    }

    /** The view's planes when it is Minecraft's frustum with OptiFine's test switched on, else null (no quick test). */
    /**
     * OptiFine's test for one section, done here with the same float steps as ClippingHelper.isBoxInFrustum, so the answer
     * is the same: out only when all eight corners are behind one plane. OptiFine first asks whether the 32 block parent is
     * wholly in view, which only says yes where this does too; that test was a fifth of a Bed Wars frame.
     */
    private static boolean sectionIn(float[][] p, int k, double vx, double vy, double vz) {
        float x0 = (float) (posX[k] - vx), y0 = (float) (posY[k] - vy), z0 = (float) (posZ[k] - vz);
        float x1 = (float) (posX[k] + 16 - vx), y1 = (float) (posY[k] + 16 - vy), z1 = (float) (posZ[k] + 16 - vz);
        for (int i = 0; i < 6; i++) {
            float[] q = p[i];
            float a = q[0], b = q[1], c = q[2], d = q[3];
            if (a * x0 + b * y0 + c * z0 + d <= 0 && a * x1 + b * y0 + c * z0 + d <= 0 && a * x0 + b * y1 + c * z0 + d <= 0
                    && a * x1 + b * y1 + c * z0 + d <= 0 && a * x0 + b * y0 + c * z1 + d <= 0 && a * x1 + b * y0 + c * z1 + d <= 0
                    && a * x0 + b * y1 + c * z1 + d <= 0 && a * x1 + b * y1 + c * z1 + d <= 0) {
                return false;
            }
        }
        return true;
    }

    private static float[][] planes(ICamera view) throws IllegalAccessException {
        if (view == null || view.getClass() != net.minecraft.client.renderer.culling.Frustum.class) {
            return null;
        }
        Object helper = H.HELPER.get(view);
        if (helper == null || H.DISABLED != null && H.DISABLED.getBoolean(helper)) {
            return null;
        }
        return (float[][]) H.PLANES.get(helper);
    }

    /**
     * True only when the box (16 blocks wide and h high at x, y, z from the view's origin, taken a block larger) is wholly
     * behind one plane: OptiFine's own test, run next, would say so too for every section in it.
     */
    private static boolean outside(float[][] p, double x, double y, double z, int h) {
        double x0 = x - 1, y0 = y - 1, z0 = z - 1, x1 = x + 17, y1 = y + h + 1, z1 = z + 17;
        // Only the four side planes: OptiFine's test passes a section whose 32 block parent is wholly inside them, even
        // past the far plane.
        for (int i = 0; i < 4; i++) {
            float[] q = p[i];
            double d = q[0] * (q[0] >= 0 ? x1 : x0) + q[1] * (q[1] >= 0 ? y1 : y0) + q[2] * (q[2] >= 0 ? z1 : z0) + q[3];
            if (d < -0.01) {
                return true;
            }
        }
        return false;
    }

    /**
     * True when the box (16 blocks wide, h high, at x, y, z from the view's origin) is in front of all six planes with
     * every corner: each section in it then has a corner in front of each plane, so OptiFine's test passes them all.
     */
    private static boolean whollyIn(float[][] p, double x, double y, double z, int h) {
        for (int i = 0; i < 6; i++) {
            float[] q = p[i];
            double d = q[0] * (q[0] >= 0 ? x : x + 16) + q[1] * (q[1] >= 0 ? y : y + h) + q[2] * (q[2] >= 0 ? z : z + 16) + q[3];
            if (d <= 0.05) {
                return false;
            }
        }
        return true;
    }

    /**
     * True only when OptiFine's test passes the section for sure: its own box test (ClippingHelper.isBoxInFrustum) passes a
     * box with a corner in front of each of the six planes, and here the farthest corner in front is clear by a margin
     * that float rounding cannot take away.
     */
    /** Self-test: false tests each section with x and z worked out again, as before. */
    public static boolean hoist = true;
    public static final long[] hoistNanos = new long[2], hoistFills = new long[2];
    /** The x and z part of outside's four and inView's six plane tests, the same for every section of a column. */
    private static final double[] OUT_XZ = new double[4], IN_XZ = new double[6];

    private static void columnPlanes(float[][] p, double x, double z) {
        for (int i = 0; i < 6; i++) {
            float[] q = p[i];
            if (i < 4) {
                OUT_XZ[i] = q[0] * (q[0] >= 0 ? x + 17 : x - 1) + q[2] * (q[2] >= 0 ? z + 17 : z - 1) + q[3];
            }
            IN_XZ[i] = q[0] * (q[0] >= 0 ? x + 16 : x) + q[2] * (q[2] >= 0 ? z + 16 : z) + q[3];
        }
    }

    /** Self-test: random planes and sections where the column tests answer otherwise than outside and inView. */
    public static int hoistMismatches(int cases) {
        java.util.Random r = new java.util.Random(189);
        float[][] p = new float[6][4];
        int wrong = 0;
        for (int n = 0; n < cases; n++) {
            for (float[] q : p) {
                for (int j = 0; j < 4; j++) {
                    q[j] = (float) (r.nextGaussian() * (j == 3 ? 200 : 1));
                }
            }
            double x = r.nextInt(1024) - 512 + r.nextDouble(), y = r.nextInt(512) - 256 + r.nextDouble(), z = r.nextInt(1024) - 512 + r.nextDouble();
            columnPlanes(p, x, z);
            if (outsideY(p, y) != outside(p, x, y, z, 16) || inViewY(p, y) != inView(p, x, y, z)) {
                wrong++;
            }
        }
        return wrong;
    }

    /** outside(p, x, y, z, 16) for the column columnPlanes was given. */
    private static boolean outsideY(float[][] p, double y) {
        for (int i = 0; i < 4; i++) {
            float b = p[i][1];
            if (OUT_XZ[i] + b * (b >= 0 ? y + 17 : y - 1) < -0.01) {
                return true;
            }
        }
        return false;
    }

    /** inView(p, x, y, z) for the column columnPlanes was given. */
    private static boolean inViewY(float[][] p, double y) {
        for (int i = 0; i < 6; i++) {
            float b = p[i][1];
            if (IN_XZ[i] + b * (b >= 0 ? y + 16 : y) <= 0.01) {
                return false;
            }
        }
        return true;
    }

    private static boolean inView(float[][] p, double x, double y, double z) {
        for (int i = 0; i < 6; i++) {
            float[] q = p[i];
            double d = q[0] * (q[0] >= 0 ? x + 16 : x) + q[1] * (q[1] >= 0 ? y + 16 : y) + q[2] * (q[2] >= 0 ? z + 16 : z) + q[3];
            if (d <= 0.01) {
                return false;
            }
        }
        return true;
    }

    private static boolean sameMembers(List<Object> a, List<Object> b) {
        java.util.Set<Object> s = java.util.Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>());
        s.addAll(a);
        for (Object o : b) {
            if (!s.remove(o)) {
                return false;
            }
        }
        return s.isEmpty();
    }

    /** Self-test: OptiFine's walk for this frame, counting the sections it reaches that the lists here lack. */
    @SuppressWarnings("rawtypes")
    private static void compare(List infos, RenderChunk seed, BlockPos camera, ICamera view, int frame, boolean occlusion, boolean fog,
            int maxY, int renderDistanceSq) throws Throwable {
        java.util.Set<Object> drawn = java.util.Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>());
        drawn.addAll(infos);
        IdentityHashMap<RenderChunk, Integer> setFacing = new IdentityHashMap<RenderChunk, Integer>();
        java.util.ArrayDeque<Object[]> walk = new java.util.ArrayDeque<Object[]>();
        setFacing.put(seed, 0);
        walk.add(new Object[] {seed, null, 0});
        while (!walk.isEmpty()) {
            Object[] at = walk.poll();
            RenderChunk c = (RenderChunk) at[0];
            EnumFacing entered = (EnumFacing) at[1];
            int facings = (Integer) at[2];
            CompiledChunk compiled = c.compiledChunk;
            // A section of a chunk not loaded holds nothing; the search here leaves those out.
            if ((!compiled.isEmpty() || c.isNeedsUpdate()) && !drawn.contains((Object) H.RENDER_INFO.invokeExact(c))
                    && !(skipUnloaded && !((net.minecraft.world.chunk.Chunk) H.CHUNK.invokeExact(c)).isLoaded())) {
                missing++;
            }
            EnumFacing[] sides = occlusion ? (EnumFacing[]) H.NOT_OPPOSITE.invokeExact(facings) : FACINGS;
            for (EnumFacing side : sides) {
                if (occlusion && entered != null && !compiled.isVisible(entered.getOpposite(), side)) {
                    continue;
                }
                RenderChunk next = (RenderChunk) H.NEIGHBOUR.invokeExact(c, side);
                if (next == null || next.getPosition().getY() > maxY || setFacing.containsKey(next)) {
                    continue;
                }
                if (fog) {
                    int dx = camera.getX() - next.getPosition().getX(), dz = camera.getZ() - next.getPosition().getZ();
                    if (dx * dx + dz * dz > renderDistanceSq) {
                        continue;
                    }
                }
                setFacing.put(next, 0);
                if ((boolean) H.IN_FRUSTUM.invokeExact(next, view, frame)) {
                    walk.add(new Object[] {next, side, facings | 1 << side.ordinal()});
                }
            }
        }
        checkedFrames++;
        if (layerOwner == infos && !layersStale) {
            for (int l = 0; l < LAYERS.length; l++) {
                java.util.List<Object> want = new java.util.ArrayList<Object>();
                for (Object info : infos) {
                    if (!((RenderChunk) H.INFO_CHUNK.invokeExact(info)).compiledChunk.isLayerEmpty(LAYER_VALUES[l])) {
                        want.add(info);
                    }
                }
                boolean same = LAYER_VALUES[l] == net.minecraft.util.EnumWorldBlockLayer.TRANSLUCENT ? want.equals(layerInfos(l))
                        : sameMembers(want, layerInfos(l));
                if (!same) {
                    layerMismatch++;
                }
            }
        }
    }
}
