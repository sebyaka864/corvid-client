package corvid;

import java.awt.Color;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;

public final class Render {
    private Render() {
    }

    /** Everything drawn here is this see-through (1 opaque): a whole button fades in with it. */
    public static float fade = 1;

    public static int faded(int color) {
        return fade >= 1 ? color >>> 24 : Math.round((color >>> 24) * Math.max(0, fade));
    }

    public static int alpha(int color, float alpha) {
        int a = Math.max(0, Math.min(255, Math.round(((color >>> 24) & 0xFF) * alpha)));
        return a << 24 | color & 0xFFFFFF;
    }

    public static int withAlpha(int color, int alpha) {
        return Math.max(0, Math.min(255, alpha)) << 24 | color & 0xFFFFFF;
    }

    /** `t` of the way from a to b, alpha included. */
    public static int mix(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        int r = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            int ca = a >>> shift & 0xFF, cb = b >>> shift & 0xFF;
            r |= Math.round(ca + (cb - ca) * t) << shift;
        }
        return r;
    }

    public static int hsb(float hueDegrees, float saturation, float brightness) {
        return 0xFF000000 | Color.HSBtoRGB(((hueDegrees % 360) + 360) % 360 / 360f, saturation, brightness);
    }

    public static void gradient(int x1, int y1, int x2, int y2, int top, int bottom) {
        quad(x1, y1, x2, y2, top, top, bottom, bottom);
    }

    public static void gradientH(int x1, int y1, int x2, int y2, int left, int right) {
        quad(x1, y1, x2, y2, left, right, right, left);
    }

    private static void quad(int x1, int y1, int x2, int y2, int topLeft, int topRight, int bottomRight, int bottomLeft) {
        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.disableAlpha();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.shadeModel(7425);
        Tessellator tessellator = Tessellator.getInstance();
        WorldRenderer w = tessellator.getWorldRenderer();
        w.begin(7, DefaultVertexFormats.POSITION_COLOR);
        vertex(w, x2, y1, topRight);
        vertex(w, x1, y1, topLeft);
        vertex(w, x1, y2, bottomLeft);
        vertex(w, x2, y2, bottomRight);
        tessellator.draw();
        GlStateManager.shadeModel(7424);
        GlStateManager.disableBlend();
        GlStateManager.enableAlpha();
        GlStateManager.enableTexture2D();
    }

    private static void vertex(WorldRenderer w, int x, int y, int c) {
        w.pos(x, y, 0).color(c >> 16 & 0xFF, c >> 8 & 0xFF, c & 0xFF, faded(c)).endVertex();
    }

    public static void line(float x1, float y1, float x2, float y2, int color) {
        lines(new float[] {x1, y1, x2, y2}, color, 1);
    }

    public static void ellipse(float cx, float cy, float rx, float ry, int color) {
        int n = 24;
        float[] p = new float[(n + 1) * 2];
        for (int i = 0; i <= n; i++) {
            double a = i * Math.PI * 2 / n;
            p[i * 2] = (float) (cx + Math.cos(a) * rx);
            p[i * 2 + 1] = (float) (cy + Math.sin(a) * ry);
        }
        lines(p, color, 3);
    }

    /** GL lines (mode 1) or a line strip (mode 3), as wide as one scaled pixel. */
    private static void lines(float[] points, int c, int mode) {
        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        org.lwjgl.opengl.GL11.glLineWidth(Math.max(1, new net.minecraft.client.gui.ScaledResolution(
                net.minecraft.client.Minecraft.getMinecraft()).getScaleFactor()));
        Tessellator tessellator = Tessellator.getInstance();
        WorldRenderer w = tessellator.getWorldRenderer();
        w.begin(mode, DefaultVertexFormats.POSITION_COLOR);
        for (int i = 0; i + 1 < points.length; i += 2) {
            w.pos(points[i], points[i + 1], 0).color(c >> 16 & 0xFF, c >> 8 & 0xFF, c & 0xFF, faded(c)).endVertex();
        }
        tessellator.draw();
        org.lwjgl.opengl.GL11.glLineWidth(1);
        GlStateManager.disableBlend();
        GlStateManager.enableTexture2D();
    }

    /** A one-pixel frame; `rounded` leaves the corner pixels out. */
    public static void outline(int x1, int y1, int x2, int y2, int color, boolean rounded) {
        int r = rounded ? 1 : 0;
        beginRects();
        rect(x1 + r, y1, x2 - r, y1 + 1, color);
        rect(x1 + r, y2 - 1, x2 - r, y2, color);
        rect(x1, y1 + 1, x1 + 1, y2 - 1, color);
        rect(x2 - 1, y1 + 1, x2, y2 - 1, color);
        endRects();
    }

    private static final Tessellator RECTS = new Tessellator(0x20000);
    private static int rectDepth;

    /**
     * Flat rectangles between beginRects and endRects are drawn together, one draw instead of one each (Gui.drawRect
     * draws every rectangle on its own). Pairs nest; the outermost endRects draws.
     */
    public static void beginRects() {
        if (rectDepth++ == 0) {
            RECTS.getWorldRenderer().begin(7, DefaultVertexFormats.POSITION_COLOR);
        }
    }

    /** As Gui.drawRect; collected when inside beginRects/endRects. */
    public static void rect(int x1, int y1, int x2, int y2, int color) {
        if (rectDepth == 0) {
            Gui.drawRect(x1, y1, x2, y2, fade < 1 ? withAlpha(color, faded(color)) : color);
            return;
        }
        if (x1 > x2) {
            int t = x1;
            x1 = x2;
            x2 = t;
        }
        if (y1 > y2) {
            int t = y1;
            y1 = y2;
            y2 = t;
        }
        int r = color >> 16 & 0xFF, g = color >> 8 & 0xFF, b = color & 0xFF, a = faded(color);
        WorldRenderer w = RECTS.getWorldRenderer();
        w.pos(x1, y2, 0).color(r, g, b, a).endVertex();
        w.pos(x2, y2, 0).color(r, g, b, a).endVertex();
        w.pos(x2, y1, 0).color(r, g, b, a).endVertex();
        w.pos(x1, y1, 0).color(r, g, b, a).endVertex();
    }

    public static void endRects() {
        if (--rectDepth > 0) {
            return;
        }
        GlStateManager.enableBlend();
        GlStateManager.disableTexture2D();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        RECTS.draw();
        GlStateManager.enableTexture2D();
        GlStateManager.disableBlend();
    }

    /**
     * A border that follows a round-cornered box of radius r: `width` pixels from 1 inside the box's edge outwards (as
     * width plain outlines would cover), its corners bent the way the box's are. One strip of triangles.
     */
    public static void roundOutline(float x1, float y1, float x2, float y2, float r, float width, int c) {
        roundOutline(x1, y1, x2, y2, r, 1, width - 1, c);
    }

    /** A rounded frame reaching `in` inside the edge and `out` outside it. */
    public static void roundOutline(float x1, float y1, float x2, float y2, float r, float in, float out, int c) {
        r = Math.max(0, Math.min(r, Math.min(x2 - x1, y2 - y1) / 2));
        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        Tessellator tessellator = Tessellator.getInstance();
        WorldRenderer w = tessellator.getWorldRenderer();
        w.begin(5, DefaultVertexFormats.POSITION_COLOR);
        int red = c >> 16 & 0xFF, green = c >> 8 & 0xFF, blue = c & 0xFF, alpha = faded(c);
        float[][] centres = {{x2 - r, y1 + r}, {x1 + r, y1 + r}, {x1 + r, y2 - r}, {x2 - r, y2 - r}};
        int steps = 8;
        for (int corner = 0; corner <= 4; corner++) {
            float[] p = centres[corner % 4];
            for (int i = 0; i <= (corner == 4 ? 0 : steps); i++) {
                double a = Math.PI / 2 * (corner % 4) + Math.PI / 2 * i / steps;
                float cos = (float) Math.cos(a), sin = (float) Math.sin(a);
                float outer = r + out, inner = Math.max(0, r - in);
                // Inner then outer: the triangles then face the screen like roundRect's, so face culling keeps them.
                w.pos(p[0] + cos * inner, p[1] - sin * inner, 0).color(red, green, blue, alpha).endVertex();
                w.pos(p[0] + cos * outer, p[1] - sin * outer, 0).color(red, green, blue, alpha).endVertex();
            }
        }
        tessellator.draw();
        GlStateManager.enableTexture2D();
        GlStateManager.disableBlend();
    }

    public static void glow(int x1, int y1, int x2, int y2, int color, int size, float strength) {
        beginRects();
        try {
            glowRings(x1, y1, x2, y2, color, size, strength);
        } finally {
            endRects();
        }
    }

    private static void glowRings(int x1, int y1, int x2, int y2, int color, int size, float strength) {
        for (int i = 1; i <= size; i++) {
            float f = 1 - (i - 1) / (float) size;
            outline(x1 - i, y1 - i, x2 + i, y2 + i, alpha(color, strength * f * f), true);
        }
    }

    public static void roundRect(float x1, float y1, float x2, float y2, float r, int c) {
        roundRect(x1, y1, x2, y2, r, r, c);
    }

    public static void roundRect(float x1, float y1, float x2, float y2, float left, float right, int c) {
        float most = Math.min(x2 - x1, y2 - y1) / 2;
        left = Math.max(0, Math.min(left, most));
        right = Math.max(0, Math.min(right, most));
        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        Tessellator tessellator = Tessellator.getInstance();
        WorldRenderer w = tessellator.getWorldRenderer();
        w.begin(6, DefaultVertexFormats.POSITION_COLOR);
        int red = c >> 16 & 0xFF, green = c >> 8 & 0xFF, blue = c & 0xFF, alpha = faded(c);
        w.pos((x1 + x2) / 2, (y1 + y2) / 2, 0).color(red, green, blue, alpha).endVertex();
        float[] radii = {right, left, left, right};
        float[][] corners = {{x2 - right, y1 + right}, {x1 + left, y1 + left}, {x1 + left, y2 - left}, {x2 - right, y2 - right}};
        int steps = 6;
        for (int corner = 0; corner <= 4; corner++) {
            float[] p = corners[corner % 4];
            float r = radii[corner % 4];
            for (int i = 0; i <= (corner == 4 ? 0 : steps); i++) {
                double a = Math.PI / 2 * (corner % 4) + Math.PI / 2 * i / steps;
                w.pos(p[0] + Math.cos(a) * r, p[1] - Math.sin(a) * r, 0).color(red, green, blue, alpha).endVertex();
            }
        }
        tessellator.draw();
        GlStateManager.disableBlend();
        GlStateManager.enableTexture2D();
    }

    /** 1 at a background's edge to 0 at `size` past it, level at both ends so neither shows as a line. */
    public static float softness(float past, float size) {
        float t = Math.max(0, Math.min(1, 1 - past / size));
        return t * t * (3 - 2 * t);
    }

    /**
     * A background's colour fading out over `size` around it. Only the outside is drawn, on the same points as
     * roundRect's rim, so it joins a roundRect (or with radius 0 a plain rectangle) of that colour without a seam.
     */
    public static void softEdge(float x1, float y1, float x2, float y2, float left, float right, int size, int c) {
        if (size <= 0) {
            return;
        }
        float[] past = new float[11], share = new float[11];
        for (int i = 0; i <= 10; i++) {
            past[i] = size * i / 10f;
            share[i] = softness(past[i], size);
        }
        rim(x1, y1, x2, y2, left, right, past, share, c);
    }

    /** Bands around a box whose corners are rounded by left and right: `share` of c's alpha at each distance `past` its edge. */
    private static void rim(float x1, float y1, float x2, float y2, float left, float right, float[] past, float[] share, int c) {
        if (c >>> 24 == 0) {
            return;
        }
        float most = Math.min(x2 - x1, y2 - y1) / 2;
        left = Math.max(0, Math.min(left, most));
        right = Math.max(0, Math.min(right, most));
        float[] radii = {right, left, left, right};
        float[][] corners = {{x2 - right, y1 + right}, {x1 + left, y1 + left}, {x1 + left, y2 - left}, {x2 - right, y2 - right}};
        int steps = 6, around = 4 * (steps + 1);
        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        // The alpha test would cut the faint end off.
        GlStateManager.disableAlpha();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.shadeModel(7425);
        Tessellator tessellator = Tessellator.getInstance();
        WorldRenderer w = tessellator.getWorldRenderer();
        w.begin(7, DefaultVertexFormats.POSITION_COLOR);
        int red = c >> 16 & 0xFF, green = c >> 8 & 0xFF, blue = c & 0xFF, alpha = faded(c);
        for (int k = 0; k < around; k++) {
            int next = (k + 1) % around, ca = k / (steps + 1), cb = next / (steps + 1);
            double a = Math.PI / 2 * ca + Math.PI / 2 * (k % (steps + 1)) / steps, b = Math.PI / 2 * cb + Math.PI / 2 * (next % (steps + 1)) / steps;
            double ax = Math.cos(a), ay = Math.sin(a), bx = Math.cos(b), by = Math.sin(b);
            float ra = radii[ca], rb = radii[cb];
            for (int i = 0; i + 1 < past.length; i++) {
                float in = past[i], out = past[i + 1];
                int from = Math.round(alpha * share[i]), to = Math.round(alpha * share[i + 1]);
                w.pos(corners[ca][0] + ax * (ra + in), corners[ca][1] - ay * (ra + in), 0).color(red, green, blue, from).endVertex();
                w.pos(corners[ca][0] + ax * (ra + out), corners[ca][1] - ay * (ra + out), 0).color(red, green, blue, to).endVertex();
                w.pos(corners[cb][0] + bx * (rb + out), corners[cb][1] - by * (rb + out), 0).color(red, green, blue, to).endVertex();
                w.pos(corners[cb][0] + bx * (rb + in), corners[cb][1] - by * (rb + in), 0).color(red, green, blue, from).endVertex();
            }
        }
        tessellator.draw();
        GlStateManager.shadeModel(7424);
        GlStateManager.disableBlend();
        GlStateManager.enableAlpha();
        GlStateManager.enableTexture2D();
    }

    /**
     * A box with an outline `line` screen pixels wide just inside its edge, its corners smoothed: every edge fades over one
     * screen pixel, which leaves straight sides on the pixel grid as sharp as a plain rectangle's.
     */
    public static void smoothBox(float x1, float y1, float x2, float y2, float r, int fill, int edge, int line) {
        float px = 1f / new net.minecraft.client.gui.ScaledResolution(net.minecraft.client.Minecraft.getMinecraft()).getScaleFactor();
        if (fill >>> 24 != 0) {
            float in = px / 2, round = Math.max(0, r - in);
            roundRect(x1 + in, y1 + in, x2 - in, y2 - in, round, fill);
            rim(x1 + in, y1 + in, x2 - in, y2 - in, round, round, new float[] {0, px}, new float[] {1, 0}, fill);
        }
        if (line > 0) {
            float in = (line + 0.5f) * px, round = Math.max(0, r - in);
            rim(x1 + in, y1 + in, x2 - in, y2 - in, round, round, new float[] {0, px, line * px, (line + 1) * px}, new float[] {0, 1, 1, 0}, edge);
        }
    }

    /** A round light: `center` in the middle fading to `edge` at the rim of an ellipse. */
    public static void radial(float cx, float cy, float rx, float ry, int center, int edge) {
        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        Tessellator tessellator = Tessellator.getInstance();
        WorldRenderer w = tessellator.getWorldRenderer();
        w.begin(6, DefaultVertexFormats.POSITION_COLOR);
        w.pos(cx, cy, 0).color(center >> 16 & 0xFF, center >> 8 & 0xFF, center & 0xFF, faded(center)).endVertex();
        for (int i = 0; i <= 24; i++) {
            double a = -Math.PI * 2 * i / 24;
            w.pos(cx + Math.cos(a) * rx, cy + Math.sin(a) * ry, 0).color(edge >> 16 & 0xFF, edge >> 8 & 0xFF, edge & 0xFF, faded(edge)).endVertex();
        }
        tessellator.draw();
        GlStateManager.disableBlend();
        GlStateManager.enableTexture2D();
    }

    public static void box(int x1, int y1, int x2, int y2, int top, int bottom, boolean rounded) {
        if (!rounded) {
            gradient(x1, y1, x2, y2, top, bottom);
            return;
        }
        gradient(x1 + 1, y1, x2 - 1, y2, top, bottom);
        int span = y2 - y1;
        int t2 = mix(top, bottom, 1f / span), b2 = mix(top, bottom, (span - 1f) / span);
        gradient(x1, y1 + 1, x1 + 1, y2 - 1, t2, b2);
        gradient(x2 - 1, y1 + 1, x2, y2 - 1, t2, b2);
    }
}
