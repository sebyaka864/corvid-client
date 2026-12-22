package corvid.gui;

import java.util.List;

import org.lwjgl.input.Keyboard;

import corvid.Config;
import corvid.HudModule;
import corvid.Modules;
import corvid.Render;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;

/**
 * Drag the HUD modules where you want them. Over a module: its settings button (bottom left), its switch-off button
 * (bottom right), and its corners, which resize it from the opposite corner. Right-click opens its settings too.
 */
public class HudEditorScreen extends GuiScreen {
    private static final int SNAP = 4, BUTTON = 10, CORNER = 4;
    private final GuiScreen parent;
    private HudModule dragging, resizing;
    private int grabX, grabY, anchorX, anchorY, corner;
    private int guideX = -1, guideY = -1;

    public HudEditorScreen(GuiScreen parent) {
        this.parent = parent;
    }

    @Override
    public void initGui() {
        buttonList.clear();
        buttonList.add(new GuiButton(1, width / 2 - 124, height - 28, 80, 20, "Reset"));
        buttonList.add(new GuiButton(2, width / 2 - 40, height - 28, 80, 20, "Modules"));
        buttonList.add(new GuiButton(0, width / 2 + 44, height - 28, 80, 20, "Done"));
    }

    private List<HudModule> shown() {
        List<HudModule> list = Modules.hud();
        list.removeIf(m -> !m.enabled() || !m.inEditor());
        return list;
    }

    private int x(HudModule m) {
        return m.left(width);
    }

    private int y(HudModule m) {
        return m.top(height);
    }

    private int w(HudModule m) {
        return Math.round(m.width() * m.size());
    }

    private int h(HudModule m) {
        return Math.round(m.height() * m.size());
    }

    private HudModule at(int mouseX, int mouseY) {
        List<HudModule> list = shown();
        for (int i = list.size() - 1; i >= 0; i--) {
            HudModule m = list.get(i);
            if (mouseX >= x(m) - CORNER && mouseX < x(m) + w(m) + CORNER && mouseY >= y(m) - CORNER && mouseY < y(m) + h(m) + CORNER) {
                return m;
            }
        }
        return null;
    }

    /** 0 to 3 (top left, top right, bottom left, bottom right) when the mouse is on one of m's corners, else -1. */
    private int cornerAt(HudModule m, int mouseX, int mouseY) {
        for (int c = 0; c < 4; c++) {
            int cx = c % 2 == 0 ? x(m) : x(m) + w(m), cy = c < 2 ? y(m) : y(m) + h(m);
            if (Math.abs(mouseX - cx) <= CORNER && Math.abs(mouseY - cy) <= CORNER) {
                return c;
            }
        }
        return -1;
    }

    private boolean onSettings(HudModule m, int mouseX, int mouseY) {
        return inside(mouseX, mouseY, x(m) + 1, y(m) + h(m) - BUTTON - 1);
    }

    private boolean onDisable(HudModule m, int mouseX, int mouseY) {
        return inside(mouseX, mouseY, x(m) + w(m) - BUTTON - 1, y(m) + h(m) - BUTTON - 1);
    }

