package corvid.feature;

import corvid.Module;
import corvid.Modules;
import corvid.Setting;
import corvid.theme.Menus;

/**
 * 1.7's animations: a swing in progress keeps moving the item while you block, eat, drink or draw a bow (1.8 holds it
 * still), and armour turns red with you when you are hurt. Only what you see changes; nothing extra is sent to the
 * server (see corvid.core.ScreenTransformer).
 */
public final class OldAnimations extends Module {
    private final Setting blockHit = add(Setting.bool("blockhit", "Swing while blocking (1.7 block hit)", true));
    private final Setting eat = add(Setting.bool("eat", "Swing while eating and drinking", true));
    private final Setting bow = add(Setting.bool("bow", "Swing while drawing a bow", true));
    private final Setting redArmor = add(Setting.bool("redarmor", "Armour turns red when hurt", true));

    public OldAnimations() {
        super("oldanimations", "Old Animations", "1.7's block hit, swinging while eating or drawing a bow, red armour when hurt", false);
        category = "PvP";
    }

    public static final int BLOCK = 0, EAT = 1, BOW = 2;

    /** The swing an item in use is drawn with (kind: BLOCK, EAT or BOW); Minecraft 1.8 always uses 0. */
    public static float swing(float swing, int kind) {
        if (!Menus.ready || !Modules.oldAnimations.enabled()) {
            return 0;
        }
        OldAnimations m = Modules.oldAnimations;
        Setting s = kind == BLOCK ? m.blockHit : kind == EAT ? m.eat : m.bow;
        return s.on() ? swing : 0;
    }

    /** LayerArmorBase.shouldCombineTextures: true lets the hurt tint reach the armour, as in 1.7. */
    public static boolean redArmor() {
        return Menus.ready && Modules.oldAnimations.enabled() && Modules.oldAnimations.redArmor.on();
    }
}
