package corvid.feature;

import java.util.ArrayList;
import java.util.List;

import org.lwjgl.input.Keyboard;

import corvid.Keys;
import corvid.Module;
import corvid.Setting;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;

/** The F3 debug screen in a size and colours of your own, on a key of your own, drawn over the HUD mods if wanted. */
public final class DebugMenu extends Module {
    private final Setting scale = add(Setting.choice("scale", "Scale", 0, "Auto", "Small", "Medium", "Large"));
    private final Setting adjust = add(Setting.number("adjust", "Scale adjustment", 0, -0.5, 0.5, 0.01));
    private final Setting overMods = add(Setting.bool("overmods", "Render over mods", false));
    private final Setting mode = add(Setting.choice("mode", "Keybind mode", 0, "Toggle", "Hold"));
    private final Setting background = add(Setting.colorArgb("bgcolor", "Background color", 0x80505050));
    {
        addCorners(0);
        addSoftEdge(() -> true);
        addBlur(() -> background.argb() >>> 24 != 0);
    }
    private final Setting text = add(Setting.colorArgb("textcolor", "Text color", 0xFFE0E0E0));
    private final Setting font = add(HdFont.own());
    private final Setting shadow = add(Setting.bool("shadow", "Text shadow", false));
    private List<String> left, right;
    private boolean shown;
    /** Self-test: sides of F3 text drawn here. */
    public static int drawn;

    public DebugMenu() {
        super("debugmenu", "F3 Menu", "The F3 debug screen: its size, colors, key and place over the mods", false);
    }

    /** The Show debug menu key (Controls, Corvid): with F3 and Toggle, vanilla's own handling is left as it is. */
    @Override
    public void tick() {
        int key = Keys.debugMenu.getKeyCode();
        if (mode.index() == 1) {
            mc.gameSettings.showDebugInfo = key != 0 && Keys.debugMenu.isKeyDown();
        } else if (key != Keyboard.KEY_F3) {
            while (Keys.debugMenu.isPressed()) {
                shown = !shown;
            }
            mc.gameSettings.showDebugInfo = shown;
        } else {
            shown = mc.gameSettings.showDebugInfo;
        }
    }

    /** RenderGameOverlayEvent.Text with F3 open: true when it takes the lines (the event is then cancelled). */
    public boolean take(List<String> l, List<String> r) {
        if (!enabled() || !mc.gameSettings.showDebugInfo) {
            return false;
        }
        left = new ArrayList<String>(l);
        right = new ArrayList<String>(r);
        return true;
    }

    /** Draws the lines taken this frame: before the HUD mods (`afterMods` false) or after them. */
    public void draw(boolean afterMods) {
        if (left == null || afterMods != overMods.on()) {
            return;
        }
        try {
            ScaledResolution res = new ScaledResolution(mc);
            float f = scale.index() == 0 ? 1 : scale.index() / (float) res.getScaleFactor();
            f *= (float) (1 + adjust.get());
            GlStateManager.pushMatrix();
            GlStateManager.scale(f, f, 1);
            int width = (int) Math.ceil(res.getScaledWidth() / f);
            int was = HdFont.use(font);
            // Panels first: on a small window they meet, and the right one would cover the ends of the left lines.
            for (int pass = 0; pass < 2; pass++) {
                lines(left, false, width, pass == 1);
                lines(right, true, width, pass == 1);
            }
            HdFont.back(was);
            GlStateManager.popMatrix();
        } finally {
            left = right = null;
        }
    }

    private void lines(List<String> lines, boolean rightSide, int width, boolean letters) {
        int widest = 0, last = 0;
        float r = roundness();
        // Round corners need room, or the first and last lines stick out of them.
        int pad = (int) Math.ceil(r * 0.3);
        drawn++;
        if (edge() > 0 || r > 0) {
            // One panel per side: an edge around each line would darken the lines next to it.
            for (int i = 0; i < lines.size(); i++) {
                if (lines.get(i) != null && !lines.get(i).isEmpty()) {
                    widest = Math.max(widest, mc.fontRendererObj.getStringWidth(lines.get(i)));
                    last = i;
                }
            }
            if (widest > 0 && !letters) {
                int x1 = rightSide ? width - 3 - widest - 2 * pad : 1, x2 = rightSide ? width - 1 : widest + 3 + 2 * pad, y2 = 10 + 9 * last + 2 * pad;
                blur(x1, 1, x2, y2, r, r, edge(), true);
                corvid.Render.roundRect(x1, 1, x2, y2, r, background.color());
                corvid.Render.softEdge(x1, 1, x2, y2, r, r, edge(), background.color());
            }
        }
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            if (line == null || line.isEmpty()) {
                continue;
            }
            int w = mc.fontRendererObj.getStringWidth(line), y = 2 + pad + 9 * i;
            int x = rightSide ? width - 2 - pad - w : 2 + pad;
            if (widest == 0 && !letters) {
                blur(x - 1, y - 1, x + w + 1, y + 8, 0, 0, 0, true);
                Gui.drawRect(x - 1, y - 1, x + w + 1, y + 8, background.color());
            }
            if (letters) {
                mc.fontRendererObj.drawString(line, x, y, text.color(), shadow.on());
            }
        }
    }
}
