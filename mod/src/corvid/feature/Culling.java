package corvid.feature;

import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityBeacon;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.world.World;

/**
 * Entity Culling: entities and tile entities that solid blocks hide from the camera are not drawn. Minecraft 1.8 draws
 * everything inside the view, walls or not. Each one the renderer is about to draw (so already inside the view) is
 * checked with rays from the eyes to its box's centre and corners through full opaque blocks, and the answer is kept
 * until the next tick, or until it or the camera moves. The checks get at most a fifth of the time: past that, what has
 * no answer from the last 100 ms is drawn, and what has one keeps it. Players and entities whose name shows through
 * walls are drawn as their name tag only when hidden, since vanilla shows name tags through walls; past the time limit
 * they are drawn whole.
 */
public final class Culling {
    private static final long KEEP_NANOS = 30_000_000L, TRUST_NANOS = 100_000_000L;
    private static final long WINDOW_NANOS = 10_000_000L, BUDGET_NANOS = 2_000_000L;
    private static final double MAX_DISTANCE = 128;
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final Map<Object, State> states = new IdentityHashMap<Object, State>();
    private static final BlockPos.MutableBlockPos cell = new BlockPos.MutableBlockPos();
    private static World checkedWorld;
    private static long windowStart, spent, purgedAt;
    public static int hiddenCount;

    private static final class State {
        long at, frame = -1;
        int tick = -1;
        double x, y, z, ex, ey, ez;
        boolean hidden;
        int seen;
        /** No longer in `states`: the object that still holds this one starts over. */
        boolean gone;
    }

    /** Off only to measure: found in the map every time. */
    public static boolean inObject = true;

    /** The state in `states`, read from the object itself: the map was searched for everything in view on every frame. */
    private static State state(Object o) {
        if (!inObject || !(o instanceof Kept)) {
            return states.get(o);
        }
        State state = (State) ((Kept) o).corvid$state();
        return state == null || state.gone ? null : state;
    }

    private Culling() {
    }

    /** Left out whole: never a player or an entity whose name shows through walls. */
    public static boolean hidden(Object o) {
        return !named(o) && hiddenNow(o, false);
    }

    /** RendererLivingEntity.doRender: a player or named entity behind blocks, drawn as its name tag only. */
    public static boolean nameOnly(Entity e) {
        return named(e) && hiddenNow(e, true);
    }

    /** Another player the first person camera is inside of, as where a game puts everyone on one spot: their skin's inner sides filled the view. */
    public static boolean around(Entity e) {
        return around(e, 0.1);
    }

    /** The same with `more` blocks around the player's box. */
    static boolean around(Entity e, double more) {
        Entity viewer = mc.getRenderViewEntity();
        if (!(e instanceof EntityPlayer) || viewer == null || e == viewer || mc.gameSettings.thirdPersonView != 0) {
            return false;
        }
        net.minecraft.client.renderer.entity.RenderManager rm = mc.getRenderManager();
        // Between two ticks it is drawn on the way from its last place.
        net.minecraft.util.AxisAlignedBB b = e.getEntityBoundingBox();
        return within(rm.viewerPosX, b.minX, b.maxX, e.lastTickPosX - e.posX, more) && within(rm.viewerPosZ, b.minZ, b.maxZ, e.lastTickPosZ - e.posZ, more)
                && within(rm.viewerPosY + viewer.getEyeHeight(), b.minY, b.maxY, e.lastTickPosY - e.posY, more);
    }

    private static boolean within(double v, double min, double max, double moved, double more) {
        return v > (moved < 0 ? min + moved : min) - more && v < (moved > 0 ? max + moved : max) + more;
    }

    private static boolean named(Object o) {
        return o instanceof EntityPlayer || o instanceof Entity && ((Entity) o).getAlwaysRenderNameTag() && ((Entity) o).hasCustomName();
    }

    private static boolean hiddenNow(Object o, boolean named) {
        Entity viewer = mc.getRenderViewEntity();
        World world = mc.theWorld;
        // Third person puts the camera behind the eyes, where the rays do not start.
        if (world == null || viewer == null || mc.gameSettings.thirdPersonView != 0) {
            return false;
        }
        State state = state(o);
        // Asked for every entity on every frame: the clock is read only when there is something to work out.
        if (state != null && perTick && world == checkedWorld && sameView(state, o, viewer)) {
            return state.hidden;
        }
        long now = System.nanoTime();
        if (world != checkedWorld || now - purgedAt > 1_000_000_000L) {
            purge(world, now);
            state = state(o);
        }
        if (state != null && !perTick && (named ? state.frame == corvid.Events.renderFrames : now - state.at < KEEP_NANOS)) {
            return state.hidden;
        }
        if (now - windowStart > WINDOW_NANOS) {
            windowStart = now;
            spent = 0;
        }
        if (spent > BUDGET_NANOS) {
            // An answer from before the camera turned away can be a second old: drawn rather than trusted.
            return !named && state != null && state.hidden && now - state.at < TRUST_NANOS;
        }
        if (state == null) {
            state = new State();
            states.put(o, state);
            if (o instanceof Kept) {
                ((Kept) o).corvid$state(state);
            }
        }
        boolean wasHidden = state.hidden;
        state.hidden = check(o, viewer, world, state);
        state.at = System.nanoTime();
        state.frame = corvid.Events.renderFrames;
        state.tick = ticks;
        state.x = viewer.posX;
        state.y = viewer.posY + viewer.getEyeHeight();
        state.z = viewer.posZ;
        if (o instanceof Entity) {
            AxisAlignedBB box = ((Entity) o).getEntityBoundingBox();
            state.ex = box.minX;
            state.ey = box.minY;
            state.ez = box.minZ;
        }
        spent += state.at - now;
        if (state.hidden != wasHidden) {
            hiddenCount += state.hidden ? 1 : -1;
        }
        return state.hidden;
    }

