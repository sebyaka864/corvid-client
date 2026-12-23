package corvid.feature;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.storage.IChunkLoader;
import net.minecraft.world.gen.ChunkProviderServer;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * Entering a singleplayer world without waiting for its terrain. The integrated server made the 625 chunks around spawn
 * before it let anyone in, then every chunk a joining player could see, while the game showed a loading screen. Here
 * both wait in a queue the server works through between ticks, a player's chunks first and the nearest first: the world
 * opens at once and fills in around you, as in later versions. Saved chunks a player sees still load at once (from
 * disk, quickly); anything that asks for a queued chunk directly still gets it at once, and the spawn chunks are all
 * loaded in the end as before.
 */
public final class WorldLoad {
    /** Time the queue may take of each 50 ms server tick. */
    private static final long BUDGET = 40_000_000L;

    private static final class Wait {
        final WorldServer world;
        final int x, z;
        boolean spawn, player;

        Wait(WorldServer world, int x, int z) {
            this.world = world;
            this.x = x;
            this.z = z;
        }
    }

    private static final Map<String, Wait> QUEUE = new LinkedHashMap<String, Wait>();
    private static java.lang.reflect.Field loaderField;
    /** Chunks queued instead of made on the spot, and spawn loads skipped at start; tests read them. */
    public static int deferred, spawnSkipped;
    public static final WorldLoad EVENTS = new WorldLoad();

    private WorldLoad() {
    }

    private static boolean singleplayer() {
        return MinecraftServer.getServer() instanceof net.minecraft.server.integrated.IntegratedServer;
    }

    private static String key(World world, int x, int z) {
        return System.identityHashCode(world) + "/" + x + "/" + z;
    }

    private static Wait wait(WorldServer world, int x, int z) {
        String key = key(world, x, z);
        Wait w = QUEUE.get(key);
        if (w == null) {
            w = new Wait(world, x, z);
            QUEUE.put(key, w);
        }
        return w;
    }

    /**
     * PlayerManager.PlayerInstance's constructor loads its chunk at once (ChunkProviderServer.loadChunk): a chunk not made
     * yet is queued instead. The player's chunk list still holds it, and EntityPlayerMP sends it once it is loaded.
     */
    public static net.minecraft.world.chunk.Chunk playerChunk(ChunkProviderServer provider, int x, int z) {
        WorldServer world = worldOf(provider);
        if (world == null || !singleplayer() || provider.chunkExists(x, z) || saved(loader(provider), world, x, z)) {
            return provider.loadChunk(x, z);
        }
        wait(world, x, z).player = true;
        deferred++;
        return null;
    }

    /**
     * PlayerInstance.removePlayer takes its chunk to send the player an unload: for a chunk still queued (never sent) an
     * empty one, which sends nothing, instead of making it now. With nobody else in the world it is not wanted any more.
     */
    public static net.minecraft.world.chunk.Chunk leavingChunk(WorldServer world, int x, int z) {
        Wait w = QUEUE.get(key(world, x, z));
        if (w == null) {
            return world.getChunkFromChunkCoords(x, z);
        }
        if (!w.spawn && world.playerEntities.size() <= 1) {
            QUEUE.remove(key(world, x, z));
        }
        return new net.minecraft.world.chunk.EmptyChunk(world, x, z);
    }

    /**
     * WorldServer.updateBlocks, for each chunk near a player: true while it is still queued, and its tick waits with it.
     * The tick asked for the chunk, which made every queued one at once, in one server tick.
     */
    public static boolean queued(World world, net.minecraft.world.ChunkCoordIntPair at) {
        return !QUEUE.isEmpty() && QUEUE.containsKey(key(world, at.chunkXPos, at.chunkZPos))
                && !((WorldServer) world).theChunkProviderServer.chunkExists(at.chunkXPos, at.chunkZPos);
    }

