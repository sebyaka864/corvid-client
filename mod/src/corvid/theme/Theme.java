package corvid.theme;

import corvid.Module;
import corvid.Render;
import corvid.Setting;
import net.minecraft.client.gui.FontRenderer;

/**
 * The look of Corvid's screens and, if wanted, of every plain Minecraft button: see-through boxes with a thin outline and
 * an accent colour with an optional animation. Off: Minecraft's buttons and a plain red accent.
 */
public final class Theme extends Module {
    private static final int DEFAULT_ACCENT = 0xFFE5263C;
    private long choiceChecked;

    /**
     * A colour the launcher's theme picker left in config/corvid/theme-choice ("#rrggbb"): becomes the accent (and so the
     * Corvid badge others see) and the file is taken away. Checked every two seconds, so it applies while playing too.
     */
    public void launcherChoice() {
        long time = System.currentTimeMillis();
        if (time - choiceChecked < 2000) {
            return;
        }
        choiceChecked = time;
        java.io.File file = new java.io.File(net.minecraft.client.Minecraft.getMinecraft().mcDataDir, "config/corvid/theme-choice");
        if (!file.isFile()) {
            return;
        }
        try {
            String choice = new String(java.nio.file.Files.readAllBytes(file.toPath()), "UTF-8").trim();
            file.delete();
            if (choice.matches("#[0-9a-fA-F]{6}")) {
                accentColor.set(0xFF000000L | Long.parseLong(choice.substring(1), 16));
                corvid.Config.save();
            }
        } catch (java.io.IOException e) {
            System.out.println("[corvid] theme-choice: " + e);
        }
    }
    public final Setting accentColor = add(Setting.colorArgb("accent", "Accent color", Render.hsb(355, 0.85f, 1)));
    private final Setting buttonColor = add(Setting.colorArgb("buttoncolor", "Button color", 0x8C0B0F18));
    private final Setting buttonHover = add(Setting.colorArgb("buttonhover", "Button color under the mouse", 0xA62A3448));
    private final Setting buttonEdge = add(Setting.colorArgb("buttonedge", "Button outline color", 0x46FFFFFF));
    private final Setting buttonEdgeHover = add(Setting.colorArgb("buttonedgehover", "Button outline under the mouse", 0xA0FFFFFF));
    private final Setting buttonLine = add(Setting.number("buttonline", "Button outline width", 1, 0, 4, 1));
    private final Setting buttonRadius = add(Setting.number("buttonradius", "Rounded corners", 2, 0, 10, 0.5)
            .about("For buttons, boxes and cards; 0 is square."));
    private final Setting buttonText = add(Setting.colorArgb("buttontext", "Button text color", 0xFFFFFFFF));
    private final Setting buttonShadow = add(Setting.bool("buttontextshadow", "Button text shadow", false));
    public final Setting background = add(Setting.number("background", "Background brightness", 4, 0, 40, 1));
    public final Setting animation = add(Setting.choice("animation", "Animation", 1, "None", "Pulse", "Rainbow", "Wave"));
    public final Setting speed = add(Setting.number("speed", "Animation speed", 1, 0.25, 3, 0.25));
    /** The Mods and Settings window; at 85 as it always was. */
    public final Setting menuOpacity = add(Setting.number("menuopacity", "Corvid menu background opacity (%)", 85, 0, 100, 1));
    public final Setting panelOpacity = add(Setting.number("panelopacity", "Panel opacity (%)", 94, 10, 100, 2));
    public final Setting buttons = add(Setting.bool("buttons", "Theme buttons and sliders", true));
    public final Setting hotbar = add(Setting.bool("hotbar", "Themed hotbar", true));
    public final Setting hotbarNumbers = add(Setting.bool("hotbarnumbers", "Hotbar slot numbers", false));
    public final Setting menus = add(Setting.bool("menus", "Corvid panorama, logo and menu backgrounds", true));
    public final Setting smallMods = add(Setting.bool("smallmods", "Small mod squares", false));
    public final Setting sorting = add(Setting.bool("sorting", "Enhanced mod sorting (switched-on modules first)", false));
    public final Setting menuAnimations = add(Setting.bool("menuanimations", "Menu animations", true));
    public final Setting menuSpeed = add(Setting.number("menuspeed", "Menu animation speed", 1, 0.25, 3, 0.25)
            .showIf(() -> menuAnimations.on()));

