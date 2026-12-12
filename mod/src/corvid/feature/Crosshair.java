package corvid.feature;

import corvid.Module;
import corvid.Setting;
import net.minecraft.client.gui.Gui;

/** A crosshair of your own: length, gap, thickness, colour, dot and outline. */
public final class Crosshair extends Module {
    private final Setting length = add(Setting.number("length", "Length", 4, 1, 12, 1));
    private final Setting gap = add(Setting.number("gap", "Gap", 2, 0, 8, 1));
    private final Setting thickness = add(Setting.number("thickness", "Thickness", 1, 1, 4, 1));
    private final Setting color = add(Setting.color("color", "Colour", 0));
    private final Setting dot = add(Setting.bool("dot", "Centre dot", false));
    private final Setting outline = add(Setting.bool("outline", "Outline", true));

    public Crosshair() {
        super("crosshair", "Custom Crosshair", "Your own crosshair shape and colour", false);
    }

    /** False when the vanilla crosshair should be drawn (F3's axes, third person). */
    public boolean replaces() {
        return enabled() && !mc.gameSettings.showDebugInfo && mc.gameSettings.thirdPersonView == 0;
    }

    public void draw(int screenWidth, int screenHeight) {
        int cx = screenWidth / 2, cy = screenHeight / 2;
        int len = (int) length.get(), g = (int) gap.get(), t = (int) thickness.get();
        int lo = -(t / 2), hi = lo + t;
        int c = color.color();
        corvid.Render.beginRects();
        try {
            shape(cx, cy, len, g, lo, hi, c);
        } finally {
            corvid.Render.endRects();
        }
    }

    private void shape(int cx, int cy, int len, int g, int lo, int hi, int c) {
        if (outline.on()) {
            int o = 0xFF000000;
            corvid.Render.rect(cx + lo - 1, cy - g - len - 1, cx + hi + 1, cy - g + 1, o);
            corvid.Render.rect(cx + lo - 1, cy + g, cx + hi + 1, cy + g + len + 1, o);
            corvid.Render.rect(cx - g - len - 1, cy + lo - 1, cx - g + 1, cy + hi + 1, o);
            corvid.Render.rect(cx + g, cy + lo - 1, cx + g + len + 1, cy + hi + 1, o);
            if (dot.on()) {
                corvid.Render.rect(cx + lo - 1, cy + lo - 1, cx + hi + 1, cy + hi + 1, o);
            }
        }
        corvid.Render.rect(cx + lo, cy - g - len, cx + hi, cy - g, c);
        corvid.Render.rect(cx + lo, cy + g + 1, cx + hi, cy + g + len + 1, c);
        corvid.Render.rect(cx - g - len, cy + lo, cx - g, cy + hi, c);
        corvid.Render.rect(cx + g + 1, cy + lo, cx + g + len + 1, cy + hi, c);
        if (dot.on()) {
            corvid.Render.rect(cx + lo, cy + lo, cx + hi, cy + hi, c);
        }
    }
}
