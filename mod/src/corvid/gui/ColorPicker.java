package corvid.gui;

import java.awt.Color;

import org.lwjgl.input.Keyboard;

import corvid.Render;
import corvid.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiTextField;

/**
 * A colour setting's picker, over the screen that opened it: saturation and brightness in the square, hue and opacity
 * in the bars, a column of ready colours, the effect (static, breathing, rainbow, chroma) and the hex value.
 */
final class ColorPicker {
    /** H is the tallest it gets, with the speed row: where it is placed leaves that much room. */
    static final int W = 186, H = 150;
    private static final int HEX = 116, SPEED = 133;
    private static final int[] PRESETS = {0xFFFF0000, 0xFF00FF00, 0xFF0000FF, 0xFFFFFF00, 0xFFFF7700, 0xFFAA00FF, 0xFFD0D0D0,
        0xFFFFFFFF, 0xFF000000};

    final Setting setting;
    private final Runnable changed;
    final int x, y;
    private float hue, saturation, brightness, alpha;
    private int effect, dragging = -1;
    private double speed;
    private boolean effects;
    private final GuiTextField hex;

    ColorPicker(Setting setting, int x, int y, Runnable changed) {
        this.setting = setting;
        this.changed = changed;
        this.x = x;
        this.y = y;
        int c = setting.argb();
        float[] hsb = Color.RGBtoHSB(c >> 16 & 0xFF, c >> 8 & 0xFF, c & 0xFF, null);
        hue = hsb[0];
        saturation = hsb[1];
        brightness = hsb[2];
        alpha = setting.opaque ? 1 : (c >>> 24) / 255f;
        effect = setting.effect();
        speed = setting.speed();
        hex = new GuiTextField(0, Minecraft.getMinecraft().fontRendererObj, x + 34, y + HEX, 60, 12);
        hex.setEnableBackgroundDrawing(false);
        hex.setMaxStringLength(8);
        hex.setText(hexText());
    }

    /** Where it fits on a screen: below or above the row at y, kept inside the screen. */
    static int[] place(int x, int y, int rowH, int width, int height) {
        int px = Math.max(4, Math.min(width - W - 4, x));
        int py = y + rowH + H + 4 < height ? y + rowH : Math.max(4, y - H);
        return new int[] {px, py};
    }

    private int argb() {
        return Math.round(alpha * 255) << 24 | Color.HSBtoRGB(hue, saturation, brightness) & 0xFFFFFF;
    }

    private String hexText() {
        return String.format("%06X", argb() & 0xFFFFFF);
    }

    private void apply() {
        setting.setColor(argb(), effect, speed);
        if (changed != null) {
            changed.run();
        }
    }

    /** The height now: the speed row only shows for an effect that moves. */
    private int height() {
        return effect != 0 ? H : 142;
    }

    boolean contains(int mx, int my) {
        return mx >= x && mx < x + W && my >= y && my < y + Math.max(height(), effects ? 98 + 14 + 4 * 12 : 0);
    }

