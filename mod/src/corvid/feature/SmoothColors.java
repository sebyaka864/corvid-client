package corvid.feature;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

import net.minecraft.client.Minecraft;
import net.minecraft.world.IBlockAccess;

/**
 * OptiFine's sky, fog and under-water colours average a biome colour over the 7x7 columns around the camera
 * (CustomColormap.getColorSmooth), several times a frame. The answer only changes with the camera's block, the world
 * and its biomes, so on the client thread it is kept for the rest of the world tick it was worked out in.
 */
public final class SmoothColors {
    private static final int SLOTS = 4;
    private static final Object[] map = new Object[SLOTS], world = new Object[SLOTS];
    private static final int[] x = new int[SLOTS], y = new int[SLOTS], z = new int[SLOTS], radius = new int[SLOTS], color = new int[SLOTS];
    private static final long[] tick = new long[SLOTS];
    private static int next;
    private static Thread client;
    private static MethodHandle smooth;
    public static long hits, misses;

    private SmoothColors() {
    }

    /** CustomColormap.getColorSmooth(blockAccess, x, y, z, radius), from CustomColors. */
    public static int get(Object colormap, IBlockAccess blocks, double dx, double dy, double dz, int r) throws Throwable {
        if (smooth == null) {
            smooth = MethodHandles.publicLookup().findVirtual(colormap.getClass(), "getColorSmooth",
                    MethodType.methodType(int.class, IBlockAccess.class, double.class, double.class, double.class, int.class))
                    .asType(MethodType.methodType(int.class, Object.class, IBlockAccess.class, double.class, double.class, double.class, int.class));
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (client == null && "Client thread".equals(Thread.currentThread().getName())) {
            client = Thread.currentThread();
        }
        if (Thread.currentThread() != client || mc.theWorld == null) {
            return (int) smooth.invokeExact(colormap, blocks, dx, dy, dz, r);
        }
        int bx = (int) Math.floor(dx), by = (int) Math.floor(dy), bz = (int) Math.floor(dz);
        long now = mc.theWorld.getTotalWorldTime();
        for (int i = 0; i < SLOTS; i++) {
            if (map[i] == colormap && world[i] == blocks && tick[i] == now && x[i] == bx && y[i] == by && z[i] == bz && radius[i] == r) {
                hits++;
                return color[i];
            }
        }
        misses++;
        int c = (int) smooth.invokeExact(colormap, blocks, dx, dy, dz, r);
        int i = next;
        next = (next + 1) % SLOTS;
        map[i] = colormap;
        world[i] = blocks;
        tick[i] = now;
        x[i] = bx;
        y[i] = by;
        z[i] = bz;
        radius[i] = r;
        color[i] = c;
        return c;
    }
}
