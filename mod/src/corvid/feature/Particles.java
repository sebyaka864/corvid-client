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

    private Particles() {
    }

    /** RenderGlobal.renderEntities: this frame's view. */
    public static void camera(ICamera view) {
        camera = view instanceof Frustum ? (Frustum) view : null;
        cameraFrame = Events.renderFrames;
    }

    /** EffectRenderer.renderParticles / renderLitParticles: EntityFX.renderParticle, skipped when out of view. */
    public static void render(EntityFX fx, WorldRenderer wr, Entity viewer, float partialTicks, float rx, float rz, float ryz,
            float rxy, float rxz) {
        Frustum view = camera;
        if (view != null && cameraFrame == Events.renderFrames && !(fx instanceof EntityPickupFX)) {
            AxisAlignedBB b = fx.getEntityBoundingBox();
            if (!view.isBoxInFrustum(b.minX - MARGIN, b.minY - MARGIN, b.minZ - MARGIN, b.maxX + MARGIN, b.maxY + MARGIN,
                    b.maxZ + MARGIN)) {
                culled++;
                return;
            }
        }
        drawn++;
        fx.renderParticle(wr, viewer, partialTicks, rx, rz, ryz, rxy, rxz);
    }
}
