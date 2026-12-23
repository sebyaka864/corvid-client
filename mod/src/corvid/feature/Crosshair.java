package corvid.feature;

import org.lwjgl.opengl.GL11;

import corvid.Module;
import corvid.Setting;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.monster.IMob;
import net.minecraft.entity.player.EntityPlayer;

/** A crosshair of your own: its shape, size, colours (by what you aim at), dot and outline, and where it shows. */
public final class Crosshair extends Module {
    public static final int CUSTOM = 0, PRESET = 1, CANVAS = 2;
    /** Which of its three crosshairs is used: the tab open on its page. */
    public final Setting mode = add(Setting.choice("mode", "Crosshair", CUSTOM, "Custom", "Preset", "Canvas"));
    private final Setting type = add(Setting.choice("type", "Crosshair Type", 0, "Cross", "Circle", "Arrow", "Triangle", "Square", "Dot",
            "Circle Dot", "X", "None"));
    private final Setting width = add(Setting.number("width", "Width", 5, 1, 40, 1));
    private final Setting height = add(Setting.number("height", "Height", 5, 1, 40, 1));
    private final Setting gap = add(Setting.number("gap", "Gap", 0, 0, 40, 1));
    private final Setting thickness = add(Setting.number("thickness", "Thickness", 2, 1, 10, 1));
    private final Setting color = add(Setting.color("color", "Color", 0));
    private final Setting colored = add(Setting.bool("colored", "Color", true).swatch(color)
            .about("Off, it takes the opposite of the color behind it, as Minecraft's own does"));
    private final Setting outlineColor = add(Setting.color("outlinecolor", "Outline color", 10));
    private final Setting outline = add(Setting.bool("outline", "Outline", true).swatch(outlineColor));
    private final Setting dotColor = add(Setting.color("dotcolor", "Dot color", 0));
    private final Setting dot = add(Setting.bool("dot", "Dot", false).swatch(dotColor));
    private final Setting dotSize = add(Setting.number("dotsize", "Dot Size", 1, 1, 10, 1).showIf(this::dotted));

    private final Setting dotType = add(Setting.choice("dottype", "Dot Type", 0, "Circle", "Square").showIf(this::dotted));
    private final Setting withGui = add(Setting.bool("guiscale", "Gui Mod Crosshair Scale", true).about("Grows and shrinks with Minecraft's GUI Scale; off, it stays as at GUI Scale Normal"));
    private final Setting dotOutline = add(Setting.bool("dotoutline", "Crosshair Dot Outline", true).showIf(() -> dotted() && outline.on()));
    private final Setting outlineSize = add(Setting.number("outlinesize", "Outline Size", 1, 1, 10, 1).showIf(() -> outline.on()));
    private final Setting inThirdPerson = add(Setting.bool("inthirdperson", "Show in Third Person", false));
    private final Setting hostileColor = add(Setting.color("hostilecolor", "Hostile Color", 2));
    private final Setting hostile = add(Setting.bool("hostile", "Highlight Hostile Mobs", false).swatch(hostileColor));
    private final Setting passiveColor = add(Setting.color("passivecolor", "Passive Color", 4));
    private final Setting passive = add(Setting.bool("passive", "Highlight Passive Mobs", false).swatch(passiveColor));
    private final Setting playerColor = add(Setting.color("playercolor", "Player Color", 5));
    private final Setting players = add(Setting.bool("players", "Highlight Players", false).swatch(playerColor));
    private final Setting inF3 = add(Setting.bool("inf3", "Visible in Debug Screen", false));
    private final Setting inSpectator = add(Setting.bool("inspectator", "Visible in Spectator Mode", true));
    private final Setting inF1 = add(Setting.bool("inf1", "Visible in Hide GUI", false));
    private final Setting bow = add(Setting.bool("bow", "Dynamic Bow Animation", false).about("The crosshair opens when you start to draw a bow and closes as it charges"));
    private final Setting hitSpread = add(Setting.bool("hitspread", "Dynamic Attack Animation", true).about("The crosshair opens for a moment when your hit lands"));
    private final Setting healthColor = add(Setting.color("healthcolor", "Health color shift color", 1));
    private final Setting healthShift = add(Setting.bool("healthshift", "Health Color Shift", false).swatch(healthColor).about("Another color on a target low on health"));
    private final Setting scale = add(Setting.number("scale", "Size Multiplier", 1, 1, 4, 0.1));
    private final Setting threshold = add(Setting.number("threshold", "Health Color Shift Threshold (hearts)", 4.5, 0.5, 10, 0.5)
            .showIf(() -> healthShift.on()));

