package corvid.theme;

import corvid.Modules;
import corvid.Render;
import corvid.gui.Icons;
import net.minecraft.client.gui.Gui;

/** The server list's ping bars, Forge's marks under them and the arrows over a server's picture, drawn smooth at any size instead of from their small pictures. */
public final class ServerIcons {
    private static final int GREEN = 0xFF45D483, YELLOW = 0xFFF5C542, ORANGE = 0xFFF58A42, RED = 0xFFF05252, OFF = 0x38FFFFFF;
    private static final int[] LEVELS = {RED, ORANGE, YELLOW, GREEN, GREEN};
    /** Forge's icons.png from the top, 16 pixels each. */
    private static final String[] MARKS = {"+yes", "+no", "+bukkit", "+vanilla", "+unknown", "+blocked"};
    private static final int[] COLORS = {GREEN, RED, 0xFF5B9DF5, 0xFFF1DFA0, YELLOW, RED};

    private ServerIcons() {
    }

    /** Gui.drawRect over the server's picture under the mouse: darker than Minecraft's grey, the arrows stand out on it. */
    public static void dim(int x1, int y1, int x2, int y2, int color) {
        Gui.drawRect(x1, y1, x2, y2, Menus.art() ? 0xA8101014 : color);
    }

    /** Gui.drawModalRectWithCustomSizedTexture in ServerListEntryNormal.drawEntry: the ping bars, 10 by 8, or an arrow. */
    public static void entry(int x, int y, float u, float v, int w, int h, float sheetW, float sheetH) {
        if (Menus.art() && w == 32) {
            // Each where Minecraft takes its click: the right half joins, the left one's quarters move the server. v is 32 under the mouse.
            int color = v > 0 ? Modules.theme.accent() : 0xFFFFFFFF;
            if (u == 0) {
                Icons.draw("+join", x + 23, y + 16, 18, color);
            } else {
                Icons.draw(u == 96 ? "+up" : "+down", x + 8, y + (u == 96 ? 9 : 23), 14, color);
            }
            return;
        }
        if (w != 10 || !Menus.art()) {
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
