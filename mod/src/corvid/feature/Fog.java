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
    private final Setting fromOptiFine = add(Setting.bool("ofmoved", "OptiFine's fog setting taken over", false).showIf(() -> false));

    public Fog() {
        super("fog", "Fog", "Less or no distance fog, optionally in your colour", false);
        category = "Visual";
    }

    /**
     * OptiFine's fog type, which this module now stands for (its Fog and Fog Start are out of the video settings): 3 (off)
     * with No fog at all, else 2 (fancy, the fog this module moves). Once, OptiFine's own Off becomes No fog at all here.
     */
    public int optiFineFog(int current) {
        if (!fromOptiFine.on()) {
            fromOptiFine.set(1);
            if (current == 3) {
                none.set(1);
                setEnabled(true);
            }
        }
        return enabled() && none.on() ? 3 : 2;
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
