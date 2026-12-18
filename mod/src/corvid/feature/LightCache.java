package corvid.feature;

import java.lang.ref.WeakReference;

import net.minecraft.client.Minecraft;
import net.minecraft.util.BlockPos;
import net.minecraft.world.World;

/**
 * The light that entities, particles and tile entities are drawn with, looked up once per block per tick instead of
 * once per thing per frame (see corvid.core.ScreenTransformer#lightCache). Light only changes as the world ticks, so
 * the picture is the same; a block change shows in the light from the next tick.
 */
public final class LightCache {
    private static final int BITS = 13, SIZE = 1 << BITS, MASK = SIZE - 1, PROBES = 8;
    private static final long[] KEYS = new long[SIZE];
    private static final int[] LIGHT = new int[SIZE], GENERATION = new int[SIZE];
    private static final long[] BRIGHT_KEYS = new long[SIZE];
    private static final float[] BRIGHT = new float[SIZE];
    private static final int[] BRIGHT_GENERATION = new int[SIZE];
    private static int generation = 1;
    private static long time = Long.MIN_VALUE;
    private static WeakReference<World> world = new WeakReference<World>(null);

    private LightCache() {
    }

    /** World.getCombinedLight(pos, min), from the client's world on its own thread through the cache. */
    public static int combinedLight(World w, BlockPos pos, int min) {
        if (min != 0 || w == null || !w.isRemote || !Minecraft.getMinecraft().isCallingFromMinecraftThread()) {
            return w.getCombinedLight(pos, min);
        }
        refresh(w);
        long key = pos.toLong();
        int i = (int) ((key * 0x9E3779B97F4A7C15L) >>> (64 - BITS));
        for (int p = 0; p < PROBES; p++, i = (i + 1) & MASK) {
            if (GENERATION[i] != generation) {
                int light = w.getCombinedLight(pos, 0);
                KEYS[i] = key;
                LIGHT[i] = light;
                GENERATION[i] = generation;
                return light;
            }
            if (KEYS[i] == key) {
                return LIGHT[i];
            }
        }
        return w.getCombinedLight(pos, 0);
    }

    /** World.getLightBrightness(pos) (Entity.getBrightness, read for every layer of every mob each frame) through the cache. */
    public static float brightness(World w, BlockPos pos) {
        if (w == null || !w.isRemote || !Minecraft.getMinecraft().isCallingFromMinecraftThread()) {
            return w.getLightBrightness(pos);
        }
        refresh(w);
        long key = pos.toLong();
        int i = (int) ((key * 0x9E3779B97F4A7C15L) >>> (64 - BITS));
        for (int p = 0; p < PROBES; p++, i = (i + 1) & MASK) {
            if (BRIGHT_GENERATION[i] != generation) {
                float light = w.getLightBrightness(pos);
                BRIGHT_KEYS[i] = key;
                BRIGHT[i] = light;
                BRIGHT_GENERATION[i] = generation;
                return light;
            }
            if (BRIGHT_KEYS[i] == key) {
                return BRIGHT[i];
            }
        }
        return w.getLightBrightness(pos);
    }

    /** A new tick or world starts a new generation: everything kept before is stale. */
    private static void refresh(World w) {
        long now = w.getTotalWorldTime();
        if (now != time || world.get() != w) {
            time = now;
            if (world.get() != w) {
                world = new WeakReference<World>(w);
            }
            if (++generation == 0) {
                java.util.Arrays.fill(GENERATION, 0);
                java.util.Arrays.fill(BRIGHT_GENERATION, 0);
                generation = 1;
            }
        }
    }
}
