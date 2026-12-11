package corvid.gui;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.lwjgl.input.Keyboard;

import corvid.Config;
import corvid.HudModule;
import corvid.Module;
import corvid.Setting;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;

/** One module's options: switches, choices (click, right-click goes back) and sliders. */
public class SettingsScreen extends GuiScreen {
    private static final int ROW = 22;
    private final GuiScreen parent;
    private final Module module;
    private final List<Setting> rows = new ArrayList<Setting>();
    /** HUD modules get a size row: a slider that is not one of the module's own settings. */
    private final Setting scale = Setting.number("scale", "Size", 1, 0.5, 3, 0.05);
    private int left, top, panelW, panelH;
    private Setting dragging;

    public SettingsScreen(GuiScreen parent, Module module) {
        this.parent = parent;
        this.module = module;
        rows.addAll(module.settings);
        if (module instanceof HudModule) {
            scale.set(((HudModule) module).scale);
            rows.add(scale);
        }
    }

    @Override
    public void initGui() {
        panelW = Math.min(width - 20, 320);
        panelH = Math.min(height - 20, 46 + rows.size() * ROW + 32);
        left = (width - panelW) / 2;
        top = (height - panelH) / 2;
        buttonList.clear();
        buttonList.add(new GuiButton(1, left + 8, top + panelH - 26, 80, 20, "Reset"));
        buttonList.add(new GuiButton(0, left + panelW - 88, top + panelH - 26, 80, 20, "Done"));
    }

    private int rowY(int i) {
        return top + 30 + i * ROW;
    }

    private int controlX() {
        return left + panelW - 118;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        if (dragging != null) {
            slide(dragging, mouseX);
        }
        Draw.rect(left, top, left + panelW, top + panelH, Draw.PANEL);
        Draw.rect(left, top, left + panelW, top + 2, Draw.ACCENT);
        Draw.text(module.name, left + 10, top + 10, Draw.TEXT);
        Draw.toggle(left + panelW - 30, top + 9, module.enabled());
        for (int i = 0; i < rows.size(); i++) {
            Setting s = rows.get(i);
            int y = rowY(i);
            boolean hover = mouseY >= y && mouseY < y + ROW - 2 && mouseX >= left && mouseX < left + panelW;
            if (hover) {
                Draw.rect(left + 4, y, left + panelW - 4, y + ROW - 2, 0x20FFFFFF);
            }
            Draw.text(s.name, left + 10, y + 6, Draw.TEXT);
            int cx = controlX();
            switch (s.kind) {
                case BOOLEAN:
                    Draw.toggle(cx + 90, y + 5, s.on());
                    break;
                case CHOICE:
                    String value = s.display();
                    if (s.choices == Setting.COLOR_NAMES) {
                        Draw.rect(cx + 98, y + 4, cx + 110, y + 16, s.color());
                        Draw.outline(cx + 97, y + 3, cx + 111, y + 17, 0xFF000000);
                        Draw.text(value, cx + 94 - Draw.width(value), y + 6, Draw.WEAK);
                    } else {
                        Draw.text("< " + value + " >", cx + 110 - Draw.width("< " + value + " >"), y + 6, Draw.WEAK);
                    }
                    break;
                default:
                    int w = 80;
                    float f = (float) ((s.get() - s.min) / (s.max - s.min));
                    Draw.rect(cx, y + 9, cx + w, y + 11, Draw.OFF);
                    Draw.rect(cx, y + 9, cx + (int) (w * f), y + 11, Draw.ACCENT);
                    Draw.rect(cx + (int) (w * f) - 2, y + 5, cx + (int) (w * f) + 2, y + 15, 0xFFFFFFFF);
                    Draw.text(s.display(), cx + w + 6, y + 6, Draw.WEAK);
            }
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    private void slide(Setting s, int mouseX) {
        s.set(s.min + (s.max - s.min) * Math.max(0, Math.min(1, (mouseX - controlX()) / 80.0)));
        if (s == scale) {
            ((HudModule) module).scale = (float) s.get();
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        if (mouseY >= top + 6 && mouseY < top + 22 && mouseX >= left + panelW - 34) {
            module.setEnabled(!module.enabled());
            return;
        }
        for (int i = 0; i < rows.size(); i++) {
            int y = rowY(i);
            if (mouseY < y || mouseY >= y + ROW - 2 || mouseX < left || mouseX >= left + panelW) {
                continue;
            }
            Setting s = rows.get(i);
            if (s.kind == Setting.Kind.NUMBER) {
                if (mouseX >= controlX() - 4) {
                    dragging = s;
                    slide(s, mouseX);
                }
            } else {
                s.cycle(button == 1);
            }
            return;
        }
        super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        dragging = null;
        super.mouseReleased(mouseX, mouseY, state);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == 0) {
            mc.displayGuiScreen(parent);
        } else if (button.id == 1) {
            for (Setting s : module.settings) {
                s.set(s.defaultValue);
            }
            scale.set(1);
            if (module instanceof HudModule) {
                ((HudModule) module).scale = 1;
            }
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
