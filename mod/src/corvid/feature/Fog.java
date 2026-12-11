package corvid.feature;

import corvid.Module;
import corvid.Setting;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.potion.Potion;

/** Pushes the distance fog back (or removes it) and can tint it; water, lava and blindness keep their own fog. */
public final class Fog extends Module {
    private final Setting distance = add(Setting.number("distance", "Fog starts at (% of render distance)", 100, 75, 200, 5));
    private final Setting none = add(Setting.bool("none", "No fog at all", false));
    private final Setting tint = add(Setting.bool("tint", "Custom fog colour", false));
    private final Setting color = add(Setting.color("color", "Fog colour", 6));

    public Fog() {
        super("fog", "Fog", "Less or no distance fog, optionally in your colour", false);
        category = "Visual";
    }

    private boolean plain() {
        return mc.thePlayer != null && !mc.thePlayer.isPotionActive(Potion.blindness)
                && !mc.thePlayer.isInsideOfMaterial(Material.water) && !mc.thePlayer.isInsideOfMaterial(Material.lava);
    }

    public void render(int fogMode, float far) {
        if (fogMode < 0 || !plain()) {
            return;
        }
        if (none.on()) {
            GlStateManager.setFogStart(far * 50);
            GlStateManager.setFogEnd(far * 60);
            return;
        }
        double k = distance.get() / 100;
        GlStateManager.setFogStart((float) (far * 0.75 * k));
        GlStateManager.setFogEnd((float) (far * k));
    }

    /** The fog colour as red, green, blue (0..1), or null to keep Minecraft's. */
    public float[] colour() {
        if (!tint.on() || !plain()) {
            return null;
        }
        int c = color.color();
        return new float[] {(c >> 16 & 0xFF) / 255f, (c >> 8 & 0xFF) / 255f, (c & 0xFF) / 255f};
    }
}
