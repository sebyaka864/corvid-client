package corvid.feature;

import corvid.Module;
import corvid.Setting;

/** The enchantment glint on items and armour in a colour of your own, also breathing, rainbow or chroma. */
public final class GlintColour extends Module {
    private final Setting colour = add(Setting.color("colour", "Glint color", 7));

    public GlintColour() {
        super("glintcolour", "Glint Color", "Enchantment glint in your own color", false);
        category = "Visual";
    }

    public int colour() {
        return colour.color();
    }
}
