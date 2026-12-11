package corvid;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.entity.RenderManager;

/** Text in the world that faces the camera, like a name tag; for RenderWorldLastEvent. */
public final class Labels {
    private Labels() {
    }

    /**
     * `fixedSize` keeps the label the same size on screen at any distance (waypoints); otherwise it shrinks like a name
     * tag. `throughWalls` draws it over blocks.
     */
    public static void draw(String text, double x, double y, double z, int color, boolean fixedSize, boolean throughWalls) {
        Minecraft mc = Minecraft.getMinecraft();
        RenderManager rm = mc.getRenderManager();
        FontRenderer font = mc.fontRendererObj;
        double dx = x - rm.viewerPosX, dy = y - rm.viewerPosY, dz = z - rm.viewerPosZ;
        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        float scale = 0.026f;
        if (fixedSize) {
            double max = 0.8 * mc.gameSettings.renderDistanceChunks * 16;
            if (dist > max) {
                double k = max / dist;
                dx *= k;
                dy *= k;
                dz *= k;
                dist = max;
            }
            scale = (float) (0.0028 * Math.max(dist, 6));
        }
        GlStateManager.pushMatrix();
        GlStateManager.translate(dx, dy, dz);
        GlStateManager.rotate(-rm.playerViewY, 0, 1, 0);
        GlStateManager.rotate(rm.playerViewX * (mc.gameSettings.thirdPersonView == 2 ? -1 : 1), 1, 0, 0);
        GlStateManager.scale(-scale, -scale, scale);
        GlStateManager.disableLighting();
        GlStateManager.depthMask(false);
        if (throughWalls) {
            GlStateManager.disableDepth();
        }
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        int half = font.getStringWidth(text) / 2;
        Gui.drawRect(-half - 3, -3, half + 3, 10, 0x70000000);
        Gui.drawRect(-half - 3, 9, half + 3, 10, color);
        font.drawString(text, -half, 0, color);
        GlStateManager.enableDepth();
        GlStateManager.depthMask(true);
        GlStateManager.disableBlend();
        GlStateManager.color(1, 1, 1, 1);
        GlStateManager.popMatrix();
    }
}
