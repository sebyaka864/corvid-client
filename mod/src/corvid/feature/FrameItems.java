package corvid.feature;

import net.minecraft.entity.item.EntityItemFrame;
import net.minecraft.item.ItemStack;

/**
 * RenderItemFrame asks the frame for its item three times while drawing it, each a locked DataWatcher read. Here it is
 * read once per drawing: doRender starts with begin(), and its getDisplayedItem calls go through item().
 */
public final class FrameItems {
    private static EntityItemFrame frame;
    private static ItemStack item;
    /** Self-test: reads answered from the one before. */
    public static int reused;

    private FrameItems() {
    }

    public static void begin() {
        frame = null;
        item = null;
    }

    public static ItemStack item(EntityItemFrame f) {
        if (f == frame) {
            reused++;
            return item;
        }
        frame = f;
        item = f.getDisplayedItem();
        return item;
    }
}
