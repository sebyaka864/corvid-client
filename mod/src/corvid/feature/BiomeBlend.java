package corvid.feature;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;

import net.minecraft.util.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.biome.BiomeGenBase;

/**
 * Biome Blend: grass, leaves and water take their colour from the biomes around them, averaged over a square of
 * (2 × radius + 1) blocks a side, as newer Minecraft does. Minecraft 1.8.9 always averages 3 × 3 (radius 1)
 * (BiomeColorHelper) and so does OptiFine's Smooth Biomes with its Custom Colors (CustomColors.getSmoothColorMultiplier);
 * both come here and ask the same colour source over the chosen square. Chunks are built on several threads, so
 * nothing here is shared between calls.
 */
public final class BiomeBlend {
    /** Returned to let the original method work it out (radius 1, or something unreadable). */
    public static final int VANILLA = Integer.MIN_VALUE;
    public static volatile int radius = 1;
    private static MethodHandle resolve, colorize;
    private static boolean resolveLooked, colorizeLooked;

    private BiomeBlend() {
    }

    /** BiomeColorHelper.getColorAtPos(access, pos, resolver). */
    public static int vanilla(IBlockAccess access, BlockPos pos, Object resolver) {
        int r = radius;
        if (r == 1 || access == null || pos == null || resolver == null) {
            return VANILLA;
        }
        if (!resolveLooked) {
            resolveLooked = true;
            resolve = handle(resolver.getClass().getInterfaces().length > 0 ? resolver.getClass().getInterfaces()[0] : null,
                    BiomeGenBase.class, BlockPos.class);
        }
        if (resolve == null) {
            return VANILLA;
        }
        try {
            int red = 0, green = 0, blue = 0, n = 0;
            BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    at.set(pos.getX() + dx, pos.getY(), pos.getZ() + dz);
                    int c = (int) resolve.invoke(resolver, access.getBiomeGenForCoords(at), (BlockPos) at);
                    red += c >> 16 & 0xFF;
                    green += c >> 8 & 0xFF;
                    blue += c & 0xFF;
                    n++;
                }
            }
            return (red / n & 0xFF) << 16 | (green / n & 0xFF) << 8 | blue / n & 0xFF;
        } catch (Throwable e) {
            resolve = null;
            return VANILLA;
        }
    }

    /** OptiFine's CustomColors.getSmoothColorMultiplier(state, access, pos, colorizer, scratch position). */
    public static int optifine(IBlockAccess access, BlockPos pos, Object colorizer) {
        int r = radius;
        if (r == 1 || access == null || pos == null || colorizer == null) {
            return VANILLA;
        }
        if (!colorizeLooked) {
            colorizeLooked = true;
            for (Class<?> c : colorizer.getClass().getInterfaces()) {
                if (c.getSimpleName().equals("IColorizer")) {
                    colorize = handle(c, IBlockAccess.class, BlockPos.class);
                }
            }
        }
        if (colorize == null) {
            return VANILLA;
        }
        try {
            int red = 0, green = 0, blue = 0, n = 0;
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    int c = (int) colorize.invoke(colorizer, access, (BlockPos) new BlockPos(pos.getX() + dx, pos.getY(), pos.getZ() + dz));
                    red += c >> 16 & 0xFF;
                    green += c >> 8 & 0xFF;
                    blue += c & 0xFF;
                    n++;
                }
            }
            return (red / n & 0xFF) << 16 | (green / n & 0xFF) << 8 | blue / n & 0xFF;
        } catch (Throwable e) {
            colorize = null;
            return VANILLA;
        }
    }

    /** The interface's one method taking these arguments and returning an int colour, callable from here. */
    private static MethodHandle handle(Class<?> type, Class<?> a, Class<?> b) {
        if (type == null) {
            return null;
        }
        for (Method m : type.getDeclaredMethods()) {
            Class<?>[] p = m.getParameterTypes();
            if (m.getReturnType() == int.class && p.length == 2 && p[0] == a && p[1] == b) {
                try {
                    m.setAccessible(true);
                    return MethodHandles.lookup().unreflect(m).asType(MethodType.methodType(int.class, Object.class, Object.class, BlockPos.class));
                } catch (ReflectiveOperationException | RuntimeException e) {
                    System.out.println("[corvid] Biome Blend stays vanilla here: " + e);
                    return null;
                }
            }
        }
        return null;
    }
}
