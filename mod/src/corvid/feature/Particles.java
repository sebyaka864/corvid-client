package corvid.feature;

import corvid.Events;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.client.particle.EntityPickupFX;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.culling.ICamera;
import net.minecraft.entity.Entity;
import net.minecraft.util.AxisAlignedBB;

/**
 * Particles out of view are not drawn (Minecraft and OptiFine draw every one). The view is the frame's own frustum,
 * taken where RenderGlobal.renderEntities gets it; a particle's box is widened by 4 blocks, more than the largest
 * particle (an explosion) reaches from its place. Particles flying into the player (item pickup) are always drawn.
 */
public final class Particles {
    private static final double MARGIN = 4;
    private static Frustum camera;
    private static long cameraFrame = -1;
    public static long culled, drawn;
    /** Self-test: the box test and removeAll as Minecraft has them. */
    public static boolean classic;
    private static java.lang.reflect.Field helperField, xField, yField, zField;
    private static boolean fieldsTried;
    private static float[][] planes;
    private static double camX, camY, camZ;

    private Particles() {
    }

    /** RenderGlobal.renderEntities: this frame's view. */
    public static void camera(ICamera view) {
        camera = view instanceof Frustum ? (Frustum) view : null;
        cameraFrame = Events.renderFrames;
        planes = camera == null ? null : planes(camera);
    }

    /**
     * A beacon whose beam is out of this frame's view. Forge gives beacons a box without end, and OptiFine's loop over them
     * asks for none, so every one loaded was drawn, behind the camera too.
     */
    static boolean beamHidden(net.minecraft.util.BlockPos p) {
        Frustum view = camera;
        // Up to the world's top, where the game ends the beam.
        return view != null && cameraFrame == Events.renderFrames && !classic && !view.isBoxInFrustum(p.getX() - MARGIN, p.getY() - MARGIN,
                p.getZ() - MARGIN, p.getX() + 1 + MARGIN, p.getY() + 256 + MARGIN, p.getZ() + 1 + MARGIN);
    }

    /** EffectRenderer.renderParticles / renderLitParticles: EntityFX.renderParticle, skipped when out of view. */
    public static void render(EntityFX fx, WorldRenderer wr, Entity viewer, float partialTicks, float rx, float rz, float ryz,
            float rxy, float rxz) {
        Frustum view = camera;
        if (view != null && cameraFrame == Events.renderFrames && !(fx instanceof EntityPickupFX)) {
            AxisAlignedBB b = fx.getEntityBoundingBox();
            float[][] p = planes;
            if (p != null && !classic) {
                // A sphere around the widened box against the six planes: 6 products instead of 48, and it hides only
                // particles the box test would hide too.
                double hx = (b.maxX - b.minX) * 0.5 + MARGIN, hy = (b.maxY - b.minY) * 0.5 + MARGIN, hz = (b.maxZ - b.minZ) * 0.5 + MARGIN;
                double r = Math.sqrt(hx * hx + hy * hy + hz * hz);
                double x = (b.minX + b.maxX) * 0.5 - camX, y = (b.minY + b.maxY) * 0.5 - camY, z = (b.minZ + b.maxZ) * 0.5 - camZ;
                for (float[] q : p) {
                    if (q[0] * x + q[1] * y + q[2] * z + q[3] < -r) {
                        culled++;
                        return;
                    }
                }
            } else if (!view.isBoxInFrustum(b.minX - MARGIN, b.minY - MARGIN, b.minZ - MARGIN, b.maxX + MARGIN, b.maxY + MARGIN,
                    b.maxZ + MARGIN)) {
                culled++;
                return;
            }
        }
        drawn++;
        fx.renderParticle(wr, viewer, partialTicks, rx, rz, ryz, rxy, rxz);
    }
    /** The frustum's planes and position, when they are six unit planes as Minecraft makes them; null otherwise. */
    private static float[][] planes(Frustum view) {
        try {
            if (!fieldsTried) {
                fieldsTried = true;
                java.util.List<java.lang.reflect.Field> doubles = new java.util.ArrayList<java.lang.reflect.Field>();
                for (java.lang.reflect.Field f : Frustum.class.getDeclaredFields()) {
                    if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) {
                        continue;
                    }
                    f.setAccessible(true);
                    if (f.getType() == net.minecraft.client.renderer.culling.ClippingHelper.class) {
                        helperField = f;
                    } else if (f.getType() == double.class) {
                        doubles.add(f);
                    }
                }
                if (helperField == null || doubles.size() != 3) {
                    helperField = null;
                    return null;
                }
                xField = doubles.get(0);
                yField = doubles.get(1);
                zField = doubles.get(2);
            }
            if (helperField == null) {
                return null;
            }
            float[][] p = ((net.minecraft.client.renderer.culling.ClippingHelper) helperField.get(view)).frustum;
            if (p == null || p.length != 6) {
                return null;
            }
            for (float[] q : p) {
                float n = q[0] * q[0] + q[1] * q[1] + q[2] * q[2];
                if (Math.abs(n - 1) > 1e-3f) {
                    return null;
                }
            }
            camX = xField.getDouble(view);
            camY = yField.getDouble(view);
            camZ = zField.getDouble(view);
            return p;
        } catch (ReflectiveOperationException | RuntimeException e) {
            helperField = null;
            return null;
        }
    }

    /** EffectRenderer.updateEffectAlphaLayer: removeAll looks each dead particle up in the whole list; one pass instead. */
    public static boolean removeDead(java.util.List<?> list, java.util.Collection<?> dead) {
        if (classic || dead.size() < 8) {
            return list.removeAll(dead);
        }
        java.util.Set<Object> gone = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<Object, Boolean>());
        gone.addAll(dead);
        return list.removeIf(gone::contains);
    }
}