    private final Setting presetColor = add(Setting.color("presetcolor", "Color", 0));
    private final Setting presetColored = add(Setting.bool("presetcolored", "Color", true).swatch(presetColor)
            .about("Off, it takes the opposite of the color behind it; a saved drawing keeps its own colors"));
    private final Setting presetScale = add(Setting.choice("presetscale", "Scale", 0, "Auto", "Small", "Medium", "Large"));
    private final Setting presetExtra = add(Setting.number("presetextra", "Extra Scaling", 0, -0.5, 0.5, 0.01));
    /** The preset in use: one of Corvid's, or the file of a saved drawing when `presetfile` names one. */
    public final Setting preset = add(Setting.number("preset", "Preset", 0, 0, CrosshairPicture.OWN.size() - 1, 1));
    public final Setting presetFile = add(Setting.text("presetfile", "Saved preset", ""));

    public final Setting canvasSize = add(Setting.choice("canvassize", "Canvas size", 0, "16x", "32x", "64x"));
    public final Setting mirror = add(Setting.choice("mirror", "Mirror", 0, "None", "Horizontal", "Vertical", "Quadrant"));
    public final Setting pencil = add(Setting.color("pencil", "Pencil Color", 0));
    /** The drawing, as a PNG in Base64. */
    private final Setting drawing = add(Setting.text("drawing", "Drawing", ""));
    private CrosshairPicture canvas;
    private String canvasText;

    /** The rows of each tab beside its picture, and those under Advanced. */
    public final Setting[] customRows = {type, width, height, gap, thickness, colored, outline, dot, dotSize}, canvasRows = {canvasSize, mirror, pencil},
            presetRows = {presetColored, presetScale, presetExtra}, customAdvanced = {dotType, withGui, dotOutline, outlineSize, scale},
            advanced = {inThirdPerson, hostile, passive, players, inF3, inSpectator, inF1, bow, hitSpread, healthShift, threshold};
    /** What a Custom crosshair saved to presets keeps. */
    private final Setting[] kept = {type, width, height, gap, thickness, colored, color, outline, outlineColor, outlineSize, dot, dotColor, dotSize, dotType,
        dotOutline, scale};

    public Crosshair() {
        super("crosshair", "Custom Crosshair", "Customize your in-game crosshair", false);
    }

    private boolean dotted() {
        return dot.on() || type.index() == 5 || type.index() == 6;
    }

    /** Before 0.11 the arms had one length (1-12) and the thickness went to 4. */
    @Override
    protected void migrate(com.google.gson.JsonObject settings) {
        if (settings.has("length") && !settings.has("width")) {
            settings.addProperty("width", settings.get("length").getAsDouble());
            settings.addProperty("height", settings.get("length").getAsDouble());
        }
        settings.remove("length");
    }

    /** False when the vanilla crosshair should be drawn (F3's axes): the HUD's crosshair event is then left alone. */
    public boolean replaces() {
        return enabled() && !(mc.gameSettings.showDebugInfo && !inF3.on());
    }

    /** Whether it shows now; called once it replaces the vanilla one. */
    private boolean shown() {
        if (mc.playerController != null && mc.playerController.isSpectator() && !inSpectator.on()) {
            return false;
        }
        return mc.gameSettings.thirdPersonView == 0 || inThirdPerson.on();
    }

