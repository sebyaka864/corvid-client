package corvid.feature;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.util.BlockPos;
import net.minecraft.world.NextTickListEntry;
import net.minecraft.world.WorldServer;
import net.minecraft.world.gen.structure.StructureBoundingBox;

/**
 * Saving a chunk writes its pending block updates, and WorldServer finds them by walking every pending update of the
 * world: a save of all chunks walks them once per chunk, so time grows with chunks times updates (88 s at render
 * distance 45). While ChunkProviderServer.saveChunks runs, the updates are walked once and split by chunk instead, and
 * so they are while unloadQueuedChunks saves the up to 100 chunks a tick that players left behind.
 */
public final class SaveTicks {
    private static Field treeSet, thisTick;
    private static boolean failed, saving;
    /** Chunks still to be answered by a walk: splitting costs a few walks, so it has to serve more chunks than that. */
    private static int walks;
    private static WorldServer indexed;
    private static int indexedSize;
    private static Map<Long, List<NextTickListEntry>> byChunk;
    private static List<NextTickListEntry> answer;

    private SaveTicks() {
    }

    /** ChunkProviderServer.saveChunks starts. */
    public static void begin() {
        walks = 0;
        saving = true;
        indexed = null;
        byChunk = null;
    }

    /** ChunkProviderServer.unloadQueuedChunks starts: often for no chunk or one. */
    public static void beginUnload() {
        begin();
        walks = 4;
    }

    /** ChunkProviderServer.saveChunks or unloadQueuedChunks returns. */
    public static void end() {
        saving = false;
        indexed = null;
        byChunk = null;
    }

    /**
     * WorldServer.func_175712_a: true when the answer (from {@link #answer()}, null for none, as vanilla) comes from
     * the index; false to walk the updates as vanilla does (outside a save, removal, or a box that is not a chunk's).
     */
    public static boolean indexed(WorldServer world, StructureBoundingBox box, boolean remove) {
        if (!saving || remove || failed || box.minY != 0 || box.maxY != 256 || box.maxX - box.minX != 18
                || box.maxZ - box.minZ != 18 || ((box.minX + 2) & 15) != 0 || ((box.minZ + 2) & 15) != 0) {
            return false;
        }
        if (walks > 0) {
            walks--;
            return false;
        }
        try {
            Collection<?> tree = (Collection<?>) treeSet(world).get(world), now = (Collection<?>) thisTick.get(world);
            if (indexed != world || indexedSize != tree.size() + now.size()) {
                index(tree, now);
                indexed = world;
                indexedSize = tree.size() + now.size();
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            failed = true;
            System.out.println("[corvid] chunk saves walk block updates as vanilla: " + e);
            return false;
        }
        answer = byChunk.get(key((box.minX + 2) >> 4, (box.minZ + 2) >> 4));
        return true;
    }

    public static List<NextTickListEntry> answer() {
        List<NextTickListEntry> a = answer;
        answer = null;
        return a;
    }

    private static void index(Collection<?> tree, Collection<?> now) {
        byChunk = new HashMap<Long, List<NextTickListEntry>>();
        add(tree);
        add(now);
    }

    /** An update belongs to every chunk whose box holds it (WorldServer: from 2 blocks before the chunk to its end): up to four. */
    private static void add(Collection<?> entries) {
        for (Object o : entries) {
            NextTickListEntry entry = (NextTickListEntry) o;
            BlockPos pos = entry.position;
            for (int cx = Math.floorDiv(pos.getX(), 16), maxX = Math.floorDiv(pos.getX() + 2, 16); cx <= maxX; cx++) {
                for (int cz = Math.floorDiv(pos.getZ(), 16), maxZ = Math.floorDiv(pos.getZ() + 2, 16); cz <= maxZ; cz++) {
                    Long k = key(cx, cz);
                    List<NextTickListEntry> list = byChunk.get(k);
                    if (list == null) {
                        byChunk.put(k, list = new ArrayList<NextTickListEntry>());
                    }
                    list.add(entry);
                }
            }
        }
    }

    static long key(int cx, int cz) {
        return (long) cx << 32 | cz & 0xFFFFFFFFL;
    }

    private static Field treeSet(WorldServer world) throws ReflectiveOperationException {
        if (treeSet == null) {
            thisTick = field("field_94579_S", "pendingTickListEntriesThisTick");
            treeSet = field("field_73065_O", "pendingTickListEntriesTreeSet");
        }
        return treeSet;
    }

    private static Field field(String srg, String mcp) throws NoSuchFieldException {
        Field f;
        try {
            f = WorldServer.class.getDeclaredField(srg);
        } catch (NoSuchFieldException e) {
            f = WorldServer.class.getDeclaredField(mcp);
        }
        f.setAccessible(true);
        return f;
    }
}