    /** Client ticks, counted by ExtraEvents. */
    public static int ticks;
    /** Self-test: false checks players and named entities on every frame and the rest every 30 ms, as before. */
    public static boolean perTick = true;

    /**
     * The rays only read tick positions (posX, the bounding box) and blocks, so between ticks the answer is the same frame
     * after frame; a teleport or a new box between ticks is still checked at once. A block changed between ticks shows at
     * the next one.
     */
    private static boolean sameView(State state, Object o, Entity viewer) {
        if (state.tick != ticks || state.x != viewer.posX || state.y != viewer.posY + viewer.getEyeHeight() || state.z != viewer.posZ) {
            return false;
        }
        if (o instanceof Entity) {
            AxisAlignedBB box = ((Entity) o).getEntityBoundingBox();
            return state.ex == box.minX && state.ey == box.minY && state.ez == box.minZ;
        }
        return true;
    }

    /** Forgets what is gone (or everything, in a new world), so the map holds only what is drawn now. */
    private static void purge(World world, long now) {
        purgedAt = now;
        if (world != checkedWorld) {
            checkedWorld = world;
            for (State state : states.values()) {
                state.gone = true;
            }
            states.clear();
            chunk = null;
            hiddenCount = 0;
            return;
        }
        Iterator<State> it = states.values().iterator();
        while (it.hasNext()) {
            State state = it.next();
            if (now - state.at > 1_000_000_000L) {
                if (state.hidden) {
                    hiddenCount--;
                }
                state.gone = true;
                it.remove();
            }
        }
        chunk = null;
    }

    /** Points a side on each face of a tile entity's block turned to the camera; 0 only to measure the wider box alone, as before. */
    public static int faceGrid = 4;

