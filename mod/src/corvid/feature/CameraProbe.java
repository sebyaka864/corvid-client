package corvid.feature;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Locale;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.tileentity.TileEntity;

import org.lwjgl.BufferUtils;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

/**
 * While the screenshot key is held: if something is right at the camera in the middle of the view (the grey strip seen
 * before Hypixel games), writes to the log what it is. Only depth is drawn, so the picture stays as it was.
 */
public final class CameraProbe {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final double NEAR = 1, AROUND = 6;
    private static final FloatBuffer depth = BufferUtils.createFloatBuffer(1);
    private static final ByteBuffer pixel = BufferUtils.createByteBuffer(4);
    private static boolean told;

    private CameraProbe() {
    }

    /** RenderWorldLastEvent. */
    public static void frame(float partialTicks) {
        int key = mc.gameSettings.keyBindScreenshot.getKeyCode();
        if (key <= 0 || !Keyboard.isKeyDown(key)) {
            told = false;
            return;
        }
        double at = told ? NEAR : middle();
        if (at < NEAR) {
            told = true;
            System.out.println("[corvid] camera probe: " + look(partialTicks, at));
        }
    }

    /** Blocks from the camera to what is drawn in the middle of the view; the near plane is at 0.05, the far one far away. */
    public static double middle() {
        depth.clear();
        GL11.glReadPixels(mc.displayWidth / 2, mc.displayHeight / 2, 1, 1, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, depth);
        return 0.05 / Math.max(1e-6, 1 - depth.get(0));
    }

    /** Draws each thing around the camera again, on its own, and names those that reach the middle of the view this close. */
    public static String look(float partialTicks, double at) {
        pixel.clear();
        GL11.glReadPixels(mc.displayWidth / 2, mc.displayHeight / 2, 1, 1, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixel);
        Entity viewer = mc.getRenderViewEntity();
        StringBuilder out = new StringBuilder(String.format(Locale.ROOT, "%.3f blocks away, colour %d %d %d, yaw %.1f pitch %.1f;", at,
                pixel.get(0) & 255, pixel.get(1) & 255, pixel.get(2) & 255, viewer.rotationYaw, viewer.rotationPitch));
        GlStateManager.colorMask(false, false, false, false);
        GlStateManager.enableDepth();
        RenderHelper.enableStandardItemLighting();
        try {
            for (Entity e : new ArrayList<Entity>(mc.theWorld.loadedEntityList)) {
                if (e == viewer || e.getDistanceToEntity(viewer) > AROUND) {
                    continue;
                }
                clear();
                mc.getRenderManager().renderEntitySimple(e, partialTicks);
                tell(out, e.getClass().getSimpleName(), e.posX - viewer.posX, e.posY - viewer.posY, e.posZ - viewer.posZ);
                if (e.isInvisible()) {
                    out.append(" invisible");
                }
                if (e instanceof EntityLivingBase) {
                    for (int i = 0; i < 5; i++) {
                        net.minecraft.item.ItemStack s = ((EntityLivingBase) e).getEquipmentInSlot(i);
                        out.append(s == null ? "" : " " + s.getUnlocalizedName());
                    }
                }
                out.append(';');
            }
            for (TileEntity t : new ArrayList<TileEntity>(mc.theWorld.loadedTileEntityList)) {
                if (viewer.getDistanceSqToCenter(t.getPos()) > AROUND * AROUND) {
                    continue;
                }
                clear();
                TileEntityRendererDispatcher.instance.renderTileEntity(t, partialTicks, -1);
                tell(out, t.getClass().getSimpleName(), t.getPos().getX() - viewer.posX, t.getPos().getY() - viewer.posY, t.getPos().getZ() - viewer.posZ);
                out.append(';');
            }
        } finally {
            RenderHelper.disableStandardItemLighting();
            GlStateManager.colorMask(true, true, true, true);
        }
        return out.toString();
    }

    private static void clear() {
        GlStateManager.depthMask(true);
        GlStateManager.clear(GL11.GL_DEPTH_BUFFER_BIT);
    }

    private static void tell(StringBuilder out, String name, double x, double y, double z) {
        double now = middle();
        out.append(String.format(Locale.ROOT, "%s %s at %.2f %.2f %.2f", now < NEAR ? String.format(Locale.ROOT, " HERE (%.3f)", now) : "", name, x, y, z));
    }
}
