package corvid.theme;

import corvid.Render;
import corvid.gui.Icons;
import net.minecraft.client.gui.Gui;

/** The server list's ping bars and Forge's marks under them, drawn smooth at any size instead of from their small pictures. */
public final class ServerIcons {
    private static final int GREEN = 0xFF45D483, YELLOW = 0xFFF5C542, ORANGE = 0xFFF58A42, RED = 0xFFF05252, OFF = 0x38FFFFFF;
    private static final int[] LEVELS = {RED, ORANGE, YELLOW, GREEN, GREEN};
    /** Forge's icons.png from the top, 16 pixels each. */
    private static final String[] MARKS = {"+yes", "+no", "+bukkit", "+vanilla", "+unknown", "+blocked"};
    private static final int[] COLORS = {GREEN, RED, 0xFF5B9DF5, 0xFFF1DFA0, YELLOW, RED};

    private ServerIcons() {
    }

    /** Gui.drawModalRectWithCustomSizedTexture in ServerListEntryNormal.drawEntry: the bars are its only 10 by 8 picture. */
    public static void entry(int x, int y, float u, float v, int w, int h, float sheetW, float sheetH) {
        if (w != 10 || h != 8 || !Menus.art()) {
            Gui.drawModalRectWithCustomSizedTexture(x, y, u, v, w, h, sheetW, sheetH);
            return;
        }
        // In Minecraft's picture: 0 is all five bars, 4 is one, 5 no connection; the second column is the wave of "Pinging...".
        int row = ((int) v - 176) / 8, lit = u > 0 || row > 4 ? 0 : 5 - row;
        for (int i = 0; i < 5; i++) {
            int color = i < lit ? LEVELS[lit - 1] : u > 0 && i == row ? 0xE0FFFFFF : OFF;
            Render.smoothBox(x + i * 2, y + 6 - i * 1.5f, x + i * 2 + 1.5f, y + 8, 0.5f, color, 0, 0);
        }
        if (u == 0 && row > 4) {
            Icons.draw("+cross", x + 5, y + 4, 10, RED);
        }
    }

    /** The same call in FMLClientHandler.enhanceServerListEntry. */
    public static void forge(int x, int y, float u, float v, int w, int h, float sheetW, float sheetH) {
        int mark = (int) v / 16;
        if (mark >= MARKS.length || !Menus.art()) {
            Gui.drawModalRectWithCustomSizedTexture(x, y, u, v, w, h, sheetW, sheetH);
            return;
        }
        Icons.draw(MARKS[mark], x + 8, y + 8, 14, COLORS[mark]);
    }
}
