package corvid;

/**
 * "HUD": switches every HUD module at once. Each module has its own look (see HudModule); the look here is a profile
 * default, put on every HUD module at once from Corvid Options, Profiles.
 */
public final class HudStyle extends Module {
    public final Setting hideInF3 = add(Setting.bool("hideInF3", "Hide with F3 open", true));
    public final Setting textColor = add(Setting.color("textcolor", "Text colour", 0));
    public final Setting textShadow = add(Setting.bool("textshadow", "Text shadow", true));
    public final Setting background = add(Setting.bool("background", "Background", true));
    public final Setting backgroundColor = add(Setting.color("bgcolor", "Background colour", 10));
    public final Setting opacity = add(Setting.number("bgopacity", "Background opacity (%)", 40, 0, 100, 5));
    public final Setting radius = add(Setting.number("radius", "Corner radius", 3, 0, 8, 1));
    public final Setting border = add(Setting.bool("border", "Border", false));
    public final Setting borderColor = add(Setting.colorArgb("bordercolor", "Border colour", 0xFFE8303A));
    public final Setting borderWidth = add(Setting.number("borderwidth", "Border width", 1, 1, 10, 1));

    HudStyle() {
        super("hud", "HUD", "Shows the HUD modules; each has its own colours and background", true);
    }

    /** The HUD itself is always on: each HUD module has its own switch, and this has no place in the mod menu. */
    @Override
    public boolean enabled() {
        return true;
    }

    /** Puts `setting`'s value on the setting of the same id in every HUD module. */
    public void applyToAll(Setting setting) {
        for (HudModule module : Modules.hud()) {
            for (Setting s : module.settings) {
                if (s.id.equals(setting.id)) {
                    s.set(setting.get());
                }
            }
        }
    }
}
