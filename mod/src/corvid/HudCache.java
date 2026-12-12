package corvid;

import org.lwjgl.opengl.GL11;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.shader.Framebuffer;

/**
 * GUI Pre Render: the HUD modules are drawn into a picture a set number of times a second, and every frame only the
 * picture is drawn. Text and items cost far more than one textured square, so at high frame rates this gives frames
 * back; values on the HUD then change at the refresh rate instead of every frame.
 */
public final class HudCache {
    private static Framebuffer buffer;
    private static long drawnAt;

    private HudCache() {
    }

    /**
     * True while the HUD is drawn into the picture. GlStateManager's blend functions then keep alpha adding up (see
     * ScreenTransformer), so the picture holds colours multiplied by their alpha whatever the HUD code asks for.
     */
    public static boolean capturing;

    /** Draws the HUD through the picture; false if it cannot (no framebuffers), so the caller draws it directly. */
    public static boolean draw(Runnable hud, double refreshRate) {
        return draw(hud, refreshRate, null);
    }

    /** As above; `under` is drawn every frame straight to the screen, before the picture. */
    public static boolean draw(Runnable hud, double refreshRate, Runnable under) {
        Minecraft mc = Minecraft.getMinecraft();
        if (capturing) {
            // Inside the whole-HUD picture already (Corvid's modules are drawn during the vanilla overlay).
            hud.run();
            return true;
        }
        if (!OpenGlHelper.isFramebufferEnabled()) {
            return false;
        }
        long now = System.nanoTime();
        boolean resized = buffer == null || buffer.framebufferWidth != mc.displayWidth || buffer.framebufferHeight != mc.displayHeight;
        if (resized) {
            if (buffer == null) {
                buffer = new Framebuffer(mc.displayWidth, mc.displayHeight, true);
            } else {
                buffer.createBindFramebuffer(mc.displayWidth, mc.displayHeight);
            }
            buffer.setFramebufferColor(0, 0, 0, 0);
        }
        if (resized || now - drawnAt >= 1e9 / refreshRate) {
            drawnAt = now;
            // With OptiFine's Fast Render the game draws straight to the screen, not into Minecraft's framebuffer, so
            // whatever was bound before is what gets bound back.
            int previous = GL11.glGetInteger(0x8CA6);
            buffer.framebufferClear();
            buffer.bindFramebuffer(false);
            // Colour blends as usual and alpha adds up, so the picture holds colours already multiplied by their alpha.
            GlStateManager.enableBlend();
            capturing = true;
            try {
                GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
                hud.run();
            } finally {
                capturing = false;
                OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, previous);
            }
        }
        if (under != null) {
            under.run();
        }
        drawPicture(mc);
        return true;
    }

    private static void drawPicture(Minecraft mc) {
        net.minecraft.client.gui.ScaledResolution res = new net.minecraft.client.gui.ScaledResolution(mc);
        double w = res.getScaledWidth_double(), h = res.getScaledHeight_double();
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GlStateManager.disableAlpha();
        GlStateManager.color(1, 1, 1, 1);
        buffer.bindFramebufferTexture();
        Tessellator tessellator = Tessellator.getInstance();
        WorldRenderer wr = tessellator.getWorldRenderer();
        wr.begin(7, DefaultVertexFormats.POSITION_TEX);
        wr.pos(0, h, 0).tex(0, 0).endVertex();
        wr.pos(w, h, 0).tex(1, 0).endVertex();
        wr.pos(w, 0, 0).tex(1, 1).endVertex();
        wr.pos(0, 0, 0).tex(0, 1).endVertex();
        tessellator.draw();
        buffer.unbindFramebufferTexture();
        GlStateManager.enableAlpha();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
    }
}
