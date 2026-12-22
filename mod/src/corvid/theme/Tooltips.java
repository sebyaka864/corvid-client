package corvid.theme;

import corvid.Modules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraftforge.fml.client.config.GuiUtils;

/** The boxes behind tooltips (items, menus, OptiFine's options) drawn as the theme's panels; see corvid.core.ScreenTransformer. */
public final class Tooltips {
    private static final int BACKGROUND = 0xF0100010;
    /** Self-test: boxes drawn in the theme. */
    public static int drawn;

    private Tooltips() {
    }

    private static boolean themed() {
        return Menus.ready && Modules.theme.styleButtons();
    }

    /** GuiUtils.drawHoveringText's nine rectangles: the middle one becomes the panel, its edges and border go. */
    public static void rect(int z, int left, int top, int right, int bottom, int from, int to) {
        if (!themed()) {
            GuiUtils.drawGradientRect(z, left, top, right, bottom, from, to);
        } else if (from == BACKGROUND && right - left > 1 && bottom - top > 1) {
            panel(z, left - 1, top - 1, right + 1, bottom + 1);
        }
    }

    /** OptiFine's TooltipManager draws one box for eight long lines: here it is as big as the text. */
    public static void optifine(int left, int top, int right, int bottom, int color, String[] lines) {
        if (!themed()) {
            Gui.drawRect(left, top, right, bottom, color);
            return;
        }
        FontRenderer font = Minecraft.getMinecraft().fontRendererObj;
        int width = 0;
        for (String line : lines) {
            width = Math.max(width, font.getStringWidth(line));
        }
        panel(300, left, top, left + width + 10, top + 7 + lines.length * 11);
    }

    public static void optifineEdge(int left, int top, int right, int bottom, int color) {
        if (!themed()) {
            Gui.drawRect(left, top, right, bottom, color);
        }
    }

    private static void panel(int z, int left, int top, int right, int bottom) {
        GlStateManager.pushMatrix();
        GlStateManager.translate(0, 0, z);
        Modules.theme.panel(left, top, right, bottom);
        GlStateManager.popMatrix();
        GlStateManager.color(1, 1, 1, 1);
        drawn++;
    }
}
