package corvid.feature;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;

/** DataWatcher takes a read lock for every flag read; a client entity's data only changes on the client thread. */
public final class Watchers {
    private Watchers() {
    }

    public static boolean lockFree(Entity owner) {
        return owner != null && owner.worldObj != null && owner.worldObj.isRemote
                && Minecraft.getMinecraft().isCallingFromMinecraftThread();
    }
}
