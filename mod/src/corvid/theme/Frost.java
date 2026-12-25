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
 * Blur behind HUD backgrounds: the game is copied once a frame, before the HUD, into a texture with
 * mipmaps. A pane draws a small mipmap level of what is behind it five times, a little apart, each mixed evenly with the
 * ones before: one level alone, stretched, shows its square pixels.
 */
public final class Frost {
    private static final float[][] TAPS = {{0, 0}, {0.75f, 0.3f}, {-0.3f, 0.75f}, {-0.75f, -0.3f}, {0.3f, -0.75f}};
    /** Few points: each is sent once per tap, and with twice as many the points were most of a pane's cost. */
    private static final int STEPS = 3, AROUND = 4 * (STEPS + 1), RINGS = 3;
    private static int texture = -1, width, height;
    private static float bias;
    private static boolean ready, failed;
    private static long worldFrame = -1;
    private static final java.nio.FloatBuffer MATRIX = org.lwjgl.BufferUtils.createFloatBuffer(16);
    /** Self-test: panes drawn blurred, copies of the game made. */
    public static int drawn, copies;

    private Frost() {
    }

    /** Before the HUD: the frame so far becomes what blurred panes show, when something on the HUD wants it. */
    public static void capture() {
        ready = false;
        if (wanted()) {
            Minecraft mc = Minecraft.getMinecraft();
            // The HUD may be drawn into GUI Pre Render's own framebuffer: the game is read from Minecraft's.
            int read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
            int game = net.minecraft.client.renderer.OpenGlHelper.isFramebufferEnabled() ? mc.getFramebuffer().framebufferObject : 0;
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, game);
            copy(mc);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
        }
    }

    private static boolean wanted() {
        if (corvid.Modules.roundedChat.enabled() && corvid.Modules.roundedChat.blurs()) {
            return true;
        }
        for (corvid.Module m : corvid.Modules.all) {
            if (m != corvid.Modules.nametags && m.enabled() && m.blurs()) {
                return true;
            }
        }
        return false;
    }

    private static void copy(Minecraft mc) {
        if (failed) {
            return;
        }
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
            }
            GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, width, height);
            GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
            copies++;
            ready = true;
        } catch (RuntimeException | LinkageError e) {
            System.out.println("[corvid] background blur off: " + e);
            failed = true;
        }
    }

    /** Draws a pane in the world (a name tag): over a copy of the frame so far, without the world's fog and light on it. */
    public static void inWorld(Runnable pane) {
        if (worldFrame != corvid.Events.renderFrames) {
            worldFrame = corvid.Events.renderFrames;
            copy(Minecraft.getMinecraft());
        }
        boolean fog = GL11.glIsEnabled(GL11.GL_FOG);
        GL11.glDisable(GL11.GL_FOG);
        net.minecraft.client.renderer.OpenGlHelper.setActiveTexture(net.minecraft.client.renderer.OpenGlHelper.lightmapTexUnit);
        boolean light = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        net.minecraft.client.renderer.OpenGlHelper.setActiveTexture(net.minecraft.client.renderer.OpenGlHelper.defaultTexUnit);
        try {
            pane.run();
        } finally {
            net.minecraft.client.renderer.OpenGlHelper.setActiveTexture(net.minecraft.client.renderer.OpenGlHelper.lightmapTexUnit);
            if (light) {
                GL11.glEnable(GL11.GL_TEXTURE_2D);
            }
            net.minecraft.client.renderer.OpenGlHelper.setActiveTexture(net.minecraft.client.renderer.OpenGlHelper.defaultTexUnit);
            if (fog) {
                GL11.glEnable(GL11.GL_FOG);
            }
        }
    }

    /**
     * What is behind x1..y2 (moved by the current matrices), blurred over about `strength` GUI pixels, corners as
     * Render.roundRect's, fading out over `edge` around it; `inside` false draws only the fading part. False when there is
     * no copy of the game.
     */
    public static boolean blur(float x1, float y1, float x2, float y2, float left, float right, int edge, float strength, boolean inside) {
        if (!ready || corvid.Render.fade <= 0) {
            return false;
        }
        Minecraft mc = Minecraft.getMinecraft();
        float[] view = matrix(GL11.GL_MODELVIEW_MATRIX), screen = matrix(GL11.GL_PROJECTION_MATRIX);
        float most = Math.min(x2 - x1, y2 - y1) / 2;
        left = Math.max(0, Math.min(left, most));
        right = Math.max(0, Math.min(right, most));
        float[] radii = {right, left, left, right};
        float[][] corners = {{x2 - right, y1 + right}, {x1 + left, y1 + left}, {x1 + left, y2 - left}, {x2 - right, y2 - right}};
        // Each ring's points: x, y, and where on the copy they are.
        int rings = edge > 0 ? RINGS : 0;
        float[][][] points = new float[rings + 1][AROUND][];
        for (int k = 0; k < AROUND; k++) {
            int c = k / (STEPS + 1);
            double a = Math.PI / 2 * (c + k % (STEPS + 1) / (double) STEPS);
            for (int i = 0; i <= rings; i++) {
                float r = radii[c] + (rings == 0 ? 0 : edge * i / (float) rings);
                points[i][k] = point(corners[c][0] + (float) Math.cos(a) * r, corners[c][1] - (float) Math.sin(a) * r, view, screen);
            }
        }
        float[] middle = point((x1 + x2) / 2, (y1 + y2) / 2, view, screen);
        float wide = Math.max(1, strength * new ScaledResolution(mc).getScaleFactor());
        GlStateManager.enableTexture2D();
        GlStateManager.bindTexture(texture);
        float level = (float) (Math.log(wide) / Math.log(2));
        if (bias != level) {
            // A bias, not a base level: mipmaps are made from the base level, and the bias also applies when a pane is drawn 1:1.
            GL11.glTexParameterf(GL11.GL_TEXTURE_2D, org.lwjgl.opengl.GL14.GL_TEXTURE_LOD_BIAS, level);
            bias = level;
        }
        GlStateManager.enableBlend();
        GlStateManager.disableAlpha();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.shadeModel(7425);
        Tessellator t = Tessellator.getInstance();
        WorldRenderer wr = t.getWorldRenderer();
        wr.begin(7, DefaultVertexFormats.POSITION_TEX_COLOR);
        int[] data = new int[TAPS.length * AROUND * (rings + (inside ? 1 : 0)) * 24];
        int p = 0;
        for (int tap = 0; tap < TAPS.length; tap++) {
            float du = TAPS[tap][0] * wide / width, dv = TAPS[tap][1] * wide / height;
            float alpha = Math.min(1, corvid.Render.fade) / (tap + 1);
            for (int k = 0; k < AROUND; k++) {
                int next = (k + 1) % AROUND;
                if (inside) {
                    p = vertex(data, p, middle, du, dv, alpha);
                    p = vertex(data, p, points[0][k], du, dv, alpha);
                    p = vertex(data, p, points[0][next], du, dv, alpha);
                    p = vertex(data, p, points[0][next], du, dv, alpha);
                }
                for (int i = 0; i < rings; i++) {
                    float from = alpha * corvid.Render.softness(i, rings), to = alpha * corvid.Render.softness(i + 1, rings);
                    p = vertex(data, p, points[i][k], du, dv, from);
                    p = vertex(data, p, points[i + 1][k], du, dv, to);
                    p = vertex(data, p, points[i + 1][next], du, dv, to);
                    p = vertex(data, p, points[i][next], du, dv, from);
                }
            }
        }
        wr.addVertexData(data);
        t.draw();
        GlStateManager.shadeModel(7424);
        GlStateManager.disableBlend();
        GlStateManager.enableAlpha();
        GlStateManager.resetColor();
        GlStateManager.color(1, 1, 1, 1);
        drawn++;
        return true;
    }

    private static float[] matrix(int which) {
        MATRIX.clear();
        GL11.glGetFloat(which, MATRIX);
        float[] m = new float[16];
        MATRIX.get(m);
        return m;
    }

    private static float[] point(float x, float y, float[] view, float[] screen) {
        float[] eye = new float[4], clip = new float[4];
        for (int i = 0; i < 4; i++) {
            eye[i] = view[i] * x + view[4 + i] * y + view[12 + i];
        }
        for (int i = 0; i < 4; i++) {
            clip[i] = screen[i] * eye[0] + screen[4 + i] * eye[1] + screen[8 + i] * eye[2] + screen[12 + i] * eye[3];
        }
        return new float[] {x, y, (clip[0] / clip[3] + 1) / 2, (clip[1] / clip[3] + 1) / 2};
    }

    /** What pos, tex, color and endVertex write; all of a pane's go to the buffer in one copy. */
    private static int vertex(int[] data, int at, float[] p, float du, float dv, float alpha) {
        data[at] = Float.floatToRawIntBits(p[0]);
        data[at + 1] = Float.floatToRawIntBits(p[1]);
        data[at + 3] = Float.floatToRawIntBits(p[2] + du);
        data[at + 4] = Float.floatToRawIntBits(p[3] + dv);
        data[at + 5] = (int) (alpha * 255) << 24 | 0xFFFFFF;
        return at + 6;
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
        return menu(guiWidth, guiHeight, 1);
    }

    /** As above, `shown` from 0 to 1: the blur going away. */
    static boolean menu(int guiWidth, int guiHeight, float shown) {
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
            if (shown < 1) {
                GlStateManager.enableBlend();
                GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
                GlStateManager.disableAlpha();
            } else {
                GlStateManager.disableBlend();
            }
            GlStateManager.enableTexture2D();
            GlStateManager.resetColor();
            GlStateManager.color(1, 1, 1, shown);
            Tessellator t = Tessellator.getInstance();
            WorldRenderer wr = t.getWorldRenderer();
            wr.begin(7, DefaultVertexFormats.POSITION_TEX);
            wr.pos(0, guiHeight, 0).tex(0, 0).endVertex();
            wr.pos(guiWidth, guiHeight, 0).tex(1, 0).endVertex();
            wr.pos(guiWidth, 0, 0).tex(1, 1).endVertex();
            wr.pos(0, 0, 0).tex(0, 1).endVertex();
            t.draw();
            GlStateManager.enableBlend();
            GlStateManager.enableAlpha();
            menuBlurred++;
            return true;
        } catch (RuntimeException | LinkageError e) {
            menuFailed = true;
            System.out.println("[corvid] menu blur off: " + e);
            return false;
        }
    }
}
