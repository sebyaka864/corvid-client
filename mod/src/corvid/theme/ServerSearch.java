package corvid.theme;

import java.lang.reflect.Field;
import java.util.Iterator;
import java.util.List;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import corvid.Modules;
import corvid.Render;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiMultiplayer;
import net.minecraft.client.gui.GuiSlot;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.ServerListEntryNormal;
import net.minecraft.client.gui.ServerSelectionList;
import net.minecraft.client.multiplayer.ServerList;

/**
 * A search box on the multiplayer screen, under its title, that narrows the server list to the servers whose name or
 * address has the text. Minecraft's screen stays as it is; only the list's entries are left out while searching.
 * Deleting and moving servers go by their place in the full list, so they wait until the search is cleared.
 */
public final class ServerSearch {
    private static final int TOP = 50;
    private static GuiMultiplayer screen;
    private static GuiTextField field;
    private static String applied = "";
    private static Field selector, saved, entries, top, bottom;
    private static final int BOX_Y = 31, BOX_W = 300, BOX_H = 16;
    private static int boxX;

    private ServerSearch() {
    }

    public static boolean on() {
        return Menus.art();
    }

    private static Field field(Class<?> owner, String srg, String name) throws NoSuchFieldException {
        try {
            Field f = owner.getDeclaredField(srg);
            f.setAccessible(true);
            return f;
        } catch (NoSuchFieldException e) {
            Field f = owner.getDeclaredField(name);
            f.setAccessible(true);
            return f;
        }
    }

    private static void fields() throws NoSuchFieldException {
        if (selector == null) {
            selector = field(GuiMultiplayer.class, "field_146803_h", "serverListSelector");
            saved = field(GuiMultiplayer.class, "field_146804_i", "savedServerList");
            entries = field(ServerSelectionList.class, "field_148198_l", "serverListInternet");
            top = field(GuiSlot.class, "field_148153_b", "top");
            bottom = field(GuiSlot.class, "field_148154_c", "bottom");
        }
    }