    private static boolean faces(World world, double x, double y, double z, int bx, int by, int bz, int n) {
        double[] at = {x - bx, y - by, z - bz};
        for (int axis = 0; axis < 3; axis++) {
            if (at[axis] > 0 && at[axis] < 1) {
                continue;
            }
            double fixed = at[axis] <= 0 ? 0.02 : 0.98;
            for (int i = 0; i < n * n; i++) {
                double u = 0.02 + 0.96 * (i % n) / (n - 1), w = 0.02 + 0.96 * (i / n) / (n - 1);
                double px = axis == 0 ? fixed : u, py = axis == 1 ? fixed : axis == 0 ? u : w, pz = axis == 2 ? fixed : w;
                if (clear(world, x, y, z, bx + px, by + py, bz + pz)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean check(Object o, Entity viewer, World world, State state) {
        double x = viewer.posX, y = viewer.posY + viewer.getEyeHeight(), z = viewer.posZ;
        if (o instanceof Entity) {
            Entity e = (Entity) o;
            if (e == viewer || e == viewer.ridingEntity || e.riddenByEntity == viewer) {
                return false;
            }
            return !visible(world, x, y, z, e.getEntityBoundingBox().expand(0.5, 0.5, 0.5), state);
        }
        if (o instanceof TileEntity && !(o instanceof TileEntityBeacon)) {
            BlockPos p = ((TileEntity) o).getPos();
            // Points on the faces turned to the camera too: the wider box's corners sit in the blocks around, so a chest
            // seen only by an edge or through a gap had every ray stopped.
            return !(faceGrid > 0 && faces(world, x, y, z, p.getX(), p.getY(), p.getZ(), faceGrid))
                    && !visible(world, x, y, z, new AxisAlignedBB(p.getX() - 1, p.getY() - 1, p.getZ() - 1, p.getX() + 2, p.getY() + 2, p.getZ() + 2), state);
        }
        return false;
    }

    private static boolean visible(World world, double x, double y, double z, AxisAlignedBB box, State state) {
        double cx = (box.minX + box.maxX) / 2, cy = (box.minY + box.maxY) / 2, cz = (box.minZ + box.maxZ) / 2;
        double dx = cx - x, dy = cy - y, dz = cz - z;
        if (dx * dx + dy * dy + dz * dz > MAX_DISTANCE * MAX_DISTANCE || box.isVecInside(new net.minecraft.util.Vec3(x, y, z))) {
            return true;
        }
        // The point seen last time first: any one of them is enough, so the answer is the same with fewer rays.
        int last = state.seen;
        if (clearTo(world, x, y, z, box, last)) {
            return true;
        }
        for (int i = 0; i < 9; i++) {
            if (i != last && clearTo(world, x, y, z, box, i)) {
                state.seen = i;
                return true;
            }
        }
        return false;
    }

    /** A clear ray to the box's middle (0) or one of its corners (1 to 8). */
    private static boolean clearTo(World world, double x, double y, double z, AxisAlignedBB box, int point) {
        int i = point - 1;
        return point == 0
                ? clear(world, x, y, z, (box.minX + box.maxX) / 2, (box.minY + box.maxY) / 2, (box.minZ + box.maxZ) / 2)
                : clear(world, x, y, z, (i & 1) == 0 ? box.minX : box.maxX, (i & 2) == 0 ? box.minY : box.maxY, (i & 4) == 0 ? box.minZ : box.maxZ);
    }

    /** Walks the blocks the line from (x, y, z) to (tx, ty, tz) passes through; false at the first full opaque one. */
    private static net.minecraft.world.chunk.Chunk chunk;
    private static net.minecraft.world.chunk.storage.ExtendedBlockStorage[] sections;
    private static int chunkX, chunkZ;
    /** By block id: a full opaque cube. Blocks are all registered before a world loads, and these answers never change. */
    private static boolean[] solid;
    /** Self-test: blocks looked up through the chunk and asked one by one, as before. */
    public static boolean classic;
    public static long rays;

    private static boolean[] solid() {
        if (solid == null) {
            boolean[] table = new boolean[4096];
            for (int id = 0; id < table.length; id++) {
                Block block = Block.getBlockById(id);
                table[id] = block != null && block.isOpaqueCube() && block.isFullCube();
            }
            solid = table;
        }
        return solid;
    }

    private static boolean clear(World world, double x, double y, double z, double tx, double ty, double tz) {
        rays++;
        return ray(world, x, y, z, tx, ty, tz);
    }

    private static boolean ray(World world, double x, double y, double z, double tx, double ty, double tz) {
        boolean[] solid = classic ? null : solid();
        int bx = floor(x), by = floor(y), bz = floor(z);
        int ex = floor(tx), ey = floor(ty), ez = floor(tz);
        double dx = tx - x, dy = ty - y, dz = tz - z;
        int sx = dx > 0 ? 1 : -1, sy = dy > 0 ? 1 : -1, sz = dz > 0 ? 1 : -1;
        double inf = Double.POSITIVE_INFINITY;
        double stepX = dx == 0 ? inf : Math.abs(1 / dx), stepY = dy == 0 ? inf : Math.abs(1 / dy), stepZ = dz == 0 ? inf : Math.abs(1 / dz);
        double nextX = dx == 0 ? inf : (sx > 0 ? bx + 1 - x : x - bx) * stepX;
        double nextY = dy == 0 ? inf : (sy > 0 ? by + 1 - y : y - by) * stepY;
        double nextZ = dz == 0 ? inf : (sz > 0 ? bz + 1 - z : z - bz) * stepZ;
        for (int steps = 0; steps < 400; steps++) {
            if (bx == ex && by == ey && bz == ez) {
                return true;
            }
            if (nextX < nextY && nextX < nextZ) {
                bx += sx;
                nextX += stepX;
            } else if (nextY < nextZ) {
                by += sy;
                nextY += stepY;
            } else {
                bz += sz;
                nextZ += stepZ;
            }
            if (bx == ex && by == ey && bz == ez) {
                return true;
            }
            if (by < 0 || by > 255) {
                continue;
            }
            if (chunk == null || chunkX != bx >> 4 || chunkZ != bz >> 4) {
                chunkX = bx >> 4;
                chunkZ = bz >> 4;
                chunk = world.getChunkFromChunkCoords(chunkX, chunkZ);
                sections = chunk.getBlockStorageArray();
            }
            if (solid != null) {
                // The section's raw ids (block id << 4 | meta) instead of a looked-up state per block.
                net.minecraft.world.chunk.storage.ExtendedBlockStorage section = sections[by >> 4];
                if (section != null && solid[section.getData()[(by & 15) << 8 | (bz & 15) << 4 | (bx & 15)] >> 4]) {
                    return false;
                }
                continue;
            }
            Block block = chunk.getBlockState(cell.set(bx, by, bz)).getBlock();
            if (block.isOpaqueCube() && block.isFullCube()) {
                return false;
            }
        }
        return true;
    }

    private static int floor(double v) {
        int i = (int) v;
        return v < i ? i - 1 : i;
    }
}
