package corvid.feature;

import java.util.Arrays;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.entity.Entity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

/**
 * Forge's LayerArmorBase.getArmorResource builds each armour piece's texture name with String.format on every frame. For
 * armour whose item keeps Item's getArmorTexture the answer depends only on material, layer and overlay, so the whole
 * result is kept per material; other armour still goes through format.
 */
public final class ArmorTextures {
    private static final Map<String, Map<List<Object>, String>> names = new IdentityHashMap<String, Map<List<Object>, String>>();
    public static int reused;
    /** Self-test: the FPS without the kept results. */
    public static boolean off;

    private ArmorTextures() {
    }

    public static synchronized String format(String pattern, Object[] args) {
        Map<List<Object>, String> byArgs = names.get(pattern);
        if (byArgs == null) {
            names.put(pattern, byArgs = new HashMap<List<Object>, String>());
        }
        String name = byArgs.get(Arrays.asList(args));
        if (name != null) {
            reused++;
            return name;
        }
        if (byArgs.size() > 512) {
            byArgs.clear();
        }
        name = String.format(pattern, args);
        byArgs.put(Arrays.asList(args.clone()), name);
        return name;
    }

    private static final Map<ItemArmor.ArmorMaterial, ResourceLocation[]> CACHE = new IdentityHashMap<>();
    private static final Map<Class<?>, Boolean> PLAIN = new IdentityHashMap<>();

    /** getArmorResource, first: the texture it returned before, or null to work it out. */
    public static ResourceLocation cached(ItemStack stack, int slot, String type) {
        int i = off ? -1 : index(stack, slot, type);
        if (i < 0) {
            return null;
        }
        ResourceLocation[] row = CACHE.get(((ItemArmor) stack.getItem()).getArmorMaterial());
        if (row == null || row[i] == null) {
            return null;
        }
        reused++;
        return row[i];
    }

    /** getArmorResource, before it returns. */
    public static void store(ResourceLocation result, ItemStack stack, int slot, String type) {
        int i = index(stack, slot, type);
        if (i >= 0 && result != null) {
            CACHE.computeIfAbsent(((ItemArmor) stack.getItem()).getArmorMaterial(), k -> new ResourceLocation[4])[i] = result;
        }
    }

    private static int index(ItemStack stack, int slot, String type) {
        if (stack == null || !(stack.getItem() instanceof ItemArmor) || type != null && !type.equals("overlay")) {
            return -1;
        }
        Class<?> c = stack.getItem().getClass();
        Boolean plain = PLAIN.get(c);
        if (plain == null) {
            try {
                plain = c.getMethod("getArmorTexture", ItemStack.class, Entity.class, int.class, String.class).getDeclaringClass() == Item.class;
            } catch (NoSuchMethodException | RuntimeException | LinkageError e) {
                plain = false;
            }
            PLAIN.put(c, plain);
        }
        return plain ? (slot == 2 ? 1 : 0) + (type == null ? 0 : 2) : -1;
    }
}
