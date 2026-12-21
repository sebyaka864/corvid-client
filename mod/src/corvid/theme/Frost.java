package corvid.theme;

import java.nio.ByteBuffer;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;

/**
 * Frosted glass: the game is copied once a frame, before the HUD, into a texture with mipmaps; a pane draws a small
 * mipmap level of what is behind it, stretched with linear filtering, which reads as a soft blur.
 */
public final class Frost {
    /** Mipmap level drawn: about 1/16 of the screen, stretched. */
    private static final float LEVEL = 4.5f;
    private static int texture = -1, width, height;
    private static float guiWidth, guiHeight;
    private static boolean ready;
    private static final java.nio.FloatBuffer MATRIX = org.lwjgl.BufferUtils.createFloatBuffer(16);
    /** Self-test: panes drawn frosted. */
    public static int drawn;

    private Frost() {
    }

    /** Before the HUD: the frame so far becomes what frosted panes show. */
    public static void capture() {
        ready = false;
        if (!corvid.Modules.theme.frosted()) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        try {
            if (texture < 0) {
                texture = GL11.glGenTextures();
            }
            GlStateManager.bindTexture(texture);
            if (width != mc.displayWidth || height != mc.displayHeight) {
                width = mc.displayWidth;
                height = mc.displayHeight;
                GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGB8, width, height, 0, GL11.GL_RGB, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
                // A bias, not a base level: mipmaps are made from the base level, and the bias also applies when the pane is drawn 1:1.
                GL11.glTexParameterf(GL11.GL_TEXTURE_2D, org.lwjgl.opengl.GL14.GL_TEXTURE_LOD_BIAS, LEVEL);
            }
            // The HUD may be drawn into GUI Pre Render's own framebuffer: the game is read from Minecraft's.
            int read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
            int game = net.minecraft.client.renderer.OpenGlHelper.isFramebufferEnabled() ? mc.getFramebuffer().framebufferObject : 0;
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, game);
            GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, width, height);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
            GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
            ScaledResolution res = new ScaledResolution(mc);
            guiWidth = (float) res.getScaledWidth_double();
            guiHeight = (float) res.getScaledHeight_double();
            ready = true;
        } catch (RuntimeException | LinkageError e) {
            System.out.println("[corvid] Frosted glass off: " + e);
            corvid.Modules.theme.glassStyle.set(0);
        }
    }

    /** What is behind x1..y2 (GUI coordinates, moved by the current matrix), blurred; false when there is no copy. */
    public static boolean draw(float x1, float y1, float x2, float y2, float r) {
        if (!ready) {
            return false;
        }
        MATRIX.clear();
        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, MATRIX);
        float sx = MATRIX.get(0), sy = MATRIX.get(5), tx = MATRIX.get(12), ty = MATRIX.get(13);
        GlStateManager.enableTexture2D();
        GlStateManager.bindTexture(texture);
        GlStateManager.resetColor();
        GlStateManager.color(1, 1, 1, 1);
        Tessellator t = Tessellator.getInstance();
        WorldRenderer wr = t.getWorldRenderer();
        wr.begin(7, DefaultVertexFormats.POSITION_TEX);
        // A cross of three rectangles keeps inside the pane's rounded corners.
        quad(wr, x1 + r, y1, x2 - r, y2, sx, sy, tx, ty);
        quad(wr, x1, y1 + r, x1 + r, y2 - r, sx, sy, tx, ty);
        quad(wr, x2 - r, y1 + r, x2, y2 - r, sx, sy, tx, ty);
        t.draw();
        drawn++;
        return true;
    }

    private static int menuTexture = -1, menuWidth, menuHeight;
    private static boolean menuFailed;
    /** Self-test: frames a menu was drawn over the blurred game. */
    public static int menuBlurred;

    /**
     * The game behind a see-through menu, lightly blurred: the frame so far copied with mipmaps and drawn over itself
     * from a level between full size and half size, stretched with linear filtering.
     */
    public static boolean menu(int guiWidth, int guiHeight) {
        if (menuFailed) {
            return false;
        }
        Minecraft mc = Minecraft.getMinecraft();
        try {
            if (menuTexture < 0) {
                menuTexture = GL11.glGenTextures();
            }
            GlStateManager.bindTexture(menuTexture);
            if (menuWidth != mc.displayWidth || menuHeight != mc.displayHeight) {
                menuWidth = mc.displayWidth;
                menuHeight = mc.displayHeight;
                GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGB8, menuWidth, menuHeight, 0, GL11.GL_RGB, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
                GL11.glTexParameterf(GL11.GL_TEXTURE_2D, org.lwjgl.opengl.GL14.GL_TEXTURE_LOD_BIAS, 1.6f);
            }
            GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, menuWidth, menuHeight);
            GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
            GlStateManager.disableBlend();
            GlStateManager.enableTexture2D();
            GlStateManager.resetColor();
            GlStateManager.color(1, 1, 1, 1);
            Tessellator t = Tessellator.getInstance();
            WorldRenderer wr = t.getWorldRenderer();
            wr.begin(7, DefaultVertexFormats.POSITION_TEX);
            wr.pos(0, guiHeight, 0).tex(0, 0).endVertex();
            wr.pos(guiWidth, guiHeight, 0).tex(1, 0).endVertex();
            wr.pos(guiWidth, 0, 0).tex(1, 1).endVertex();
            wr.pos(0, 0, 0).tex(0, 1).endVertex();
            t.draw();
            GlStateManager.enableBlend();
            menuBlurred++;
            return true;
        } catch (RuntimeException | LinkageError e) {
            menuFailed = true;
            System.out.println("[corvid] menu blur off: " + e);
            return false;
        }
    }

    private static void quad(WorldRenderer wr, float x1, float y1, float x2, float y2, float sx, float sy, float tx, float ty) {
        float u1 = (x1 * sx + tx) / guiWidth, u2 = (x2 * sx + tx) / guiWidth;
        float v1 = 1 - (y1 * sy + ty) / guiHeight, v2 = 1 - (y2 * sy + ty) / guiHeight;
        wr.pos(x1, y2, 0).tex(u1, v2).endVertex();
        wr.pos(x2, y2, 0).tex(u2, v2).endVertex();
        wr.pos(x2, y1, 0).tex(u2, v1).endVertex();
        wr.pos(x1, y1, 0).tex(u1, v1).endVertex();
    }
}
