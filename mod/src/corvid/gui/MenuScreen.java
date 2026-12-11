package corvid.gui;

import java.util.ArrayList;
import java.util.List;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import corvid.Config;
import corvid.HudModule;
import corvid.Module;
import corvid.Modules;
import corvid.Render;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

/** Right Shift: tabs on the left, a search box, every module as a card; click to switch it, the dots for its options. */
public class MenuScreen extends GuiScreen {
    private static final String[] TABS = {"All", "HUD", "PvP", "Visual", "Chat", "Utility"};
    private static final int CARD_H = 32, GAP = 5, SIDE = 92;
    private static String tab = "All";
    private final GuiScreen parent;
    private final long opened = System.currentTimeMillis();
    private GuiTextField search;
    private List<Module> shown = new ArrayList<Module>();
    private int left, baseTop, top, panelW, panelH, cardW, scroll, columns;

    public MenuScreen(GuiScreen parent) {
        this.parent = parent;
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        panelW = Math.min(width - 16, 580);
        panelH = Math.min(height - 16, 320);
        left = (width - panelW) / 2;
        baseTop = top = (height - panelH) / 2;
        columns = mainW() >= 420 ? 3 : 2;
        cardW = (mainW() - (columns - 1) * GAP) / columns;
        String old = search == null ? "" : search.getText();
        search = new GuiTextField(9, fontRendererObj, mainX() + 1, top + 9, Math.min(180, mainW() - 70), 14);
        search.setMaxStringLength(32);
        search.setEnableBackgroundDrawing(false);
        search.setText(old);
        buttonList.clear();
        buttonList.add(new GuiButton(1, left + 8, top + panelH - 28, SIDE - 14, 20, "Edit HUD"));
        buttonList.add(new GuiButton(2, left + 8, top + panelH - 52, SIDE - 14, 20, "Theme"));
        buttonList.add(new GuiButton(3, left + 8, top + panelH - 76, SIDE - 14, 20, "Profiles"));
        buttonList.add(new GuiButton(0, left + panelW - 78, top + panelH - 28, 70, 20, "Done"));
        filter();
    }

    private int mainX() {
        return left + SIDE + 6;
    }

    private int mainW() {
        return panelW - SIDE - 14;
    }

    private int listTop() {
        return top + 32;
    }

    private int listHeight() {
        return panelH - 32 - 36;
    }

    private void filter() {
        String query = search == null ? "" : search.getText().trim().toLowerCase();
        shown = new ArrayList<Module>();
        for (Module m : Modules.all) {
            boolean inTab = tab.equals("All") || m.category.equals(tab);
            boolean matches = query.isEmpty() || m.name.toLowerCase().contains(query)
                    || m.description.toLowerCase().contains(query);
            if (query.isEmpty() ? inTab : matches) {
                shown.add(m);
            }
        }
        if (Modules.theme.sorting.on()) {
            java.util.Collections.sort(shown, (a, b) -> Boolean.compare(b.enabled(), a.enabled()));
        }
        scroll = MathHelper.clamp_int(scroll, 0, maxScroll());
    }

    private int maxScroll() {
        int rows = (shown.size() + columns - 1) / columns;
        return Math.max(0, rows * (CARD_H + GAP) - GAP - listHeight());
    }

    private int cardX(int i) {
        return mainX() + i % columns * (cardW + GAP);
    }

    private int cardY(int i) {
        return listTop() + i / columns * (CARD_H + GAP) - scroll;
    }

    private int cardAt(int mouseX, int mouseY) {
        if (mouseY < listTop() || mouseY >= listTop() + listHeight()) {
            return -1;
        }
        for (int i = 0; i < shown.size(); i++) {
            int x = cardX(i), y = cardY(i);
            if (mouseX >= x && mouseX < x + cardW && mouseY >= y && mouseY < y + CARD_H) {
                return i;
            }
        }
        return -1;
    }

    private int tabAt(int mouseX, int mouseY) {
        for (int i = 0; i < TABS.length; i++) {
            int y = top + 34 + i * 20;
            if (mouseX >= left + 6 && mouseX < left + SIDE - 4 && mouseY >= y && mouseY < y + 18) {
                return i;
            }
        }
        return -1;
    }

