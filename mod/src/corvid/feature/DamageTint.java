package corvid.feature;

import corvid.Module;
import corvid.Render;
import corvid.Setting;

/** Red screen edges when your health is low, stronger the lower it gets. */
public final class DamageTint extends Module {
    private final Setting below = add(Setting.number("below", "Starts below (% health)", 50, 10, 100, 5));
    private final Setting strength = add(Setting.number("strength", "Strength (%)", 70, 10, 100, 5));

    public DamageTint() {
        super("damagetint", "Damage Tint", "Red screen edges when your health is low", false);
        category = "Visual";
    }

    public void draw(int w, int h) {
        if (mc.thePlayer == null || mc.thePlayer.capabilities.isCreativeMode) {
            return;
        }
        float health = mc.thePlayer.getHealth() / mc.thePlayer.getMaxHealth();
        float start = (float) below.get() / 100;
        if (health >= start) {
            return;
        }
        float f = (1 - health / start) * (float) strength.get() / 100;
        int red = Render.withAlpha(0xFF1010, Math.round(200 * f)), clear = 0x00FF1010;
        int edge = Math.max(24, Math.min(w, h) / 4);
        Render.gradient(0, 0, w, edge, red, clear);
        Render.gradient(0, h - edge, w, h, clear, red);
        Render.gradientH(0, 0, edge, h, red, clear);
        Render.gradientH(w - edge, 0, w, h, clear, red);
    }
}