    /** With F1 the HUD is not drawn at all: called after the frame, it draws the crosshair over it. */
    public void drawHidden() {
        if (!enabled() || !inF1.on() || !mc.gameSettings.hideGUI || mc.currentScreen != null || mc.theWorld == null) {
            return;
        }
        mc.entityRenderer.setupOverlayRendering();
        net.minecraft.client.gui.ScaledResolution res = new net.minecraft.client.gui.ScaledResolution(mc);
        draw(res.getScaledWidth(), res.getScaledHeight());
    }

    /** The colour for what you aim at, or 0 for its own. */
    private int highlight() {
        Entity target = mc.objectMouseOver != null ? mc.objectMouseOver.entityHit : null;
        if (target == null) {
            target = mc.pointedEntity;
        }
        if (target instanceof EntityLivingBase && healthShift.on() && ((EntityLivingBase) target).getHealth() / 2 <= threshold.get()) {
            return healthColor.color();
        }
        if (target instanceof EntityPlayer && players.on()) {
            return playerColor.color();
        }
        if (target instanceof IMob && hostile.on()) {
            return hostileColor.color();
        }
        if (target instanceof EntityLivingBase && !(target instanceof EntityPlayer) && !(target instanceof IMob) && passive.on()) {
            return passiveColor.color();
        }
        return 0;
    }

    /** The drawing, on a canvas of the size picked. */
    public CrosshairPicture canvas() {
        int size = 16 << canvasSize.index();
        if (canvas == null || !drawing.text().equals(canvasText)) {
            canvasText = drawing.text();
            try {
                canvas = canvasText.isEmpty() ? null : CrosshairPicture.read(java.util.Base64.getDecoder().decode(canvasText));
            } catch (IllegalArgumentException e) {
                canvas = null;
            }
            if (canvas == null) {
                canvas = new CrosshairPicture(size);
            }
        }
        if (canvas.size != size) {
            canvas(canvas.resized(size));
        }
        return canvas;
    }

    /** Another drawing, or the same one after a change. */
    public void canvas(CrosshairPicture picture) {
        canvas = picture;
        canvasText = picture.text();
        drawing.setText(canvasText);
    }

    /** In a shared profile, the saved preset's picture: its file is only on the computer of whoever shares it. */
    public static final String PRESET_PICTURE = "presetpicture";

    /** The picture a profile's crosshair settings show, to share with it: {setting, picture as text}; null when it needs none. */
    public static String[] picture(com.google.gson.JsonObject settings) {
        try {
            int mode = settings.get("mode").getAsInt();
            if (mode == CANVAS && !settings.get("drawing").getAsString().isEmpty()) {
                return new String[] {"drawing", settings.get("drawing").getAsString()};
            }
            for (CrosshairPicture.Saved s : CrosshairPicture.saved()) {
                if (mode == PRESET && s.picture != null && s.file.getName().equals(settings.get("presetfile").getAsString())) {
                    return new String[] {PRESET_PICTURE, s.picture.text()};
                }
            }
        } catch (RuntimeException e) {
            // Saved before these settings, or by hand: shared without a picture.
        }
        return null;
    }

    /** A shared profile's crosshair settings, about to be saved here: its preset's picture becomes one of yours, and your own drawing is kept as one. */
    public void receive(com.google.gson.JsonObject settings) {
        com.google.gson.JsonElement preset = settings.remove(PRESET_PICTURE);
        settings.addProperty("presetfile", preset == null ? "" : CrosshairPicture.keep(CrosshairPicture.shared(preset.getAsString())));
        if (settings.has("drawing") && java.util.Arrays.stream(canvas().argb).anyMatch(pixel -> pixel != 0)) {
            CrosshairPicture.keep(canvas());
        }
    }

