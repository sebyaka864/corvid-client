package corvid.feature;

import java.lang.ref.WeakReference;

import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.util.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraftforge.common.ForgeModContainer;

/**
 * Forge blends the sky's colour from up to 1681 biomes around you, all of them in the frame in which you walk onto another
 * block: longer than the rest of that frame at high FPS. The same blend is made here over ten frames, and the colour of the
 * block before stays until it is ready.
 */
public final class SkyBlend {
    /** Asked for twice a frame (fog and sky). */
    private static final int PARTS = 20;
    private static WeakReference<World> world = new WeakReference<World>(null);
    private static BlockPos center;
    private static int side, next, red, green, blue, colour;

    private SkyBlend() {
    }

    public static int colour(World in, BlockPos at) {
        // A world just entered, or a teleport: there is no colour from next door to show meanwhile.
        boolean far = in != world.get() || Math.abs(at.getX() - center.getX()) > 8 || Math.abs(at.getZ() - center.getZ()) > 8;
        if (far || next == side * side && (at.getX() != center.getX() || at.getZ() != center.getZ())) {
            start(in, at);
        }
        int all = side * side;
        if (next < all) {
            blend(in, far ? all : Math.min(all, next + all / PARTS + 1));
            if (next == all) {
                colour = (red / all & 255) << 16 | (green / all & 255) << 8 | blue / all & 255;
            }
        }
        return colour;
    }

    /**
     * The colour each block gave last, by where it is and how high (two heights, for jumping): on the next block all but one
     * row of them are the same. Forgotten every ten seconds, for mods whose biomes change colour.
     */
    private static final int WIDTH = 64;
    private static final long[] PLACE = new long[WIDTH * WIDTH * 2];
    private static final BiomeGenBase[] BIOME = new BiomeGenBase[PLACE.length];
    private static final int[] COLOUR = new int[PLACE.length];
    private static final BlockPos.MutableBlockPos POS = new BlockPos.MutableBlockPos();
    private static long since;

    private static void start(World in, BlockPos at) {
        long now = System.nanoTime();
        if (now - since > 10_000_000_000L) {
            since = now;
            java.util.Arrays.fill(BIOME, null);
        }
        GameSettings settings = Minecraft.getMinecraft().gameSettings;
        int[] ranges = ForgeModContainer.blendRanges;
        int chunks = settings.renderDistanceChunks;
        side = (settings.fancyGraphics && chunks >= 0 && chunks < ranges.length ? ranges[chunks] : 0) * 2 + 1;
        world = new WeakReference<World>(in);
        center = new BlockPos(at);
        next = red = green = blue = 0;
    }

    private static void blend(World world, int end) {
        for (; next < end; next++) {
            int x = center.getX() + next / side - side / 2, y = center.getY(), z = center.getZ() + next % side - side / 2;
            BiomeGenBase biome = world.getBiomeGenForCoords(POS.set(x, y, z));
            int i = ((x & WIDTH - 1) * WIDTH + (z & WIDTH - 1)) * 2 + (y & 1);
            long place = (long) x << 38 | (z & 0x3FFFFFFL) << 12 | y & 0xFFF;
            if (BIOME[i] != biome || PLACE[i] != place) {
                BIOME[i] = biome;
                PLACE[i] = place;
                COLOUR[i] = biome.getSkyColorByTemp(biome.getFloatTemperature(POS));
            }
            int c = COLOUR[i];
            red += c >> 16 & 255;
            green += c >> 8 & 255;
            blue += c & 255;
        }
    }
}
