package corvid.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;

/** Shapes and text the client's screens share. */
final class Draw {
    static final int PANEL = 0xE0141418, CARD_HOVER = 0x40FFFFFF, ACCENT = 0xFF8B5CF6,
        ON = 0xFF3FBF5F, OFF = 0xFF555560, TEXT = 0xFFFFFFFF, WEAK = 0xFF9A9AA4;

    private Draw() {
    }

    static void rect(int x1, int y1, int x2, int y2, int color) {
        Gui.drawRect(x1, y1, x2, y2, color);
    }

    static void outline(int x1, int y1, int x2, int y2, int color) {
        Gui.drawRect(x1, y1, x2, y1 + 1, color);
        Gui.drawRect(x1, y2 - 1, x2, y2, color);
        Gui.drawRect(x1, y1, x1 + 1, y2, color);
        Gui.drawRect(x2 - 1, y1, x2, y2, color);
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

    /** An on/off pill. */
    static void toggle(int x, int y, boolean on) {
        rect(x, y, x + 20, y + 10, on ? ON : OFF);
        int knob = on ? x + 11 : x + 1;
        rect(knob, y + 1, knob + 8, y + 9, 0xFFFFFFFF);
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
}
