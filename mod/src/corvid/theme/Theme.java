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
    public final Setting buttonStyle = add(Setting.choice("buttonstyle", "Button style", 0, "Clean", "Glow"));
    private final Setting buttonColor = add(Setting.colorArgb("buttoncolor", "Button color", 0x8C0B0F18).showIf(this::cleanShown));
    private final Setting buttonHover = add(Setting.colorArgb("buttonhover", "Button color under the mouse", 0xA62A3448).showIf(this::cleanShown));
    private final Setting buttonEdge = add(Setting.colorArgb("buttonedge", "Button outline color", 0x46FFFFFF).showIf(this::cleanShown));
    private final Setting buttonEdgeHover = add(Setting.colorArgb("buttonedgehover", "Button outline under the mouse", 0xA0FFFFFF).showIf(this::cleanShown));
    private final Setting buttonLine = add(Setting.number("buttonline", "Button outline width", 1, 0, 4, 1).showIf(this::cleanShown));
    private final Setting buttonRadius = add(Setting.number("buttonradius", "Rounded corners", 2, 0, 10, 0.5)
            .about("For buttons, boxes and cards; 0 is square. The Glow style has one size: any above 0."));
    private final Setting buttonText = add(Setting.colorArgb("buttontext", "Button text color", 0xFFFFFFFF).showIf(this::cleanShown));
    private final Setting buttonShadow = add(Setting.bool("buttontextshadow", "Button text shadow", false).showIf(this::cleanShown));
    public final Setting background = add(Setting.number("background", "Background brightness", 4, 0, 40, 1));
    public final Setting gradient = add(Setting.bool("gradient", "Gradient", true).showIf(() -> !cleanShown()));
    public final Setting gradientStrength = add(Setting.number("gradientstrength", "Gradient strength", 40, 0, 100, 5).showIf(() -> !cleanShown()));
    public final Setting glow = add(Setting.bool("glow", "Glow", true).showIf(() -> !cleanShown()));
    public final Setting glowSize = add(Setting.number("glowsize", "Glow size", 4, 1, 8, 1).showIf(() -> !cleanShown()));
    public final Setting outline = add(Setting.number("outline", "Outline opacity", 85, 0, 100, 5).showIf(() -> !cleanShown()));
    public final Setting animation = add(Setting.choice("animation", "Animation", 1, "None", "Pulse", "Rainbow", "Wave"));
    public final Setting speed = add(Setting.number("speed", "Animation speed", 1, 0.25, 3, 0.25));
    /** The Mods and Settings window; at 85 as it always was. */
    public final Setting menuOpacity = add(Setting.number("menuopacity", "Corvid menu background opacity (%)", 85, 0, 100, 1));
    public final Setting panelOpacity = add(Setting.number("panelopacity", "Panel opacity (%)", 94, 10, 100, 2));
    public final Setting buttonOpacity = add(Setting.number("buttonopacity", "Button and slider opacity (%)", 94, 10, 100, 2).showIf(() -> !cleanShown()));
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
        super("theme", "Theme", "Clean see-through buttons and sliders with a thin outline, or glowing ones; every color is yours to pick", true);
    }

    private boolean cleanShown() {
        return buttonStyle.index() == 0;
    }

    public boolean clean() {
        return enabled() && buttonStyle.index() == 0;
    }

    /** How round the big menu windows are: always a little more than what is inside them. */
    public float windowCorner() {
        return 6 + corner();
    }

    private float corner() {
        return (float) buttonRadius.get();
    }

    /** A button, box or card in the clean look, lit from 0 to 1 under the mouse; false when another look is on. */
    public boolean clean(float x1, float y1, float x2, float y2, float lit) {
        return clean(x1, y1, x2, y2, lit, 0);
    }

    /** As above with an outline colour of its own (a focused field), 0 for the usual one. */
    public boolean clean(float x1, float y1, float x2, float y2, float lit, int edge) {
        if (!clean()) {
            return false;
        }
        cleanBox(x1, y1, x2, y2, corner(), Render.mix(buttonColor.color(), buttonHover.color(), lit),
                edge != 0 ? edge : Render.mix(buttonEdge.color(), buttonEdgeHover.color(), lit));
        return true;
    }

    /** The main action or the chosen item: filled with the accent. */
    public boolean cleanAccent(float x1, float y1, float x2, float y2, float lit) {
        if (!clean()) {
            return false;
        }
        cleanBox(x1, y1, x2, y2, corner(), Render.alpha(accent(), 0.45f + 0.25f * lit), Render.alpha(accent(), 0.9f));
        return true;
    }

    private void cleanBox(float x1, float y1, float x2, float y2, float r, int fill, int edge) {
        Render.smoothBox(x1, y1, x2, y2, r, fill, edge, (int) buttonLine.get());
    }

    /** A slider's box, filled up to its value (0 to 1) with the accent. */
    private boolean cleanSlider(int x, int y, int w, int h, float lit, boolean active, float value) {
        if (!clean(x, y, x + w, y + h, active ? lit : 0)) {
            return false;
        }
        int accent = active ? accent() : 0xFF5A5A62;
        float in = Math.min(1, h / 8f), at = x + in + (w - 2 * in) * Math.max(0, Math.min(1, value)), r = Math.max(0, corner() - in);
        if (at - x - in > 0.5f) {
            Render.roundRect(x + in, y + in, at, y + h - in, r, 0, Render.alpha(accent, 0.35f + 0.15f * lit));
        }
        return true;
    }

    /** A slider's knob: white with a dark rim. Returns its middle. */
    private static float knob(int x, int y, int w, int h, boolean active, float value) {
        float at = Math.max(x + 2, Math.min(x + w - 2, x + 1 + (w - 2) * value));
        Render.smoothBox(at - 3, y - 1, at + 3, y + h + 1, 2.5f, 0xE0101014, 0, 0);
        Render.smoothBox(at - 2, y, at + 2, y + h, 1.5f, active ? 0xFFFFFFFF : 0xFF8A8A92, 0, 0);
        return at;
    }

    private static final java.nio.DoubleBuffer PLANE = org.lwjgl.BufferUtils.createDoubleBuffer(4);

    /** Only what lies between x1 and x2 is drawn; unlike a scissor it follows a button that is sinking or growing. */
    private static void between(double x1, double x2) {
        for (int i = 0; i < 2; i++) {
            PLANE.clear();
            PLANE.put(i == 0 ? 1 : -1).put(0).put(0).put(i == 0 ? -x1 : x2).flip();
            org.lwjgl.opengl.GL11.glClipPlane(org.lwjgl.opengl.GL11.GL_CLIP_PLANE0 + i, PLANE);
            org.lwjgl.opengl.GL11.glEnable(org.lwjgl.opengl.GL11.GL_CLIP_PLANE0 + i);
        }
    }

    /** An on/off switch, `on` from 0 to 1 as it moves. */
    public boolean cleanToggle(int x, int y, float on) {
        if (!clean()) {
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
     * The accent colour with the animation applied, so every outline, toggle, slider and glow that uses it moves:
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

    /** The colour with the chosen opacity (panels or buttons); Minecraft's own when the theme is off. */
    private int opacity(int color, Setting setting) {
        return enabled() ? Render.withAlpha(color, (int) Math.round(setting.get() * 2.55)) : color;
    }

    public boolean round() {
        return !enabled() || buttonRadius.get() > 0;
    }

    public boolean styleButtons() {
        return enabled() && buttons.on();
    }

    public boolean menuArt() {
        return enabled() && menus.on();
    }

    public void slider(FontRenderer font, int x, int y, int w, int h, boolean hover, boolean active, String text, float value) {
        boolean clean = cleanSlider(x, y, w, h, corvid.gui.Draw.motion("slider-" + x + "-" + y, hover), active, value);
        if (!clean) {
            glowSlider(x, y, w, h, hover, active, value);
        }
        // Room for the knob at either end.
        int in = clean ? 3 : 0, color = textFade(!active ? 0xFF8A8A92 : clean ? buttonText.color() : 0xFFF2F2F2);
        label(font, text, x + in, y, w - 2 * in, h, color, !clean || buttonShadow.on());
        float at = knob(x, y, w, h, active, value);
        // The knob hides the words under it: there they are drawn again, dark on its white.
        between(at - 3, at + 3);
        label(font, text, x + in, y, w - 2 * in, h, color, false);
        between(at - 2, at + 2);
        label(font, text, x + in, y, w - 2 * in, h, textFade(0xFF101014), false);
        org.lwjgl.opengl.GL11.glDisable(org.lwjgl.opengl.GL11.GL_CLIP_PLANE0);
        org.lwjgl.opengl.GL11.glDisable(org.lwjgl.opengl.GL11.GL_CLIP_PLANE0 + 1);
    }

    private void glowSlider(int x, int y, int w, int h, boolean hover, boolean active, float value) {
        int accent = active ? accent() : 0xFF5A5A62;
        if (enabled() && glow.on() && active && hover) {
            Render.glow(x, y, x + w, y + h, accent, (int) glowSize.get(), 0.4f * pulse());
        }
        Render.box(x, y, x + w, y + h, opacity(backgroundTop(), buttonOpacity), opacity(backgroundBottom(), buttonOpacity), round());
        int fill = x + 1 + Math.round((w - 2) * Math.max(0, Math.min(1, value)));
        Render.gradientH(x + 1, y + 1, fill, y + h - 1, Render.alpha(accent, 0.15f), Render.alpha(accent, 0.55f));
        Render.outline(x, y, x + w, y + h, Render.alpha(accent, hover ? 1 : (float) (enabled() ? outline.get() / 100 : 0.85)), round());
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
        Render.smoothBox(x1, y1, x2, y2, windowCorner(), opacity(backgroundTop(), panelOpacity), clean() ? buttonEdge.color()
                : Render.alpha(accent(), (float) outline.get() / 100), 1);
    }

    public void panel(int x1, int y1, int x2, int y2) {
        if (clean()) {
            cleanBox(x1, y1, x2, y2, corner(), opacity(backgroundTop(), panelOpacity), buttonEdge.color());
            return;
        }
        if (enabled() && glow.on()) {
            Render.glow(x1, y1, x2, y2, accent(), (int) glowSize.get() + 2, 0.35f * pulse());
        }
        Render.box(x1, y1, x2, y2, opacity(backgroundTop(), panelOpacity), opacity(backgroundBottom(), panelOpacity), round());
        Render.outline(x1, y1, x2, y2, Render.alpha(accent(), (float) outline.get() / 100), round());
    }

    /** A panel without the glow, for the hotbar: a thin edge that stays inside its own bounds. */
    public void bar(int x1, int y1, int x2, int y2) {
        if (clean()) {
            cleanBox(x1, y1, x2, y2, corner(), opacity(backgroundTop(), panelOpacity), buttonEdge.color());
            return;
        }
        Render.box(x1, y1, x2, y2, opacity(backgroundTop(), panelOpacity), opacity(backgroundBottom(), panelOpacity), round());
        Render.outline(x1, y1, x2, y2, Render.alpha(accent(), (float) outline.get() / 200), round());
    }

    public void button(FontRenderer font, int x, int y, int w, int h, boolean hover, boolean active, String text) {
        button(font, x, y, w, h, hover ? 1 : 0, active, text);
    }

    /** `hover` from 0 to 1, so the mouse coming and going fades. */
    public void button(FontRenderer font, int x, int y, int w, int h, float hover, boolean active, String text) {
        int accent = active ? accent() : 0xFF5A5A62;
        float lit = active ? hover : 0;
        if (clean(x, y, x + w, y + h, lit)) {
            label(font, text, x, y, w, h, textFade(!active ? 0xFF8A8A92 : buttonText.color()), buttonShadow.on());
            return;
        }
        int top = backgroundTop(), bottom = backgroundBottom();
        top = Render.mix(top, Render.withAlpha(accent, 0xF0), 0.12f * lit);
        bottom = Render.mix(bottom, Render.withAlpha(accent, 0xF0), 0.18f * lit);
        if (enabled() && glow.on() && active) {
            Render.glow(x, y, x + w, y + h, accent, (int) glowSize.get(), (0.3f + 0.25f * lit) * pulse());
        }
        Render.box(x, y, x + w, y + h, opacity(top, buttonOpacity), opacity(bottom, buttonOpacity), round());
        float edge = (float) (enabled() ? outline.get() / 100 : 0.85);
        Render.outline(x, y, x + w, y + h, Render.alpha(accent, edge + (1 - edge) * hover), round());
        int color = !active ? 0xFF8A8A92 : Render.mix(0xFFF2F2F2, Render.mix(0xFFFFFFFF, accent, 0.25f), lit);
        label(font, text, x, y, w, h, textFade(color));
    }

    /** A label wider than its button (a bigger font, a longer translation) is drawn smaller so it stays inside. */
    /** A button's words, over what was drawn on it. */
    void label(FontRenderer font, String text, int x, int y, int w, int h, boolean active) {
        label(font, text, x, y, w, h, textFade(!active ? 0xFF8A8A92 : clean() ? buttonText.color() : 0xFFF2F2F2), !clean() || buttonShadow.on());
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