    private int count(String category) {
        int n = 0;
        for (Module m : Modules.all) {
            if ((category.equals("All") || m.category.equals(category)) && m.enabled()) {
                n++;
            }
        }
        return n;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        float in = Draw.ease(opened, 180);
        top = baseTop + Math.round((1 - in) * 12);
        for (Object b : buttonList) {
            GuiButton button = (GuiButton) b;
            button.yPosition = top + panelH - (button.id == 2 ? 52 : button.id == 3 ? 76 : 28);
        }
        search.yPosition = top + 9;
        Render.gradient(0, 0, width, height, Render.alpha(0x90000000, in), Render.alpha(0xB0000000, in));
        Draw.panel(left, top, left + panelW, top + panelH);
        int accent = Draw.accent();

        Draw.rect(left + SIDE, top + 6, left + SIDE + 1, top + panelH - 6, 0x30FFFFFF);
        Draw.text("Corvid", left + 10, top + 11, Draw.TEXT);
        Draw.text("Client", left + 12 + Draw.width("Corvid"), top + 11, accent);
        int hoveredTab = tabAt(mouseX, mouseY);
        for (int i = 0; i < TABS.length; i++) {
            int y = top + 34 + i * 20;
            boolean active = TABS[i].equals(tab) && search.getText().isEmpty();
            if (active) {
                Render.gradientH(left + 6, y, left + SIDE - 4, y + 18, Render.alpha(accent, 0.45f), Render.alpha(accent, 0.05f));
                Draw.rect(left + 6, y, left + 8, y + 18, accent);
            } else if (i == hoveredTab) {
                Draw.rect(left + 6, y, left + SIDE - 4, y + 18, 0x18FFFFFF);
            }
            Draw.text(TABS[i], left + 13, y + 5, active ? Draw.TEXT : Draw.WEAK);
            String n = String.valueOf(count(TABS[i]));
            Draw.small(n, left + SIDE - 10 - (int) (Draw.width(n) * 0.75f), y + 6, Draw.WEAK);
        }

        Render.box(mainX() - 3, top + 6, mainX() + search.getWidth() + 4, top + 22, 0x50000000, 0x50000000, true);
        Render.outline(mainX() - 3, top + 6, mainX() + search.getWidth() + 4, top + 22,
                search.isFocused() ? accent : 0x40FFFFFF, true);
        if (search.getText().isEmpty() && !search.isFocused()) {
            Draw.text("Search " + Modules.all.size() + " modules...", mainX() + 1, top + 10, 0xFF6A6A72);
        }
        search.drawTextBox();
        String on = count("All") + " on";
        Draw.text(on, left + panelW - 10 - Draw.width(on), top + 11, Draw.WEAK);

        int hovered = cardAt(mouseX, mouseY);
        scissor(mainX() - 4, listTop(), mainW() + 8, listHeight());
        for (int i = 0; i < shown.size(); i++) {
            Module m = shown.get(i);
            int x = cardX(i), y = cardY(i);
            if (y + CARD_H < listTop() || y > listTop() + listHeight()) {
                continue;
            }
            boolean hover = i == hovered;
            int top0 = hover ? 0x34FFFFFF : 0x24FFFFFF, bottom0 = hover ? 0x22FFFFFF : 0x14FFFFFF;
            if (m.enabled()) {
                bottom0 = Render.mix(bottom0, Render.withAlpha(accent, 0x30), 0.6f);
            }
            Render.box(x, y, x + cardW, y + CARD_H, top0, bottom0, true);
            Render.outline(x, y, x + cardW, y + CARD_H, hover ? Render.alpha(accent, 0.9f)
                    : m.enabled() ? Render.alpha(accent, 0.35f) : 0x22FFFFFF, true);
            if (m.enabled()) {
                Draw.rect(x + 1, y + 4, x + 3, y + CARD_H - 4, accent);
            }
            Draw.text(Draw.fit(m.name, cardW - 40), x + 8, y + 6, Draw.TEXT);
            Draw.small(Draw.fit(m.description, (int) ((cardW - 30) / 0.75f)), x + 8, y + 19, Draw.WEAK);
            Draw.toggle(x + cardW - 26, y + 5, m.enabled());
            if (!m.settings.isEmpty() || m instanceof HudModule) {
                Draw.text("...", x + cardW - 18, y + 17, hover ? accent : Draw.WEAK);
            }
        }
        if (shown.isEmpty()) {
            Draw.centered("Nothing matches \"" + search.getText() + "\"", mainX() + mainW() / 2, listTop() + 30, Draw.WEAK);
        }
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        if (maxScroll() > 0) {
            int track = listHeight(), bar = Math.max(16, track * track / (track + maxScroll()));
            int by = listTop() + (track - bar) * scroll / maxScroll();
            Draw.rect(left + panelW - 5, by, left + panelW - 3, by + bar, Render.alpha(accent, 0.7f));
        }
        if (hovered >= 0) {
            String d = Draw.fit(shown.get(hovered).description, mainW() - 90);
            Draw.text(d, mainX(), top + panelH - 22, Draw.WEAK);
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    private void scissor(int x, int y, int w, int h) {
        int scale = new ScaledResolution(mc).getScaleFactor();
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(x * scale, mc.displayHeight - (y + h) * scale, w * scale, h * scale);
    }

    private void click() {
        mc.getSoundHandler().playSound(PositionedSoundRecord.create(new ResourceLocation("gui.button.press"), 1.0F));
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        search.mouseClicked(mouseX, mouseY, button);
        int t = tabAt(mouseX, mouseY);
        if (t >= 0) {
            tab = TABS[t];
            search.setText("");
            scroll = 0;
            filter();
            click();
            return;
        }
        int i = cardAt(mouseX, mouseY);
        if (i >= 0) {
            Module m = shown.get(i);
            boolean options = mouseX >= cardX(i) + cardW - 22 && mouseY >= cardY(i) + 15;
            if ((options || button == 1) && (!m.settings.isEmpty() || m instanceof HudModule)) {
                mc.displayGuiScreen(new SettingsScreen(this, m));
            } else if (button == 0) {
                m.setEnabled(!m.enabled());
                filter();
            }
            click();
            return;
        }
        super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            scroll = MathHelper.clamp_int(scroll - Integer.signum(wheel) * (CARD_H + GAP), 0, maxScroll());
        }
    }

    @Override
    public void updateScreen() {
        search.updateCursorCounter();
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == 0) {
            mc.displayGuiScreen(parent);
        } else if (button.id == 1) {
            mc.displayGuiScreen(new HudEditorScreen(this));
        } else if (button.id == 3) {
            mc.displayGuiScreen(new OptionsScreen(this, true));
        } else if (button.id == 2) {
            mc.displayGuiScreen(new SettingsScreen(this, Modules.theme));
        }
    }

    @Override
    protected void keyTyped(char typed, int key) {
        if (key == Keyboard.KEY_ESCAPE) {
            mc.displayGuiScreen(parent);
            return;
        }
        if (!search.isFocused() && typed >= ' ' && typed != 127) {
            search.setFocused(true);
        }
        if (search.textboxKeyTyped(typed, key)) {
            scroll = 0;
            filter();
        }
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        Config.save();
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
