package corvid.feature;

import corvid.Module;
import corvid.Setting;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.potion.Potion;

/** Fog density, color, and fog without vanilla's extra calculations; water, lava and blindness keep their own fog. */
public final class Fog extends Module {
    private final Setting overrideDensity = add(Setting.bool("override", "Override vanilla density", false).allowIf(Fog::optiFineFogOn));
    private final Setting density = add(Setting.number("density", "Density", 50, 0, 100, 1).showIf(() -> this.overrideDensity.on()));
    private final Setting color = add(Setting.colorArgb("color", "Color", 0xFFC0D8FF).opaque());
    private final Setting overrideValues = add(Setting.bool("values", "Override vanilla fog values (ignore additional vanilla fog calculations like night vision)", false));
    /** The fog color's brightness without night vision over the world's own fog brightness, from the last frame without it. */
    private float brightness = 1;

    public Fog() {
        super("fog", "Fog Customizer", "Fog density and color", false);
        category = "Visual";
    }

    /** OptiFine's Fog is Fast or Fancy (or there is no OptiFine, so fog is always on). */
    public static boolean optiFineFogOn() {
        try {
            if (fogType == null) {
                fogType = mc.gameSettings.getClass().getDeclaredField("ofFogType");
                fogType.setAccessible(true);
            }
            return fogType.getInt(mc.gameSettings) != 3;
        } catch (ReflectiveOperationException e) {
            return true;
        }
    }

    /** Looked up once: asked on every frame. */
    private static java.lang.reflect.Field fogType;

    @Override
    public void tick() {
        // Override vanilla density can only be on while OptiFine's Fog is.
        if (overrideDensity.on() && !optiFineFogOn()) {
            overrideDensity.set(0);
        }
    }

    private boolean plain() {
        return mc.thePlayer != null && !mc.thePlayer.isPotionActive(Potion.blindness)
                && !mc.thePlayer.isInsideOfMaterial(Material.water) && !mc.thePlayer.isInsideOfMaterial(Material.lava);
    }

    public void render(int fogMode, float far) {
        if (fogMode < 0 || !plain() || !overrideDensity.on() || !optiFineFogOn()) {
            return;
        }
        double t = density.get() / 100, end = far * (2 - 1.9 * t);
        GlStateManager.setFogStart((float) (end * 0.75 * (1 - t)));
        GlStateManager.setFogEnd((float) end);
    }

    /**
     * The fog as the chosen color, as bright as Minecraft's fog is this frame (r, g, b): darker at night and in rain, lifted
     * by night vision; with Override vanilla fog values night vision's lift is taken out. Null keeps Minecraft's.
     */
    public float[] colour(float r, float g, float b, float partialTicks) {
        if (!plain()) {
            return null;
        }
        // Worked out with the override off too, so the brightness without night vision is known when it is switched on.
        float[] undone = withoutNightVision(r, g, b, partialTicks), base = overrideValues.on() ? undone : null;
        float k = Math.min(1, base != null ? Math.max(base[0], Math.max(base[1], base[2])) : Math.max(r, Math.max(g, b)));
        int c = color.color();
        return new float[] {(c >> 16 & 0xFF) / 255f * k, (c >> 8 & 0xFF) / 255f * k, (c & 0xFF) / 255f * k};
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
