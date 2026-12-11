package corvid;

/** "HUD": switches every HUD module at once. Each module has its own look (see HudModule). */
public final class HudStyle extends Module {
    public final Setting hideInF3 = add(Setting.bool("hideInF3", "Hide with F3 open", true));

    HudStyle() {
        super("hud", "HUD", "Shows the HUD modules; each has its own colours and background", true);
    }
}
