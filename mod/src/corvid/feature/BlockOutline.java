package corvid.feature;

import org.lwjgl.opengl.GL11;

import corvid.Module;
import corvid.Setting;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MovingObjectPosition;

/** The outline of the block you look at, in a colour and width of your own. */
public final class BlockOutline extends Module {
    private final Setting color = add(Setting.color("color", "Colour", 0));
    private final Setting opacity = add(Setting.number("opacity", "Opacity", 60, 10, 100, 5));
    private final Setting width = add(Setting.number("width", "Line width", 2, 1, 6, 0.5));
    private final Setting fill = add(Setting.bool("fill", "Fill", false));

    public BlockOutline() {
        super("outline", "Block Outline", "Colour and width of the selected block's outline", false);
    }

    /** True when it drew the outline, in place of the vanilla one. */
    public boolean draw(EntityPlayer player, MovingObjectPosition target, float partialTicks) {
        if (target == null || target.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK) {
            return false;
        }
        BlockPos pos = target.getBlockPos();
        Block block = mc.theWorld.getBlockState(pos).getBlock();
        if (block.getMaterial() == Material.air || !mc.theWorld.getWorldBorder().contains(pos)) {
            return true;
        }
        int c = color.color();
        float r = (c >> 16 & 0xFF) / 255f, g = (c >> 8 & 0xFF) / 255f, b = (c & 0xFF) / 255f;
        float a = (float) opacity.get() / 100f;
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GL11.glLineWidth((float) width.get());
        GlStateManager.disableTexture2D();
        GlStateManager.depthMask(false);
        block.setBlockBoundsBasedOnState(mc.theWorld, pos);
        double x = player.lastTickPosX + (player.posX - player.lastTickPosX) * partialTicks;
        double y = player.lastTickPosY + (player.posY - player.lastTickPosY) * partialTicks;
        double z = player.lastTickPosZ + (player.posZ - player.lastTickPosZ) * partialTicks;
        AxisAlignedBB box = block.getSelectedBoundingBox(mc.theWorld, pos).expand(0.002, 0.002, 0.002).offset(-x, -y, -z);
        GlStateManager.color(r, g, b, a);
        RenderGlobal.drawSelectionBoundingBox(box);
        if (fill.on()) {
            GlStateManager.color(r, g, b, a * 0.3f);
            fill(box);
        }
        GlStateManager.color(1, 1, 1, 1);
        GlStateManager.depthMask(true);
        GlStateManager.enableTexture2D();
        GlStateManager.disableBlend();
        return true;
    }

    private static void fill(AxisAlignedBB b) {
        Tessellator tessellator = Tessellator.getInstance();
        WorldRenderer wr = tessellator.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION);
        double[][] faces = {
            {b.minX, b.minY, b.minZ, b.maxX, b.minY, b.minZ, b.maxX, b.minY, b.maxZ, b.minX, b.minY, b.maxZ},
            {b.minX, b.maxY, b.minZ, b.minX, b.maxY, b.maxZ, b.maxX, b.maxY, b.maxZ, b.maxX, b.maxY, b.minZ},
            {b.minX, b.minY, b.minZ, b.minX, b.maxY, b.minZ, b.maxX, b.maxY, b.minZ, b.maxX, b.minY, b.minZ},
            {b.minX, b.minY, b.maxZ, b.maxX, b.minY, b.maxZ, b.maxX, b.maxY, b.maxZ, b.minX, b.maxY, b.maxZ},
            {b.minX, b.minY, b.minZ, b.minX, b.minY, b.maxZ, b.minX, b.maxY, b.maxZ, b.minX, b.maxY, b.minZ},
            {b.maxX, b.minY, b.minZ, b.maxX, b.maxY, b.minZ, b.maxX, b.maxY, b.maxZ, b.maxX, b.minY, b.maxZ}};
        for (double[] f : faces) {
            for (int i = 0; i < 12; i += 3) {
                wr.pos(f[i], f[i + 1], f[i + 2]).endVertex();
            }
        }
        tessellator.draw();
    }
}
