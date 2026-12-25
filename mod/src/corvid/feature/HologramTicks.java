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

    private static Object checkedManager, checkedWorld;
    private static boolean plain;

    /**
     * RendererLivingEntity.doRender: an invisible armour stand that wears and holds nothing shows only its name, yet its
     * body was posed, its layers gone through and a dozen matrix calls made.
     */
    static boolean onlyName(Entity e) {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
        if (!enabled || e.getClass() != EntityArmorStand.class || !e.isInvisible() || e.isBurning() || mc.thePlayer == null
                || !e.isInvisibleToPlayer(mc.thePlayer)) {
            return false;
        }
        for (int slot = 0; slot < 5; slot++) {
            if (((EntityArmorStand) e).getEquipmentInSlot(slot) != null) {
                return false;
            }
        }
        if (checkedManager != mc.getRenderManager() || checkedWorld != mc.theWorld) {
            checkedManager = mc.getRenderManager();
            checkedWorld = mc.theWorld;
            plain = plain(mc.getRenderManager().getEntityRenderObject(e));
        }
        return plain && OptiFineCalls.livingUnheard();
    }

    /** The game's own renderer with only its own layers: a mod's could draw something for a stand that wears nothing. */
    private static boolean plain(Object renderer) {
        if (renderer == null || renderer.getClass() != net.minecraft.client.renderer.entity.ArmorStandRenderer.class) {
            return false;
        }
        try {
            java.lang.reflect.Field f;
            try {
                f = net.minecraft.client.renderer.entity.RendererLivingEntity.class.getDeclaredField("field_177097_h");
            } catch (NoSuchFieldException e) {
                f = net.minecraft.client.renderer.entity.RendererLivingEntity.class.getDeclaredField("layerRenderers");
            }
            f.setAccessible(true);
            for (Object layer : (java.util.List<?>) f.get(renderer)) {
                if (!layer.getClass().getName().startsWith("net.minecraft.client.renderer.entity.")) {
                    return false;
                }
            }
            return true;
        } catch (ReflectiveOperationException | RuntimeException t) {
            System.out.println("[corvid] holograms drawn as before: " + t);
            return false;
        }
    }
}
