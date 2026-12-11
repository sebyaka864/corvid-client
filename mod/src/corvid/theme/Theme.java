package corvid.theme;

import corvid.Module;
import corvid.Render;
import corvid.Setting;
import net.minecraft.client.gui.FontRenderer;

/**
 * The look of Corvid's screens and, if wanted, of every plain Minecraft button: a dark gradient, an accent outline
 * with a glow, and an optional animation. Off: Minecraft's buttons and a plain red accent.
 */
public final class Theme extends Module {
    private static final int DEFAULT_ACCENT = 0xFFE5263C;
    public final Setting hue = add(Setting.number("hue", "Accent colour (hue)", 355, 0, 360, 5));
    public final Setting saturation = add(Setting.number("saturation", "Accent saturation", 85, 0, 100, 5));
    public final Setting background = add(Setting.number("background", "Background brightness", 4, 0, 40, 1));
    public final Setting gradient = add(Setting.bool("gradient", "Gradient", true));
    public final Setting gradientStrength = add(Setting.number("gradientstrength", "Gradient strength", 40, 0, 100, 5));
    public final Setting glow = add(Setting.bool("glow", "Glow", true));
    public final Setting glowSize = add(Setting.number("glowsize", "Glow size", 4, 1, 8, 1));
    public final Setting outline = add(Setting.number("outline", "Outline opacity", 85, 0, 100, 5));
    public final Setting animation = add(Setting.choice("animation", "Animation", 1, "None", "Pulse", "Rainbow", "Wave"));
    public final Setting speed = add(Setting.number("speed", "Animation speed", 1, 0.25, 3, 0.25));
    public final Setting rounded = add(Setting.bool("rounded", "Rounded corners", true));
    public final Setting buttons = add(Setting.bool("buttons", "Theme Minecraft's buttons", true));

    public Theme() {
        super("theme", "Theme", "Black buttons with a glowing red outline and a gradient; every colour is yours to pick", true);
    }

    private double seconds() {
        return System.nanoTime() / 1e9 * speed.get();
    }

    /** The accent colour, animated (rainbow) if chosen. */
    public int accent() {
        if (!enabled()) {
            return DEFAULT_ACCENT;
        }
        float h = (float) hue.get();
        if (animation.index() == 2) {
            h += (float) (seconds() * 40 % 360);
        }
        return Render.hsb(h, (float) saturation.get() / 100, 1);
    }

    /** 0.7 to 1 and back with Pulse, 1 otherwise: how strong the glow is now. */
    public float pulse() {
        return enabled() && animation.index() == 1 ? (float) (0.85 + 0.15 * Math.sin(seconds() * Math.PI)) : 1;
    }

    public int backgroundTop() {
        int b = (int) Math.round(background.get() * 2.55);
        return 0xF0000000 | b << 16 | b << 8 | b;
    }

    public int backgroundBottom() {
        if (!enabled() || !gradient.on()) {
            return backgroundTop();
        }
        float strength = (float) gradientStrength.get() / 100 * 0.45f;
        if (animation.index() == 3) {
            strength *= (float) (0.6 + 0.4 * Math.sin(seconds() * 2));
        }
        return Render.mix(backgroundTop(), Render.withAlpha(accent(), 0xF0), strength);
    }

    public boolean round() {
        return !enabled() || rounded.on();
    }

    /** Whether plain Minecraft buttons are drawn in the theme. */
    public boolean styleButtons() {
        return enabled() && buttons.on();
    }

    /** A panel: dark gradient, accent frame, glow. */
    public void panel(int x1, int y1, int x2, int y2) {
        if (enabled() && glow.on()) {
            Render.glow(x1, y1, x2, y2, accent(), (int) glowSize.get() + 2, 0.35f * pulse());
        }
        Render.box(x1, y1, x2, y2, backgroundTop(), backgroundBottom(), round());
        Render.outline(x1, y1, x2, y2, Render.alpha(accent(), (float) outline.get() / 100), round());
    }

    /** A button in the theme. */
    public void button(FontRenderer font, int x, int y, int w, int h, boolean hover, boolean active, String text) {
        int accent = active ? accent() : 0xFF5A5A62;
        int top = backgroundTop(), bottom = backgroundBottom();
        if (hover && active) {
            top = Render.mix(top, Render.withAlpha(accent, 0xF0), 0.12f);
            bottom = Render.mix(bottom, Render.withAlpha(accent, 0xF0), 0.18f);
        }
        if (enabled() && glow.on() && active) {
            Render.glow(x, y, x + w, y + h, accent, (int) glowSize.get(), (hover ? 0.55f : 0.3f) * pulse());
        }
        Render.box(x, y, x + w, y + h, top, bottom, round());
        float edge = (float) (enabled() ? outline.get() / 100 : 0.85);
        Render.outline(x, y, x + w, y + h, Render.alpha(accent, hover ? 1 : edge), round());
        int color = !active ? 0xFF8A8A92 : hover ? Render.mix(0xFFFFFFFF, accent, 0.25f) : 0xFFF2F2F2;
        font.drawStringWithShadow(text, x + (w - font.getStringWidth(text)) / 2f, y + (h - 8) / 2f, color);
    }
}
