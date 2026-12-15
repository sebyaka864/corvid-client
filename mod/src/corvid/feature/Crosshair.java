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
    private final Setting type = add(Setting.choice("type", "Crosshair type", 0, "Cross", "Circle", "Arrow", "Triangle", "Square", "Dot",
            "Circle Dot", "X", "None"));
    private final Setting width = add(Setting.number("width", "Width", 5, 1, 40, 1));
    private final Setting height = add(Setting.number("height", "Height", 5, 1, 40, 1));
    private final Setting gap = add(Setting.number("gap", "Gap", 0, 0, 40, 1));
    private final Setting hitSpread = add(Setting.bool("hitspread", "Spread on hit", true));
    private final Setting thickness = add(Setting.number("thickness", "Thickness", 2, 1, 10, 1));
    private final Setting color = add(Setting.color("color", "Colour", 0));
    private final Setting outline = add(Setting.bool("outline", "Outline", true));
    private final Setting outlineColor = add(Setting.color("outlinecolor", "Outline colour", 10).showIf(() -> outline.on()));
    private final Setting outlineSize = add(Setting.number("outlinesize", "Outline size", 1, 1, 10, 1).showIf(() -> outline.on()));
    private final Setting dot = add(Setting.bool("dot", "Dot", false));
    private final Setting dotColor = add(Setting.color("dotcolor", "Dot colour", 0).showIf(() -> dot.on() || type.index() == 5 || type.index() == 6));
    private final Setting dotSize = add(Setting.number("dotsize", "Dot size", 1, 1, 10, 1).showIf(() -> dot.on() || type.index() == 5 || type.index() == 6));
    private final Setting dotType = add(Setting.choice("dottype", "Dot type", 0, "Circle", "Square").showIf(() -> dot.on() || type.index() == 5 || type.index() == 6));
    private final Setting scale = add(Setting.number("scale", "Size multiplier", 1, 1, 4, 0.1));
    private final Setting players = add(Setting.bool("players", "Player colour", false));
    private final Setting playerColor = add(Setting.color("playercolor", "Player colour", 5).showIf(() -> players.on()));
    private final Setting hostile = add(Setting.bool("hostile", "Hostile colour", false));
    private final Setting hostileColor = add(Setting.color("hostilecolor", "Hostile colour", 2).showIf(() -> hostile.on()));
    private final Setting passive = add(Setting.bool("passive", "Passive colour", false));
    private final Setting passiveColor = add(Setting.color("passivecolor", "Passive colour", 4).showIf(() -> passive.on()));
    private final Setting healthShift = add(Setting.bool("healthshift", "Health colour shift", false));
    private final Setting healthColor = add(Setting.color("healthcolor", "Health colour shift colour", 1).showIf(() -> healthShift.on()));
    private final Setting threshold = add(Setting.number("threshold", "Health colour shift threshold (hearts)", 4.5, 0.5, 10, 0.5)
            .showIf(() -> healthShift.on()));
    private final Setting inF3 = add(Setting.bool("inf3", "Visible in F3 menu", false));
    private final Setting inSpectator = add(Setting.bool("inspectator", "Visible in spectator mode", true));
    private final Setting inF1 = add(Setting.bool("inf1", "Visible in hide GUI (F1)", false));
    private final Setting inThirdPerson = add(Setting.bool("inthirdperson", "Visible in third person", false));

    public Crosshair() {
        super("crosshair", "Custom Crosshair", "Your own crosshair shape and colour", false);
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

    private int targetColor() {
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
        return color.color();
    }

    public void draw(int screenWidth, int screenHeight) {
        if (!shown()) {
            return;
        }
        GlStateManager.pushMatrix();
        GlStateManager.translate(screenWidth / 2f, screenHeight / 2f, 0);
        GlStateManager.scale(scale.get(), scale.get(), 1);
        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.disableCull();
        try {
            int kind = type.index();
            boolean withDot = dot.on() || kind == 5 || kind == 6;
            float o = (float) outlineSize.get();
            if (outline.on()) {
                shape(kind, o, outlineColor.color());
                if (withDot) {
                    dot(o, outlineColor.color());
                }
            }
            shape(kind, 0, targetColor());
            if (withDot) {
                dot(0, dotColor.color());
            }
        } finally {
            GlStateManager.enableCull();
            GlStateManager.enableTexture2D();
            GlStateManager.color(1, 1, 1, 1);
            GlStateManager.popMatrix();
        }
    }

    /** The gap opens by 3 when a hit lands and closes over 250 ms. */
    private float spread() {
        float t = (System.currentTimeMillis() - corvid.Combat.lastHit) / 250f;
        return hitSpread.on() && t < 1 ? 3 * (1 - t) * (1 - t) : 0;
    }

    /** The shape around 0, 0, grown by `grow` on every side (the outline is the shape grown, drawn first). */
    private void shape(int kind, float grow, int c) {
        float w = (float) width.get(), h = (float) height.get(), g = (float) gap.get() + spread(), t = (float) thickness.get();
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