    void draw(int mouseX, int mouseY) {
        int accent = Draw.accent();
        int h = height();
        Render.glow(x, y, x + W, y + h, 0xFF000000, 6, 0.5f);
        Render.box(x, y, x + W, y + h, 0xF0141418, 0xF0141418, true);
        Render.outline(x, y, x + W, y + h, Render.alpha(accent, 0.6f), true);
        int sx = x + 6, sy = y + 6, sw = 96, sh = 86;
        int pure = 0xFF000000 | Color.HSBtoRGB(hue, 1, 1);
        Render.gradientH(sx, sy, sx + sw, sy + sh, 0xFFFFFFFF, pure);
        Render.gradient(sx, sy, sx + sw, sy + sh, 0x00000000, 0xFF000000);
        int kx = sx + Math.round(saturation * sw), ky = sy + Math.round((1 - brightness) * sh);
        Draw.outline(kx - 2, ky - 2, kx + 2, ky + 2, 0xFFFFFFFF);

        int hx = x + 108;
        for (int i = 0; i < 6; i++) {
            int a = 0xFF000000 | Color.HSBtoRGB(i / 6f, 1, 1), b = 0xFF000000 | Color.HSBtoRGB((i + 1) / 6f, 1, 1);
            Render.gradient(hx, sy + i * sh / 6, hx + 10, sy + (i + 1) * sh / 6, a, b);
        }
        int hy = sy + Math.round(hue * sh);
        Draw.rect(hx - 1, hy - 1, hx + 11, hy + 1, 0xFFFFFFFF);

        int ax = x + 124, rgb = argb() & 0xFFFFFF;
        for (int i = 0; i < sh / 5 && !setting.opaque; i++) {
            for (int k = 0; k < 2; k++) {
                Draw.rect(ax + k * 5, sy + i * 5, ax + k * 5 + 5, sy + i * 5 + 5, (i + k) % 2 == 0 ? 0xFF808080 : 0xFFC0C0C0);
            }
        }
        if (!setting.opaque) {
            Render.gradient(ax, sy, ax + 10, sy + sh, 0xFF000000 | rgb, rgb);
            int ay = sy + Math.round((1 - alpha) * sh);
            Draw.rect(ax - 1, ay - 1, ax + 11, ay + 1, 0xFFFFFFFF);
        }

        for (int i = 0; i < PRESETS.length; i++) {
            int px = x + 142 + i / 5 * 20, py = sy + i % 5 * 17;
            Draw.rect(px, py, px + 14, py + 14, PRESETS[i]);
            Draw.outline(px - 1, py - 1, px + 15, py + 15, 0x60FFFFFF);
        }

        int ly = y + 98;
        Draw.text("Effect:", x + 6, ly + 3, Draw.TEXT);
        if (!corvid.Modules.theme.clean(x + 40, ly, x + 112, ly + 14, 0, effects ? accent : 0)) {
            Render.box(x + 40, ly, x + 112, ly + 14, 0xFF202026, 0xFF202026, true);
            Render.outline(x + 40, ly, x + 112, ly + 14, effects ? accent : 0x40FFFFFF, true);
        }
        Draw.text(Setting.EFFECTS[effect], x + 44, ly + 3, Draw.TEXT);
        Draw.text("v", x + 104, ly + 3, Draw.WEAK);
        if (effect != 0) {
            int sy2 = y + SPEED;
            double shown = Math.max(0.1, Math.min(1, speed));
            Draw.text("Speed:", x + 6, sy2 + 1, Draw.TEXT);
            int bx = x + 40, bw = 56, k = bx + (int) Math.round(bw * (shown - 0.1) / 0.9);
            if (!corvid.Modules.theme.cleanSlider(bx, sy2, bw, 9, 0, true, (float) ((shown - 0.1) / 0.9))) {
                Render.box(bx, sy2 + 3, bx + bw, sy2 + 6, 0xFF3A3A40, 0xFF3A3A40, true);
                Render.box(bx, sy2 + 3, k, sy2 + 6, accent, accent, true);
                Render.roundRect(k - 3, sy2, k + 3, sy2 + 9, 3, 0xFFFFFFFF);
            }
            Draw.text(String.format("%.1f", shown), x + 101, sy2 + 1, Draw.WEAK);
        }
        Draw.text("Hex:", x + 6, y + HEX, Draw.TEXT);
        if (!corvid.Modules.theme.clean(x + 30, y + HEX - 3, x + 112, y + HEX + 11, 0, hex.isFocused() ? accent : 0)) {
            Render.box(x + 30, y + HEX - 3, x + 112, y + HEX + 11, 0xFF202026, 0xFF202026, true);
            Render.outline(x + 30, y + HEX - 3, x + 112, y + HEX + 11, hex.isFocused() ? accent : 0x40FFFFFF, true);
        }
        hex.drawTextBox();
        int c = argb();
        Draw.text("R: " + (c >> 16 & 0xFF), x + 124, ly + 2, Draw.TEXT);
        Draw.text("G: " + (c >> 8 & 0xFF), x + 124, ly + 12, Draw.TEXT);
        Draw.text("B: " + (c & 0xFF), x + 124, ly + 22, Draw.TEXT);
        if (!setting.opaque) {
            Draw.text("A: " + Math.round(alpha * 100) + "%", x + 124, ly + 32, Draw.TEXT);
        }
        Draw.rect(x + 160, ly + 2, x + 180, ly + 22, setting.color());

        if (effects) {
            for (int i = 0; i < Setting.EFFECTS.length; i++) {
                int ey = ly + 14 + i * 12;
                boolean hover = mouseX >= x + 40 && mouseX < x + 112 && mouseY >= ey && mouseY < ey + 12;
                Draw.rect(x + 40, ey, x + 112, ey + 12, hover ? 0xFF34343C : 0xFF1A1A20);
                Draw.text(Setting.EFFECTS[i], x + 44, ey + 2, i == effect ? accent : Draw.TEXT);
            }
        }
    }

