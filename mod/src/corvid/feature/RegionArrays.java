package corvid.feature;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GLContext;

/**
 * Each of OptiFine's terrain buffers keeps its vertex layout in a vertex array object (OpenGL 3.0), so drawing from it takes
 * one call instead of seven (the buffer, four pointers and the texture unit there and back).
 */
public final class RegionArrays {
    /** Off only to measure. */
    public static boolean enabled = true;
    private static boolean on, bound, ready;

    private RegionArrays() {
    }

    /** ChunkSearch, before a layer's draws. OptiFine's shaders add vertex attributes of their own: theirs stay as they were. */
    static void start() {
        on = enabled && GLContext.getCapabilities().OpenGL30 && !NameTags.shaders();
    }

    /** After them: nothing else may change a buffer's layout. */
    static void stop() {
        on = false;
        if (bound) {
            bound = false;
            GL30.glBindVertexArray(0);
        }
    }

    /**
     * VboRegion.finishDraw, first, with the region's array: 0 for none yet, negative when its buffer is another one now.
     * Returns the array to keep; ready says whether it knows the buffer, or VboRegion has to set its pointers.
     */
    public static int bind(int array) {
        ready = false;
        if (!on) {
            return array;
        }
        ready = array > 0;
        int name = array == 0 ? GL30.glGenVertexArrays() : Math.abs(array);
        GL30.glBindVertexArray(name);
        bound = true;
        if (!ready) {
            GL11.glEnableClientState(GL11.GL_VERTEX_ARRAY);
            GL11.glEnableClientState(GL11.GL_COLOR_ARRAY);
            GL11.glEnableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
            GL13.glClientActiveTexture(GL13.GL_TEXTURE1);
            GL11.glEnableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
            GL13.glClientActiveTexture(GL13.GL_TEXTURE0);
        }
        return name;
    }

    public static boolean ready() {
        return ready;
    }

    /** VboRegion.expandVbo: the region has a new buffer. */
    public static int moved(int array) {
        return -Math.abs(array);
    }

    /** VboRegion.deleteGlBuffers. */
    public static int deleted(int array) {
        if (array != 0) {
            GL30.glDeleteVertexArrays(Math.abs(array));
        }
        return 0;
    }
}
