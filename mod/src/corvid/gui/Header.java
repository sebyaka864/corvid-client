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
    static final int MODS = 0, SETTINGS = 1, PROFILES = 2, CLOSE = 3, SIZES = 4;
    static final int TOP = 50, SIDE = 84;
    private static final String[] TABS = {"Mods", "Settings", "Profiles"};
    private static final ResourceLocation EMBLEM = new ResourceLocation("corvid", "textures/gui/emblem.png");

    private Header() {
    }

    static GuiTextField search(int width, String text) {
        GuiTextField search = new GuiTextField(0, Minecraft.getMinecraft().fontRendererObj, width - 136, 33, 124, 12);
        search.setEnableBackgroundDrawing(false);
        search.setMaxStringLength(32);
        search.setText(text);
        return search;
    }

    static void draw(int width, int mouseX, int mouseY, int active, GuiTextField search, String hint, boolean sizes) {
        Minecraft mc = Minecraft.getMinecraft();
        int accent = Draw.accent();
        GlStateManager.enableBlend();
        GlStateManager.color(1, 1, 1, 1);
        mc.getTextureManager().bindTexture(EMBLEM);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        Gui.drawModalRectWithCustomSizedTexture(10, 6, 0, 0, 20, 20, 20, 20);
        GlStateManager.pushMatrix();
        GlStateManager.translate(34, 10, 0);
        GlStateManager.scale(1.5f, 1.5f, 1);
        Draw.text("CORVID CLIENT", 0, 0, Draw.TEXT);
        GlStateManager.popMatrix();
        boolean close = at(width, mouseX, mouseY) == CLOSE;
        Render.box(width - 24, 6, width - 8, 22, close ? 0x50FFFFFF : 0x30000000, close ? 0x50FFFFFF : 0x30000000, true);
        Render.outline(width - 24, 6, width - 8, 22, 0x60FFFFFF, true);
        Draw.centered("x", width - 16, 10, Draw.TEXT);
        for (int i = 0; i < TABS.length; i++) {
            int x = 12 + i * 84, y = 30;
            boolean hover = at(width, mouseX, mouseY) == i;
            if (i == active) {
                Render.box(x, y, x + 80, y + 16, accent, Render.mix(accent, 0xFF000000, 0.25f), true);
            } else {
                Render.box(x, y, x + 80, y + 16, hover ? 0x40FFFFFF : 0x30000000, hover ? 0x40FFFFFF : 0x30000000, true);
                Render.outline(x, y, x + 80, y + 16, 0x50FFFFFF, true);
            }
            Draw.centered(TABS[i], x + 40, y + 4, Draw.TEXT);
        }
        if (sizes) {
            boolean hover = at(width, mouseX, mouseY) == SIZES;
            Render.box(width - 160, 29, width - 144, 46, hover ? 0x50FFFFFF : 0x50000000, hover ? 0x50FFFFFF : 0x50000000, true);
            Render.outline(width - 160, 29, width - 144, 46, 0x40FFFFFF, true);
            for (int i = 0; i < 3; i++) {
                Draw.rect(width - 156, 33 + i * 4, width - 148, 34 + i * 4, Draw.TEXT);
            }
            if (hover) {
                String tip = "Toggle mod square sizes";
                Render.box(width - 160, 48, width - 154 + Draw.width(tip), 60, 0xF0101014, 0xF0101014, true);
                Draw.text(tip, width - 157, 50, Draw.TEXT);
            }
        }
        if (search != null) {
            Render.box(width - 140, 29, width - 10, 46, 0x50000000, 0x50000000, true);
            Render.outline(width - 140, 29, width - 10, 46, search.isFocused() ? accent : 0x40FFFFFF, true);
            if (search.getText().isEmpty() && !search.isFocused()) {
                Draw.text(hint, width - 136, 33, 0xFF6A6A72);
            }
            search.drawTextBox();
        }
    }

    /** What is under the mouse: a tab, CLOSE, SIZES, or -1. */
    static int at(int width, int mouseX, int mouseY) {
        if (mouseX >= width - 24 && mouseX < width - 8 && mouseY >= 6 && mouseY < 22) {
            return CLOSE;
        }
        if (mouseY >= 29 && mouseY < 46 && mouseX >= width - 160 && mouseX < width - 144) {
            return SIZES;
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
        Render.box(12, y, 12 + SIDE, y + 18, hover ? 0x50FFFFFF : 0x40000000, hover ? 0x50FFFFFF : 0x40000000, true);
        Render.outline(12, y, 12 + SIDE, y + 18, 0x40FFFFFF, true);
        Draw.centered(label, 12 + SIDE / 2, y + 5, Draw.TEXT);
        return hover;
    }

    static boolean sideAt(int height, int i, int mouseX, int mouseY) {
        int y = height - 26 - i * 22;
        return mouseX >= 12 && mouseX < 12 + SIDE && mouseY >= y && mouseY < y + 18;
    }
}
