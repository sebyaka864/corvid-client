package corvid.feature;

import java.lang.ref.WeakReference;
import java.util.IdentityHashMap;

import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

/**
 * OptiFine's Custom Items (a resource pack's CIT rules): which rule an item matches is worked out for every armour
 * piece and held item of every player, on every frame, by comparing its NBT with each rule. That was 16% of the frame
 * on a server. Here the answer is kept per item per tick (see corvid.core.ScreenTransformer#customItems); a changed
 * item shows from the next tick, and reloading resources starts over.
 */
public final class CustomItemCache {
    /** What {@link #get} answers when the item's rule is not known yet: OptiFine then looks and calls {@link #put}. */
    public static final Object MISS = new Object();
    private static final IdentityHashMap<ItemStack, Object[]> CACHE = new IdentityHashMap<ItemStack, Object[]>();
    private static final Object NONE = new Object();
    private static long time = Long.MIN_VALUE;
    private static WeakReference<World> world = new WeakReference<World>(null);
    public static long reused;

    private CustomItemCache() {
    }

    public static void clear() {
        CACHE.clear();
    }

    /** The rule CustomItems.getCustomItemProperties(stack, type) gave this tick, null for none, or MISS. */
    public static Object get(ItemStack stack, int type) {
        Minecraft mc = Minecraft.getMinecraft();
        World w = mc.theWorld;
        if (stack == null || w == null || type < 0 || type > 3 || !mc.isCallingFromMinecraftThread()) {
            return MISS;
        }
        long now = w.getTotalWorldTime();
        if (now != time || world.get() != w) {
            time = now;
            if (world.get() != w) {
                world = new WeakReference<World>(w);
            }
            CACHE.clear();
            return MISS;
        }
        Object[] found = CACHE.get(stack);
        Object p = found == null ? null : found[type];
        if (p == null) {
            return MISS;
        }
        reused++;
        return p == NONE ? null : p;
    }

    public static void put(ItemStack stack, int type, Object rule) {
        Minecraft mc = Minecraft.getMinecraft();
        if (stack == null || mc.theWorld == null || type < 0 || type > 3 || !mc.isCallingFromMinecraftThread()) {
            return;
        }
        Object[] found = CACHE.get(stack);
        if (found == null) {
            found = new Object[4];
            CACHE.put(stack, found);
        }
        found[type] = rule == null ? NONE : rule;
    }
}
