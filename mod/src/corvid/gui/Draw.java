package corvid.gui;

import corvid.Modules;
import corvid.Render;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;

/** Shapes and text the client's screens share, in the colours of the theme. */
final class Draw {
    static final int CARD = 0x2CFFFFFF, CARD_HOVER = 0x40FFFFFF, OFF = 0xFF4A4A52, TEXT = 0xFFFFFFFF, WEAK = 0xFF9A9AA4;

    private Draw() {
    }

    static int accent() {
        return Modules.theme.accent();
    }

    static void panel(int x1, int y1, int x2, int y2) {
        Modules.theme.panel(x1, y1, x2, y2);
    }

    static void rect(int x1, int y1, int x2, int y2, int color) {
        Render.rect(x1, y1, x2, y2, color);
    }

    static void outline(int x1, int y1, int x2, int y2, int color) {
        Render.outline(x1, y1, x2, y2, color, false);
    }

    static void text(String s, int x, int y, int color) {
        Minecraft.getMinecraft().fontRendererObj.drawStringWithShadow(s, x, y, color);
    }

    static void centered(String s, int cx, int y, int color) {
        text(s, cx - width(s) / 2, y, color);
    }

    static int width(String s) {
        return Minecraft.getMinecraft().fontRendererObj.getStringWidth(s);
    }

    static void small(String s, int x, int y, int color) {
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, 0);
        GlStateManager.scale(0.75f, 0.75f, 1);
        Minecraft.getMinecraft().fontRendererObj.drawString(s, 0, 0, color);
        GlStateManager.popMatrix();
    }

    /** An on/off pill in the accent colour. */
    static void toggle(int x, int y, boolean on) {
        int accent = accent();
        if (on && Modules.theme.enabled() && Modules.theme.glow.on()) {
            Render.glow(x, y, x + 20, y + 10, accent, 2, 0.35f * Modules.theme.pulse());
        }
        Render.box(x, y, x + 20, y + 10, on ? accent : OFF, on ? Render.mix(accent, 0xFF000000, 0.3f) : 0xFF3A3A40, true);
        int knob = on ? x + 11 : x + 1;
        Render.box(knob, y + 1, knob + 8, y + 9, 0xFFFFFFFF, 0xFFD8D8DE, true);
    }

    static String fit(String s, int width) {
        if (width(s) <= width) {
            return s;
        }
        while (s.length() > 1 && width(s + "...") > width) {
            s = s.substring(0, s.length() - 1);
        }
        return s + "...";
    }

    /** 0 to 1 over `ms` since `start`, easing out. */
    static float ease(long start, float ms) {
        if (!Modules.theme.menuAnimations.on()) {
            return 1;
        }
        ms /= (float) Modules.theme.menuSpeed.get();
        float t = Math.min(1, (System.currentTimeMillis() - start) / ms);
        return 1 - (1 - t) * (1 - t) * (1 - t);
    }
}
