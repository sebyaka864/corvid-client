package corvid.theme;

import corvid.gui.Icons;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

/** The helmet, chestplate, leggings and boots in empty armour slots: Minecraft's are almost black, lost on a dark pack's slots. */
public final class SlotIcons {
    private static final String EMPTY = "empty_armor_slot_";

    private SlotIcons() {
    }

    /** Gui.drawTexturedModalRect(int, int, TextureAtlasSprite, int, int) in GuiContainer.drawSlot. */
    public static void draw(Gui gui, int x, int y, TextureAtlasSprite sprite, int w, int h) {
        int name = Menus.art() ? sprite.getIconName().indexOf(EMPTY) : -1;
        if (name < 0) {
            gui.drawTexturedModalRect(x, y, sprite, w, h);
            return;
        }
        Icons.draw("+" + sprite.getIconName().substring(name + EMPTY.length()), x + 8, y + 8, 16, 0xA0FFFFFF);
    }
}
