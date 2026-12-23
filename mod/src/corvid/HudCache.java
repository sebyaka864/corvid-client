package corvid;

import org.lwjgl.opengl.GL11;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;

/**
 * GUI Pre Render: the HUD modules are drawn into a picture a set number of times a second, and every frame only the
 * picture is drawn. Text and items cost far more than one textured square, so at high frame rates this gives frames
 * back; values on the HUD then change at the refresh rate instead of every frame. The picture is a framebuffer of its
 * own, made with OpenGL's calls directly: Minecraft's Framebuffer class does nothing when the game's framebuffers are
 * off (Use Framebuffers off, or OptiFine's Fast Render), and the HUD costs just as much then.
 */
public final class HudCache {
    private static final Picture HUD = new Picture();
    /** The picture being drawn into while capturing. */
    private static Picture current;
    private static long drawnAt;
    /** Pictures drawn and frames shown through them, for the self-test. */
    public static int pictures, frames;
    /** Pictures whose drawing ended with another framebuffer bound: the HUD after that point missed them. */
    public static int leaks, redirects;

    private HudCache() {
    }

    /**
     * True while the HUD is drawn into the picture. GlStateManager's blend functions then keep alpha adding up (see
     * ScreenTransformer), so the picture holds colours multiplied by their alpha whatever the HUD code asks for.
     */
    public static boolean capturing;

    /**
     * The picture's alpha factors for a blend whose colour factors end in dstRgb. Usual blending adds alpha up (ONE,
     * ONE_MINUS_SRC_ALPHA). Blending that adds light (destination factor ONE: the enchantment glint) leaves alpha as it
     * is (ZERO, ONE): its colour then adds to what is under the picture, as it does on the screen, where adding alpha
     * would turn the glint's square into a dark one.
     */
    public static int alphaSrc(int dstRgb) {
        return dstRgb == GL11.GL_ONE ? GL11.GL_ZERO : GL11.GL_ONE;
    }

    public static int alphaDst(int dstRgb) {
        return dstRgb == GL11.GL_ONE ? GL11.GL_ONE : GL11.GL_ONE_MINUS_SRC_ALPHA;
    }

    private static int screen;

    /**
     * The framebuffer a bind really goes to. Mods with a framebuffer of their own (Xaero's Minimap) bind the game's back
     * when done; while capturing, that has to be the picture, or the rest of the HUD skips it and flickers.
     */
    public static int bindTarget(int framebuffer) {
        if (capturing && (framebuffer == screen || framebuffer == 0)) {
            redirects++;
            return current.fbo;
        }
        return framebuffer;
    }

