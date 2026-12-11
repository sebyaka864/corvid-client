package corvid.feature;

import corvid.Module;
import corvid.Modules;
import corvid.Setting;
import corvid.theme.Menus;

/**
 * 1.7's look for blocking with a sword: a swing in progress keeps moving the sword while it blocks, instead of the
 * sword sitting still. Only what you see changes; nothing extra is sent to the server (see corvid.core.ScreenTransformer).
 */
public final class OldAnimations extends Module {
    private final Setting blockHit = add(Setting.bool("blockhit", "Swing while blocking (1.7 block hit)", true));

    public OldAnimations() {
        super("oldanimations", "Old Animations", "1.7's block hit: your sword swings while blocking", false);
        category = "PvP";
    }

    /** The swing the blocking sword is drawn with; Minecraft 1.8 always uses 0. */
    public static float blockSwing(float swing) {
        return Menus.ready && Modules.oldAnimations.enabled() && Modules.oldAnimations.blockHit.on() ? swing : 0;
    }
}
