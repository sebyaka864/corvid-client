package corvid.feature;

import java.lang.ref.WeakReference;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

/**
 * World.setActivePlayerChunksAndCheckLight rebuilds the set of chunks around the players every tick: at render
 * distance 45 that is 8281 new objects and hash insertions, 20 times a second, for the same chunks. On the client the
 * set only changes when a player moves to another chunk, the render distance changes, or the world does.
 */
public final class ActiveChunks {
    private static WeakReference<World> lastWorld = new WeakReference<World>(null);
    private static int lastDistance = -1, lastCount = -1;
    private static long[] lastChunks = new long[16];

    private ActiveChunks() {
    }

    /** True when the client world's set would come out the same as last tick, so it is kept. */
    public static boolean unchanged(World world) {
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
        return same;
    }
}
