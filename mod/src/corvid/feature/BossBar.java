package corvid.feature;

import corvid.Module;
import corvid.Setting;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;

/** The boss bar at the top of the screen: hide it, make it smaller or move it down. */
public final class BossBar extends Module {
    private final Setting glass = addGlass();
    private final Setting hide = add(Setting.bool("hide", "Hide the boss bar", false));
    private final Setting scale = add(Setting.number("scale", "Size (%)", 100, 50, 150, 5));
    private final Setting down = add(Setting.number("down", "Move down (pixels)", 0, 0, 100, 2));
    private boolean pushed;

    public BossBar() {
        super("bossbar", "Boss Bar", "Hide, resize or move the boss bar (servers use it for messages)", false);
        category = "Visual";
    }

    /** Before the bar is drawn: true to skip it. */
    public boolean begin(ScaledResolution res) {
        if (hide.on()) {
            return true;
        }
        float f = (float) scale.get() / 100;
        middle = res.getScaledWidth() / 2;
        showing = net.minecraft.entity.boss.BossStatus.bossName != null && net.minecraft.entity.boss.BossStatus.statusBarTime > 0;
        GlStateManager.pushMatrix();
        GlStateManager.translate(res.getScaledWidth() / 2f, (float) down.get() - (1 - Animations.appearing("bossbar", 240)) * 24, 0);
        GlStateManager.scale(f, f, 1);
        GlStateManager.translate(-res.getScaledWidth() / 2f, 0, 0);
        pushed = true;
        return false;
    }

    private int middle;
    private boolean showing;

    public void end() {
        if (pushed && showing && glassy()) {
            // Liquid Glass's light over the bar, as a capsule around it.
            corvid.Modules.theme.glassTinted(middle - 93, 10, middle + 93, 19, 0x30000000);
        }
        if (pushed) {
            pushed = false;
            GlStateManager.popMatrix();
        }
    }
}
