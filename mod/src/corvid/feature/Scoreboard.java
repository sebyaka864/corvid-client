package corvid.feature;

import corvid.Failures;
import corvid.Module;
import corvid.Modules;
import corvid.Render;
import corvid.Setting;
import corvid.theme.Menus;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;

/**
 * The sidebar scoreboard: hide it, hide its red numbers, change its size and background. Called from Minecraft's own
 * scoreboard drawing (see corvid.core.ScreenTransformer).
 */
public final class Scoreboard extends Module {
    private final Setting hide = add(Setting.bool("hide", "Hide the scoreboard", false));
    private final Setting numbers = add(Setting.bool("numbers", "Show the red numbers", false));
    private final Setting scale = add(Setting.number("scale", "Size (%)", 100, 50, 150, 5));
    private final Setting background = add(Setting.number("background", "Background (%)", 160, 0, 300, 10));
    private final Setting shadow = add(Setting.bool("shadow", "Text shadow", true));
    private static boolean scaled;
    /** Sidebars drawn so far; the self test checks the hook works. */
    public static int drawn;

    public Scoreboard() {
        super("scoreboard", "Scoreboard", "Hide the sidebar or its red numbers, change its size and background", false);
        category = "Visual";
    }

    private static boolean active() {
        return Menus.ready && Modules.scoreboard.enabled();
    }

    /** Before the sidebar is drawn: true to skip it. */
    public static boolean begin(ScaledResolution res) {
        scaled = false;
        if (!active()) {
            return false;
        }
        drawn++;
        Scoreboard s = Modules.scoreboard;
        if (s.hide.on()) {
            return true;
        }
        float f = (float) s.scale.get() / 100;
        if (f != 1) {
            GlStateManager.pushMatrix();
            GlStateManager.translate(res.getScaledWidth(), res.getScaledHeight() / 2f, 0);
            GlStateManager.scale(f, f, 1);
            GlStateManager.translate(-res.getScaledWidth(), -res.getScaledHeight() / 2f, 0);
            scaled = true;
        }
        return false;
    }

    public static void end() {
        if (scaled) {
            scaled = false;
            GlStateManager.popMatrix();
        }
    }

    public static int text(FontRenderer font, String text, int x, int y, int color) {
        if (active() && !Modules.scoreboard.numbers.on() && text != null && text.startsWith("§c")) {
            return 0;
        }
        return font.drawString(text, x, y, color, active() && Modules.scoreboard.shadow.on());
    }

    public static void rect(int left, int top, int right, int bottom, int color) {
        if (active()) {
            try {
                float f = (float) Modules.scoreboard.background.get() / 100;
                color = Render.withAlpha(color, Math.min(255, Math.round((color >>> 24) * f)));
            } catch (RuntimeException e) {
                Failures.report(Modules.scoreboard, e);
            }
        }
        Gui.drawRect(left, top, right, bottom, color);
    }
}