    private static IChunkLoader loader(ChunkProviderServer provider) {
        try {
            if (loaderField == null) {
                for (java.lang.reflect.Field f : ChunkProviderServer.class.getDeclaredFields()) {
                    if (f.getType() == IChunkLoader.class) {
                        f.setAccessible(true);
                        loaderField = f;
                    }
                }
            }
            return (IChunkLoader) loaderField.get(provider);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private static java.lang.reflect.Method savedMethod;

    /** Forge's AnvilChunkLoader.chunkExists(world, x, z): the chunk is in the world's files. True when it cannot tell. */
    private static boolean saved(IChunkLoader loader, World world, int x, int z) {
        try {
            if (savedMethod == null) {
                savedMethod = net.minecraft.world.chunk.storage.AnvilChunkLoader.class.getMethod("chunkExists", World.class, int.class, int.class);
            }
            return (Boolean) savedMethod.invoke(loader, world, x, z);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return true;
        }
    }

    private static java.lang.reflect.Field worldField;

    private static WorldServer worldOf(ChunkProviderServer provider) {
        try {
            if (worldField == null) {
                for (java.lang.reflect.Field f : ChunkProviderServer.class.getDeclaredFields()) {
                    if (f.getType() == WorldServer.class) {
                        f.setAccessible(true);
                        worldField = f;
                    }
                }
            }
            return (WorldServer) worldField.get(provider);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** At the start of MinecraftServer.initialWorldChunkLoad: true when the spawn area was queued instead of loaded now. */
    public static boolean skipSpawnLoad(MinecraftServer server) {
        if (!(server instanceof net.minecraft.server.integrated.IntegratedServer)) {
            return false;
        }
        WorldServer world = net.minecraftforge.common.DimensionManager.getWorld(0);
        if (world == null) {
            return false;
        }
        BlockPos spawn = world.getSpawnPoint();
        for (int dx = -192; dx <= 192; dx += 16) {
            for (int dz = -192; dz <= 192; dz += 16) {
                wait(world, spawn.getX() + dx >> 4, spawn.getZ() + dz >> 4).spawn = true;
            }
        }
        spawnSkipped++;
        return true;
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && !QUEUE.isEmpty()) {
            work(BUDGET);
        }
    }

    /** Makes queued chunks, nearest a player first, for up to budget nanoseconds. */
    public static void work(long budget) {
        long end = System.nanoTime() + budget;
        while (!QUEUE.isEmpty() && System.nanoTime() < end) {
            Wait next = null;
            double best = Double.MAX_VALUE;
            for (Iterator<Wait> it = QUEUE.values().iterator(); it.hasNext();) {
                Wait w = it.next();
                if (net.minecraftforge.common.DimensionManager.getWorld(w.world.provider.getDimensionId()) != w.world) {
                    // From a world that has closed.
                    it.remove();
                    continue;
                }
                double d = w.player ? 0 : 1e12;
                double near = Double.MAX_VALUE;
                for (EntityPlayer p : w.world.playerEntities) {
                    double ax = p.posX / 16 - w.x - 0.5, az = p.posZ / 16 - w.z - 0.5;
                    near = Math.min(near, ax * ax + az * az);
                }
                d += near == Double.MAX_VALUE ? 0 : near;
                if (d < best) {
                    best = d;
                    next = w;
                }
            }
            if (next == null) {
                return;
            }
            QUEUE.remove(key(next.world, next.x, next.z));
            next.world.theChunkProviderServer.loadChunk(next.x, next.z);
        }
    }

    private static int held;
    private static World heldWorld;
    /** Ticks the player was held for its chunk, for the self-test. */
    public static int heldTicks;

    /**
     * EntityPlayerSP.onUpdate: false (the player stays where it is, as the game meant) while the chunk under it has not
     * come from the server. At most 10 s in a row, for a server that never sends one.
     */
    public static boolean clientLoaded(World world, net.minecraft.util.BlockPos pos) {
        if (world != heldWorld) {
            heldWorld = world;
            held = 0;
        }
        boolean arrived = !world.getChunkFromBlockCoords(pos).isEmpty();
        if (arrived) {
            held = 0;
        }
        if (!world.isRemote || arrived || held >= 200) {
            return world.isBlockLoaded(pos);
        }
        held++;
        heldTicks++;
        return false;
    }

    public static int waiting() {
        return QUEUE.size();
    }
}