    /** Sets the factors on OpenGL whatever GlStateManager remembers (see ScreenTransformer). */
    public static void glBlend(int srcRgb, int dstRgb, int srcAlpha, int dstAlpha) {
        OpenGlHelper.glBlendFunc(srcRgb, dstRgb, srcAlpha, dstAlpha);
    }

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
        if (!OpenGlHelper.framebufferSupported) {
            return false;
        }
        long now = System.nanoTime();
        boolean resized = HUD.resize(mc.displayWidth, mc.displayHeight);
        if (resized || now - drawnAt >= 1e9 / refreshRate) {
            drawnAt = now;
            pictures++;
            HUD.fill(hud);
        }
        if (under != null) {
            under.run();
        }
        HUD.draw(1, 1);
        frames++;
        return true;
    }

    /** A see-through picture the size of the window that anything can be drawn into, then drawn on the screen as one square. */
    public static final class Picture {
        private int fbo = -1, texture = -1, depth = -1, width, height;

        /** Makes it, or makes it again at the window's new size; true when it is new and so empty. */
        public boolean resize(int w, int h) {
            if (fbo >= 0 && width == w && height == h) {
                return false;
            }
            create(w, h);
            return true;
        }

        public void fill(Runnable drawing) {
            // With OptiFine's Fast Render the game draws straight to the screen, not into Minecraft's framebuffer, so
            // whatever was bound before is what gets bound back.
            int previous = GL11.glGetInteger(0x8CA6);
            screen = previous;
            current = this;
            OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, fbo);
            GlStateManager.clearColor(0, 0, 0, 0);
            GlStateManager.clearDepth(1);
            GlStateManager.clear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
            // Colour blends as usual and alpha adds up, so the picture holds colours already multiplied by their alpha.
            GlStateManager.enableBlend();
            capturing = true;
            try {
                GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
                drawing.run();
                if (GL11.glGetInteger(0x8CA6) != fbo) {
                    leaks++;
                }
            } finally {
                capturing = false;
                OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, previous);
            }
        }

        /** The picture's texture with a depth buffer (items in the hotbar are drawn in 3D), at the window's size. */
        private void create(int w, int h) {
            if (fbo >= 0) {
                OpenGlHelper.glDeleteFramebuffers(fbo);
                OpenGlHelper.glDeleteRenderbuffers(depth);
                net.minecraft.client.renderer.texture.TextureUtil.deleteTexture(texture);
            }
            width = w;
            height = h;
            int previous = GL11.glGetInteger(0x8CA6);
            texture = net.minecraft.client.renderer.texture.TextureUtil.glGenTextures();
            GlStateManager.bindTexture(texture);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, 0x812F);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, 0x812F);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, 0x8058, w, h, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (java.nio.ByteBuffer) null);
            GlStateManager.bindTexture(0);
            fbo = OpenGlHelper.glGenFramebuffers();
            depth = OpenGlHelper.glGenRenderbuffers();
            OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, fbo);
            OpenGlHelper.glFramebufferTexture2D(OpenGlHelper.GL_FRAMEBUFFER, OpenGlHelper.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, texture, 0);
            OpenGlHelper.glBindRenderbuffer(OpenGlHelper.GL_RENDERBUFFER, depth);
            OpenGlHelper.glRenderbufferStorage(OpenGlHelper.GL_RENDERBUFFER, 0x81A6, w, h);
            OpenGlHelper.glFramebufferRenderbuffer(OpenGlHelper.GL_FRAMEBUFFER, OpenGlHelper.GL_DEPTH_ATTACHMENT, OpenGlHelper.GL_RENDERBUFFER, depth);
            OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, previous);
        }

        /** `size` 1 fills the window, less shrinks it about the middle; `shown` 1 is as drawn, 0 gone. */
        public void draw(float size, float shown) {
            net.minecraft.client.gui.ScaledResolution res = new net.minecraft.client.gui.ScaledResolution(Minecraft.getMinecraft());
            double w = res.getScaledWidth_double(), h = res.getScaledHeight_double(), x = w * (1 - size) / 2, y = h * (1 - size) / 2;
            GlStateManager.enableTexture2D();
            GlStateManager.enableBlend();
            GlStateManager.blendFunc(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GlStateManager.disableAlpha();
            // A draw with vertex colours (the purple enchantment glint of the held item) leaves OpenGL's colour changed on
            // some drivers (seen on NVIDIA) while GlStateManager still remembers white, so its color() would skip the call.
            GlStateManager.resetColor();
            GlStateManager.color(shown, shown, shown, shown);
            GlStateManager.bindTexture(texture);
            if (size != 1) {
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            }
            // Drawn after it, the vanilla crosshair sits at zLevel -90, behind the picture's depth: it would be hidden.
            GlStateManager.depthMask(false);
            Tessellator tessellator = Tessellator.getInstance();
            WorldRenderer wr = tessellator.getWorldRenderer();
            wr.begin(7, DefaultVertexFormats.POSITION_TEX);
            wr.pos(x, h - y, 0).tex(0, 0).endVertex();
            wr.pos(w - x, h - y, 0).tex(1, 0).endVertex();
            wr.pos(w - x, y, 0).tex(1, 1).endVertex();
            wr.pos(x, y, 0).tex(0, 1).endVertex();
            tessellator.draw();
            GlStateManager.depthMask(true);
            GlStateManager.bindTexture(0);
            GlStateManager.enableAlpha();
            GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        }
    }
}
