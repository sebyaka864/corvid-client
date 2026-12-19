package corvid.feature;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.lwjgl.opengl.GL11;

import net.minecraft.client.renderer.GLAllocation;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.resources.model.IBakedModel;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;

/**
 * Cached Item Models: RenderItem.renderModel builds every item model vertex by vertex and draws it on its own, each
 * time an item is drawn (dropped items up to five times per stack, every slot of the hotbar and inventory). Here
 * each model, with each colour it is drawn in, is built once into an OpenGL display list and only replayed after.
 * Colours that come from the item (dyed leather, potions, spawn eggs) are part of what names the list.
 */
public final class ItemModelCache {
    /** Display lists kept before the cache starts over, so it cannot grow without end. */
    private static final int MAX_LISTS = 8192;
    private static final Map<Key, Entry> cache = new HashMap<Key, Entry>();
    private static int lists;
    private static boolean compiling, failed;
    private static MethodHandle renderModel;

    private static final class Entry {
        /** The tint indices the model's quads use (Forge gives every layer of a flat item one). */
        final int[] tints;
        final Map<Object, Integer> byColor = new HashMap<Object, Integer>();

        Entry(int[] tints) {
            this.tints = tints;
        }
    }

    /** A tinted model's colours come from the item: its tint colours (and the item and damage, for resource packs). */
    private static final class TintKey {
        final Object item;
        final int damage, c0, c1;

        TintKey(Object item, int damage, int c0, int c1) {
            this.item = item;
            this.damage = damage;
            this.c0 = c0;
            this.c1 = c1;
        }

        @Override
        public int hashCode() {
            return ((System.identityHashCode(item) * 31 + damage) * 31 + c0) * 31 + c1;
        }

        @Override
        public boolean equals(Object o) {
            if (!(o instanceof TintKey)) {
                return false;
            }
            TintKey k = (TintKey) o;
            return k.item == item && k.damage == damage && k.c0 == c0 && k.c1 == c1;
        }
    }

    /**
     * Forge wraps models in a new object for each draw (perspective handling), but the quad lists inside are the same
     * ones, so the lists' identities name the model.
     */
    private static final EnumFacing[] SIDES = EnumFacing.values();

    private static final class Key {
        final Object[] lists = new Object[7];
        final int hash;

        Key(IBakedModel model) {
            int h = 1;
            lists[0] = model.getGeneralQuads();
            for (EnumFacing side : SIDES) {
                lists[side.ordinal() + 1] = model.getFaceQuads(side);
            }
            for (Object list : lists) {
                h = h * 31 + System.identityHashCode(list);
            }
            hash = h;
        }

        @Override
        public int hashCode() {
            return hash;
        }

        @Override
        public boolean equals(Object o) {
            if (!(o instanceof Key)) {
                return false;
            }
            Object[] other = ((Key) o).lists;
            for (int i = 0; i < lists.length; i++) {
                if (lists[i] != other[i]) {
                    return false;
                }
            }
            return true;
        }
    }

    private ItemModelCache() {
    }

    /** True when the model was drawn from the cache; false lets vanilla draw it. */
    public static boolean draw(RenderItem renderer, IBakedModel model, int color, ItemStack stack) {
        if (compiling || failed || model == null) {
            return false;
        }
        Key key = new Key(model);
        Entry entry = cache.get(key);
        if (entry == null) {
            entry = new Entry(tints(model));
            cache.put(key, entry);
        }
        Object colorKey;
        if (entry.tints.length > 0 && color == -1 && stack != null) {
            if (entry.tints.length > 2) {
                return false;
            }
            colorKey = new TintKey(stack.getItem(), stack.getMetadata(), stack.getItem().getColorFromItemStack(stack, entry.tints[0]),
                    entry.tints.length > 1 ? stack.getItem().getColorFromItemStack(stack, entry.tints[1]) : 0);
        } else {
            colorKey = color;
        }
        Integer list = entry.byColor.get(colorKey);
        if (list == null) {
            if (lists >= MAX_LISTS) {
                clear();
                return false;
            }
            int id = GLAllocation.generateDisplayLists(1);
            ModelBatch.flush();
            GL11.glNewList(id, GL11.GL_COMPILE);
            compiling = true;
            try {
                handle().invokeExact(renderer, model, color, stack);
            } catch (Throwable e) {
                System.out.println("[corvid] Cached Item Models off: " + e);
                failed = true;
            } finally {
                compiling = false;
                ModelBatch.flush();
                GL11.glEndList();
            }
            if (failed) {
                GLAllocation.deleteDisplayLists(id);
                return false;
            }
            list = id;
            entry.byColor.put(colorKey, list);
            lists++;
        }
        GlStateManager.callList(list);
        // The list ends on its last vertex's colour (a glint's purple) on NVIDIA; GlStateManager does not know that.
        corvid.GlCache.restoreColor();
        return true;
    }

    public static boolean compiling() {
        return compiling;
    }

    /** After a resource reload the models are new objects; the old lists are freed. */
    public static void clear() {
        for (Entry entry : cache.values()) {
            for (int id : entry.byColor.values()) {
                GLAllocation.deleteDisplayLists(id);
            }
        }
        cache.clear();
        lists = 0;
    }

    public static int size() {
        return lists;
    }

    private static int[] tints(IBakedModel model) {
        java.util.TreeSet<Integer> found = new java.util.TreeSet<Integer>();
        tints(model.getGeneralQuads(), found);
        for (EnumFacing side : EnumFacing.values()) {
            tints(model.getFaceQuads(side), found);
        }
        int[] out = new int[found.size()];
        int i = 0;
        for (int t : found) {
            out[i++] = t;
        }
        return out;
    }

    private static void tints(List<BakedQuad> quads, java.util.Set<Integer> found) {
        for (BakedQuad quad : quads) {
            if (quad.hasTintIndex()) {
                found.add(quad.getTintIndex());
            }
        }
    }

    private static MethodHandle handle() throws ReflectiveOperationException {
        if (renderModel == null) {
            Method m;
            try {
                m = RenderItem.class.getDeclaredMethod("func_175045_a", IBakedModel.class, int.class, ItemStack.class);
            } catch (NoSuchMethodException e) {
                m = RenderItem.class.getDeclaredMethod("renderModel", IBakedModel.class, int.class, ItemStack.class);
            }
            m.setAccessible(true);
            renderModel = MethodHandles.lookup().unreflect(m).asType(
                    MethodType.methodType(void.class, RenderItem.class, IBakedModel.class, int.class, ItemStack.class));
        }
        return renderModel;
    }
}
