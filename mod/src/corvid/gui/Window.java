package corvid.gui;

import corvid.Render;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;

/**
 * The Right Shift menu and Corvid Options sit in a window with room above and below, over the dimmed game. The
 * screens lay themselves out in the window's own size; Window moves drawing and the mouse by its corner.
 */
final class Window {
    int x, y, fullWidth, fullHeight;

    /** The window's size for the screen's current resolution: written into the screen's width and height. */
    void fit(GuiScreen screen) {
        ScaledResolution res = new ScaledResolution(Minecraft.getMinecraft());
        fullWidth = res.getScaledWidth();
        fullHeight = res.getScaledHeight();
        x = Math.max(6, fullWidth / 40);
        y = Math.max(6, Math.min(fullHeight / 8, (fullHeight - 250) / 2));
        screen.width = fullWidth - 2 * x;
        screen.height = fullHeight - 2 * y;
    }

    /** Dims the whole screen, draws the window and moves drawing into it; end() undoes the move. */
    void begin(GuiScreen screen, boolean world, float in) {
        int a = Math.round(in * 255);
        Render.gradient(0, 0, fullWidth, fullHeight, Render.alpha(world ? 0x90000000 : 0x60000000, in),
                Render.alpha(world ? 0xB0000000 : 0x90000000, in));
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, 0);
        Render.box(0, 0, screen.width, screen.height, Render.withAlpha(0x16161C, a * 0xD0 / 255),
                Render.withAlpha(0x0E0E12, a * 0xE0 / 255), true);
        Render.outline(0, 0, screen.width, screen.height, Render.withAlpha(0xFFFFFF, a * 0x30 / 255), true);
    }

    void end() {
        GlStateManager.popMatrix();
    }
}
