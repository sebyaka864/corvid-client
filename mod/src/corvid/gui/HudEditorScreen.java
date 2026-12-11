package corvid.gui;

import java.io.IOException;
import java.util.List;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import corvid.Config;
import corvid.HudModule;
import corvid.Modules;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;

/** Drag the HUD modules where you want them; scroll over one to resize it, right-click for its options. */
public class HudEditorScreen extends GuiScreen {
    private static final int SNAP = 4;
    private final GuiScreen parent;
    private HudModule dragging;
    private int grabX, grabY;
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
        list.removeIf(m -> !m.enabled());
        return list;
    }

    private HudModule at(int mouseX, int mouseY) {
        List<HudModule> list = shown();
        for (int i = list.size() - 1; i >= 0; i--) {
            HudModule m = list.get(i);
            int x = m.left(width), y = m.top(height);
            if (mouseX >= x && mouseX < x + m.width() * m.scale && mouseY >= y && mouseY < y + m.height() * m.scale) {
                return m;
            }
        }
        return null;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        Draw.rect(0, 0, width, height, 0x50000000);
        if (dragging != null) {
            drag(mouseX, mouseY);
        }
        if (guideX >= 0) {
            Draw.rect(guideX, 0, guideX + 1, height, corvid.Render.alpha(Draw.accent(), 0.5f));
        }
        if (guideY >= 0) {
            Draw.rect(0, guideY, width, guideY + 1, corvid.Render.alpha(Draw.accent(), 0.5f));
        }
        HudModule hovered = dragging != null ? dragging : at(mouseX, mouseY);
        for (HudModule m : shown()) {
            try {
                m.render(width, height, true);
            } catch (RuntimeException e) {
                corvid.Failures.report(m, e);
                continue;
            }
            int x = m.left(width), y = m.top(height);
            int w = Math.round(m.width() * m.scale), h = Math.round(m.height() * m.scale);
            if (m == hovered) {
                corvid.Render.glow(x - 1, y - 1, x + w + 1, y + h + 1, Draw.accent(), 3, 0.5f);
            }
            Draw.outline(x - 1, y - 1, x + w + 1, y + h + 1, m == hovered ? Draw.accent() : 0x60FFFFFF);
        }
        String help = "Drag to move · Scroll to resize · Right-click for options";
        String line = hovered != null ? hovered.name + String.format(" (%.0f%%)", hovered.scale * 100) : help;
        Draw.rect(width / 2 - Draw.width(line) / 2 - 4, height - 44, width / 2 + Draw.width(line) / 2 + 4, height - 32, 0xA0000000);
        Draw.centered(line, width / 2, height - 42, hovered != null ? Draw.TEXT : 0xFFDDDDDD);
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    /** Follows the mouse, snapping to the screen's edges and centre lines. */
    private void drag(int mouseX, int mouseY) {
        int w = Math.round(dragging.width() * dragging.scale), h = Math.round(dragging.height() * dragging.scale);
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

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        HudModule m = at(mouseX, mouseY);
        if (m != null) {
            if (button == 1) {
                mc.displayGuiScreen(new SettingsScreen(this, m));
            } else if (button == 0) {
                dragging = m;
                grabX = mouseX - m.left(width);
                grabY = mouseY - m.top(height);
            }
            return;
        }
        super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        dragging = null;
        guideX = guideY = -1;
        super.mouseReleased(mouseX, mouseY, state);
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0) {
            return;
        }
        int mouseX = Mouse.getEventX() * width / mc.displayWidth;
        int mouseY = height - Mouse.getEventY() * height / mc.displayHeight - 1;
        HudModule m = at(mouseX, mouseY);
        if (m != null) {
            int x = m.left(width), y = m.top(height);
            m.scale = Math.max(0.5f, Math.min(3f, Math.round((m.scale + (wheel > 0 ? 0.1f : -0.1f)) * 10) / 10f));
            m.moveTo(x, y, width, height);
        }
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
