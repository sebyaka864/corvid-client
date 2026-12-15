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
    int x, y, fullWidth, fullHeight, width, height;
    private float originX = Float.NaN, originY, from;
    private long closing;

    /** Closing: the window shrinks back where it came from and its glass fades, as Liquid Glass dematerializes. */
    void close() {
        if (closing == 0) {
            closing = System.currentTimeMillis();
        }
    }

    boolean closing() {
        return closing != 0;
    }

    /** Whether the closing has played out: the screen can go now. */
    boolean closed() {
        return closing != 0 && Draw.ease(closing, 170) >= 1;
    }

    /** The window's size for the screen's current resolution: written into the screen's width and height. */
    void fit(GuiScreen screen) {
        ScaledResolution res = new ScaledResolution(Minecraft.getMinecraft());
        fullWidth = res.getScaledWidth();
        fullHeight = res.getScaledHeight();
        x = Math.max(6, fullWidth / 40);
        y = Math.max(6, Math.min(fullHeight / 8, (fullHeight - 250) / 2));
        width = fullWidth - 2 * x;
        height = fullHeight - 2 * y;
        inner(screen);
    }

    /**
     * Minecraft turns the mouse into screen coordinates with the screen's width and height, so they are the whole
     * screen's while it does (full) and the window's again before the screen handles the click (inner).
     */
    void full(GuiScreen screen) {
        screen.width = fullWidth;
        screen.height = fullHeight;
    }

    void inner(GuiScreen screen) {
        screen.width = width;
        screen.height = height;
    }

    /** Dims the whole screen, draws the window and moves drawing into it; end() undoes the move. */
    void begin(GuiScreen screen, boolean world, float in) {
        if (closing != 0) {
            in = Math.min(in, 1 - Draw.ease(closing, 170));
        }
        int a = Math.round(in * 255);
        Render.gradient(0, 0, fullWidth, fullHeight, Render.alpha(world ? 0x90000000 : 0x60000000, in),
                Render.alpha(world ? 0xB0000000 : 0x90000000, in));
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, 0);
        corvid.theme.Theme.offsetX = x;
        corvid.theme.Theme.offsetY = y;
        if (Float.isNaN(originX)) {
            // Opened by a button just pressed, the window pops out of it, as Liquid Glass menus do; otherwise it
            // opens as an iOS sheet, from 96% about its middle.
            boolean button = System.currentTimeMillis() - corvid.theme.ThemedButtons.pressTime < 800;
            originX = button ? corvid.theme.ThemedButtons.pressX - x : screen.width / 2f;
            originY = button ? corvid.theme.ThemedButtons.pressY - y : screen.height / 2f;
            from = button ? 0.82f : 0.96f;
        }
        float size = from + (1 - from) * in;
        GlStateManager.translate(originX, originY, 0);
        GlStateManager.scale(size, size, 1);
        GlStateManager.translate(-originX, -originY, 0);
        if (corvid.Modules.theme.glass()) {
            // Glass over the blur, kept darker than a button so text stays easy to read.
            Render.box(0, 0, screen.width, screen.height, Render.withAlpha(0x1A1A22, a * 0x90 / 255), Render.withAlpha(0x101016, a * 0xA8 / 255), true);
            float was = Render.fade;
            Render.fade = in * was;
            corvid.theme.Theme.materialize = in;
            corvid.Modules.theme.glass(0, 0, screen.width, screen.height, 0);
            corvid.theme.Theme.materialize = 1;
            Render.fade = was;
            return;
        }
        a = Math.round((0.5f + 0.5f * in) * 255);
        Render.box(0, 0, screen.width, screen.height, Render.withAlpha(0x16161C, a * 0xD0 / 255),
                Render.withAlpha(0x0E0E12, a * 0xE0 / 255), true);
        Render.outline(0, 0, screen.width, screen.height, Render.withAlpha(0xFFFFFF, a * 0x30 / 255), true);
    }

    void end() {
        corvid.theme.Theme.offsetX = 0;
        corvid.theme.Theme.offsetY = 0;
        GlStateManager.popMatrix();
    }
}
