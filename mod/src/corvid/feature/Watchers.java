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
     * S0CPacketSpawnPlayer's metadata getter: a packet read from the network with no metadata has neither list nor
     * watcher, and vanilla's NullPointerException there left the player unspawned. Null is what the spawn handler skips.
     */
    public static java.util.List<net.minecraft.entity.DataWatcher.WatchableObject> allWatched(net.minecraft.entity.DataWatcher watcher) {
        return watcher == null ? null : watcher.getAllWatched();
    }

    /** Self-test: false reads every entry from the map, as before. */
    public static boolean arrays = true;

    /** The entry with this id if it was read before, else null. */
    public static Object byId(Object[] ids, int id) {
        return ids != null && id >= 0 && id < ids.length ? ids[id] : null;
    }

    /** Keeps the map's entry for this id (0 to 31, a DataWatcher's ids) in the array, made on first use. */
    public static Object[] remember(Object[] ids, java.util.Map<Integer, ?> map, int id) {
        if (!arrays || id < 0 || id > 31) {
            return ids;
        }
        if (ids == null) {
            ids = new Object[32];
        }
        ids[id] = map.get(id);
        return ids;
    }

    /**
     * rotateCorpse turns an entity named Dinnerbone or Grumm upside down; a mob without a custom name cannot be one, so its
     * translated type name is not looked up and stripped of colours on every frame (null skips both).
     */
    public static String corpseName(Entity entity) {
        return entity instanceof net.minecraft.entity.player.EntityPlayer || entity.hasCustomName() ? entity.getName() : null;
    }
}
