package corvid.feature;

import java.lang.ref.WeakReference;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.MathHelper;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;

/**
 * World.setActivePlayerChunksAndCheckLight rebuilds the set of chunks around the players every tick: at render
 * distance 45 that is 8281 new objects and hash insertions, 20 times a second, for the same chunks. On the client the
 * set only changes when a player moves to another chunk, the render distance changes, or the world does. In a lobby some
 * player does on most ticks, and each of a hundred adds the same thousand chunks: then only those not in it yet are added.
 */
public final class ActiveChunks {
    private static WeakReference<World> lastWorld = new WeakReference<World>(null);
    private static int lastDistance = -1, lastCount = -1;
    private static long[] lastChunks = new long[16];
    /** The set is the one of the tick before; its chunks in order, and the first one not handed out yet this round. */
    private static boolean kept;
    private static Object[] order;
    private static int next;

    private ActiveChunks() {
    }

    /** True when the client world's set is as the game would make it: kept from last tick, or made again here. */
    public static boolean done(World world, Set<ChunkCoordIntPair> active) {
        if (!world.isRemote) {
            return false;
        }
        int distance = Minecraft.getMinecraft().gameSettings.renderDistanceChunks;
        List<EntityPlayer> players = world.playerEntities;
        int n = players.size();
        boolean same = lastWorld.get() == world && distance == lastDistance && n == lastCount;
        if (lastChunks.length < n) {
            lastChunks = new long[n * 2];
            same = false;
        }
        for (int i = 0; i < n; i++) {
            EntityPlayer p = players.get(i);
            long chunk = (long) MathHelper.floor_double(p.posX / 16.0) << 32 | MathHelper.floor_double(p.posZ / 16.0) & 0xFFFFFFFFL;
            if (lastChunks[i] != chunk) {
                lastChunks[i] = chunk;
                same = false;
            }
        }
        if (lastWorld.get() != world) {
            lastWorld = new WeakReference<World>(world);
        }
        lastDistance = distance;
        lastCount = n;
        kept = same;
        if (!same) {
            order = null;
        }
        return same || fill(active, lastChunks, n, distance);
    }

    /**
     * WorldClient.updateBlocks, right after: each tick ten chunks of the set not seen this round have their light checked.
     * It went over the whole set twice to find them. While the set is kept, all seen are in it already...
     */
    public static boolean retain(Set<?> seen, Collection<?> active) {
        return !kept && seen.retainAll(active);
    }

    /** ...and those before the last one handed out are all seen, so the search goes on from there. */
    public static Iterator<?> unseen(Set<?> active, Set<?> seen) {
        if (!kept) {
            return active.iterator();
        }
        if (order == null) {
            order = active.toArray();
            next = 0;
        }
        if (seen.isEmpty()) {
            next = 0;
        }
        return REST;
    }

    private static final Iterator<Object> REST = new Iterator<Object>() {
        @Override
        public boolean hasNext() {
            return next < order.length;
        }

        @Override
        public Object next() {
            return order[next++];
        }

        @Override
        public void remove() {
            throw new UnsupportedOperationException();
        }
    };

    /** The game's loop over the players (x << 32 | z, in chunks), in its order, passing over what is in the set already; false when they are too far apart. */
    private static boolean fill(Set<ChunkCoordIntPair> active, long[] at, int n, int distance) {
        long minX = Long.MAX_VALUE, minZ = Long.MAX_VALUE, maxX = Long.MIN_VALUE, maxZ = Long.MIN_VALUE;
        for (int i = 0; i < n; i++) {
            minX = Math.min(minX, (int) (at[i] >> 32));
            maxX = Math.max(maxX, (int) (at[i] >> 32));
            minZ = Math.min(minZ, (int) at[i]);
            maxZ = Math.max(maxZ, (int) at[i]);
        }
        int size = 2 * distance + 1;
        if (n == 0 || distance < 0 || maxX - minX > 2048 || maxZ - minZ > 2048) {
            return false;
        }
        int words = (int) (maxZ - minZ) + size + 63 >> 6;
        long[] in = new long[((int) (maxX - minX) + size) * words];
        active.clear();
        for (int i = 0; i < n; i++) {
            int row = (int) ((int) (at[i] >> 32) - minX), from = (int) ((int) at[i] - minZ), to = from + size;
            for (int x = row; x < row + size; x++) {
                for (int w = from >> 6; w <= to - 1 >> 6; w++) {
                    long wanted = (w == from >> 6 ? -1L << from : -1L) & (w == to - 1 >> 6 ? -1L >>> -to : -1L), add = wanted & ~in[x * words + w];
                    in[x * words + w] |= wanted;
                    for (; add != 0; add &= add - 1) {
                        active.add(new ChunkCoordIntPair((int) (x + minX) - distance, (int) ((w << 6) + Long.numberOfTrailingZeros(add) + minZ) - distance));
                    }
                }
            }
        }
        return true;
    }
}