    public static void init(GuiMultiplayer menu) {
        if (!on()) {
            return;
        }
        try {
            fields();
            String text = menu == screen && field != null ? field.getText() : "";
            screen = menu;
            boxX = menu.width / 2 - BOX_W / 2;
            // Drawn from the box's corner.
            field = new GuiTextField(0x6d1895, Minecraft.getMinecraft().fontRendererObj, 5, 4, 290, 12);
            field.setEnableBackgroundDrawing(false);
            field.setMaxStringLength(48);
            field.setText(text);
            Object list = selector.get(menu);
            if (list != null) {
                top.setInt(list, TOP);
                bottom.setInt(list, menu.height - 64);
            }
            if (text.isEmpty()) {
                applied = "";
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            System.out.println("[corvid] server search off: " + e);
            field = null;
        }
    }

    private static boolean shown() {
        return field != null && Minecraft.getMinecraft().currentScreen == screen;
    }

    /** ServerSelectionList.getListWidth: the servers as wide as the search box, the scroll bar just inside its right end. */
    public static int listWidth(int width) {
        return shown() ? BOX_W - 14 : width;
    }

    public static int scrollBar(int x) {
        return shown() ? boxX + BOX_W - 6 : x;
    }

    private static boolean searching() {
        return field != null && !field.getText().trim().isEmpty();
    }

    /** Before the screen draws: the list narrowed to the search, and Delete waits while searching. */
    public static void before(GuiMultiplayer menu) {
        if (menu != screen || field == null) {
            return;
        }
        try {
            ServerSelectionList list = (ServerSelectionList) selector.get(menu);
            String query = field.getText().trim().toLowerCase();
            if (!query.equals(applied)) {
                list.func_148195_a((ServerList) saved.get(menu));
                applied = query;
            }
            if (!query.isEmpty()) {
                List<?> shown = (List<?>) entries.get(list);
                for (Iterator<?> it = shown.iterator(); it.hasNext(); ) {
                    net.minecraft.client.multiplayer.ServerData data = ((ServerListEntryNormal) it.next()).getServerData();
                    if (!data.serverName.toLowerCase().contains(query) && !data.serverIP.toLowerCase().contains(query)) {
                        it.remove();
                    }
                }
            }
            for (GuiButton b : buttons(menu)) {
                if (b.id == 2 && !query.isEmpty()) {
                    b.enabled = false;
                }
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            System.out.println("[corvid] server search off: " + e);
            field = null;
        }
    }

    @SuppressWarnings("unchecked")
    private static List<GuiButton> buttons(GuiMultiplayer menu) throws ReflectiveOperationException {
        Field f;
        try {
            f = net.minecraft.client.gui.GuiScreen.class.getDeclaredField("field_146292_n");
        } catch (NoSuchFieldException e) {
            f = net.minecraft.client.gui.GuiScreen.class.getDeclaredField("buttonList");
        }
        f.setAccessible(true);
        return (List<GuiButton>) f.get(menu);
    }

    public static void after(GuiMultiplayer menu) {
        if (menu != screen || field == null) {
            return;
        }
        int accent = Modules.theme.accent(), x2 = boxX + BOX_W, y2 = BOX_Y + BOX_H;
        // The list's hover text (ping, players) ends with item lighting switched on, which darkened the box.
        net.minecraft.client.renderer.RenderHelper.disableStandardItemLighting();
        net.minecraft.client.renderer.GlStateManager.color(1, 1, 1, 1);
        if (!Modules.theme.clean(boxX, BOX_Y, x2, y2, 0, field.isFocused() ? accent : 0)) {
            Render.box(boxX, BOX_Y, x2, y2, 0x60000000, 0x60000000, true);
            Render.outline(boxX, BOX_Y, x2, y2, field.isFocused() ? accent : 0x50FFFFFF, true);
        }
        net.minecraft.client.renderer.GlStateManager.pushMatrix();
        net.minecraft.client.renderer.GlStateManager.translate(boxX, BOX_Y, 0);
        if (field.getText().isEmpty() && !field.isFocused()) {
            Minecraft.getMinecraft().fontRendererObj.drawString("Search servers...", 5, 4, 0xFF8A8A92);
        }
        field.drawTextBox();
        net.minecraft.client.renderer.GlStateManager.popMatrix();
    }

    /** A click: true when it was the search box's, or a move arrow that must wait for the search to be cleared. */
    public static boolean click(GuiMultiplayer menu, int mouseX, int mouseY) {
        if (menu != screen || field == null) {
            return false;
        }
        field.mouseClicked(mouseX - boxX, mouseY - BOX_Y, Mouse.getEventButton());
        if (mouseX >= boxX && mouseX < boxX + BOX_W && mouseY >= BOX_Y && mouseY < BOX_Y + BOX_H) {
            return true;
        }
        int listLeft = menu.width / 2 - listWidth(305) / 2 + 2;
        return searching() && mouseY >= TOP && mouseY < menu.height - 64 && mouseX >= listLeft && mouseX < listLeft + 32;
    }

    /** A key: true when the search box took it (typing anywhere starts a search), or a move that must wait. */
    public static boolean key(GuiMultiplayer menu) {
        if (menu != screen || field == null || !Keyboard.getEventKeyState()) {
            return false;
        }
        int key = Keyboard.getEventKey();
        char c = Keyboard.getEventCharacter();
        if (searching() && (key == Keyboard.KEY_UP || key == Keyboard.KEY_DOWN) && net.minecraft.client.gui.GuiScreen.isShiftKeyDown()) {
            return true;
        }
        if (key == Keyboard.KEY_ESCAPE || key == Keyboard.KEY_RETURN || key == Keyboard.KEY_UP || key == Keyboard.KEY_DOWN
                || key == Keyboard.KEY_TAB) {
            if (key == Keyboard.KEY_ESCAPE && field.isFocused() && !field.getText().isEmpty()) {
                field.setText("");
                return true;
            }
            return false;
        }
        if (!field.isFocused() && c >= ' ' && c != 127) {
            field.setFocused(true);
        }
        return field.isFocused() && field.textboxKeyTyped(c, key);
    }

    /** The self test's search. */
    public static void type(String text) {
        if (field != null) {
            field.setText(text);
        }
    }

    public static void tick() {
        if (field != null) {
            field.updateCursorCounter();
        }
    }
}
