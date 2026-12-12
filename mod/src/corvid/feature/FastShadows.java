package corvid.feature;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;

import org.lwjgl.opengl.GL11;

import corvid.Events;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;

/**
 * Batched Entity Shadows: Render.renderShadow draws each entity's shadow with its own draw call, which with a crowd
 * of mobs is a large part of the frame. The same quads (vanilla's projection onto each block, texture, fade and
 * brightness) are collected here and drawn at once when RenderGlobal.renderEntities ends, right where vanilla's last
 * shadow would have been drawn.
 */
public final class FastShadows {
    private static final ResourceLocation SHADOW = new ResourceLocation("textures/misc/shadow.png");
    private static final Tessellator BATCH = new Tessellator(0x80000);
    private static final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
    private static MethodHandle shadowSize;
    private static boolean failed, collecting;
    private static long frame;
    /** Shadow squares in the last batch, for the self-test. */
    public static int lastQuads;

    private FastShadows() {
    }

    /** False when it cannot collect (the field is unreadable), so vanilla draws the shadow itself. */
    public static boolean draw(Render<?> render, Entity e, double x, double y, double z, float alpha, float partialTicks) {
        float size = size(render);
        if (size < 0) {
            return false;
        }
        if (e instanceof EntityLiving) {
            EntityLiving living = (EntityLiving) e;
            size *= living.getRenderSizeModifier();
            if (living.isChild()) {
                size *= 0.5f;
            }
        }
        WorldRenderer wr = BATCH.getWorldRenderer();
        if (collecting && frame != Events.renderFrames) {
            // Shadows collected outside renderEntities last frame were never drawn; their positions are stale now.
            wr.finishDrawing();
            collecting = false;
        }
        if (!collecting) {
            wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
            collecting = true;
            frame = Events.renderFrames;
        }
        World world = Minecraft.getMinecraft().theWorld;
        double ex = e.lastTickPosX + (e.posX - e.lastTickPosX) * partialTicks;
        double ey = e.lastTickPosY + (e.posY - e.lastTickPosY) * partialTicks;
        double ez = e.lastTickPosZ + (e.posZ - e.lastTickPosZ) * partialTicks;
        double ox = x - ex, oy = y - ey, oz = z - ez;
        int x0 = MathHelper.floor_double(ex - size), x1 = MathHelper.floor_double(ex + size);
        int y0 = MathHelper.floor_double(ey - size), y1 = MathHelper.floor_double(ey);
        int z0 = MathHelper.floor_double(ez - size), z1 = MathHelper.floor_double(ez + size);
        for (int bx = x0; bx <= x1; bx++) {
            for (int by = y0; by <= y1; by++) {
                for (int bz = z0; bz <= z1; bz++) {
                    Block block = world.getBlockState(pos.set(bx, by - 1, bz)).getBlock();
                    if (block.getRenderType() == -1 || !block.isFullCube() || world.getLightFromNeighbors(pos.set(bx, by, bz)) <= 3) {
                        continue;
                    }
                    double a = (alpha - (y - (by + oy)) / 2.0) * 0.5 * world.getLightBrightness(pos);
                    if (a < 0) {
                        continue;
                    }
                    float fade = (float) Math.min(a, 1);
                    double left = bx + block.getBlockBoundsMinX() + ox, right = bx + block.getBlockBoundsMaxX() + ox;
                    double h = by + block.getBlockBoundsMinY() + oy + 0.015625;
                    double front = bz + block.getBlockBoundsMinZ() + oz, back = bz + block.getBlockBoundsMaxZ() + oz;
                    float u0 = (float) ((x - left) / 2.0 / size + 0.5), u1 = (float) ((x - right) / 2.0 / size + 0.5);
                    float v0 = (float) ((z - front) / 2.0 / size + 0.5), v1 = (float) ((z - back) / 2.0 / size + 0.5);
                    wr.pos(left, h, front).tex(u0, v0).color(1, 1, 1, fade).endVertex();
                    wr.pos(left, h, back).tex(u0, v1).color(1, 1, 1, fade).endVertex();
                    wr.pos(right, h, back).tex(u1, v1).color(1, 1, 1, fade).endVertex();
                    wr.pos(right, h, front).tex(u1, v0).color(1, 1, 1, fade).endVertex();
                }
            }
        }
        return true;
    }

    /** RenderGlobal.renderEntities, before it returns: every shadow collected, in one draw. */
    public static void flush() {
        if (!collecting) {
            return;
        }
        collecting = false;
        lastQuads = BATCH.getWorldRenderer().getVertexCount() / 4;
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        Minecraft.getMinecraft().getTextureManager().bindTexture(SHADOW);
        GlStateManager.depthMask(false);
        BATCH.draw();
        GlStateManager.color(1, 1, 1, 1);
        GlStateManager.disableBlend();
        GlStateManager.depthMask(true);
    }

    /** Render.shadowSize; -1 if unreadable. */
    private static float size(Render<?> render) {
        if (failed) {
            return -1;
        }
        try {
            if (shadowSize == null) {
                Field f;
                try {
                    f = Render.class.getDeclaredField("field_76989_e");
                } catch (NoSuchFieldException ex) {
                    f = Render.class.getDeclaredField("shadowSize");
                }
                f.setAccessible(true);
                shadowSize = MethodHandles.lookup().unreflectGetter(f).asType(MethodType.methodType(float.class, Object.class));
            }
            return (float) shadowSize.invokeExact((Object) render);
        } catch (Throwable ex) {
            System.out.println("[corvid] Batched Entity Shadows off: " + ex);
            failed = true;
            return -1;
        }
    }
}
