package corvid.feature;

import corvid.Labels;
import corvid.Module;
import corvid.Render;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityTNTPrimed;

/** Seconds left above every lit TNT. */
public final class TntTimer extends Module {
    public TntTimer() {
        super("tnttimer", "TNT Timer", "Seconds until lit TNT explodes, above it", true);
        category = "Visual";
    }

    public void render(float partialTicks) {
        for (Entity e : mc.theWorld.loadedEntityList) {
            if (!(e instanceof EntityTNTPrimed) || e.getDistanceSqToEntity(mc.thePlayer) > 64 * 64) {
                continue;
            }
            float left = Math.max(0, (((EntityTNTPrimed) e).fuse - partialTicks) / 20f);
            int color = Render.mix(0xFFFF3030, 0xFF40FF40, Math.min(1, left / 4f));
            double x = e.lastTickPosX + (e.posX - e.lastTickPosX) * partialTicks;
            double y = e.lastTickPosY + (e.posY - e.lastTickPosY) * partialTicks + e.height + 0.5;
            double z = e.lastTickPosZ + (e.posZ - e.lastTickPosZ) * partialTicks;
            Labels.draw(String.format("%.1f", left), x, y, z, color, false, false);
        }
    }
}
