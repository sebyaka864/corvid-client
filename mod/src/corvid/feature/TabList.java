package corvid.feature;

import corvid.Module;
import corvid.Setting;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;

/** The player list (Tab): smaller or larger, or moved down under a boss bar. */
public final class TabList extends Module {
    /** Lists drawn so far; the self test checks it works. */
    public static int drawn;
    private final Setting scale = add(Setting.number("scale", "Size (%)", 100, 50, 150, 5));
    private final Setting down = add(Setting.number("down", "Move down (pixels)", 0, 0, 100, 2));
    private boolean pushed;

    public TabList() {
        super("tablist", "Tab List", "Change the size of the player list or move it down", false);
        category = "Visual";
    }

    public void begin(ScaledResolution res) {
        drawn++;
        float f = (float) scale.get() / 100;
        GlStateManager.pushMatrix();
        GlStateManager.translate(res.getScaledWidth() / 2f, (float) down.get(), 0);
        GlStateManager.scale(f, f, 1);
        GlStateManager.translate(-res.getScaledWidth() / 2f, 0, 0);
        pushed = true;
    }

    public void end() {
        if (pushed) {
            pushed = false;
            GlStateManager.popMatrix();
        }
    }
}