    private static boolean inside(int mouseX, int mouseY, int bx, int by) {
        return mouseX >= bx && mouseX < bx + BUTTON && mouseY >= by && mouseY < by + BUTTON;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        Draw.rect(0, 0, width, height, 0x50000000);
        if (dragging != null) {
            drag(mouseX, mouseY);
        }
        if (resizing != null) {
            resize(mouseX, mouseY);
        }
        if (guideX >= 0) {
            Draw.rect(guideX, 0, guideX + 1, height, Render.alpha(Draw.accent(), 0.5f));
        }
        if (guideY >= 0) {
            Draw.rect(0, guideY, width, guideY + 1, Render.alpha(Draw.accent(), 0.5f));
        }
        HudModule busy = dragging != null ? dragging : resizing;
        HudModule hovered = busy != null ? busy : at(mouseX, mouseY);
        for (HudModule m : shown()) {
            try {
                m.render(width, height, true);
            } catch (RuntimeException e) {
                corvid.Failures.report(m, e);
                continue;
            }
            int x = x(m), y = y(m), w = w(m), h = h(m);
            if (m == hovered) {
                Render.glow(x - 1, y - 1, x + w + 1, y + h + 1, Draw.accent(), 3, 0.5f);
            }
            Draw.outline(x - 1, y - 1, x + w + 1, y + h + 1, m == hovered ? Draw.accent() : 0x60FFFFFF);
            if (m == hovered && busy == null) {
                for (int c = 0; c < 4; c++) {
                    int cx = c % 2 == 0 ? x : x + w, cy = c < 2 ? y : y + h;
                    Draw.rect(cx - 2, cy - 2, cx + 2, cy + 2, cornerAt(m, mouseX, mouseY) == c ? 0xFFFFFFFF : Draw.accent());
                }
                button(Icons.SETTINGS, x + 1, y + h - BUTTON - 1, onSettings(m, mouseX, mouseY));
                button(Icons.DISABLE, x + w - BUTTON - 1, y + h - BUTTON - 1, onDisable(m, mouseX, mouseY));
            }
        }
        String help = "Drag to move · Drag a corner to resize · Right-click for options";
        String line = hovered != null ? hovered.name + String.format(" (%.0f%%)", hovered.scale * 100) : help;
        if (hovered != null && busy == null) {
            line = onSettings(hovered, mouseX, mouseY) ? "Open " + hovered.name + " settings"
                    : onDisable(hovered, mouseX, mouseY) ? "Switch " + hovered.name + " off" : line;
        }
        int lw = Draw.width(line) / 2 + 4;
        if (corvid.Modules.theme.glass()) {
            // A glass capsule that glides wider or narrower as its text changes.
            float half = Draw.glide("hud-editor-line", lw + 2, 0.5f);
            corvid.Modules.theme.glassTinted(width / 2f - half, height - 45, width / 2f + half, height - 31, 0xB0101014);
        } else {
            Draw.rect(width / 2 - lw, height - 44, width / 2 + lw, height - 32, 0xA0000000);
        }
        Draw.centered(line, width / 2, height - 42, hovered != null ? Draw.TEXT : 0xFFDDDDDD);
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    private void button(String icon, int bx, int by, boolean hover) {
        if (corvid.Modules.theme.glass()) {
            corvid.Modules.theme.glassTinted(bx, by, bx + BUTTON, by + BUTTON, hover ? 0xA0FFFFFF : 0xB0101014);
        } else if (!corvid.Modules.theme.clean(bx, by, bx + BUTTON, by + BUTTON, hover ? 1 : 0)) {
            Render.box(bx, by, bx + BUTTON, by + BUTTON, hover ? 0xE0FFFFFF : 0xC0101014, hover ? 0xE0FFFFFF : 0xC0101014, true);
        }
        Icons.draw(icon, bx + BUTTON / 2, by + BUTTON / 2, 8);
    }

    /** Follows the mouse, snapping to the screen's edges and centre lines. */
    private void drag(int mouseX, int mouseY) {
        int w = w(dragging), h = h(dragging);
        int x = mouseX - grabX, y = mouseY - grabY;
        guideX = guideY = -1;
        if (!isShiftKeyDown()) {
            if (Math.abs(x + w / 2 - width / 2) < SNAP) {
                x = width / 2 - w / 2;
                guideX = width / 2;
            } else if (Math.abs(x) < SNAP) {
                x = 0;
            } else if (Math.abs(x + w - width) < SNAP) {
                x = width - w;
            }
            if (Math.abs(y + h / 2 - height / 2) < SNAP) {
                y = height / 2 - h / 2;
                guideY = height / 2;
            } else if (Math.abs(y) < SNAP) {
                y = 0;
            } else if (Math.abs(y + h - height) < SNAP) {
                y = height - h;
            }
        }
        dragging.moveTo(x, y, width, height);
    }

    /** The grabbed corner follows the mouse; the opposite corner stays where it is and the module keeps its shape. */
    private void resize(int mouseX, int mouseY) {
        HudModule m = resizing;
        float factor = m.size() / m.scale;
        float wide = Math.abs(mouseX - anchorX) / (float) m.width(), tall = Math.abs(mouseY - anchorY) / (float) m.height();
        float size = Math.max(0.3f, Math.min(4f, Math.max(wide, tall)));
        m.scale = Math.round(size / factor * 20) / 20f;
        int left = corner % 2 == 0 ? anchorX - w(m) : anchorX, top = corner < 2 ? anchorY - h(m) : anchorY;
        m.moveTo(left, top, width, height);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        HudModule m = at(mouseX, mouseY);
        if (m != null) {
            if (button == 1 || button == 0 && onSettings(m, mouseX, mouseY)) {
                mc.displayGuiScreen(new SettingsScreen(this, m.settingsModule()));
            } else if (button == 0 && onDisable(m, mouseX, mouseY)) {
                m.switchOff();
            } else if (button == 0 && cornerAt(m, mouseX, mouseY) >= 0) {
                resizing = m;
                corner = cornerAt(m, mouseX, mouseY);
                anchorX = corner % 2 == 0 ? x(m) + w(m) : x(m);
                anchorY = corner < 2 ? y(m) + h(m) : y(m);
            } else if (button == 0) {
                dragging = m;
                grabX = mouseX - x(m);
                grabY = mouseY - y(m);
            }
            return;
        }
        super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        dragging = resizing = null;
        guideX = guideY = -1;
        super.mouseReleased(mouseX, mouseY, state);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == 0) {
            mc.displayGuiScreen(parent);
        } else if (button.id == 1) {
            for (HudModule m : Modules.hud()) {
                m.x = m.defaultX();
                m.y = m.defaultY();
                m.scale = 1;
            }
        } else if (button.id == 2) {
            mc.displayGuiScreen(new MenuScreen(this));
        }
    }

    @Override
    protected void keyTyped(char typed, int key) {
        if (key == Keyboard.KEY_ESCAPE) {
            mc.displayGuiScreen(parent);
            return;
        }
        super.keyTyped(typed, key);
    }

    @Override
    public void onGuiClosed() {
        Config.save();
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