    public Theme() {
        super("theme", "Theme", "Clean see-through buttons and sliders with a thin outline; every color is yours to pick", true);
    }

    /** How round the big menu windows are: always a little more than what is inside them. */
    public float windowCorner() {
        return 6 + corner();
    }

    /** How round buttons are. */
    public float corner() {
        return enabled() ? (float) buttonRadius.get() : 2;
    }

    /** A button, box or card in the clean look, lit from 0 to 1 under the mouse; false when the theme is off. */
    public boolean clean(float x1, float y1, float x2, float y2, float lit) {
        return clean(x1, y1, x2, y2, lit, 0);
    }

    /** As above with an outline colour of its own (a focused field), 0 for the usual one. */
    public boolean clean(float x1, float y1, float x2, float y2, float lit, int edge) {
        if (!enabled()) {
            return false;
        }
        cleanBox(x1, y1, x2, y2, corner(), Render.mix(buttonColor.color(), buttonHover.color(), lit),
                edge != 0 ? edge : Render.mix(buttonEdge.color(), buttonEdgeHover.color(), lit));
        return true;
    }

    /** The main action or the chosen item: filled with the accent. */
    public boolean cleanAccent(float x1, float y1, float x2, float y2, float lit) {
        if (!enabled()) {
            return false;
        }
        cleanBox(x1, y1, x2, y2, corner(), Render.alpha(accent(), 0.45f + 0.25f * lit), Render.alpha(accent(), 0.9f));
        return true;
    }

    private void cleanBox(float x1, float y1, float x2, float y2, float r, int fill, int edge) {
        Render.smoothBox(x1, y1, x2, y2, r, fill, edge, (int) buttonLine.get());
    }

    /** An on/off switch, `on` from 0 to 1 as it moves. */
    public boolean cleanToggle(int x, int y, float on) {
        if (!enabled()) {
            return false;
        }
        // Always a pill, whatever the corners of the rest: its knob slides along it.
        cleanBox(x, y, x + 20, y + 10, 5, Render.mix(buttonColor.color(), Render.alpha(accent(), 0.7f), on),
                Render.mix(buttonEdge.color(), Render.alpha(accent(), 0.9f), on));
        float knob = x + 1 + 10 * on;
        Render.smoothBox(knob, y + 1, knob + 8, y + 9, 4, Render.mix(0xFFB8B8C0, 0xFFFFFFFF, on), 0, 0);
        return true;
    }

    /** Before 0.10.32 the accent was a hue and a saturation. */
    @Override
    protected void migrate(com.google.gson.JsonObject settings) {
        com.google.gson.JsonElement rounded = settings.remove("rounded");
        if (rounded != null && rounded.getAsDouble() == 0) {
            settings.addProperty("buttonradius", 0);
        }
        if (settings.has("hue") && !settings.has("accent")) {
            float h = settings.get("hue").getAsFloat();
            float s = settings.has("saturation") ? settings.get("saturation").getAsFloat() / 100 : 0.85f;
            settings.addProperty("accent", (double) (Render.hsb(h, s, 1) & 0xFFFFFFFFL));
        }
    }

    private double seconds() {
        return System.nanoTime() / 1e9 * speed.get();
    }

    /**
     * The accent colour with the animation applied, so every outline, toggle and slider that uses it moves:
     * Pulse breathes it darker and back, Rainbow turns its hue all the way round, Wave sways the hue to either side.
     */
    public int accent() {
        if (!enabled()) {
            return DEFAULT_ACCENT;
        }
        int c = accentColor.color();
        switch (animation.index()) {
            case 1:
                return Render.mix(c, c & 0xFF000000, (float) (0.175 - 0.175 * Math.sin(seconds() * Math.PI)));
            case 2:
                return shiftHue(c, (float) (seconds() * 40 % 360));
            case 3:
                return shiftHue(c, (float) (28 * Math.sin(seconds() * 2)));
            default:
                return c;
        }
    }

    private static int shiftHue(int c, float degrees) {
        float[] hsb = java.awt.Color.RGBtoHSB(c >> 16 & 0xFF, c >> 8 & 0xFF, c & 0xFF, null);
        return c & 0xFF000000 | java.awt.Color.HSBtoRGB(hsb[0] + degrees / 360, hsb[1], hsb[2]) & 0xFFFFFF;
    }

