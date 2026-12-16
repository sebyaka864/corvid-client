package corvid.feature;

import corvid.Module;
import corvid.Setting;
import net.minecraft.client.renderer.GlStateManager;

/** The item in your hand (and the empty hand) bigger or smaller, and moved, in first person. */
public final class ItemSize extends Module {
    private final Setting size = add(Setting.number("size", "Size (%)", 100, 40, 160, 5));
    private final Setting x = add(Setting.number("x", "Left or right", 0, -1, 1, 0.05));
    private final Setting y = add(Setting.number("y", "Down or up", 0, -1, 1, 0.05));
    private final Setting z = add(Setting.number("z", "Nearer or farther", 0, -1, 1, 0.05));

    public ItemSize() {
        super("itemsize", "Item Size", "Size and place of the item in your hand", false);
        category = "Visual";
    }

    /** Around where Minecraft holds the item (transformFirstPersonItem), so it grows in place instead of toward the eye. */
    public void apply() {
        GlStateManager.translate(0.56 + x.get() / 2, -0.52 + y.get() / 2, -0.72 - z.get() / 2);
        float s = (float) size.get() / 100;
        GlStateManager.scale(s, s, s);
        GlStateManager.translate(-0.56, 0.52, 0.72);
    }
}