    public java.util.Properties custom() {
        java.util.Properties p = new java.util.Properties();
        for (Setting s : kept) {
            p.setProperty(s.id, String.valueOf(s.get()));
        }
        return p;
    }

    /** Takes a saved Custom crosshair's settings. */
    public void custom(java.util.Properties p) {
        for (Setting s : kept) {
            try {
                s.set(Double.parseDouble(p.getProperty(s.id, String.valueOf(s.defaultValue))));
            } catch (NumberFormatException e) {
                s.reset();
            }
        }
    }

    /** The preset in use, one of Corvid's or a saved drawing. */
    public CrosshairPicture presetPicture() {
        for (CrosshairPicture.Saved s : CrosshairPicture.saved()) {
            if (s.picture != null && s.file.getName().equals(presetFile.text())) {
                return s.picture;
            }
        }
        return CrosshairPicture.OWN.get(preset.index());
    }

    public void draw(int screenWidth, int screenHeight) {
        if (shown()) {
            // The window's exact middle: a size that is not a multiple of the GUI scale is rounded in screenWidth.
            float gui = new net.minecraft.client.gui.ScaledResolution(mc).getScaleFactor();
            paint(mode.index() == CUSTOM ? screenWidth / 2f : mc.displayWidth / 2f / gui, mode.index() == CUSTOM ? screenHeight / 2f : mc.displayHeight / 2f / gui,
                    highlight(), opening());
        }
    }

    /** The crosshair in use around x, y, in `target` when that is a colour, its gap opened by `open`. */
    public void paint(float x, float y, int target, float open) {
        int gui = new net.minecraft.client.gui.ScaledResolution(mc).getScaleFactor(), as = withGui.on() ? gui : 2;
        if (mode.index() == PRESET) {
            CrosshairPicture p = presetPicture();
            boolean own = CrosshairPicture.OWN.contains(p);
            double px = presetScale.index() == 0 ? unit(p, gui) : presetScale.index();
            picture(p, x, y, px * (1 + presetExtra.get()) * (1 + open / 10), gui, target != 0 ? target : presetColored.on() ? presetColor.color() : 0,
                    own && target == 0 && !presetColored.on());
        } else if (mode.index() == CANVAS) {
            CrosshairPicture p = canvas();
            picture(p, x, y, unit(p, gui) * (1 + open / 10), gui, target, false);
        } else {
            custom(x, y, scale.get() * as / gui, target, open);
        }
    }

    /** Screen pixels to a picture's pixel: together about 16 GUI pixels, as Minecraft's own crosshair, and never less than one. */
    private static int unit(CrosshairPicture p, int gui) {
        return Math.max(1, Math.round(gui * 16f / Math.max(15, p.size)));
    }

    private static void state(boolean opposite) {
        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        if (opposite) {
            GlStateManager.tryBlendFuncSeparate(775, 769, 1, 0);
        } else {
            GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        }
        GlStateManager.disableCull();
    }

    private static void restore() {
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.enableCull();
        GlStateManager.enableTexture2D();
        GlStateManager.color(1, 1, 1, 1);
    }

    /** A picture with its middle at x, y, its pixels `px` screen pixels wide, on the screen's own pixels; all in `tint` unless that is 0. */
    public static void picture(CrosshairPicture p, float x, float y, double px, int gui, int tint, boolean opposite) {
        int[] at = CrosshairPicture.edges(p.size, px);
        int total = at[p.size], left = (int) Math.floor(x * gui - total / 2f), top = (int) Math.floor(y * gui - total / 2f);
        state(opposite);
        WorldRenderer w = Tessellator.getInstance().getWorldRenderer();
        w.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        for (int row = 0; row < p.size; row++) {
            for (int from = 0, to; from < p.size; from = to) {
                int c = p.argb[row * p.size + from];
                to = from + 1;
                while (to < p.size && p.argb[row * p.size + to] == c) {
                    to++;
                }
                if (c >>> 24 == 0) {
                    continue;
                }
                if (tint != 0) {
                    c = (c >>> 24) * (tint >>> 24) / 255 << 24 | tint & 0xFFFFFF;
                }
                float x1 = (left + at[from]) / (float) gui, x2 = (left + at[to]) / (float) gui;
                float y1 = (top + at[row]) / (float) gui, y2 = (top + at[row + 1]) / (float) gui;
                int r = c >> 16 & 0xFF, g = c >> 8 & 0xFF, b = c & 0xFF, a = c >>> 24;
                w.pos(x1, y2, 0).color(r, g, b, a).endVertex();
                w.pos(x2, y2, 0).color(r, g, b, a).endVertex();
                w.pos(x2, y1, 0).color(r, g, b, a).endVertex();
                w.pos(x1, y1, 0).color(r, g, b, a).endVertex();
            }
        }
        Tessellator.getInstance().draw();
        restore();
    }