    public int backgroundTop() {
        int b = (int) Math.round(background.get() * 2.55);
        return 0xF0000000 | b << 16 | b << 8 | b;
    }

    private int panelColor() {
        return enabled() ? Render.withAlpha(backgroundTop(), (int) Math.round(panelOpacity.get() * 2.55)) : backgroundTop();
    }

    public boolean styleButtons() {
        return enabled() && buttons.on();
    }

    public boolean menuArt() {
        return enabled() && menus.on();
    }

    /** The words and icons of what cannot be pressed. */
    static final int OFF = 0xFFB0B0B8;

    /** What cannot be pressed is darker: its grey words were lost on a see-through button over a bright sky. */
    private void shade(int x, int y, int w, int h) {
        Render.smoothBox(x, y, x + w, y + h, corner(), 0x70000000, 0, 0);
    }

    /** A button filled with the accent up to its value, with a handle there: under the words, never over them. */
    public void slider(FontRenderer font, int x, int y, int w, int h, boolean hover, boolean active, String text, float value) {
        float lit = active ? corvid.gui.Draw.motion("slider-" + x + "-" + y, hover) : 0;
        int accent = active ? accent() : 0xFF5A5A62;
        // Minecraft's sliders have their value under the mouse between 4 pixels from either end.
        float at = x + 4 + (w - 8) * Math.max(0, Math.min(1, value));
        clean(x, y, x + w, y + h, lit);
        if (!active) {
            shade(x, y, w, h);
        }
        Render.roundRect(x + 1, y + 1, at, y + h - 1, Math.max(0, corner() - 1), 0, Render.alpha(accent, 0.4f + 0.15f * lit));
        // Empty or full, only the handle tells it from a button: it stands out of the box, and is light where no word is on it.
        float words = Math.min(font.getStringWidth(text), w - 18) / 2f, clear = Math.max(0, Math.min(1, (Math.abs(at - x - w / 2f) - words - 2) / 2));
        Render.smoothBox(at - 2.5f, y - 1.5f, at + 2.5f, y + h + 1.5f, 2.5f, 0x90000000, 0, 0);
        Render.smoothBox(at - 2, y - 1, at + 2, y + h + 1, 2, Render.mix(accent, active ? 0xFFFFFFFF : Theme.OFF, 0.75f * clear), 0, 0);
        // Long words stop short of where the handle stands at either end, and are drawn smaller when that leaves too little.
        label(font, text, x + 6, y, w - 12, h, active);
    }

    /** A button with an icon before its words, or only the icon. */
    void iconButton(FontRenderer font, int x, int y, int w, int h, float hover, boolean active, String icon, String text) {
        button(font, x, y, w, h, hover, active, "");
        int words = text.isEmpty() ? 0 : Math.min(font.getStringWidth(text), w - 22), left = x + (w - 10 - (words > 0 ? words + 4 : 0)) / 2;
        corvid.gui.Icons.draw(icon, left + 5, y + h / 2, 10, active ? buttonText.color() : OFF);
        if (words > 0) {
            label(font, text, left + 11, y, words + 6, h, active);
        }
    }

    /** The language button: a themed button with a drawn globe. */
    public void globe(int x, int y, int w, int h, boolean hover, boolean active) {
        button(net.minecraft.client.Minecraft.getMinecraft().fontRendererObj, x, y, w, h, hover, active, "");
        int c = hover ? Render.mix(0xFFFFFFFF, accent(), 0.3f) : 0xFFE6E6EC;
        float cx = x + w / 2f, cy = y + h / 2f, r = Math.min(w, h) / 2f - 4;
        Render.ellipse(cx, cy, r, r, c);
        Render.ellipse(cx, cy, r * 0.45f, r, c);
        Render.line(cx - r, cy, cx + r, cy, c);
        Render.line(cx, cy - r, cx, cy + r, c);
        Render.line(cx - r * 0.85f, cy - r * 0.5f, cx + r * 0.85f, cy - r * 0.5f, c);
        Render.line(cx - r * 0.85f, cy + r * 0.5f, cx + r * 0.85f, cy + r * 0.5f, c);
    }

