package corvid.gui;

import corvid.Modules;
import net.minecraft.client.renderer.GlStateManager;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import corvid.Config;
import corvid.HudModule;
import corvid.Module;
import corvid.Render;
import corvid.Setting;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.util.MathHelper;

/** One module's options: switches, choices (click, right-click goes back), sliders and text; scrolls when long. */
public class SettingsScreen extends GuiScreen {
    private static final int ROW = 22;
    private final GuiScreen parent;
    private final Module module;
    private final List<Setting> all = new ArrayList<Setting>();
    /** The settings shown now: some only appear while another one has a certain value. */
    private final List<Setting> rows = new ArrayList<Setting>();
    private final Map<Setting, GuiTextField> fields = new HashMap<Setting, GuiTextField>();
    private final long opened = System.currentTimeMillis();
    private long closing;

    /** As Escape or Done: the panel shrinks back and fades, then the screen goes back. */
    public void close() {
        if (closing == 0) {
            closing = System.currentTimeMillis();
        }
    }
    /** HUD modules get a size row: a slider that is not one of the module's own settings. */
    private final Setting scale = Setting.number("scale", "Size", 1, 0.5, 3, 0.05);
    private int left, baseTop, top, panelW, panelH, scroll, view;
    private Setting dragging;
    /** The key setting waiting for a key (or mouse button); Escape clears it. */
    private Setting binding;

    public SettingsScreen(GuiScreen parent, Module module) {
        this.parent = parent;
        this.module = module;
        all.addAll(module.settings);
        if (module instanceof HudModule) {
            scale.set(((HudModule) module).scale);
            all.add(scale);
        }
        refresh();
    }

    /** True when the shown rows changed. */
    private boolean refresh() {
        List<Setting> now = new ArrayList<Setting>();
        for (Setting s : all) {
            if (s.shown()) {
                now.add(s);
            }
        }
        if (now.equals(rows)) {
            return false;
        }
        rows.clear();
        rows.addAll(now);
        return true;
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        refresh();
        panelW = Math.min(width - 20, 340);
        panelH = Math.min(height - 16, 40 + rows.size() * ROW + 36);
        left = (width - panelW) / 2;
        baseTop = top = (height - panelH) / 2;
        buttonList.clear();
        buttonList.add(new GuiButton(1, left + 8, top + panelH - 28, 80, 20, "Reset"));
        buttonList.add(new GuiButton(0, left + panelW - 88, top + panelH - 28, 80, 20, "Done"));
        for (Setting s : rows) {
            if (s.kind == Setting.Kind.TEXT) {
                GuiTextField field = fields.get(s);
                if (field == null) {
                    field = new GuiTextField(0, fontRendererObj, 0, 0, 150, 12);
                    field.setMaxStringLength(200);
                    field.setText(s.text());
                    fields.put(s, field);
                }
                field.xPosition = controlX() - 40;
            }
        }
        scroll = MathHelper.clamp_int(scroll, 0, maxScroll());
    }

    private int listTop() {
        return top + 30;
    }

    private int listHeight() {
        return panelH - 30 - 36;
    }

    private int maxScroll() {
        return Math.max(0, rows.size() * ROW - listHeight());
    }

    private int rowY(int i) {
        return listTop() + i * ROW - view;
    }

    private int controlX() {
        return left + panelW - 124;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        if (refresh()) {
            initGui();
        }
        if (closing != 0 && Draw.ease(closing, 170) >= 1) {
            mc.displayGuiScreen(parent);
            return;
        }
        view = Math.round(Draw.glide(this, scroll, 0.5f));
        float in = Draw.ease(opened, 160);
        if (closing != 0) {
            in = Math.min(in, 1 - Draw.ease(closing, 170));
        }
        top = baseTop + Math.round((1 - in) * 10);
        for (Object b : buttonList) {
            ((GuiButton) b).yPosition = top + panelH - 28;
        }
        Render.gradient(0, 0, width, height, Render.alpha(0x90000000, in), Render.alpha(0xB0000000, in));
        if (dragging != null) {
            slide(dragging, mouseX);
        }
        // The panel opens and closes as an iOS sheet: from 96% about its middle, its glass rims growing in.
        float size = 0.96f + 0.04f * in, mx = left + panelW / 2f, my = top + panelH / 2f;
        GlStateManager.pushMatrix();
        GlStateManager.translate(mx, my, 0);
        GlStateManager.scale(size, size, 1);
        GlStateManager.translate(-mx, -my, 0);
        corvid.theme.Theme.materialize = in;
        Render.fade = 0.4f + 0.6f * in;
        try {
            drawPanel(mouseX, mouseY, partialTicks);
        } finally {
            Render.fade = 1;
            corvid.theme.Theme.materialize = 1;
            GlStateManager.popMatrix();
        }
        if (picker != null) {
            picker.draw(mouseX, mouseY);
        }
    }

