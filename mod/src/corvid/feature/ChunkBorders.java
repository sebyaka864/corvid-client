package corvid.feature;

import org.lwjgl.opengl.GL11;

import corvid.Module;
import corvid.Setting;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.MathHelper;

/** Lines on the edges of the chunk you stand in, and the corners of the chunks around it. */
public final class ChunkBorders extends Module {
    private final Setting color = add(Setting.colorArgb("color", "Corner colour", 0xFFFF2640));
    private final Setting grid = add(Setting.bool("grid", "Grid on the chunk's sides", true));
    private final Setting gridColor = add(Setting.colorArgb("gridcolor", "Grid colour", 0x66FFFF55).showIf(() -> grid.on()));
    private final Setting around = add(Setting.bool("around", "Corners of the chunks around", true));
    /** Lines drawn in the last frame, for the self-test. */
    public static int lines;

    public ChunkBorders() {
        super("chunkborders", "Chunk Borders", "Lines on chunk edges; its key (Controls, Corvid) switches it", false);
        category = "Visual";
    }

    public void render() {
        RenderManager rm = mc.getRenderManager();
        double vx = rm.viewerPosX, vy = rm.viewerPosY, vz = rm.viewerPosZ;
        int x0 = MathHelper.floor_double(vx) >> 4 << 4, z0 = MathHelper.floor_double(vz) >> 4 << 4;
        int eye = MathHelper.floor_double(vy);
        WorldRenderer w = Tessellator.getInstance().getWorldRenderer();
        GlStateManager.disableTexture2D();
        GlStateManager.disableLighting();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.depthMask(false);
        GL11.glLineWidth(2);
        lines = 0;
        try {
            w.begin(GL11.GL_LINES, DefaultVertexFormats.POSITION_COLOR);
            if (around.on()) {
                for (int dx = -16; dx <= 32; dx += 16) {
                    for (int dz = -16; dz <= 32; dz += 16) {
                        if ((dx == 0 || dx == 16) && (dz == 0 || dz == 16)) {
                            continue;
                        }
                        line(w, x0 + dx - vx, -vy, z0 + dz - vz, x0 + dx - vx, 256 - vy, z0 + dz - vz, 0x80FFFFFF);
                    }
                }
            }
            for (int dx = 0; dx <= 16; dx += 16) {
                for (int dz = 0; dz <= 16; dz += 16) {
                    line(w, x0 + dx - vx, -vy, z0 + dz - vz, x0 + dx - vx, 256 - vy, z0 + dz - vz, color.color());
                }
            }
            if (grid.on()) {
                int g = gridColor.color(), low = Math.max(0, eye - 32 & ~1), high = Math.min(256, eye + 32);
                double ax = x0 - vx, az = z0 - vz, bx = ax + 16, bz = az + 16;
                for (int y = low; y <= high; y += 2) {
                    double ry = y - vy;
                    line(w, ax, ry, az, bx, ry, az, g);
                    line(w, bx, ry, az, bx, ry, bz, g);
                    line(w, bx, ry, bz, ax, ry, bz, g);
                    line(w, ax, ry, bz, ax, ry, az, g);
                }
                for (int i = 2; i < 16; i += 2) {
                    line(w, ax + i, low - vy, az, ax + i, high - vy, az, g);
                    line(w, ax + i, low - vy, bz, ax + i, high - vy, bz, g);
                    line(w, ax, low - vy, az + i, ax, high - vy, az + i, g);
                    line(w, bx, low - vy, az + i, bx, high - vy, az + i, g);
                }
            }
            Tessellator.getInstance().draw();
        } finally {
            GL11.glLineWidth(1);
            GlStateManager.depthMask(true);
            GlStateManager.disableBlend();
            GlStateManager.enableLighting();
            GlStateManager.enableTexture2D();
        }
    }

    private static void line(WorldRenderer w, double x1, double y1, double z1, double x2, double y2, double z2, int argb) {
        int r = argb >> 16 & 0xFF, g = argb >> 8 & 0xFF, b = argb & 0xFF, a = argb >>> 24;
        w.pos(x1, y1, z1).color(r, g, b, a).endVertex();
        w.pos(x2, y2, z2).color(r, g, b, a).endVertex();
        lines++;
    }
}
