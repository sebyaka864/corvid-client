package corvid.feature;

import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityArmorStand;

/**
 * Servers build holograms and lobby decorations from invisible armour stands, often hundreds of them. On the client
 * each one checked every tick for water, lava and being inside a block, every check a scan of the blocks around it. For
 * an invisible armour stand on the client none of them shows: splashes and flames are not drawn for it, the server sends
 * when it burns, and damage from a wall is the server's. Visible ones and every other entity are checked as before.
 */
public final class HologramTicks {
    /** Self-test: false checks every entity, as before. */
    public static boolean enabled = true;
    public static long skipped;

    private HologramTicks() {
    }

    private static boolean skip(Entity e) {
        return enabled && e.getClass() == EntityArmorStand.class && e.worldObj != null && e.worldObj.isRemote && e.isInvisible();
    }

    public static boolean water(Entity e) {
        if (skip(e)) {
            skipped++;
            return e.isInWater();
        }
        return e.handleWaterMovement();
    }

    public static boolean lava(Entity e) {
        if (skip(e)) {
            skipped++;
            return false;
        }
        return e.isInLava();
    }

    public static boolean inWall(Entity e) {
        if (skip(e)) {
            skipped++;
            return false;
        }
        return e.isEntityInsideOpaqueBlock();
    }
}
