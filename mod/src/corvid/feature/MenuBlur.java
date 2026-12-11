package corvid.feature;

import corvid.Module;

/** Blurs the world behind menus and the inventory (Minecraft's own blur shader). */
public final class MenuBlur extends Module {
    public MenuBlur() {
        super("menublur", "Menu Blur", "Blurs the world behind menus and your inventory", false);
        category = "Visual";
    }
}
