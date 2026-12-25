package corvid.gui;

import org.lwjgl.opengl.GL11;

import corvid.Render;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ResourceLocation;

/** The top of the Right Shift menu and Corvid Options: emblem and name, close, the Mods / Settings / Profiles tabs, search. */
final class Header {
    static final int MODS = 0, SETTINGS = 1, PROFILES = 2, CLOSE = 3;
    static final int TOP = 50, SIDE = 84;
    private static final String[] TABS = {"Mods", "Settings", "Profiles"};
    private static final ResourceLocation EMBLEM = new ResourceLocation("corvid", "textures/gui/emblem.png");
    private static final ResourceLocation TITLE = new ResourceLocation("corvid", "textures/gui/title.png");

    private static long switched;

    private Header() {
    }

    /**
     * A tab opens another screen: the window stays as it is, as between Settings and Profiles, instead of opening again.
     * The screen is made after the switch is marked, since it reads opened() when it is made.
     */
    static void switchTo(java.util.function.Supplier<net.minecraft.client.gui.GuiScreen> screen) {
        switched = System.currentTimeMillis();
        Minecraft.getMinecraft().displayGuiScreen(screen.get());
    }

    /** When a menu screen counts as opened: long ago if a tab just switched to it, so it shows already open. */
    static long opened() {
        long now = System.currentTimeMillis();
        return now - switched < 300 ? now - 10000 : now;
    }

    /** Left edge of the search box; on a narrow window it leaves room for the mod size button beside the tabs. */
    static int searchX(int width) {
        return Math.max(width - 140, 12 + 3 * 84 + 20);
    }

    /** The button between the tabs and the search box, on Mods only: big or small mod squares. */
    static boolean onSize(int width, int mouseX, int mouseY) {
        int x = searchX(width) - 20;
        return mouseX >= x && mouseX < x + 16 && mouseY >= 30 && mouseY < 46;
    }

    static void size(int width, boolean hover) {
        int x = searchX(width) - 20;
        pane(x, 30, x + 16, 46, Draw.motion("header-size", hover));
        // Small enough for a circle, which the button is at the roundest corners; half a pixel down is its middle.
        GlStateManager.pushMatrix();
        GlStateManager.translate(0, 0.5f, 0);
        for (int i = 0; i < 3; i++) {
            Gui.drawRect(x + 4, 34 + i * 3, x + 12, 35 + i * 3, Draw.TEXT);
        }
        GlStateManager.popMatrix();
    }

    static GuiTextField search(int width, String text) {
        GuiTextField search = new GuiTextField(0, Minecraft.getMinecraft().fontRendererObj, searchX(width) + 4, 33, width - 16 - searchX(width), 12);
        search.setEnableBackgroundDrawing(false);
        search.setMaxStringLength(32);
        search.setText(text);
        return search;
    }

    static void draw(int width, int mouseX, int mouseY, int active, GuiTextField search, String hint) {
        Minecraft mc = Minecraft.getMinecraft();
        int accent = Draw.accent();
        GlStateManager.enableBlend();
        GlStateManager.color(1, 1, 1, 1);
        corvid.theme.Tint.bind(corvid.theme.Tint.of(EMBLEM));
        Gui.drawModalRectWithCustomSizedTexture(8, 3, 0, 0, 26, 26, 26, 26);
        corvid.theme.Tint.bind(TITLE);
        Gui.drawModalRectWithCustomSizedTexture(38, 10, 0, 0, 120, 14, 120, 14);
        float close = Draw.motion("header-close", at(width, mouseX, mouseY) == CLOSE);
        pane(width - 24, 6, width - 8, 22, close);
        Draw.centered("x", width - 16, 10, Draw.TEXT);
        for (int i = 0; i < TABS.length; i++) {
            int x = 12 + i * 84, y = 30;
            float hover = Draw.motion(TABS[i] + "-header", at(width, mouseX, mouseY) == i && i != active);
            pane(x, y, x + 80, y + 16, hover);
        }
        // The highlight carries over between Mods, Settings and Profiles, so it slides from the page you left.
        float[] drop = Draw.droplet("header-active", 12 + active * 84, 80);
        Draw.highlight(drop[0], 30 + drop[2], drop[1], 46 - drop[2]);
        for (int i = 0; i < TABS.length; i++) {
            Draw.centered(TABS[i], 12 + i * 84 + 40, 34, Draw.TEXT);
        }
        if (search != null) {
            if (!corvid.Modules.theme.clean(searchX(width), 29, width - 10, 46, 0, search.isFocused() ? accent : 0)) {
                Render.box(searchX(width), 29, width - 10, 46, 0x50000000, 0x50000000, true);
                Render.outline(searchX(width), 29, width - 10, 46, Render.mix(0x40FFFFFF, accent, Draw.motion("header-search", search.isFocused())), true);
            }
            if (search.getText().isEmpty() && !search.isFocused()) {
                Draw.text(hint, searchX(width) + 4, 33, 0xFF6A6A72);
            }
            search.drawTextBox();
        }
    }

    /** What is under the mouse: a tab, CLOSE, or -1. */
    static int at(int width, int mouseX, int mouseY) {
        if (mouseX >= width - 24 && mouseX < width - 8 && mouseY >= 6 && mouseY < 22) {
            return CLOSE;
        }
        if (mouseY >= 30 && mouseY < 46 && mouseX >= 12 && mouseX < 12 + 3 * 84 && (mouseX - 12) % 84 < 80) {
            return (mouseX - 12) / 84;
        }
        return -1;
    }

    /** A button at the bottom of the left column; i counts up from the bottom. */
    static boolean side(int height, int i, String label, int mouseX, int mouseY) {
        int y = height - 26 - i * 22;
        boolean hover = mouseX >= 12 && mouseX < 12 + SIDE && mouseY >= y && mouseY < y + 18;
        pane(12, y, 12 + SIDE, y + 18, Draw.motion(label + "-side", hover));
        Draw.centered(label, 12 + SIDE / 2, y + 5, Draw.TEXT);
        return hover;
    }

    /** A header or side button: the theme's, or a dark box lit by `hover` (0 to 1). */
    static void pane(int x1, int y1, int x2, int y2, float hover) {
        if (corvid.Modules.theme.clean(x1, y1, x2, y2, hover)) {
            return;
        }
        int fill = Render.mix(0x30000000, 0x50FFFFFF, hover);
        Render.box(x1, y1, x2, y2, fill, fill, true);
        Render.outline(x1, y1, x2, y2, 0x50FFFFFF, true);
    }

    static boolean sideAt(int height, int i, int mouseX, int mouseY) {
        int y = height - 26 - i * 22;
        return mouseX >= 12 && mouseX < 12 + SIDE && mouseY >= y && mouseY < y + 18;
    }
}