    /** A whole screen's panel (Friends): as round as the menu windows. */
    public void window(int x1, int y1, int x2, int y2) {
        Render.smoothBox(x1, y1, x2, y2, windowCorner(), panelColor(), enabled() ? buttonEdge.color() : Render.alpha(accent(), 0.85f), 1);
    }

    public void panel(int x1, int y1, int x2, int y2) {
        if (enabled()) {
            cleanBox(x1, y1, x2, y2, corner(), panelColor(), buttonEdge.color());
            return;
        }
        Render.box(x1, y1, x2, y2, panelColor(), panelColor(), true);
        Render.outline(x1, y1, x2, y2, Render.alpha(accent(), 0.85f), true);
    }

    /** The hotbar's selected slot, one pixel inside the panel under it, its corners bent along the panel's. */
    public void selected(float x1, float y1, float x2, float y2) {
        float r = Math.max(0, corner() - 1);
        Render.smoothBox(x1, y1, x2, y2, r, Render.alpha(accent(), 0.3f), Render.alpha(accent(), 0.95f), Math.max(1, (int) buttonLine.get()));
    }

    public void button(FontRenderer font, int x, int y, int w, int h, boolean hover, boolean active, String text) {
        button(font, x, y, w, h, hover ? 1 : 0, active, text);
    }

    /** `hover` from 0 to 1, so the mouse coming and going fades. */
    public void button(FontRenderer font, int x, int y, int w, int h, float hover, boolean active, String text) {
        int accent = active ? accent() : 0xFF5A5A62;
        float lit = active ? hover : 0;
        if (clean(x, y, x + w, y + h, lit)) {
            if (!active) {
                shade(x, y, w, h);
            }
            label(font, text, x, y, w, h, textFade(!active ? OFF : buttonText.color()), buttonShadow.on());
            return;
        }
        Render.box(x, y, x + w, y + h, Render.mix(backgroundTop(), Render.withAlpha(accent, 0xF0), 0.12f * lit),
                Render.mix(backgroundTop(), Render.withAlpha(accent, 0xF0), 0.18f * lit), true);
        Render.outline(x, y, x + w, y + h, Render.alpha(accent, 0.85f + 0.15f * hover), true);
        int color = !active ? OFF : Render.mix(0xFFF2F2F2, Render.mix(0xFFFFFFFF, accent, 0.25f), lit);
        label(font, text, x, y, w, h, textFade(color));
    }

    /** A label wider than its button (a bigger font, a longer translation) is drawn smaller so it stays inside. */
    /** A button's words, over what was drawn on it. */
    void label(FontRenderer font, String text, int x, int y, int w, int h, boolean active) {
        label(font, text, x, y, w, h, textFade(!active ? OFF : enabled() ? buttonText.color() : 0xFFF2F2F2), !enabled() || buttonShadow.on());
    }

    private static void label(FontRenderer font, String text, int x, int y, int w, int h, int color) {
        label(font, text, x, y, w, h, color, true);
    }

    private static void label(FontRenderer font, String text, int x, int y, int w, int h, int color, boolean shadow) {
        int width = font.getStringWidth(text);
        if (width <= w - 6) {
            font.drawString(text, x + (w - width) / 2f, y + (h - 8) / 2f, color, shadow);
            return;
        }
        float fit = (w - 6f) / width;
        net.minecraft.client.renderer.GlStateManager.pushMatrix();
        net.minecraft.client.renderer.GlStateManager.translate(x + w / 2f, y + h / 2f, 0);
        net.minecraft.client.renderer.GlStateManager.scale(fit, fit, 1);
        font.drawString(text, -width / 2f, -4, color, shadow);
        net.minecraft.client.renderer.GlStateManager.popMatrix();
    }

    /**
     * Text fading with Render.fade: blending on (without it the font's alpha does nothing), and alpha kept at 4 or
     * more, as Minecraft's font draws less as opaque.
     */
    private static int textFade(int color) {
        if (Render.fade >= 1) {
            return color;
        }
        net.minecraft.client.renderer.GlStateManager.enableBlend();
        net.minecraft.client.renderer.GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        return Render.withAlpha(color, Math.max(4, Render.faded(color)));
    }
}
