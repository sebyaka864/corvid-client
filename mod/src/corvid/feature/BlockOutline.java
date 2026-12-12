package corvid.feature;

import org.lwjgl.opengl.GL11;

import corvid.Module;
import corvid.Setting;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MovingObjectPosition;

/** The outline of the block you look at, in a colour and width of your own. */
public final class BlockOutline extends Module {
    private final Setting outline = add(Setting.bool("outlineon", "Outline", true));
    private final Setting color = add(Setting.colorArgb("color", "Outline colour", 0x99FFFFFF).showIf(() -> outline.on()));
    private final Setting width = add(Setting.number("width", "Thickness", 2, 1, 10, 0.5).showIf(() -> outline.on()));
    private final Setting fill = add(Setting.bool("fillon", "Fill", false));
    private final Setting fillColor = add(Setting.colorArgb("fillcolor", "Fill colour", 0x50FFFFFF).showIf(() -> fill.on()));
    private final Setting focused = add(Setting.bool("focused", "Focused side only", false));
    private final Setting accurate = add(Setting.bool("accurate", "Accurate block model", false));

    public BlockOutline() {
        super("outline", "Block Outline", "Outline or fill of the block you look at, in your colours", false);
    }

    /** Before 0.11: a mode (outline, fill or both) and an outline opacity apart from its colour. */
    @Override
    protected void migrate(com.google.gson.JsonObject settings) {
        if (settings.has("mode") && !settings.has("outlineon")) {
            int mode = settings.get("mode").getAsInt();
            settings.addProperty("outlineon", mode != 1 ? 1 : 0);
            settings.addProperty("fillon", mode != 0 ? 1 : 0);
        }
        settings.remove("mode");
        foldAlpha(settings, "opacity", "color");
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
        float a = (c >>> 24) / 255f;
        int f = fillColor.color();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GL11.glLineWidth((float) width.get());
        GlStateManager.disableTexture2D();
        GlStateManager.depthMask(false);
        block.setBlockBoundsBasedOnState(mc.theWorld, pos);
        double x = player.lastTickPosX + (player.posX - player.lastTickPosX) * partialTicks;
        double y = player.lastTickPosY + (player.posY - player.lastTickPosY) * partialTicks;
        double z = player.lastTickPosZ + (player.posZ - player.lastTickPosZ) * partialTicks;
        int side = focused.on() && target.sideHit != null ? target.sideHit.getIndex() : -1;
        for (AxisAlignedBB box : boxes(block, pos)) {
            box = box.expand(0.002, 0.002, 0.002).offset(-x, -y, -z);
            if (fill.on()) {
                GlStateManager.color((f >> 16 & 0xFF) / 255f, (f >> 8 & 0xFF) / 255f, (f & 0xFF) / 255f, (f >>> 24) / 255f);
                faces(box, side, GL11.GL_QUADS);
            }
            if (outline.on()) {
                GlStateManager.color(r, g, b, a);
                if (side < 0) {
                    edges(box);
                } else {
                    faces(box, side, GL11.GL_LINE_LOOP);
                }
            }
        }
        GlStateManager.color(1, 1, 1, 1);
        GlStateManager.depthMask(true);
        GlStateManager.enableTexture2D();
        GlStateManager.disableBlend();
        return true;
    }

    /** The 12 edges of the box in one draw (Minecraft's own outline takes three). */
    private static void edges(AxisAlignedBB b) {
        Tessellator t = Tessellator.getInstance();
        WorldRenderer w = t.getWorldRenderer();
        w.begin(GL11.GL_LINES, DefaultVertexFormats.POSITION);
        double[] xs = {b.minX, b.maxX}, ys = {b.minY, b.maxY}, zs = {b.minZ, b.maxZ};
        for (int i = 0; i < 2; i++) {
            for (int j = 0; j < 2; j++) {
                w.pos(xs[0], ys[i], zs[j]).endVertex();
                w.pos(xs[1], ys[i], zs[j]).endVertex();
                w.pos(xs[i], ys[0], zs[j]).endVertex();
                w.pos(xs[i], ys[1], zs[j]).endVertex();
                w.pos(xs[i], ys[j], zs[0]).endVertex();
                w.pos(xs[i], ys[j], zs[1]).endVertex();
            }
        }
        t.draw();
    }

    /** The block's shape: its selection box, or with Accurate block model its collision boxes (stairs as two steps). */
    private java.util.List<AxisAlignedBB> boxes(Block block, BlockPos pos) {
        java.util.List<AxisAlignedBB> list = new java.util.ArrayList<AxisAlignedBB>();
        if (accurate.on()) {
            AxisAlignedBB area = new AxisAlignedBB(pos, pos.add(1, 1, 1));
            block.addCollisionBoxesToList(mc.theWorld, pos, mc.theWorld.getBlockState(pos), area, list, null);
        }
        if (list.isEmpty()) {
            list.add(block.getSelectedBoundingBox(mc.theWorld, pos));
        }
        return list;
    }

    /** The box's six faces (Minecraft's EnumFacing order), or only face `side`, as quads or as line loops. */
    private static void faces(AxisAlignedBB b, int side, int glMode) {
        double[][] faces = {
            {b.minX, b.minY, b.minZ, b.maxX, b.minY, b.minZ, b.maxX, b.minY, b.maxZ, b.minX, b.minY, b.maxZ},
            {b.minX, b.maxY, b.minZ, b.minX, b.maxY, b.maxZ, b.maxX, b.maxY, b.maxZ, b.maxX, b.maxY, b.minZ},
            {b.minX, b.minY, b.minZ, b.minX, b.maxY, b.minZ, b.maxX, b.maxY, b.minZ, b.maxX, b.minY, b.minZ},
            {b.minX, b.minY, b.maxZ, b.maxX, b.minY, b.maxZ, b.maxX, b.maxY, b.maxZ, b.minX, b.maxY, b.maxZ},
            {b.minX, b.minY, b.minZ, b.minX, b.minY, b.maxZ, b.minX, b.maxY, b.maxZ, b.minX, b.maxY, b.minZ},
            {b.maxX, b.minY, b.minZ, b.maxX, b.maxY, b.minZ, b.maxX, b.maxY, b.maxZ, b.maxX, b.minY, b.maxZ}};
        Tessellator tessellator = Tessellator.getInstance();
        WorldRenderer wr = tessellator.getWorldRenderer();
        for (int i = 0; i < faces.length; i++) {
            if (side >= 0 && i != side) {
                continue;
            }
            wr.begin(glMode, DefaultVertexFormats.POSITION);
            for (int k = 0; k < 12; k += 3) {
                wr.pos(faces[i][k], faces[i][k + 1], faces[i][k + 2]).endVertex();
            }
            tessellator.draw();
        }
    }
}
