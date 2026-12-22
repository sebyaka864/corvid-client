package corvid.feature;

import corvid.Module;
import corvid.Setting;

/** Background blur for every module with a background at once; a module whose own Background blur is on keeps its own strength. */
public final class BackgroundBlur extends Module {
    public final Setting strength = add(Setting.number("strength", "Blur strength", 4, 1, 10, 1));

    public BackgroundBlur() {
        super("backgroundblur", "Background Blur", "Blurs the game behind every background: HUD, scoreboard, chat, tab list, F3 and name tags", false);
        category = "Visual";
    }
}