    /** How far the Custom crosshair reaches from its middle, to fit it in a square. */
    public float reach() {
        return (float) ((Math.max(width.get(), height.get()) + gap.get() + thickness.get() + (outline.on() ? outlineSize.get() : 0)) * scale.get());
    }

    public void custom(float x, float y, double size, int target, float open) {
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, 0);
        GlStateManager.scale(size, size, 1);
        state(false);
        try {
            int kind = type.index();
            boolean withDot = dotted();
            float o = (float) outlineSize.get();
            if (outline.on()) {
                shape(kind, o, outlineColor.color(), open);
                if (withDot && dotOutline.on()) {
                    dot(o, outlineColor.color());
                }
            }
            boolean opposite = target == 0 && !colored.on();
            if (opposite) {
                state(true);
            }
            shape(kind, 0, target != 0 ? target : opposite ? 0xFFFFFFFF : color.color(), open);
            if (opposite) {
                state(false);
            }
            if (withDot) {
                dot(0, dotColor.color());
            }
        } finally {
            restore();
            GlStateManager.popMatrix();
        }
    }

    /** How far the gap is opened now: 3 when a hit lands, closing over 250 ms, and 4 as a bow starts to charge. */
    private float opening() {
        float t = (System.currentTimeMillis() - corvid.Combat.lastHit) / 250f, open = hitSpread.on() && t < 1 ? 3 * (1 - t) * (1 - t) : 0;
        net.minecraft.item.ItemStack used = bow.on() && mc.thePlayer != null ? mc.thePlayer.getItemInUse() : null;
        if (used != null && used.getItem() instanceof net.minecraft.item.ItemBow) {
            open += 4 * (1 - Math.min(1, mc.thePlayer.getItemInUseDuration() / 20f));
        }
        return open;
    }

    /** The shape around 0, 0, grown by `grow` on every side (the outline is the shape grown, drawn first). */
    private void shape(int kind, float grow, int c, float open) {
        float w = (float) width.get(), h = (float) height.get(), g = (float) gap.get() + open, t = (float) thickness.get();
        begin(c);
        switch (kind) {
            case 0:
                rect(g - grow, -t / 2 - grow, g + w + grow, t / 2 + grow);
                rect(-g - w - grow, -t / 2 - grow, -g + grow, t / 2 + grow);
                rect(-t / 2 - grow, -g - h - grow, t / 2 + grow, -g + grow);
                rect(-t / 2 - grow, g - grow, t / 2 + grow, g + h + grow);
                break;
            case 1:
            case 6:
                ring(w + g, h + g, t, grow);
                break;
            case 2:
                line(-w, g + h, 0, g, t, grow);
                line(w, g + h, 0, g, t, grow);
                break;
            case 3:
                line(0, -g - h, -g - w, g + h, t, grow);
                line(-g - w, g + h, g + w, g + h, t, grow);
                line(g + w, g + h, 0, -g - h, t, grow);
                break;
            case 4:
                rect(-g - w - t / 2 - grow, -g - h - t / 2 - grow, g + w + t / 2 + grow, -g - h + t / 2 + grow);
                rect(-g - w - t / 2 - grow, g + h - t / 2 - grow, g + w + t / 2 + grow, g + h + t / 2 + grow);
                rect(-g - w - t / 2 - grow, -g - h - t / 2 - grow, -g - w + t / 2 + grow, g + h + t / 2 + grow);
                rect(g + w - t / 2 - grow, -g - h - t / 2 - grow, g + w + t / 2 + grow, g + h + t / 2 + grow);
                break;
            case 7: {
                float d = (float) Math.sqrt(0.5);
                for (int sx = -1; sx <= 1; sx += 2) {
                    for (int sy = -1; sy <= 1; sy += 2) {
                        line(sx * g * d, sy * g * d, sx * (g + w) * d, sy * (g + h) * d, t, grow);
                    }
                }
                break;
            }
            default:
                break;
        }
        end();
    }

    private void dot(float grow, int c) {
        float r = (float) dotSize.get() / 2 + 0.5f + grow;
        begin(c);
        if (dotType.index() == 1) {
            rect(-r, -r, r, r);
        } else {
            ring(0, 0, 0, r);
        }
        end();
    }

    private static WorldRenderer wr;

    private static void begin(int c) {
        GlStateManager.color((c >> 16 & 0xFF) / 255f, (c >> 8 & 0xFF) / 255f, (c & 0xFF) / 255f, (c >>> 24) / 255f);
        wr = Tessellator.getInstance().getWorldRenderer();
        wr.begin(GL11.GL_TRIANGLES, DefaultVertexFormats.POSITION);
    }

    private static void end() {
        Tessellator.getInstance().draw();
    }

    private static void tri(float x1, float y1, float x2, float y2, float x3, float y3) {
        wr.pos(x1, y1, 0).endVertex();
        wr.pos(x2, y2, 0).endVertex();
        wr.pos(x3, y3, 0).endVertex();
    }

    private static void rect(float x1, float y1, float x2, float y2) {
        tri(x1, y1, x1, y2, x2, y2);
        tri(x1, y1, x2, y2, x2, y1);
    }

    /** A thick line from x1, y1 to x2, y2, grown by `grow` on its sides and at both ends. */
    private static void line(float x1, float y1, float x2, float y2, float t, float grow) {
        float dx = x2 - x1, dy = y2 - y1, len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len == 0) {
            return;
        }
        float ux = dx / len, uy = dy / len, half = t / 2 + grow;
        x1 -= ux * grow;
        y1 -= uy * grow;
        x2 += ux * grow;
        y2 += uy * grow;
        float nx = -uy * half, ny = ux * half;
        tri(x1 + nx, y1 + ny, x1 - nx, y1 - ny, x2 - nx, y2 - ny);
        tri(x1 + nx, y1 + ny, x2 - nx, y2 - ny, x2 + nx, y2 + ny);
    }

    /** An ellipse ring with radii rx, ry and thickness t, grown by `grow`; a filled circle of radius `grow` when t is 0. */
    private static void ring(float rx, float ry, float t, float grow) {
        int steps = 48;
        for (int i = 0; i < steps; i++) {
            double a1 = Math.PI * 2 * i / steps, a2 = Math.PI * 2 * (i + 1) / steps;
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1), c2 = (float) Math.cos(a2), s2 = (float) Math.sin(a2);
            float outX = rx + t / 2 + grow, outY = ry + t / 2 + grow;
            float inX = Math.max(0, rx - t / 2 - grow), inY = Math.max(0, ry - t / 2 - grow);
            if (t == 0) {
                inX = inY = 0;
                outX = outY = grow;
            }
            tri(c1 * inX, s1 * inY, c1 * outX, s1 * outY, c2 * outX, s2 * outY);
            tri(c1 * inX, s1 * inY, c2 * outX, s2 * outY, c2 * inX, s2 * inY);
        }
    }
}
