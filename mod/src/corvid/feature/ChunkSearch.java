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
 * open sides the walk is done again; until the camera's section and the world have stayed the same for a few frames, OptiFine searches as
 * before. Hooked in at the start of OptiFine's loop (see ScreenTransformer#chunkSearch), which then finds the queue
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
    /** Per column of sections, for the frame stamped: wholly out of view, and whether its chunk has entities. */
    private static int[] colSeen = new int[0];
    private static boolean[] colOut = new boolean[0];
    private static net.minecraft.world.chunk.Chunk[] chunkOf = new net.minecraft.world.chunk.Chunk[0];
    /** Per column: which chunk (x, z) chunkOf holds. */
    private static long[] chunkKey = new long[0];
    /** Per column: the entities() pass that last looked its chunk up, so a column not loaded is looked up once a pass, not per section. */
    private static int[] chunkPass = new int[0];
    private static int entityPass;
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

    /** Off only to measure: a column whose chunk is not loaded looked up again for each of its sections. */
    public static volatile boolean onePerColumn = true;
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
     * The sections in view from the last fill, for OptiFine's entity list. That list gets only the sections that hold
     * entities now, worked out again every tick: OptiFine walks it every frame, and it had every section of a chunk with
     * entities (16 to a column, nearly all empty), an eighth of the frame. A section an entity moves into, or a chunk it
     * walks into, is in the list by the next tick though the camera stays still.
     */
    private static int[] kept = new int[0];
    private static Object[] keptInfo = new Object[0];
    private static int keptCount;
    private static List entityList;
    private static Object entityWorld;
    private static int entityListSize = -1;
    /** Self-test: sections given to OptiFine's entity list by the last pass. */
    public static int entitySections;
    public static final long[] snapNanos = new long[2], snapFills = new long[2];
    /**
     * What keep reads from a section's compiled chunk (empty, tile entities, the layers it has), by the compiled chunk it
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
    private static int stamp;
    /**
     * The sections by column (colKs, from colStart[col] to colStart[col + 1], in their own order): fill tests a column
     * once and skips it whole when it is out of view. Off only to measure the difference (self-test).
     */
    public static boolean columns = true;
    /** Off only to measure: a column wholly in view still has its sections tested one by one. */
    public static volatile boolean whole = true;
    public static volatile long wholeColumns;
    /** Per column: the lowest and highest block its found sections cover (from sortByColumn). */
    private static int[] colLow = new int[0], colHigh = new int[0];
    public static final long[] fillNanos = new long[2], fills = new long[2];
    private static int[] colStart = new int[0], colAt = new int[0], colKs = new int[0];
    private static long[] pass = new long[0];
    private static boolean sorted;

    /**
     * The sections found this frame that have something in each block layer, in the same order as the list they were
     * put in: RenderGlobal.renderBlockLayer goes over these instead of every section once per layer (see layerInfos).
     */
    @SuppressWarnings("unchecked")
    private static final java.util.ArrayList<Object>[] LAYERS = new java.util.ArrayList[] {new java.util.ArrayList<Object>(),
        new java.util.ArrayList<Object>(), new java.util.ArrayList<Object>(), new java.util.ArrayList<Object>()};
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
    /** The sections of LAYERS, side by side with them, as the fill keeps them. */
    @SuppressWarnings("unchecked")
    private static final java.util.ArrayList<RenderChunk>[] LAYER_CHUNKS = new java.util.ArrayList[] {new java.util.ArrayList<RenderChunk>(),
        new java.util.ArrayList<RenderChunk>(), new java.util.ArrayList<RenderChunk>(), new java.util.ArrayList<RenderChunk>()};
    private static final java.util.BitSet[] SPRITES = new java.util.BitSet[4];
    /**
     * Smart Animations: the animated sprites of each layer's sections, added in keep only when a section shows a compiled
     * chunk not seen before, so each frame does not read every section's sprite set again. Cleared every second, so
     * sprites that left the view stop animating within a second.
     */
    private static final java.util.BitSet[] SEEN = {new java.util.BitSet(), new java.util.BitSet(), new java.util.BitSet(), new java.util.BitSet()};
    private static long seenSince;
    private static Object[] groupTemp = new Object[0];
    private static int[] groupTo = new int[0];
    private static int[] groupKey = new int[256], groupStart = new int[257];

    private static Object indexedFrustum;
    private static int countX, countY, countZ;
    /** How many times the array had to be indexed by identity (0 when the layout is ViewFrustum's). */
    public static volatile long mapped;
    private static IdentityHashMap<RenderChunk, Integer> index = new IdentityHashMap<RenderChunk, Integer>();
    private static byte[] seen = new byte[0];
    private static int[] queue = new int[0];

    private ChunkSearch() {
    }

    /** Self-test: frames left to OptiFine by reason (queue, off, seed elsewhere, new seed, version, other key, settling), then served. */
    public static final long[] BAILS = new long[8];

    public static void changed() {
        version++;
    }

    /**
     * RenderChunk.setCompiledChunk: the walk only reads which sides of a section see which, so a rebuild that keeps
     * those (a block placed or broken inside) changes nothing; otherwise the walk goes on from the section.
     */
    public static void compiled(RenderChunk c, CompiledChunk next) {
        CompiledChunk old = c.compiledChunk;
        if (old == next) {
            return;
        }
        layersStale = true;
        // A section keeps its render info for life; only the compiled chunks are read again.
        compiledStale = true;
        if (old == null || next == null) {
            REBUILT.add(c);
            return;
        }
        for (EnumFacing a : FACINGS) {
            for (EnumFacing b : FACINGS) {
                if (old.isVisible(a, b) != next.isVisible(a, b)) {
                    REBUILT.add(c);
                    return;
                }
            }
        }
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
            entityList = null;
            if (!enabled || queue.size() != 1 || !ready()) {
                BAILS[queue.size() != 1 ? 0 : 1]++;
                stable = 0;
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
            if (!same) {
                BAILS[seed != keySeed ? 3 : v != keyVersion ? 4 : 5]++;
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
                cacheValid = false;
                stable = 0;
                REBUILT.clear();
                return;
            }
            if (!cacheValid) {
                REBUILT.clear();
                if (++stable < STABLE_FRAMES) {
                    BAILS[6]++;
                    return;
                }
                walk(viewFrustum, seed, sx, sz, renderDistanceSq, occlusion, fog, maxY);
                cacheValid = true;
                walks++;
            } else if (!REBUILT.isEmpty()) {
                grow();
            }
            int way = columns && whole ? 1 : 0;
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

    /** Every section reachable from the seed, through any side it can be entered by, in the order first reached. */
    private static void walk(ViewFrustum viewFrustum, RenderChunk seed, int sx, int sz, int renderDistanceSq, boolean occlusion,
            boolean fog, int maxY) throws Throwable {
        RenderChunk[] all = viewFrustum.renderChunks;
        if (indexedFrustum != viewFrustum) {
            Class<?> c = ViewFrustum.class;
            countX = field(c, "field_178165_d", "countChunksX").getInt(viewFrustum);
            countY = field(c, "field_178168_c", "countChunksY").getInt(viewFrustum);
            countZ = field(c, "field_178166_e", "countChunksZ").getInt(viewFrustum);
            index.clear();
            indexedFrustum = viewFrustum;
            keptCount = 0;
            entityList = null;
            colSeen = new int[countX * countZ];
            colOut = new boolean[countX * countZ];
            chunkOf = new net.minecraft.world.chunk.Chunk[countX * countZ];
            chunkKey = new long[countX * countZ];
            loadedAt = new int[countX * countZ];
            java.util.Arrays.fill(loadedAt, Integer.MIN_VALUE);
            loadedThen = new boolean[countX * countZ];
            chunkPass = new int[countX * countZ];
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
        int seedIndex = indexOf(all, seed);
        if (seedIndex < 0) {
            throw new IllegalStateException("camera section not in the view frustum");
        }
        BlockPos origin = seed.getPosition();
        ox = origin.getX();
        oy = origin.getY();
        oz = origin.getZ();
        wAll = all;
        wOcclusion = occlusion;
        wFog = fog;
        wMaxY = maxY;
        wCx = cx;
        wCz = cz;
        wReachSq = reachSq;
        seen[seedIndex] = (byte) 0x40;
        add(seed);
        queue[0] = seedIndex << 3 | 6;
        expand(1);
    }

    private static RenderChunk[] wAll;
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
            int i = indexOf(wAll, c);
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
    private static void expand(int tail) throws Throwable {
        RenderChunk[] all = wAll;
        boolean occlusion = wOcclusion, fog = wFog;
        int maxY = wMaxY, cx = wCx, cz = wCz;
        double reachSq = wReachSq;
        int head = 0;
        while (head < tail) {
            int state = queue[head++], at = state >>> 3, entered = state & 7;
            RenderChunk from = all[at];
            CompiledChunk compiled = from.compiledChunk;
            BlockPos f = from.getPosition();
            int rx = Integer.signum(f.getX() - ox), ry = Integer.signum(f.getY() - oy), rz = Integer.signum(f.getZ() - oz);
            for (EnumFacing side : FACINGS) {
                if (occlusion && entered != 6 && !compiled.isVisible(FACINGS[entered].getOpposite(), side)) {
                    continue;
                }
                // OptiFine never steps back against a way already taken, so a path keeps each axis one way, and the
                // ways taken are the signs of the section's offset from the camera's.
                if (occlusion && (rx * side.getFrontOffsetX() < 0 || ry * side.getFrontOffsetY() < 0 || rz * side.getFrontOffsetZ() < 0)) {
                    continue;
                }
                RenderChunk next = (RenderChunk) H.NEIGHBOUR.invokeExact(from, side);
                if (next == null) {
                    continue;
                }
                BlockPos p = next.getPosition();
                if (p.getY() > maxY) {
                    continue;
                }
                if (fog) {
                    double dx = cx - p.getX(), dz = cz - p.getZ();
                    if (dx * dx + dz * dz > reachSq) {
                        continue;
                    }
                }
                int i = indexOf(all, next);
                if (i < 0) {
                    continue;
                }
                int bit = 1 << side.ordinal(), was = seen[i];
                if ((was & bit) != 0) {
                    continue;
                }
                seen[i] = (byte) (was | bit);
                if (was == 0) {
                    add(next);
                }
                queue[tail++] = i << 3 | side.ordinal();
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

    /**
     * The section's place in the view frustum's array, worked out from its position as ViewFrustum.getRenderChunk does;
     * looked up by identity only if the array is laid out otherwise.
     */
    private static int indexOf(RenderChunk[] all, RenderChunk c) {
        BlockPos p = c.getPosition();
        int y = p.getY() >> 4;
        if (countX > 0 && countZ > 0 && y >= 0 && y < countY) {
            int i = Math.floorMod(p.getX() >> 4, countX) + (Math.floorMod(p.getZ() >> 4, countZ) * countY + y) * countX;
            if (i < all.length && all[i] == c) {
                return i;
            }
        }
        if (index.size() != all.length) {
            index.clear();
            for (int i = 0; i < all.length; i++) {
                index.put(all[i], i);
            }
            mapped++;
        }
        Integer i = index.get(c);
        return i == null ? -1 : i;
    }

    private static void add(RenderChunk c) {
        BlockPos p = c.getPosition();
        chunks[count] = c;
        posX[count] = p.getX();
        posY[count] = p.getY();
        posZ[count] = p.getZ();
        colOf[count] = Math.floorMod(p.getX() >> 4, countX) + Math.floorMod(p.getZ() >> 4, countZ) * countX;
        count++;
        sorted = false;
        layout++;
        snapshotStale = true;
    }

    private static void sortByColumn() {
        int cols = colSeen.length;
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
        if (colLow.length != cols) {
            colLow = new int[cols];
            colHigh = new int[cols];
        }
        for (int c = 0; c < cols; c++) {
            int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
            for (int i = colStart[c]; i < colStart[c + 1]; i++) {
                low = Math.min(low, posY[colKs[i]]);
                high = Math.max(high, posY[colKs[i]] + 16);
            }
            colLow[c] = low;
            colHigh[c] = high;
        }
        sorted = true;
    }

    /** The found sections in view this frame, put in OptiFine's lists as its loop does; the first is the camera's own. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static boolean fill(List infos, List entities, List tiles, BlockPos camera, ICamera view, int frame, int renderDistanceSq,
            boolean fog) throws Throwable {
        float[][] p = planes(view);
        boolean layered = infos.isEmpty() && LAYER_VALUES.length == LAYERS.length;
        for (java.util.ArrayList<Object> l : LAYERS) {
            l.clear();
        }
        for (java.util.ArrayList<RenderChunk> l : LAYER_CHUNKS) {
            l.clear();
        }
        double vx = 0, vy = 0, vz = 0;
        if (p != null) {
            vx = H.X.getDouble(view);
            vy = H.Y.getDouble(view);
            vz = H.Z.getDouble(view);
        }
        int bx = camera.getX(), bz = camera.getZ(), now = ++stamp;
        keptCount = 0;
        keptStamp = now;
        if (snapshot && (snapshotStale || infoOf.length < count)) {
            snapshotStale = false;
            if (infoOf.length < chunks.length) {
                infoOf = new Object[chunks.length];
                compiledNow = new CompiledChunk[chunks.length];
            }
            for (int k = 0; k < count; k++) {
                infoOf[k] = H.RENDER_INFO.invokeExact(chunks[k]);
            }
            compiledStale = true;
        }
        if (snapshot && compiledStale) {
            compiledStale = false;
            for (int k = 0; k < count; k++) {
                compiledNow[k] = chunks[k].compiledChunk;
            }
        }
        long time = System.nanoTime();
        if (time - seenSince > 1_000_000_000L) {
            seenSince = time;
            for (java.util.BitSet seen : SEEN) {
                seen.clear();
            }
            java.util.Arrays.fill(compiledOf, null);
        }
        if (columns) {
            if (!sorted) {
                sortByColumn();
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
                int from = colStart[col], to = colStart[col + 1];
                if (from == to) {
                    continue;
                }
                int k0 = colKs[from];
                if (fog) {
                    int dx = bx - posX[k0], dz = bz - posZ[k0];
                    if (dx * dx + dz * dz > renderDistanceSq) {
                        continue;
                    }
                }
                if (p != null && outside(p, posX[k0] - vx, -vy, posZ[k0] - vz, 256)) {
                    continue;
                }
                if (skipUnloaded && !loaded(col, k0)) {
                    unloadedColumns++;
                    continue;
                }
                if (whole && p != null && whollyIn(p, posX[k0] - vx, colLow[col] - vy, posZ[k0] - vz, colHigh[col] - colLow[col])) {
                    for (int i = from; i < to; i++) {
                        int k = colKs[i];
                        pass[k >> 6] |= 1L << k;
                    }
                    wholeColumns++;
                    continue;
                }
                if (hoist && p != null) {
                    columnPlanes(p, posX[k0] - vx, posZ[k0] - vz);
                }
                for (int i = from; i < to; i++) {
                    int k = colKs[i];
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
            for (int w = 0; w < words; w++) {
                for (long bits = pass[w]; bits != 0; bits &= bits - 1) {
                    keep(w << 6 | Long.numberOfTrailingZeros(bits), infos, entities, tiles, frame, layered, now);
                }
            }
        }
        for (int k = 0; k < count && !columns; k++) {
            int col = colOf[k];
            if (k > 0) {
                if (fog) {
                    int dx = bx - posX[k], dz = bz - posZ[k];
                    if (dx * dx + dz * dz > renderDistanceSq) {
                        continue;
                    }
                }
                if (p != null) {
                    if (colSeen[col] != now) {
                        colSeen[col] = now;
                        colOut[col] = outside(p, posX[k] - vx, -vy, posZ[k] - vz, 256);
                    }
                    double x = posX[k] - vx, y = posY[k] - vy, z = posZ[k] - vz;
                    if (colOut[col] || outside(p, x, y, z, 16)) {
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
            }
            keep(k, infos, entities, tiles, frame, layered, now);
        }
        entityList = entities;
        entityWorld = net.minecraft.client.Minecraft.getMinecraft().theWorld;
        entities(true);
        if (layered && regions) {
            // Solid and cutout: OptiFine draws once each time the next section is in another region, so sections of one
            // region go together (depth decides what is seen there, not order). Translucent keeps the far-to-near order.
            for (int l = 0; l < LAYERS.length; l++) {
                if (LAYER_VALUES[l] != net.minecraft.util.EnumWorldBlockLayer.TRANSLUCENT) {
                    byRegion(LAYERS[l], LAYER_CHUNKS[l], layerRegion[l]);
                }
            }
        }
        if (layered) {
            layerVersion++;
        }
        return layered;
    }

    /**
     * OptiFine's entity list made again: the kept sections that hold entities. Each tick (ExtraEvents), and after a fill;
     * left alone once OptiFine has filled the list itself (its size is no longer the one left here).
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void entities(boolean filled) {
        List list = entityList;
        // A new world or render distance leaves the kept sections pointing into the old ones until the next search.
        if (list == null || !filled && (list.size() != entityListSize
                || entityWorld != net.minecraft.client.Minecraft.getMinecraft().theWorld)) {
            entityList = null;
            return;
        }
        try {
            list.clear();
            net.minecraft.client.multiplayer.WorldClient world = net.minecraft.client.Minecraft.getMinecraft().theWorld;
            // Few sections in view (a small render distance) and a crowd: asking the sections is the shorter way.
            if (byEntities && world != null && (verify || keptCount > world.loadedEntityList.size())) {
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
            } else {
                fromSections(list);
            }
            entityListSize = list.size();
            entitySections = entityListSize;
        } catch (Throwable t) {
            entityList = null;
            failed = true;
            System.out.println("[corvid] entity sections left to OptiFine: " + t);
        }
    }

    /**
     * Self-test: false asks every kept section's chunk whether it holds entities, as before. True starts from the world's
     * entities: a few hundred against thousands of kept sections, each of whose entity list was a cache miss.
     */
    public static boolean byEntities = true;
    /** Self-test: both ways each pass, timed (0 sections, 1 entities) and compared. */
    public static boolean verify;
    public static long verifyPasses, verifyMismatches;
    public static final long[] verifyNanos = new long[2];
    private static int[] keptPosOf = new int[0], keptStampOf = new int[0];
    private static int keptStamp, layout, tableLayout = -1, tableMask;
    private static long[] tableKeys = new long[0];
    private static int[] tableValues = new int[0], picked = new int[64];

    private static long sectionKey(int cx, int cy, int cz) {
        return (long) (cx & 0x3FFFFFF) << 38 | (long) (cz & 0x3FFFFFF) << 12 | cy & 0xFFF;
    }

    /** The kept sections holding an entity, in kept order, as fromSections finds them. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void fromEntities(List list) {
        if (tableLayout != layout) {
            tableLayout = layout;
            int size = Integer.highestOneBit(Math.max(16, count * 2)) * 2;
            if (tableKeys.length != size) {
                tableKeys = new long[size];
                tableValues = new int[size];
            }
            java.util.Arrays.fill(tableValues, -1);
            tableMask = size - 1;
            for (int k = 0; k < count; k++) {
                long key = sectionKey(posX[k] >> 4, posY[k] >> 4, posZ[k] >> 4);
                int h = (int) (key ^ key >>> 29) * 0x9E3779B1 & tableMask;
                while (tableValues[h] >= 0) {
                    h = h + 1 & tableMask;
                }
                tableKeys[h] = key;
                tableValues[h] = k;
            }
        }
        net.minecraft.client.multiplayer.WorldClient world = net.minecraft.client.Minecraft.getMinecraft().theWorld;
        int found = 0, mark = keptStamp ^ 0x40000000;
        for (Object o : world.loadedEntityList) {
            net.minecraft.entity.Entity e = (net.minecraft.entity.Entity) o;
            if (!e.addedToChunk) {
                continue;
            }
            long key = sectionKey(e.chunkCoordX, e.chunkCoordY, e.chunkCoordZ);
            int h = (int) (key ^ key >>> 29) * 0x9E3779B1 & tableMask, k = -1;
            for (int v; (v = tableValues[h]) >= 0; h = h + 1 & tableMask) {
                if (tableKeys[h] == key) {
                    k = v;
                    break;
                }
            }
            // Kept by the last fill, and not picked yet in this pass (the stamp's high bit marks it picked).
            if (k < 0 || k >= keptStampOf.length || keptStampOf[k] != keptStamp) {
                continue;
            }
            int pos = keptPosOf[k];
            if (pos >= keptCount || kept[pos] != k) {
                continue;
            }
            keptStampOf[k] = mark;
            if (found == picked.length) {
                picked = java.util.Arrays.copyOf(picked, found * 2);
            }
            picked[found++] = pos;
        }
        java.util.Arrays.sort(picked, 0, found);
        for (int i = 0; i < found; i++) {
            keptStampOf[kept[picked[i]]] = keptStamp;
            list.add(keptInfo[picked[i]]);
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void fromSections(List list) throws Throwable {
        {
            int now = ++entityPass;
            boolean once = onePerColumn;
            for (int i = 0; i < keptCount; i++) {
                int k = kept[i], col = colOf[k];
                long key = (long) (posX[k] >> 4) << 32 | (posZ[k] >> 4) & 0xFFFFFFFFL;
                net.minecraft.world.chunk.Chunk chunk = chunkOf[col];
                // Past the server's view distance (Bed Wars' 16 chunks against a smaller one) most columns are not loaded.
                if (chunk == null || chunkKey[col] != key || !chunk.isLoaded() && !(once && chunkPass[col] == now)) {
                    chunkPass[col] = now;
                    chunk = (net.minecraft.world.chunk.Chunk) H.CHUNK.invokeExact(chunks[k]);
                    chunkOf[col] = chunk;
                    chunkKey[col] = key;
                    chunkLookups++;
                }
                net.minecraft.util.ClassInheritanceMultiMap[] lists = chunk.getEntityLists();
                int y = posY[k] >> 4;
                if (y >= 0 && y < lists.length && !lists[y].isEmpty()) {
                    list.add(keptInfo[i]);
                }
            }
        }
    }

    /** A section in view: put in OptiFine's lists, and in the layer lists when they are built. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void keep(int k, List infos, List entities, List tiles, int frame, boolean layered, int now) throws Throwable {
        int col = colOf[k];
        RenderChunk c = chunks[k];
        if (markFrames) {
            c.setFrameIndex(frame);
        }
        Object info = snapshot ? infoOf[k] : H.RENDER_INFO.invokeExact(c);
        CompiledChunk compiled = snapshot ? compiledNow[k] : c.compiledChunk;
        int bits;
        if (keepBits && k < compiledOf.length && compiledOf[k] == compiled) {
            bits = compiledBits[k];
        } else {
            bits = (compiled.isEmpty() ? 1 : 0) | (compiled.getTileEntities().size() > 0 ? 2 : 0);
            for (int l = 0; l < LAYERS.length && l < 8; l++) {
                if (!compiled.isLayerEmpty(LAYER_VALUES[l])) {
                    bits |= 4 << l;
                }
            }
            if (keepBits) {
                if (compiledOf.length < chunks.length) {
                    compiledOf = new Object[chunks.length];
                    compiledBits = new int[chunks.length];
                }
                compiledOf[k] = compiled;
                compiledBits[k] = bits;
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
            if (layered) {
                // OptiFine never moves a section to another region's buffer: it stays in that of its place in the grid, and
                // away from where the world was joined a region's sections are in up to four buffers, a draw at each change.
                int buffer = buffers ? col / countX >> 4 << 4 | col % countX >> 4 : 0;
                int region = (posX[k] >> 8 & 0xFFF) << 20 | (posZ[k] >> 8 & 0xFFF) << 8 | buffer;
                for (int l = 0; l < LAYERS.length; l++) {
                    if ((bits & 4 << l) != 0) {
                        int at = LAYERS[l].size();
                        if (layerRegion[l].length <= at) {
                            layerRegion[l] = java.util.Arrays.copyOf(layerRegion[l], Math.max(1024, at * 2));
                        }
                        layerRegion[l][at] = region;
                        LAYERS[l].add(info);
                        LAYER_CHUNKS[l].add(c);
                    }
                }
            }
        }
        if (keptCount == kept.length) {
            kept = java.util.Arrays.copyOf(kept, Math.max(1024, keptCount * 2));
            keptInfo = java.util.Arrays.copyOf(keptInfo, kept.length);
        }
        if (keptPosOf.length < chunks.length) {
            keptPosOf = new int[chunks.length];
            keptStampOf = new int[chunks.length];
        }
        keptPosOf[k] = keptCount;
        keptStampOf[k] = keptStamp;
        kept[keptCount] = k;
        keptInfo[keptCount++] = info;
        if ((bits & 2) != 0) {
            tiles.add(info);
        }
    }

    /**
     * The list reordered so entries of one region are together: regions in the order they first come, entries of a
     * region in their own order. Gives up (list as it was) past 256 groups.
     */
    public static void byRegion(java.util.ArrayList<Object> list, int[] region) {
        byRegion(list, null, region);
    }

    /** As above, with `same` (null, or as long as `list`) put in the same order. */
    static void byRegion(java.util.ArrayList<Object> list, java.util.ArrayList<RenderChunk> same, int[] region) {
        int n = list.size(), groups = 0;
        if (groupTemp.length < n) {
            groupTemp = new Object[Math.max(1024, n * 2)];
            groupTo = new int[groupTemp.length];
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
                        return;
                    }
                    groupKey[groups++] = r;
                }
                last = g;
            }
            to[i] = g;
            groupStart[g + 1]++;
        }
        if (groups < 2) {
            return;
        }
        for (int g = 1; g <= groups; g++) {
            groupStart[g] += groupStart[g - 1];
        }
        for (int i = 0; i < n; i++) {
            to[i] = groupStart[to[i]]++;
            groupTemp[to[i]] = list.get(i);
        }
        for (int i = 0; i < n; i++) {
            list.set(i, groupTemp[i]);
            groupTemp[i] = null;
        }
        if (same != null && same.size() == n) {
            for (int i = 0; i < n; i++) {
                groupTemp[to[i]] = same.get(i);
            }
            for (int i = 0; i < n; i++) {
                same.set(i, (RenderChunk) groupTemp[i]);
                groupTemp[i] = null;
            }
        }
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
            presize(LAYERS[layer.ordinal()].size());
            return LAYERS[layer.ordinal()];
        }
        return infos;
    }

    /** Self-test: how often the solid layer changes buffer or region from one section to the next, and how many there are. */
    public static int[] regionDraws() throws ReflectiveOperationException {
        java.util.Set<Object> all = new java.util.HashSet<Object>();
        Object last = null;
        int draws = 0;
        for (RenderChunk c : CHUNKS[0]) {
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
        java.util.ArrayList<RenderChunk> chunks = CHUNKS[l];
        if (chunksVersion[l] != layerVersion) {
            chunksVersion[l] = layerVersion;
            chunks.clear();
            java.util.BitSet sprites = null;
            if (keepBits && LAYER_CHUNKS[l].size() == LAYERS[l].size()) {
                // Taken as the fill found them: going through every entry again here was a seventh of a frame with shaders,
                // whose shadow pass makes a second fill each frame.
                chunks.addAll(LAYER_CHUNKS[l]);
            } else for (Object info : LAYERS[l]) {
                RenderChunk c = (RenderChunk) H.INFO_CHUNK.invokeExact(info);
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
        if (B.RENDERED != null && SPRITES[l] != null) {
            java.util.BitSet rendered = (java.util.BitSet) B.RENDERED.get(container);
            if (rendered != null) {
                rendered.or(SPRITES[l]);
            }
        }
        bulkServed++;
        return chunks.size();
    }

    /** Self-test: every animated sprite of the frame's sections is in the kept sets. */
    public static boolean spritesCovered() throws Throwable {
        for (int l = 0; l < SEEN.length && l < LAYERS.length && B.SPRITES != null; l++) {
            for (Object info : LAYERS[l]) {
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
                boolean same = LAYER_VALUES[l] == net.minecraft.util.EnumWorldBlockLayer.TRANSLUCENT ? want.equals(LAYERS[l])
                        : sameMembers(want, LAYERS[l]);
                if (!same) {
                    layerMismatch++;
                }
            }
        }
    }
}
