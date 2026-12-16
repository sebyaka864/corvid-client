package corvid.feature;

import java.util.HashMap;
import java.util.Map;

import org.lwjgl.opengl.GL11;

import net.minecraft.client.renderer.BlockModelRenderer;
import net.minecraft.client.renderer.GLAllocation;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.model.IBakedModel;

/**
 * BlockModelRenderer.renderModelBrightnessColor builds a block model vertex by vertex and draws it, every time: item
 * frames draw their wooden frame this way each frame (half of a lobby frame with map walls). Each model, with each
 * brightness and colour, is built once into a display list and replayed. Part of Cached Item Models.
 */
public final class BlockModelCache {
    private static final int MAX_LISTS = 1024;
    private static final Map<Key, Integer> LISTS = new HashMap<Key, Integer>();
    private static boolean compiling;
    /** Self-test: models built and replayed. */
    public static int built, served;

    private BlockModelCache() {
    }

    private static final class Key {
        final IBakedModel model;
        final int brightness, red, green, blue;

        Key(IBakedModel model, float brightness, float red, float green, float blue) {
            this.model = model;
            this.brightness = Float.floatToIntBits(brightness);
            this.red = Float.floatToIntBits(red);
            this.green = Float.floatToIntBits(green);
            this.blue = Float.floatToIntBits(blue);
        }

        @Override
        public int hashCode() {
            return (((System.identityHashCode(model) * 31 + brightness) * 31 + red) * 31 + green) * 31 + blue;
        }

        @Override
        public boolean equals(Object o) {
            if (!(o instanceof Key)) {
                return false;
            }
            Key k = (Key) o;
            return k.model == model && k.brightness == brightness && k.red == red && k.green == green && k.blue == blue;
        }
    }

    public static boolean compiling() {
        return compiling;
    }

    /** True when the model was drawn from its list; false lets vanilla draw it (while compiling, or with shaders). */
    public static boolean draw(BlockModelRenderer renderer, IBakedModel model, float brightness, float red, float green, float blue) {
        if (compiling || model == null || NameTags.shaders()) {
            return false;
        }
        Key key = new Key(model, brightness, red, green, blue);
        Integer list = LISTS.get(key);
        if (list == null) {
            if (LISTS.size() >= MAX_LISTS) {
                clear();
            }
            int id = GLAllocation.generateDisplayLists(1);
            ModelBatch.flush();
            GL11.glNewList(id, GL11.GL_COMPILE);
            compiling = true;
            try {
                renderer.renderModelBrightnessColor(model, brightness, red, green, blue);
            } finally {
                compiling = false;
                GL11.glEndList();
            }
            list = id;
            LISTS.put(key, list);
            built++;
        }
        GlStateManager.callList(list);
        corvid.GlCache.restoreColor();
        served++;
        return true;
    }

    /** After a resource reload the models are new objects; the old lists are freed. */
    public static void clear() {
        for (int id : LISTS.values()) {
            GLAllocation.deleteDisplayLists(id);
        }
        LISTS.clear();
    }
}
