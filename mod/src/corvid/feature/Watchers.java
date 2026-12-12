package corvid.feature;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;

/** Entity data the renderers read for every entity on every frame. */
public final class Watchers {
    private Watchers() {
    }

    /** DataWatcher takes a read lock for every flag read; a client entity's data only changes on the client thread. */
    public static boolean lockFree(Entity owner) {
        return owner != null && owner.worldObj != null && owner.worldObj.isRemote
                && Minecraft.getMinecraft().isCallingFromMinecraftThread();
    }

    /**
     * rotateCorpse turns an entity named Dinnerbone or Grumm upside down; a mob without a custom name cannot be one, so its
     * translated type name is not looked up and stripped of colours on every frame (null skips both).
     */
    public static String corpseName(Entity entity) {
        return entity instanceof net.minecraft.entity.player.EntityPlayer || entity.hasCustomName() ? entity.getName() : null;
    }

    /**
     * The singleplayer server's view distance: the render distance, at most vanilla's 16. Every loaded chunk is saved
     * through a scan of all pending block ticks, so at OptiFine's 32+ saving takes minutes and the server falls behind
     * (blocks do not break, joining is slow).
     */
    public static int serverViewDistance(net.minecraft.client.settings.GameSettings settings) {
        return Math.min(settings.renderDistanceChunks, 16);
    }
}
