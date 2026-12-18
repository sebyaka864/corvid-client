package corvid.feature;

import corvid.Module;
import corvid.Setting;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.potion.Potion;

/**
 * Pushes the distance fog back, sets how thick it is or removes it, and can tint it; water, lava and blindness keep
 * their own fog.
 */
public final class Fog extends Module {
    private final Setting none = add(Setting.bool("none", "No fog at all", false));
    private final Setting overrideDensity = add(Setting.bool("override", "Override vanilla density", false).showIf(() -> !this.none.on()));
    private final Setting density = add(Setting.number("density", "Density", 50, 0, 100, 1)
            .showIf(() -> !this.none.on() && this.overrideDensity.on()));
    private final Setting distance = add(Setting.number("distance", "Fog starts at (% of render distance)", 100, 75, 200, 5)
            .showIf(() -> !this.none.on() && !this.overrideDensity.on()));
    private final Setting overrideValues = add(Setting.bool("values", "Override vanilla fog values (no night vision tint)", false));
    private final Setting tint = add(Setting.bool("tint", "Custom fog colour", false));
    private final Setting color = add(Setting.color("color", "Fog colour", 6).opaque().showIf(() -> this.tint.on()));
    /** The fog colour's brightness without night vision over the world's own fog brightness, from the last frame without it. */
    private float brightness = 1;
    private final Setting fromOptiFine = add(Setting.bool("ofmoved", "OptiFine's fog setting taken over", false).showIf(() -> false));

    public Fog() {
        super("fog", "Fog Customizer", "Fog thickness, distance and colour, or no fog at all", false);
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
        if (overrideDensity.on()) {
            double t = density.get() / 100, end = far * (2 - 1.9 * t);
            GlStateManager.setFogStart((float) (end * 0.75 * (1 - t)));
            GlStateManager.setFogEnd((float) end);
            return;
        }
        double k = distance.get() / 100;
        GlStateManager.setFogStart((float) (far * 0.75 * k));
        GlStateManager.setFogEnd((float) (far * k));
    }

    /** The fog colour as red, green, blue (0..1), or null to keep Minecraft's (r, g, b, worked out for this frame). */
    public float[] colour(float r, float g, float b, float partialTicks) {
        if (!plain()) {
            return null;
        }
        if (tint.on()) {
            int c = color.color();
            return new float[] {(c >> 16 & 0xFF) / 255f, (c >> 8 & 0xFF) / 255f, (c & 0xFF) / 255f};
        }
        return overrideValues.on() ? withoutNightVision(r, g, b, partialTicks) : null;
    }

    /**
     * Night vision scales the fog colour so its brightest part is lifted towards 1 by EntityRenderer's brightness f:
     * new max = max * (1 - f) + f. Undone exactly while f < 1; at f = 1 (most of the effect) the old max is gone, so it
     * is the world's fog brightness times the ratio seen in the last frame without night vision.
     */
    private float[] withoutNightVision(float r, float g, float b, float partialTicks) {
        float max = Math.max(r, Math.max(g, b));
        net.minecraft.util.Vec3 world = mc.theWorld.getFogColor(partialTicks);
        float worldMax = (float) Math.max(world.xCoord, Math.max(world.yCoord, world.zCoord));
        net.minecraft.potion.PotionEffect vision = mc.thePlayer.getActivePotionEffect(Potion.nightVision);
        if (vision == null) {
            if (worldMax > 0.001f) {
                brightness = max / worldMax;
            }
            return null;
        }
        int ticks = vision.getDuration();
        float f = ticks > 200 ? 1 : 0.7f + net.minecraft.util.MathHelper.sin((ticks - partialTicks) * (float) Math.PI * 0.2f) * 0.3f;
        float before = f < 0.999f ? Math.max(0, (max - f) / (1 - f)) : Math.min(1, brightness * worldMax);
        if (max <= 0.0001f) {
            return null;
        }
        float k = before / max;
        return new float[] {r * k, g * k, b * k};
    }
}