    /** A press inside the picker; false when it was outside, which closes it. */
    boolean click(int mx, int my) {
        int ly = y + 98;
        if (effects) {
            effects = false;
            if (mx >= x + 40 && mx < x + 112 && my >= ly + 14 && my < ly + 14 + 4 * 12) {
                effect = (my - ly - 14) / 12;
                apply();
                return true;
            }
        }
        if (!contains(mx, my)) {
            return false;
        }
        hex.mouseClicked(mx, my, 0);
        if (mx >= x + 40 && mx < x + 112 && my >= ly && my < ly + 14) {
            effects = true;
            return true;
        }
        for (int i = 0; i < PRESETS.length; i++) {
            int px = x + 142 + i / 5 * 20, py = y + 6 + i % 5 * 17;
            if (mx >= px && mx < px + 14 && my >= py && my < py + 14) {
                set(PRESETS[i]);
                return true;
            }
        }
        if (effect != 0 && my >= y + SPEED - 3 && my < y + SPEED + 12 && mx >= x + 36 && mx < x + 100) {
            dragging = 3;
            drag(mx, my);
            return true;
        }
        int sy = y + 6;
        if (my >= sy && my < sy + 86) {
            if (mx >= x + 6 && mx < x + 102) {
                dragging = 0;
            } else if (mx >= x + 106 && mx < x + 120) {
                dragging = 1;
            } else if (mx >= x + 122 && mx < x + 136 && !setting.opaque) {
                dragging = 2;
            }
            drag(mx, my);
        }
        return true;
    }

    void drag(int mx, int my) {
        if (dragging < 0) {
            return;
        }
        float fx = clamp((mx - x - 6) / 96f), fy = clamp((my - y - 6) / 86f);
        if (dragging == 0) {
            saturation = fx;
            brightness = 1 - fy;
        } else if (dragging == 3) {
            speed = 0.1 + Math.round(clamp((mx - x - 40) / 56f) * 9) / 10.0;
            apply();
            return;
        } else if (dragging == 1) {
            hue = Math.min(fy, 0.999f);
        } else {
            alpha = 1 - fy;
        }
        hex.setText(hexText());
        apply();
    }

    void release() {
        dragging = -1;
    }

    private static float clamp(float f) {
        return Math.max(0, Math.min(1, f));
    }

    private void set(int argb) {
        float[] hsb = Color.RGBtoHSB(argb >> 16 & 0xFF, argb >> 8 & 0xFF, argb & 0xFF, null);
        hue = hsb[0];
        saturation = hsb[1];
        brightness = hsb[2];
        hex.setText(hexText());
        apply();
    }

    /** A key while the picker is open: true when the hex field took it. */
    boolean key(char typed, int key) {
        if (!hex.isFocused()) {
            return false;
        }
        if (key == Keyboard.KEY_RETURN || key == Keyboard.KEY_ESCAPE) {
            hex.setFocused(false);
            return true;
        }
        if (hex.textboxKeyTyped(typed, key) && hex.getText().matches("[0-9a-fA-F]{6}")) {
            set(Integer.parseInt(hex.getText(), 16));
        }
        return true;
    }

    void tick() {
        hex.updateCursorCounter();
    }
}
