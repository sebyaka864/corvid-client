package corvid.feature;

import java.nio.FloatBuffer;
import net.minecraft.client.renderer.OpenGlHelper;

/**
 * What a chunk section asks OpenGL for when it is made or moved, without what it does not need. With OptiFine's render regions a chunk section's four vertex buffers live in buffers shared by a region: the ones made
 * with the section are deleted right after. At render distance 16 that was 70,000 made and deleted at each new world, in
 * one frame. ViewFrustum.createRenderChunks marks the sections it makes, and those start without a buffer.
 */
public final class SectionBuffers {
    private static boolean shared;

    private SectionBuffers() {
    }

    /** Before (with whether the regions are on) and after each section is made. */
    public static void making(boolean regions) {
        shared = regions;
    }

    /** VertexBuffer's constructor: its buffer's id, or -1, VertexBuffer's own mark for none. */
    public static int id() {
        return shared ? -1 : OpenGlHelper.glGenBuffers();
    }

    private static float[] matrix;

    /**
     * RenderChunk.initModelviewMatrix: the same matrix for every section, wherever it is. The first one comes from OpenGL,
     * the others are copies of it. False leaves it to Minecraft.
     */
    public static boolean matrix(FloatBuffer to) {
        if (matrix == null) {
            return false;
        }
        for (int i = 0; i < 16; i++) {
            to.put(i, matrix[i]);
        }
        return true;
    }

    /** The end of initModelviewMatrix, when it ran. */
    public static void keep(FloatBuffer made) {
        float[] m = new float[16];
        for (int i = 0; i < 16; i++) {
            m[i] = made.get(i);
        }
        // Zeros when OpenGL could not answer: not worth handing to every section.
        matrix = m[15] == 1 ? m : null;
    }
}
