package corvid.feature;

import org.lwjgl.opengl.GL11;

import corvid.Events;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;

/**
 * Batched Name Tags: Render.renderLivingLabel draws each name tag (holograms, players' names, the score under them)
 * with its own background and two passes of text, a handful of draw calls and state changes per tag. Here the same
 * quads, turned to face the camera on the CPU, are collected and drawn when RenderGlobal.renderEntities ends: all
 * backgrounds, all see-through text, then all solid text, three draws in all. Only text the Custom Font draws
 * entirely is collected (its letters come through HdFont); anything else, sneaking players' tags (vanilla draws those
 * elsewhere) and shaders stay vanilla.
 */
public final class NameTags {
    private static final Tessellator BACK = new Tessellator(0x20000), SEE = new Tessellator(0x100000), SOLID = new Tessellator(0x100000);
    private static final Minecraft mc = Minecraft.getMinecraft();
    /** Where HdFont puts the letters it is asked for, while a tag's text is collected. */
    static WorldRenderer target;
    private static boolean collecting;
    private static long frame;
    private static double ox, oy, oz, ux, uy, uz, vx, vy, vz;
    private static java.lang.invoke.MethodHandle isShaders;
    private static boolean shadersLooked;
    /** Tags in the last batch, for the self-test. */
    public static int lastTags;
    private static int tags;

    private NameTags() {
    }

    /** Render.renderLivingLabel: true when the tag was collected (or is too far to draw), false to let vanilla draw it. */
    public static boolean label(Entity entity, String text, double x, double y, double z, int maxDistance) {
        RenderManager rm = mc.getRenderManager();
        if (rm.livingPlayer == null || shaders() || !HdFont.covers(text)) {
            return false;
        }
        if (entity.getDistanceSqToEntity(rm.livingPlayer) > maxDistance * maxDistance) {
            return true;
        }
        if (collecting && frame != Events.renderFrames) {
            // Collected outside renderEntities last frame and never drawn.
            stop();
        }
        if (!collecting) {
            BACK.getWorldRenderer().begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
            SEE.getWorldRenderer().begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
            SOLID.getWorldRenderer().begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
            collecting = true;
            frame = Events.renderFrames;
            tags = 0;
        }
        tags++;
        // Vanilla's translate, rotate by the view and scale by -1/60 * 1.6, worked out once for the tag's plane.
        float scale = 0.016666668f * 1.6f;
        double yaw = Math.toRadians(-rm.playerViewY), pitch = Math.toRadians(rm.playerViewX);
        ox = x;
        oy = y + entity.height + 0.5;
        oz = z;
        ux = -scale * Math.cos(yaw);
        uy = 0;
        uz = scale * Math.sin(yaw);
        vx = -scale * Math.sin(pitch) * Math.sin(yaw);
        vy = -scale * Math.cos(pitch);
        vz = -scale * Math.sin(pitch) * Math.cos(yaw);
        FontRenderer fr = mc.fontRendererObj;
        int shift = text.equals("deadmau5") ? -10 : 0;
        int half = fr.getStringWidth(text) / 2;
        WorldRenderer back = BACK.getWorldRenderer();
        vertex(back, -half - 1, -1 + shift).color(0, 0, 0, 0.25f).endVertex();
        vertex(back, -half - 1, 8 + shift).color(0, 0, 0, 0.25f).endVertex();
        vertex(back, half + 1, 8 + shift).color(0, 0, 0, 0.25f).endVertex();
        vertex(back, half + 1, -1 + shift).color(0, 0, 0, 0.25f).endVertex();
        try {
            target = SEE.getWorldRenderer();
            fr.drawString(text, -half, shift, 553648127);
            target = SOLID.getWorldRenderer();
            fr.drawString(text, -half, shift, -1);
        } finally {
            target = null;
        }
        GlStateManager.color(1, 1, 1, 1);
        return true;
    }

    /** HdFont.draw while collecting: one letter's quad, in font units on the tag. */
    static void letter(float left, float top, float side, float skew, float u, float v, float t, int color) {
        int r = color >> 16 & 0xFF, g = color >> 8 & 0xFF, b = color & 0xFF, a = color >>> 24;
        WorldRenderer w = target;
        vertex(w, left + skew, top).tex(u, v).color(r, g, b, a).endVertex();
        vertex(w, left - skew, top + side).tex(u, v + t).color(r, g, b, a).endVertex();
        vertex(w, left + side - skew, top + side).tex(u + t, v + t).color(r, g, b, a).endVertex();
        vertex(w, left + side + skew, top).tex(u + t, v).color(r, g, b, a).endVertex();
    }

    private static WorldRenderer vertex(WorldRenderer w, double a, double b) {
        return w.pos(ox + a * ux + b * vx, oy + a * uy + b * vy, oz + a * uz + b * vz);
    }

    /** Time spent drawing entities (RenderGlobal.renderEntities, tags included), for the self-test. */
    public static long entityNanos, entityFrames;
    private static long entitiesStarted;

    public static void entitiesStart() {
        entitiesStarted = System.nanoTime();
    }

    /** RenderGlobal.renderEntities, before it returns: draws what was collected, as vanilla's tags would have been. */
    public static void flush() {
        try {
            draw();
        } finally {
            entityNanos += System.nanoTime() - entitiesStarted;
            entityFrames++;
        }
    }

    private static void draw() {
        if (!collecting) {
            return;
        }
        collecting = false;
        lastTags = tags;
        boolean lighting = GL11.glIsEnabled(GL11.GL_LIGHTING), blend = GL11.glIsEnabled(GL11.GL_BLEND), depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        GlStateManager.depthMask(false);
        GlStateManager.disableDepth();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.disableTexture2D();
        BACK.draw();
        GlStateManager.enableTexture2D();
        GlStateManager.alphaFunc(GL11.GL_GREATER, 0.004f);
        HdFont.bindTexture();
        SEE.draw();
        GlStateManager.enableDepth();
        GlStateManager.depthMask(true);
        SOLID.draw();
        GlStateManager.alphaFunc(GL11.GL_GREATER, 0.1f);
        GlStateManager.enableCull();
        GlStateManager.color(1, 1, 1, 1);
        if (!depth) {
            GlStateManager.disableDepth();
        }
        if (!blend) {
            GlStateManager.disableBlend();
        }
        if (lighting) {
            GlStateManager.enableLighting();
        }
    }

    private static void stop() {
        BACK.getWorldRenderer().finishDrawing();
        SEE.getWorldRenderer().finishDrawing();
        SOLID.getWorldRenderer().finishDrawing();
        collecting = false;
    }

    /** OptiFine's shaders draw tags in their own passes: those stay vanilla. */
    private static boolean shaders() {
        if (!shadersLooked) {
            shadersLooked = true;
            try {
                isShaders = java.lang.invoke.MethodHandles.publicLookup().findStatic(Class.forName("Config"), "isShaders",
                        java.lang.invoke.MethodType.methodType(boolean.class));
            } catch (ReflectiveOperationException | RuntimeException e) {
                isShaders = null;
            }
        }
        try {
            return isShaders != null && (boolean) isShaders.invokeExact();
        } catch (Throwable e) {
            return true;
        }
    }
}
