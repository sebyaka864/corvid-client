package corvid;

/** "HUD": switches every HUD module at once, and the look they share. */
public final class HudStyle extends Module {
    public final Setting color = add(Setting.color("color", "Text colour", 0));
    public final Setting background = add(Setting.bool("background", "Background", true));
    public final Setting opacity = add(Setting.number("opacity", "Background opacity", 40, 0, 100, 5));
    public final Setting shadow = add(Setting.bool("shadow", "Text shadow", true));
    public final Setting brackets = add(Setting.bool("brackets", "Brackets [ ]", false));
    public final Setting hideInF3 = add(Setting.bool("hideInF3", "Hide with F3 open", true));

    HudStyle() {
        super("hud", "HUD", "Shows the HUD modules; their colours and background", true);
    }

    public int backgroundColor() {
        return (int) (opacity.get() * 2.55) << 24;
    }

    public void text(String text, float x, float y, int color) {
        if (shadow.on()) {
            mc.fontRendererObj.drawStringWithShadow(text, x, y, color);
        } else {
            mc.fontRendererObj.drawString(text, (int) x, (int) y, color);
        }
    }
}