    private void drawPanel(int mouseX, int mouseY, float partialTicks) {
        Draw.panel(left, top, left + panelW, top + panelH);
        int accent = Draw.accent();
        Draw.text(module.name, left + 10, top + 11, Draw.TEXT);
        Draw.toggle(module, left + panelW - 30, top + 10, module.enabled());
        Draw.rect(left + 8, top + 25, left + panelW - 8, top + 26, 0x30FFFFFF);
        int scaleFactor = new ScaledResolution(mc).getScaleFactor();
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(left * scaleFactor, mc.displayHeight - (listTop() + listHeight()) * scaleFactor,
                panelW * scaleFactor, listHeight() * scaleFactor);
        for (int i = 0; i < rows.size(); i++) {
            Setting s = rows.get(i);
            int y = rowY(i);
            if (y + ROW < listTop() || y > listTop() + listHeight()) {
                continue;
            }
            boolean hover = mouseY >= y && mouseY < y + ROW - 2 && mouseX >= left && mouseX < left + panelW
                    && mouseY >= listTop() && mouseY < listTop() + listHeight();
            if (hover && Modules.theme.glass()) {
                Modules.theme.glass(left + 4, y, left + panelW - 4, y + ROW - 2, 0.5f);
            } else if (hover) {
                Render.box(left + 4, y, left + panelW - 4, y + ROW - 2, 0x20FFFFFF, 0x10FFFFFF, true);
            }
            int cx = controlX();
            Draw.text(Draw.fit(s.name, s.kind == Setting.Kind.TEXT ? cx - 50 - left : cx - 14 - left), left + 10, y + 6,
                    Draw.TEXT);
            switch (s.kind) {
                case BOOLEAN:
                    Draw.toggle(s, cx + 94, y + 5, s.on());
                    break;
                case CHOICE:
                    String value = s.display();
                    if (s.choices == Setting.COLOR_NAMES) {
                        Draw.rect(cx + 102, y + 4, cx + 114, y + 16, s.color());
                        Draw.outline(cx + 101, y + 3, cx + 115, y + 17, 0xFF000000);
                        Draw.text(value, cx + 98 - Draw.width(value), y + 6, Draw.WEAK);
                    } else {
                        String shown = "< " + value + " >";
                        Draw.text(shown, cx + 114 - Draw.width(shown), y + 6, hover ? accent : Draw.WEAK);
                    }
                    break;
                case COLOR:
                    Draw.rect(cx + 98, y + 4, cx + 114, y + 16, s.color());
                    Draw.outline(cx + 97, y + 3, cx + 115, y + 17, hover ? accent : 0xFF000000);
                    String hex = s.effect() == 0 ? s.display() : Setting.EFFECTS[s.effect()];
                    Draw.text(hex, cx + 94 - Draw.width(hex), y + 6, Draw.WEAK);
                    break;
                case KEY:
                    String k = s == binding ? "> press a key <" : s.display();
                    int kw = Math.max(70, Draw.width(k) + 12), kx = cx + 115 - kw;
                    Render.box(kx, y + 2, kx + kw, y + 18, 0x60000000, 0x60000000, true);
                    Render.outline(kx, y + 2, kx + kw, y + 18, s == binding ? accent : hover ? 0x80FFFFFF : 0x40FFFFFF, true);
                    Draw.centered(k, kx + kw / 2, y + 6, s == binding ? accent : Draw.TEXT);
                    break;
                case TEXT:
                    GuiTextField field = fields.get(s);
                    field.yPosition = y + 5;
                    Render.box(field.xPosition - 3, y + 2, field.xPosition + field.getWidth() + 2, y + 18, 0x60000000,
                            0x60000000, true);
                    Render.outline(field.xPosition - 3, y + 2, field.xPosition + field.getWidth() + 2, y + 18,
                            field.isFocused() ? accent : 0x40FFFFFF, true);
                    field.setEnableBackgroundDrawing(false);
                    field.drawTextBox();
                    break;
                default:
                    int w = 80;
                    float f = (float) ((s.get() - s.min) / (s.max - s.min));
                    Render.box(cx, y + 9, cx + w, y + 12, Draw.OFF, Draw.OFF, true);
                    Render.gradientH(cx, y + 9, cx + (int) (w * f), y + 12, Render.mix(accent, 0xFF000000, 0.4f), accent);
                    int knob = cx + (int) (w * f);
                    if (s == dragging) {
                        Render.glow(knob - 3, y + 5, knob + 3, y + 16, accent, 3, 0.5f);
                    }
                    if (Modules.theme.glass()) {
                        // Held or under the mouse, the knob swells into a clear lens.
                        float lens = Draw.motion(s.id + "-lens", s == dragging || hover), lw = 3 + 3 * lens, lh = 5.5f + 2 * lens;
                        Render.roundRect(knob - lw, y + 10.5f - lh, knob + lw, y + 10.5f + lh, Math.min(lw, lh), Render.mix(0xFFFFFFFF, 0x50FFFFFF, lens));
                        Render.roundRect(knob - lw + 1, y + 11 - lh, knob + lw - 1, y + 13 - lh, 1, Render.withAlpha(0xFFFFFF, Math.round(0x50 + 0x90 * lens)));
                    } else {
                        Render.box(knob - 3, y + 5, knob + 3, y + 16, 0xFFFFFFFF, 0xFFD0D0D8, true);
                    }
                    Draw.text(s.display(), cx + w + 7, y + 6, Draw.WEAK);
            }
        }
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        if (maxScroll() > 0) {
            int track = listHeight(), bar = Math.max(14, track * track / (track + maxScroll()));
            int by = listTop() + (track - bar) * view / maxScroll();
            Draw.rect(left + panelW - 5, by, left + panelW - 3, by + bar, Render.alpha(accent, 0.7f));
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    private ColorPicker picker;

    private void slide(Setting s, int mouseX) {
        s.set(s.min + (s.max - s.min) * Math.max(0, Math.min(1, (mouseX - controlX()) / 80.0)));
        if (s == scale) {
            ((HudModule) module).scale = (float) s.get();
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        if (closing != 0) {
            return;
        }
        if (binding != null) {
            binding.set(button - 100);
            binding = null;
            return;
        }
        if (picker != null) {
            if (!picker.click(mouseX, mouseY)) {
                picker = null;
            }
            return;
        }
        for (GuiTextField field : fields.values()) {
            field.mouseClicked(mouseX, mouseY, button);
        }
        if (mouseY >= top + 6 && mouseY < top + 22 && mouseX >= left + panelW - 34) {
            module.setEnabled(!module.enabled());
            return;
        }
        if (mouseY >= listTop() && mouseY < listTop() + listHeight()) {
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
                } else if (s.kind == Setting.Kind.COLOR) {
                    int[] at = ColorPicker.place(controlX() + 115 - ColorPicker.W, y, ROW, width, height);
                    picker = new ColorPicker(s, at[0], at[1], null);
                } else if (s.kind == Setting.Kind.KEY) {
                    binding = s;
                } else if (s.kind != Setting.Kind.TEXT) {
                    s.cycle(button == 1);
                }
                return;
            }
        }
        super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int button, long time) {
        if (picker != null) {
            picker.drag(mouseX, mouseY);
        }
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        if (picker != null) {
            picker.release();
        }
        dragging = null;
        super.mouseReleased(mouseX, mouseY, state);
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            scroll = MathHelper.clamp_int(scroll - Integer.signum(wheel) * ROW, 0, maxScroll());
        }
    }

