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
            .about("0 is square. The Glow style has one size: any above 0."));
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
    public final Setting liquidGlass = add(Setting.bool("liquidglass", "Liquid Glass", false));
    public final Setting glassStyle = add(Setting.choice("glassstyle", "Glass style", 0, "Regular", "Clear", "Tinted", "Frosted"));
    public final Setting menusGlass = add(Setting.bool("glassmenus", "Glass on menus and buttons", true).showIf(() -> liquidGlass.on()));
    public final Setting inventoriesGlass = add(Setting.bool("glassinventories", "Glass on inventories and lists", true)
            .showIf(() -> liquidGlass.on()));
    public final Setting glassShine = add(Setting.number("glassshine", "Glass shine (%)", 100, 0, 200, 10).showIf(() -> liquidGlass.on()));
    public final Setting glassShadow = add(Setting.bool("glassshadow", "Shadow under glass", true).showIf(() -> liquidGlass.on()));
    public final Setting glassPointer = add(Setting.bool("glasspointer", "Light follows the mouse", true).showIf(() -> liquidGlass.on()));
    public final Setting hotbarGlass = add(Setting.bool("glasshotbar", "Glass on the hotbar", true).showIf(() -> liquidGlass.on()));
    public final Setting panelOpacity = add(Setting.number("panelopacity", "Panel opacity (%)", 94, 10, 100, 2));
    public final Setting buttonOpacity = add(Setting.number("buttonopacity", "Button and slider opacity (%)", 94, 10, 100, 2).showIf(() -> !cleanShown()));
    public final Setting buttons = add(Setting.bool("buttons", "Theme buttons and sliders", true));
    public final Setting hotbar = add(Setting.bool("hotbar", "Themed hotbar", true));
    public final Setting hotbarNumbers = add(Setting.bool("hotbarnumbers", "Hotbar slot numbers", false));
    public final Setting menus = add(Setting.bool("menus", "Corvid panorama, logo and menu backgrounds", true));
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

    /** The clean look is on: Liquid Glass, when on for menus, goes before it. */
    public boolean clean() {
        return enabled() && buttonStyle.index() == 0 && !glass();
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
    public boolean cleanSlider(int x, int y, int w, int h, float lit, boolean active, float value) {
        if (!clean(x, y, x + w, y + h, active ? lit : 0)) {
            return false;
        }
        int accent = active ? accent() : 0xFF5A5A62;
        float in = Math.min(1, h / 8f), at = x + in + (w - 2 * in) * Math.max(0, Math.min(1, value)), r = Math.max(0, corner() - in);
        if (at - x - in > 0.5f) {
            Render.roundRect(x + in, y + in, at, y + h - in, r, 0, Render.alpha(accent, 0.35f + 0.15f * lit));
        }
        float half = 1.5f + 0.5f * lit, knob = Math.max(x + half, Math.min(x + w - half, at));
        Render.smoothBox(knob - half, y, knob + half, y + h, half, active ? 0xFFFFFFFF : 0xFF8A8A92, 0, 0);
        return true;
    }

    /** An on/off switch, `on` from 0 to 1 as it moves. */
    public boolean cleanToggle(int x, int y, float on) {
        if (!clean()) {
            return false;
        }
        cleanBox(x, y, x + 20, y + 10, round() ? 5 : 0, Render.mix(buttonColor.color(), Render.alpha(accent(), 0.7f), on),
                Render.mix(buttonEdge.color(), Render.alpha(accent(), 0.9f), on));
        float knob = x + 2 + 10 * on;
        Render.smoothBox(knob, y + 2, knob + 6, y + 8, round() ? 3 : 0, Render.mix(0xFFB8B8C0, 0xFFFFFFFF, on), 0, 0);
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

    /** Liquid Glass is on at all: the default for mods with their own choice. */
    public boolean glassAny() {
        return enabled() && liquidGlass.on();
    }

    /** Glass on menus, windows and buttons. */
    public boolean glass() {
        return glassAny() && menusGlass.on();
    }

    public boolean glassInventories() {
        return glassAny() && inventoriesGlass.on();
    }

    /** Frosted: the HUD's glass blurs the game behind it, as in visionOS. */
    public boolean frosted() {
        return glassAny() && glassStyle.index() == 3;
    }

    public boolean glassHotbar() {
        return glassAny() && hotbarGlass.on();
    }

    /**
     * Liquid Glass: a clear pane over the blurred world (see Shaders), lit from above. A faint white body, brighter at
     * the top; a highlight over the upper part like light on a curved edge; a bright rim on top and a faint one
     * below, tinted a little by the accent. `lit` (0 to 1) brightens it, for hover.
     */
    public void glass(int x1, int y1, int x2, int y2, float lit) {
        // A soft shadow under the pane, deeper when it is lifted.
        if (glassShadow.on()) {
            Render.glow(x1, y1 + 1, x2, y2 + 1, 0xFF000000, 3, 0.10f + 0.08f * lit);
        }
        // Apple's variants: Regular frosts a little, Clear lets nearly everything through, Tinted is coloured glass.
        int style = glassStyle.index();
        int top = style == 1 ? Render.withAlpha(0xFFFFFF, Math.round(0x10 + 0x14 * lit))
                : style == 2 ? Render.withAlpha(Render.mix(0xFFFFFFFF, accent(), 0.55f), Math.round(0x48 + 0x20 * lit))
                : style == 3 ? Render.withAlpha(0xD8DCE4, Math.round(0x40 + 0x18 * lit))
                : Render.withAlpha(0xFFFFFF, Math.round(0x2C + 0x18 * lit));
        int bottom = style == 1 ? Render.withAlpha(0xFFFFFF, Math.round(0x04 + 0x0C * lit))
                : style == 2 ? Render.withAlpha(accent(), Math.round(0x30 + 0x18 * lit))
                : style == 3 ? Render.withAlpha(0xB8BCC8, Math.round(0x28 + 0x10 * lit))
                : Render.withAlpha(0xFFFFFF, Math.round(0x10 + 0x10 * lit));
        Render.box(x1, y1, x2, y2, top, bottom, true);
        glassLight(x1, y1, x2, y2, lit);
    }

    /**
     * Glass over the game itself (HUD, tab list, chat), where nothing behind is blurred: the body is `tint` (your
     * background colour, so text stays readable), with the same light as glass().
     */
    public void glassTinted(float x1, float y1, float x2, float y2, int tint) {
        if (Frost.draw(x1, y1, x2, y2)) {
            // Over the blur the pane is a grey veil like frosted glass, a little of your background colour in it.
            Render.roundRect(x1, y1, x2, y2, 3, Render.mix(Render.withAlpha(0x2A2C33, 0x70), Render.withAlpha(tint, 0x70), 0.35f));
            glassLight(Math.round(x1), Math.round(y1), Math.round(x2), Math.round(y2), 0);
            return;
        }
        Render.roundRect(x1, y1, x2, y2, 3, Render.mix(tint, Render.withAlpha(0xFFFFFF, tint >>> 24), 0.12f));
        glassLight(Math.round(x1), Math.round(y1), Math.round(x2), Math.round(y2), 0);
    }

    /**
     * 0 to 1 while a pane materializes (ThemedButtons sets it as buttons appear): Apple's glass does not just fade in,
     * its light does, so the rims grow out from the middle.
     */
    public static float materialize = 1;

    /** Where drawing is moved to (a Corvid window's corner), so the pointer's light lands under the mouse. */
    public static float offsetX, offsetY;
    private static long downAt;
    private static boolean wasDown;

    /** An alpha scaled by Glass shine. */
    private int shine(float alpha) {
        return Math.max(0, Math.min(255, Math.round(alpha * (float) glassShine.get() / 100)));
    }

    private void glassLight(int x1, int y1, int x2, int y2, float lit) {
        int accent = accent();
        int h = Math.max(2, (y2 - y1) * 2 / 5);
        Render.gradient(x1 + 2, y1 + 1, x2 - 2, y1 + h, Render.withAlpha(0xFFFFFF, shine(0x30 + 0x18 * lit)), 0x00FFFFFF);
        Render.outline(x1, y1, x2, y2, Render.alpha(Render.mix(0xFFFFFFFF, accent, 0.25f), Math.min(1, (0.35f + 0.35f * lit) * materialize * (float) glassShine.get() / 100)), true);
        // Lensing: the sides of a thick pane catch light, brightest near the top.
        int side = Render.withAlpha(0xFFFFFF, shine(0x40)), sideEnd = Render.withAlpha(0xFFFFFF, shine(0x08));
        Render.gradient(x1, y1 + 2, x1 + 1, y2 - 2, side, sideEnd);
        Render.gradient(x2 - 1, y1 + 2, x2, y2 - 2, side, sideEnd);
        float cx = (x1 + x2) / 2f, half = (x2 - x1 - 6) / 2f * materialize;
        int rim = Render.withAlpha(0xFFFFFF, shine(0x90 + 0x50 * lit));
        Render.rect(Math.round(cx - half), y1, Math.round(cx + half), y1 + 1, rim);
        Render.rect(Math.round(cx - half), y2 - 1, Math.round(cx + half), y2, Render.withAlpha(0xFFFFFF, shine(0x30)));
        if (lit > 0.01f && glassPointer.on()) {
            pointerLight(x1, y1, x2, y2, lit);
        }
    }

    /**
     * Glass under the mouse lights up from within, where the pointer is (Apple's glow from the fingertip), and the
     * top rim's highlight gathers above it.
     */
    private void pointerLight(int x1, int y1, int x2, int y2, float lit) {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
        net.minecraft.client.gui.ScaledResolution sr = new net.minecraft.client.gui.ScaledResolution(mc);
        float mx = org.lwjgl.input.Mouse.getX() * sr.getScaledWidth() / (float) mc.displayWidth;
        float my = sr.getScaledHeight() - org.lwjgl.input.Mouse.getY() * sr.getScaledHeight() / (float) mc.displayHeight - 1 - offsetY;
        mx -= offsetX;
        boolean down = org.lwjgl.input.Mouse.isButtonDown(0);
        if (down && !wasDown) {
            downAt = System.currentTimeMillis();
        }
        wasDown = down;
        float ry = (y2 - y1) / 2f - 1, rx = Math.min((x2 - x1) / 2f - 2, ry * 2.5f);
        if (rx <= 1 || ry <= 1) {
            return;
        }
        float cx = Math.max(x1 + rx + 1, Math.min(x2 - rx - 1, mx)), cy = Math.max(y1 + ry + 1, Math.min(y2 - ry - 1, my));
        Render.radial(cx, cy, rx, ry, Render.withAlpha(0xFFFFFF, Math.round(0x38 * lit)), 0x00FFFFFF);
        // A click energizes the glass: a light spreads out from under the pointer across the pane and fades.
        long age = System.currentTimeMillis() - downAt;
        if (age < 450) {
            float p = corvid.gui.Draw.apple(age / 450f), wide = rx + ((x2 - x1) / 2f - 1 - rx) * p;
            float px = Math.max(x1 + wide + 1, Math.min(x2 - wide - 1, mx));
            Render.radial(px, cy, wide, ry, Render.withAlpha(0xFFFFFF, Math.round(0x70 * (1 - p))), 0x00FFFFFF);
        }
        float sx = Math.max(x1 + 3, Math.min(x2 - 3, mx)), spread = Math.min(24, (x2 - x1) / 3f);
        Render.gradientH(Math.round(Math.max(x1 + 3, sx - spread)), y1, Math.round(sx), y1 + 1, 0x00FFFFFF, Render.withAlpha(0xFFFFFF, Math.round(0xFF * lit)));
        Render.gradientH(Math.round(sx), y1, Math.round(Math.min(x2 - 3, sx + spread)), y1 + 1, Render.withAlpha(0xFFFFFF, Math.round(0xFF * lit)), 0x00FFFFFF);
    }

    public boolean styleButtons() {
        return enabled() && buttons.on();
    }

    public boolean menuArt() {
        return enabled() && menus.on();
    }

    public void slider(FontRenderer font, int x, int y, int w, int h, boolean hover, boolean active, String text, float value) {
        int accent = active ? accent() : 0xFF5A5A62;
        if (glass()) {
            glass(x, y, x + w, y + h, hover ? 1 : 0);
            int fill = x + 1 + Math.round((w - 2) * Math.max(0, Math.min(1, value)));
            Render.gradientH(x + 1, y + 1, fill, y + h - 1, Render.alpha(accent, 0.1f), Render.alpha(accent, 0.4f));
            // Under the mouse the knob swells into a clear lens, as Liquid Glass sliders do while dragged.
            float lens = corvid.gui.Draw.motion("slider-" + x + "-" + y, hover), kx = Math.max(x + 3, Math.min(x + w - 3, fill));
            float kw = 2 + 3 * lens, kh = (h - 4) / 2f + 2 * lens, ky = y + h / 2f;
            Render.roundRect(kx - kw, ky - kh, kx + kw, ky + kh, Math.min(kw, kh), Render.mix(0xF0FFFFFF, 0x50FFFFFF, lens));
            Render.roundRect(kx - kw + 1, ky - kh + 0.5f, kx + kw - 1, ky - kh + 2.5f, 1, Render.withAlpha(0xFFFFFF, Math.round(0x50 + 0x90 * lens)));
            label(font, text, x, y, w, h, textFade(!active ? 0xFF8A8A92 : 0xFFFFFFFF));
            return;
        }
        if (cleanSlider(x, y, w, h, corvid.gui.Draw.motion("slider-" + x + "-" + y, hover), active, value)) {
            // Room for the knob at either end.
            label(font, text, x + 3, y, w - 6, h, textFade(!active ? 0xFF8A8A92 : buttonText.color()), buttonShadow.on());
            return;
        }
        if (enabled() && glow.on() && active && hover) {
            Render.glow(x, y, x + w, y + h, accent, (int) glowSize.get(), 0.4f * pulse());
        }
        Render.box(x, y, x + w, y + h, opacity(backgroundTop(), buttonOpacity), opacity(backgroundBottom(), buttonOpacity), round());
        int fill = x + 1 + Math.round((w - 2) * Math.max(0, Math.min(1, value)));
        Render.gradientH(x + 1, y + 1, fill, y + h - 1, Render.alpha(accent, 0.15f), Render.alpha(accent, 0.55f));
        Render.outline(x, y, x + w, y + h, Render.alpha(accent, hover ? 1 : (float) (enabled() ? outline.get() / 100 : 0.85)), round());
        int knob = Math.max(x + 1, Math.min(x + w - 3, fill - 1));
        Render.box(knob, y + 1, knob + 2, y + h - 1, Render.mix(0xFFFFFFFF, accent, 0.35f), Render.mix(0xFFFFFFFF, accent, 0.35f), false);
        int color = !active ? 0xFF8A8A92 : 0xFFF2F2F2;
        label(font, text, x, y, w, h, textFade(color));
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

    public void panel(int x1, int y1, int x2, int y2) {
        if (glass()) {
            glass(x1, y1, x2, y2, 0);
            return;
        }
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
        if (glassHotbar()) {
            glass(x1, y1, x2, y2, 0);
            return;
        }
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
        if (glass()) {
            glass(x, y, x + w, y + h, active ? hover : 0);
            label(font, text, x, y, w, h, textFade(!active ? 0xFF8A8A92 : 0xFFFFFFFF));
            return;
        }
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
