package corvid.feature;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.ref.WeakReference;

import net.minecraft.block.Block;
import net.minecraft.block.BlockDynamicLiquid;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.BlockStaticLiquid;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.BlockPos;
import net.minecraft.util.Vec3;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

/**
 * Water's push on mobs (World.handleMaterialAcceleration → BlockLiquid.modifyAcceleration), its flow worked out once per
 * block per tick on the client instead of once per mob per block: squids in an ocean asked for the same blocks' flow
 * over and over (see corvid.core.ScreenTransformer#flowCache). Blocks only change between ticks, so the push is the same.
 * Players, the server and modded liquids always take the original path.
 */
public final class FlowCache {
    private static final int BITS = 12, SIZE = 1 << BITS, MASK = SIZE - 1, PROBES = 8;
    private static final long[] KEYS = new long[SIZE];
    private static final Vec3[] FLOW = new Vec3[SIZE];
    private static final Block[] OWNER = new Block[SIZE];
    private static final int[] GENERATION = new int[SIZE];
    private static int generation = 1;
    private static long time = Long.MIN_VALUE;
    private static WeakReference<World> world = new WeakReference<World>(null);
    private static final MethodHandle FLOW_VECTOR = flowVector();
    public static long hits, misses;

    private FlowCache() {
    }

    private static MethodHandle flowVector() {
        for (String name : new String[] {"func_180687_h", "getFlowVector"}) {
            try {
                java.lang.reflect.Method m = BlockLiquid.class.getDeclaredMethod(name, IBlockAccess.class, BlockPos.class);
                m.setAccessible(true);
                return MethodHandles.lookup().unreflect(m);
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    /** Block.modifyAcceleration as World.handleMaterialAcceleration calls it. */
    public static Vec3 accelerate(Block block, World w, BlockPos pos, Entity entity, Vec3 motion) {
        Class<?> type = block.getClass();
        if (FLOW_VECTOR == null || type != BlockStaticLiquid.class && type != BlockDynamicLiquid.class || w == null || !w.isRemote
                || entity instanceof EntityPlayer || !Minecraft.getMinecraft().isCallingFromMinecraftThread()) {
            return block.modifyAcceleration(w, pos, entity, motion);
        }
        try {
            return motion.add(flow(block, w, pos));
        } catch (Throwable t) {
            return block.modifyAcceleration(w, pos, entity, motion);
        }
    }

    static Vec3 flow(Block block, World w, BlockPos pos) throws Throwable {
        long now = w.getTotalWorldTime();
        if (now != time || world.get() != w) {
            time = now;
            if (world.get() != w) {
                world = new WeakReference<World>(w);
            }
            if (++generation == 0) {
                java.util.Arrays.fill(GENERATION, 0);
                generation = 1;
            }
        }
        long key = pos.toLong();
        int i = (int) ((key * 0x9E3779B97F4A7C15L) >>> (64 - BITS));
        for (int p = 0; p < PROBES; p++, i = (i + 1) & MASK) {
            if (GENERATION[i] != generation) {
                Vec3 flow = (Vec3) FLOW_VECTOR.invoke((BlockLiquid) block, (IBlockAccess) w, pos);
                KEYS[i] = key;
                FLOW[i] = flow;
                OWNER[i] = block;
                GENERATION[i] = generation;
                misses++;
                return flow;
            }
            if (KEYS[i] == key && OWNER[i] == block) {
                hits++;
                return FLOW[i];
            }
        }
        misses++;
        return (Vec3) FLOW_VECTOR.invoke((BlockLiquid) block, (IBlockAccess) w, pos);
    }

    /** Self-test: the flow straight from the block, past the cache. */
    public static Vec3 direct(Block block, World w, BlockPos pos) throws Throwable {
        return (Vec3) FLOW_VECTOR.invoke((BlockLiquid) block, (IBlockAccess) w, pos);
    }
}