    @Override
    public void updateScreen() {
        if (picker != null) {
            picker.tick();
        }
        for (GuiTextField field : fields.values()) {
            field.updateCursorCounter();
        }
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == 0) {
            close();
        } else if (button.id == 1) {
            for (Setting s : module.settings) {
                s.reset();
            }
            for (Map.Entry<Setting, GuiTextField> e : fields.entrySet()) {
                e.getValue().setText(e.getKey().text());
            }
            scale.set(1);
            if (module instanceof HudModule) {
                ((HudModule) module).scale = 1;
            }
        }
    }

    @Override
    protected void keyTyped(char typed, int key) {
        if (closing != 0) {
            return;
        }
        if (binding != null) {
            binding.set(key == Keyboard.KEY_ESCAPE ? Keyboard.KEY_NONE : key);
            binding = null;
            return;
        }
        if (picker != null) {
            if (!picker.key(typed, key) && key == Keyboard.KEY_ESCAPE) {
                picker = null;
            }
            return;
        }
        for (Map.Entry<Setting, GuiTextField> e : fields.entrySet()) {
            if (e.getValue().isFocused()) {
                if (key == Keyboard.KEY_ESCAPE || key == Keyboard.KEY_RETURN) {
                    e.getValue().setFocused(false);
                } else if (e.getValue().textboxKeyTyped(typed, key)) {
                    e.getKey().setText(e.getValue().getText());
                }
                return;
            }
        }
        if (key == Keyboard.KEY_ESCAPE) {
            close();
        }
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        Config.save();
        mc.gameSettings.saveOptions();
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
