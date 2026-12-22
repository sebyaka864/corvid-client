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
    private final Setting glass = addGlass();
    private final Setting hide = add(Setting.bool("hide", "Hide the scoreboard", false));
    private final Setting numbers = add(Setting.bool("numbers", "Show the red numbers", false));
    private final Setting scale = add(Setting.number("scale", "Size (%)", 100, 50, 150, 5));
    private final Setting background = add(Setting.number("background", "Background (%)", 160, 0, 300, 10));
    private final Setting shadow = add(Setting.bool("shadow", "Text shadow", true));
    private final Setting textColor = add(Setting.colorArgb("textcolor", "Text color", 0xFFFFFFFF));
    private final Setting titleColor = add(Setting.colorArgb("titlecolor", "Title color", 0xFFFFFFFF));
    private final Setting numberColor = add(Setting.colorArgb("numbercolor", "Number color", 0xFFFF5555));
    private final Setting backgroundColor = add(Setting.colorArgb("backgroundcolor", "Background color", 0xFF000000));
    {
        addSoftEdge(() -> background.get() > 0);
        corners = addCorners(3).showIf(() -> background.get() > 0);
        addBlur(() -> background.get() > 0);
    }
    private final Setting corners;
    /** Lines kept until the panel behind them is drawn, when it is one piece: x, y, colour. */
    private static final java.util.List<int[]> places = new java.util.ArrayList<int[]>();
    private static final java.util.List<String> lines = new java.util.ArrayList<String>();
    /** Self-test: the colour the last line was drawn in. */
    public static int lastColor;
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
        places.clear();
        lines.clear();
        if (!active()) {
            return false;
        }
        drawn++;
        Scoreboard s = Modules.scoreboard;
        if (s.hide.on()) {
            return true;
        }
        float f = (float) s.scale.get() / 100, in = Animations.appearing("scoreboard", 260);
        if (f != 1 || in < 1) {
            GlStateManager.pushMatrix();
            GlStateManager.translate(res.getScaledWidth() + (1 - in) * 60, res.getScaledHeight() / 2f, 0);
            GlStateManager.scale(f, f, 1);
            GlStateManager.translate(-res.getScaledWidth(), -res.getScaledHeight() / 2f, 0);
            scaled = true;
        }
        return false;
    }

    /** The background is one shape (round corners, a soft edge, glass) and not Minecraft's strip for each line. */
    private boolean onePiece() {
        return corners.get() > 0 || edge() > 0 || glassy();
    }

    public static void end() {
        if (glassBottom > glassTop && active() && Modules.scoreboard.onePiece()) {
            Scoreboard s = Modules.scoreboard;
            try {
                float r = s.glassy() ? 3 : (float) s.corners.get();
                s.blur(glassLeft, glassTop, glassRight, glassBottom, r, r, s.edge(), true);
                Render.softEdge(glassLeft, glassTop, glassRight, glassBottom, r, r, s.edge(), panelColor);
                Render.roundRect(glassLeft, glassTop, glassRight, glassBottom, r, panelColor);
                if (s.glassy()) {
                    Modules.theme.glassTinted(glassLeft, glassTop, glassRight, glassBottom, 0);
                }
                for (int i = 0; i < lines.size(); i++) {
                    int[] at = places.get(i);
                    s.mc.fontRendererObj.drawString(lines.get(i), at[0], at[1], at[2], s.shadow.on());
                }
            } catch (RuntimeException e) {
                Failures.report(s, e);
            }
        }
        glassTop = Integer.MAX_VALUE;
        glassBottom = Integer.MIN_VALUE;
        if (scaled) {
            scaled = false;
            GlStateManager.popMatrix();
        }
    }

    private static final java.util.Set<String> noted = new java.util.HashSet<String>();
    /** Odd lines written to the log so far. */
    public static int odd;

    /**
     * Writes a sidebar line to the log once if its formatting is odd: obfuscated (§k), a § with no known code after it,
     * or one at the end. Characters outside ASCII are written as \\uXXXX, so the log shows exactly what the server sent.
     */
    public static void note(String text) {
        if (text == null || noted.size() >= 200 || noted.contains(text)) {
            return;
        }
        boolean strange = false;
        for (int i = 0; i < text.length() && !strange; i++) {
            if (text.charAt(i) == '\u00a7') {
                strange = i + 1 == text.length() || "0123456789abcdefklmnor".indexOf(Character.toLowerCase(text.charAt(i + 1))) < 0
                        || Character.toLowerCase(text.charAt(i + 1)) == 'k';
            }
        }
        noted.add(text);
        if (!strange) {
            return;
        }
        odd++;
        StringBuilder s = new StringBuilder();
        for (char c : text.toCharArray()) {
            if (c >= 32 && c < 127) {
                s.append(c);
            } else {
                s.append(String.format("\\u%04X", (int) c));
            }
        }
        System.out.println("[corvid] sidebar line with odd formatting: " + s);
    }

    public static int text(FontRenderer font, String text, int x, int y, int color) {
        note(text);
        boolean number = number(text);
        if (active() && !Modules.scoreboard.numbers.on() && number) {
            return 0;
        }
        if (active()) {
            // Minecraft draws the lines in 0x20FFFFFF, white only while blending is off; with blending on (Liquid Glass,
            // GUI Pre Render) they came out see-through. The chosen colour is drawn solid.
            Scoreboard s = Modules.scoreboard;
            Setting pick = number ? s.numberColor : title(text) ? s.titleColor : s.textColor;
            color = 0xFF000000 | pick.color();
            if (number && (pick.color() & 0xFFFFFF) != 0xFF5555) {
                text = text.substring(2);
            }
        }
        lastColor = color;
        if (active() && Modules.scoreboard.onePiece()) {
            places.add(new int[] {x, y, color});
            lines.add(text);
            return x + font.getStringWidth(text);
        }
        return font.drawString(text, x, y, color, active() && Modules.scoreboard.shadow.on());
    }

    /** Minecraft writes a score as §c and its digits; a line that only starts red (a team's name) is not one. */
    public static boolean number(String text) {
        if (text == null || text.length() < 3 || text.charAt(0) != '\u00a7' || text.charAt(1) != 'c') {
            return false;
        }
        int from = text.charAt(2) == '-' ? 3 : 2;
        if (from == text.length()) {
            return false;
        }
        for (int i = from; i < text.length(); i++) {
            char c = text.charAt(i);
            // String.matches' \d is ASCII digits only.
            if (c < '0' || c > '9') {
                return false;
            }
        }
        return true;
    }

    private static boolean title(String text) {
        net.minecraft.scoreboard.ScoreObjective side = net.minecraft.client.Minecraft.getMinecraft().theWorld == null ? null : net.minecraft.client.Minecraft.getMinecraft().theWorld.getScoreboard().getObjectiveInDisplaySlot(1);
        return side != null && text.equals(side.getDisplayName());
    }

    private static int glassLeft, glassRight, glassTop = Integer.MAX_VALUE, glassBottom = Integer.MIN_VALUE, panelColor;

    public static void rect(int left, int top, int right, int bottom, int color) {
        glassLeft = left;
        glassRight = right;
        glassTop = Math.min(glassTop, top);
        glassBottom = Math.max(glassBottom, bottom);
        if (active()) {
            try {
                float f = (float) Modules.scoreboard.background.get() / 100;
                // Minecraft's title strip is a little darker (0x60) than the lines; one piece needs one shade.
                int line = Modules.scoreboard.onePiece() ? Math.min(0x50, color >>> 24) : color >>> 24;
                color = Render.withAlpha(Modules.scoreboard.backgroundColor.color(), Math.min(255, Math.round(line * f)));
                panelColor = color;
                if (Modules.scoreboard.onePiece()) {
                    return;
                }
                Modules.scoreboard.blur(left, top, right, bottom, 0, 0, 0, true);
            } catch (RuntimeException e) {
                Failures.report(Modules.scoreboard, e);
            }
        }
        Gui.drawRect(left, top, right, bottom, color);
    }
}
