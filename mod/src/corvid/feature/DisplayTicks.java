package corvid.feature;

import java.lang.ref.WeakReference;
import java.util.Random;
import java.util.SplittableRandom;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;

/**
 * Every tick the game picks a thousand random blocks around you and lets each show particles or play a sound (torches,
 * water, portals). Almost all are air, stone and the like, which do neither: those are told by their id alone here.
 */
public final class DisplayTicks {
    private static final int TRIES = 1000;
    private static final SplittableRandom RANDOM = new SplittableRandom();
    /** By block id: 0 not known yet, 1 shows nothing, 2 may. Ids are given out again by each server Forge joins. */
    private static byte[] kinds = new byte[4096];
    private static WeakReference<World> last = new WeakReference<World>(null);

    private DisplayTicks() {
    }

    /** False with a barrier in hand: the game then also shows where barriers are. */
    public static boolean done(WorldClient world, int x, int y, int z) {
        ItemStack held = Minecraft.getMinecraft().thePlayer.getHeldItem();
        if (held != null && Block.getBlockFromItem(held.getItem()) == Blocks.barrier) {
            return false;
        }
        if (last.get() != world) {
            last = new WeakReference<World>(world);
            kinds = new byte[4096];
        }
        // Fifteen blocks to each side: three chunks at most.
        int chunkX = x - 15 >> 4, chunkZ = z - 15 >> 4;
        ExtendedBlockStorage[][] near = new ExtendedBlockStorage[9][];
        for (int i = 0; i < 9; i++) {
            near[i] = world.getChunkFromChunkCoords(chunkX + i / 3, chunkZ + i % 3).getBlockStorageArray();
        }
        Random random = new Random();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int i = 0; i < TRIES; i++) {
            int r = RANDOM.nextInt();
            int bx = x + (r & 15) - (r >> 4 & 15), by = y + (r >> 8 & 15) - (r >> 12 & 15), bz = z + (r >> 16 & 15) - (r >> 20 & 15);
            if (by < 0 || by > 255) {
                continue;
            }
            ExtendedBlockStorage section = near[((bx >> 4) - chunkX) * 3 + (bz >> 4) - chunkZ][by >> 4];
            if (section == null || !shows(section.getData()[(by & 15) << 8 | (bz & 15) << 4 | bx & 15] >> 4)) {
                continue;
            }
            IBlockState state = world.getBlockState(pos.set(bx, by, bz));
            state.getBlock().randomDisplayTick(world, pos, state, random);
        }
        return true;
    }

    private static boolean shows(int id) {
        if (kinds[id] == 0) {
            Block block = Block.getBlockById(id);
            kinds[id] = (byte) (block == null || quiet(block.getClass()) ? 1 : 2);
        }
        return kinds[id] == 2;
    }

    /** True when the class leaves Block's own randomDisplayTick, which is empty. */
    private static boolean quiet(Class<?> type) {
        for (String name : new String[] {"func_180655_c", "randomDisplayTick"}) {
            try {
                return type.getMethod(name, World.class, BlockPos.class, IBlockState.class, Random.class).getDeclaringClass() == Block.class;
            } catch (NoSuchMethodException e) {
                // the other name
            } catch (LinkageError e) {
                return false;
            }
        }
        return false;
    }
}
