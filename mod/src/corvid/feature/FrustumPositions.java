package corvid.feature;

import net.minecraft.client.renderer.ViewFrustum;
import net.minecraft.client.renderer.chunk.RenderChunk;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MathHelper;

/**
 * ViewFrustum.updateChunkPositions, every 4 blocks walked: Minecraft looks at every section (17,000 at 16 chunks) to
 * move the few that wrapped around. A column of sections only moves when its x or its z does, so only those are looked at.
 */
public final class FrustumPositions {
    private static java.lang.reflect.Field countX, countY, countZ;
    private static boolean failed;
    private static ViewFrustum owner;
    private static RenderChunk[] ownerChunks;
    private static int[] lastX = new int[0], lastZ = new int[0];
    public static long columnsSkipped, columnsMoved;
    private static int lastViewX, lastViewZ;

    private FrustumPositions() {
    }

    /** True when the sections were placed here; false leaves it to Minecraft. */
    public static boolean update(ViewFrustum frustum, double viewX, double viewZ) {
        if (failed) {
            return false;
        }
        try {
            if (countX == null) {
                countX = field("field_178165_d", "countChunksX");
                countY = field("field_178168_c", "countChunksY");
                countZ = field("field_178166_e", "countChunksZ");
            }
            RenderChunk[] chunks = frustum.renderChunks;
            int cx = countX.getInt(frustum), cy = countY.getInt(frustum), cz = countZ.getInt(frustum);
            if (frustum != owner || chunks != ownerChunks || lastX.length != cx || lastZ.length != cz) {
                owner = frustum;
                ownerChunks = chunks;
                lastX = new int[cx];
                lastZ = new int[cz];
                java.util.Arrays.fill(lastX, Integer.MIN_VALUE);
                java.util.Arrays.fill(lastZ, Integer.MIN_VALUE);
            }
            int x0 = MathHelper.floor_double(viewX) - 8, z0 = MathHelper.floor_double(viewZ) - 8, span = cx * 16;
            lastViewX = x0;
            lastViewZ = z0;
            for (int k = 0; k < cz; k++) {
                int z = coordinate(z0, span, k);
                boolean zMoved = z != lastZ[k];
                for (int i = 0; i < cx; i++) {
                    int x = coordinate(x0, span, i);
                    if (!zMoved && x == lastX[i]) {
                        columnsSkipped++;
                        continue;
                    }
                    columnsMoved++;
                    for (int j = 0; j < cy; j++) {
                        RenderChunk chunk = chunks[(k * cy + j) * cx + i];
                        BlockPos at = chunk.getPosition();
                        if (at.getX() != x || at.getY() != j * 16 || at.getZ() != z) {
                            chunk.setPosition(new BlockPos(x, j * 16, z));
                        }
                    }
                }
                lastZ[k] = z;
            }
            for (int i = 0; i < cx; i++) {
                lastX[i] = coordinate(x0, span, i);
            }
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            failed = true;
            owner = null;
            System.out.println("[corvid] section positions left to Minecraft: " + e);
            return false;
        }
    }

    /** Self-test: sections not where Minecraft's own loop would have put them for the last view. */
    public static int misplaced() throws ReflectiveOperationException {
        if (owner == null) {
            return -1;
        }
        int cx = countX.getInt(owner), cy = countY.getInt(owner), cz = countZ.getInt(owner), span = cx * 16, wrong = 0;
        for (int k = 0; k < cz; k++) {
            for (int j = 0; j < cy; j++) {
                for (int i = 0; i < cx; i++) {
                    BlockPos at = owner.renderChunks[(k * cy + j) * cx + i].getPosition();
                    if (at.getX() != coordinate(lastViewX, span, i) || at.getY() != j * 16 || at.getZ() != coordinate(lastViewZ, span, k)) {
                        wrong++;
                    }
                }
            }
        }
        return wrong;
    }

    /** ViewFrustum.func_178157_a: where section index i sits along an axis, wrapped around the view. */
    private static int coordinate(int view, int span, int i) {
        int at = i * 16, d = at - view + span / 2;
        if (d < 0) {
            d -= span - 1;
        }
        return at - d / span * span;
    }

    private static java.lang.reflect.Field field(String srg, String name) throws NoSuchFieldException {
        java.lang.reflect.Field f;
        try {
            f = ViewFrustum.class.getDeclaredField(srg);
        } catch (NoSuchFieldException e) {
            f = ViewFrustum.class.getDeclaredField(name);
        }
        f.setAccessible(true);
        return f;
    }
}
