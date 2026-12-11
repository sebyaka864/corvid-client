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
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

/**
 * Right Shift: the Mods tab. Categories on the left, every module as a square with its name, its letters and its
 * switch; a click on the switch turns it on or off, anywhere else opens its options. The lines button beside the
 * search makes the squares small.
 */
public class MenuScreen extends GuiScreen {
    private static final String[] TABS = {"All", "HUD", "PvP", "Visual", "Chat", "Utility"};
    private static final int GAP = 6;
    private static String tab = "All";
    private static boolean small;
    private final GuiScreen parent;
    private final long opened = System.currentTimeMillis();
    private GuiTextField search;
    private List<Module> shown = new ArrayList<Module>();
    private int scroll, columns, cardW;

    public MenuScreen(GuiScreen parent) {
        this.parent = parent;
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        search = Header.search(width, search == null ? "" : search.getText());
        int min = small ? 92 : 78;
        columns = Math.max(1, (listW() + GAP) / (min + GAP));
        cardW = (listW() - (columns - 1) * GAP) / columns;
        filter();
    }

    private int listX() {
        return 12 + Header.SIDE + 10;
    }

    private int listW() {
        return width - listX() - 14;
    }

    private int listH() {
        return height - Header.TOP - 8;
    }

    private int cardH() {
        return small ? 26 : Math.min(cardW, 74);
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
        return Math.max(0, rows * (cardH() + GAP) - GAP - listH());
    }

    private int cardX(int i) {
        return listX() + i % columns * (cardW + GAP);
    }

    private int cardY(int i) {
        return Header.TOP + i / columns * (cardH() + GAP) - scroll;
    }

    private int cardAt(int mouseX, int mouseY) {
        if (mouseY < Header.TOP || mouseY >= Header.TOP + listH()) {
            return -1;
        }
        for (int i = 0; i < shown.size(); i++) {
            int x = cardX(i), y = cardY(i);
            if (mouseX >= x && mouseX < x + cardW && mouseY >= y && mouseY < y + cardH()) {
                return i;
            }
        }
        return -1;
    }

    /** The switch of a square: bottom middle, or the right end of a small one. */
    private boolean onSwitch(int i, int mouseX, int mouseY) {
        int x = cardX(i), y = cardY(i);
        int sx = small ? x + cardW - 28 : x + cardW / 2 - 10, sy = small ? y + 7 : y + cardH() - 17;
        return mouseX >= sx - 3 && mouseX < sx + 23 && mouseY >= sy - 3 && mouseY < sy + 14;
    }

    private int tabAt(int mouseX, int mouseY) {
        for (int i = 0; i < TABS.length; i++) {
            int y = tabY(i);
            if (mouseX >= 12 && mouseX < 12 + Header.SIDE && mouseY >= y && mouseY < y + 16) {
                return i;
            }
        }
        return -1;
    }

    private static int tabY(int i) {
        return Header.TOP + 14 + i * 19;
    }

    private static String letters(String name) {
        StringBuilder b = new StringBuilder();
        for (String word : name.split("[ \\-]+")) {
            if (!word.isEmpty() && b.length() < 2) {
                b.append(Character.toUpperCase(word.charAt(0)));
            }
        }
        if (b.length() == 1 && name.length() > 1) {
            b.append(Character.toLowerCase(name.charAt(1)));
        }
        return b.toString();
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        float in = Draw.ease(opened, 200);
        int a = Math.round((1 - in) * 10);
        drawDefaultBackground();
        Render.gradient(0, 0, width, height, mc.theWorld != null ? 0xC0000000 : 0x70000000,
                mc.theWorld != null ? 0xE0000000 : 0xA0000000);
        GlStateManager.pushMatrix();
        GlStateManager.translate(0, a, 0);
        mouseY -= a;
        int accent = Draw.accent();
        Header.draw(width, mouseX, mouseY, Header.MODS, search, "Search " + Modules.all.size() + " mods...", true);

        Draw.centered("Filter", 12 + Header.SIDE / 2, Header.TOP + 2, Draw.WEAK);
        int hoveredTab = tabAt(mouseX, mouseY);
        for (int i = 0; i < TABS.length; i++) {
            int y = tabY(i);
            if (TABS[i].equals(tab) && search.getText().isEmpty()) {
                Render.box(12, y, 12 + Header.SIDE, y + 16, accent, Render.mix(accent, 0xFF000000, 0.25f), true);
            } else if (i == hoveredTab) {
                Render.box(12, y, 12 + Header.SIDE, y + 16, 0x30FFFFFF, 0x30FFFFFF, true);
            }
            Draw.text(TABS[i], 18, y + 4, Draw.TEXT);
        }
        Header.side(height, 0, "Edit HUD", mouseX, mouseY);
        Header.side(height, 1, "Theme", mouseX, mouseY);

        int hovered = cardAt(mouseX, mouseY);
        scissor(listX() - 2, Header.TOP + a, listW() + 4, listH());
        for (int i = 0; i < shown.size(); i++) {
            int x = cardX(i), y = cardY(i), h = cardH();
            if (y + h < Header.TOP || y > Header.TOP + listH()) {
                continue;
            }
            Module m = shown.get(i);
            boolean hover = i == hovered;
            Render.box(x, y, x + cardW, y + h, hover ? 0x58FFFFFF : 0x40000000, hover ? 0x48FFFFFF : 0x50000000, true);
            Render.outline(x, y, x + cardW, y + h, hover ? Render.alpha(accent, 0.9f)
                    : m.enabled() ? Render.alpha(accent, 0.35f) : 0x20FFFFFF, true);
            if (small) {
                Draw.text(Draw.fit(m.name, cardW - 40), x + 6, y + 9, Draw.TEXT);
                Draw.toggle(x + cardW - 28, y + 7, m.enabled());
                continue;
            }
            Draw.centered(Draw.fit(m.name, cardW - 6), x + cardW / 2, y + 5, Draw.TEXT);
            int r = Math.max(8, Math.min(14, (h - 40) / 2)), cy = y + 16 + (h - 36) / 2;
            Render.roundRect(x + cardW / 2 - r, cy - r, x + cardW / 2 + r, cy + r, r,
                    m.enabled() ? Render.alpha(accent, 0.8f) : 0x40FFFFFF);
            GlStateManager.pushMatrix();
            GlStateManager.translate(x + cardW / 2, cy - 5, 0);
            GlStateManager.scale(1.4f, 1.4f, 1);
            String l = letters(m.name);
            Draw.text(l, -Draw.width(l) / 2, 0, Draw.TEXT);
            GlStateManager.popMatrix();
            Draw.toggle(x + cardW / 2 - 10, y + h - 17, m.enabled());
        }
        if (shown.isEmpty()) {
            Draw.text("Nothing matches \"" + search.getText() + "\"", listX(), Header.TOP + 4, Draw.WEAK);
        }
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        if (maxScroll() > 0) {
            int track = listH(), bar = Math.max(16, track * track / (track + maxScroll()));
            int by = Header.TOP + (track - bar) * scroll / maxScroll();
            Render.box(width - 8, by, width - 5, by + bar, accent, accent, true);
        }
        if (hovered >= 0) {
            String d = shown.get(hovered).description;
            int w = Math.min(Draw.width(d), width / 2), tx = Math.min(mouseX + 8, width - w - 10), ty = mouseY + 12;
            Render.box(tx - 3, ty - 3, tx + w + 3, ty + 11, 0xF0101014, 0xF0101014, true);
            Draw.text(Draw.fit(d, w), tx, ty, Draw.TEXT);
        }
        GlStateManager.popMatrix();
    }

    private void scissor(int x, int y, int w, int h) {
        int scale = new ScaledResolution(mc).getScaleFactor();
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(x * scale, mc.displayHeight - (y + h) * scale, w * scale, Math.max(0, h) * scale);
    }

    private void click() {
        mc.getSoundHandler().playSound(PositionedSoundRecord.create(new ResourceLocation("gui.button.press"), 1.0F));
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        mouseY -= Math.round((1 - Draw.ease(opened, 200)) * 10);
        search.mouseClicked(mouseX, mouseY, button);
        int h = Header.at(width, mouseX, mouseY);
        if (h == Header.CLOSE) {
            mc.displayGuiScreen(parent);
        } else if (h == Header.SETTINGS || h == Header.PROFILES) {
            mc.displayGuiScreen(new OptionsScreen(parent, h == Header.PROFILES));
        } else if (h == Header.SIZES) {
            small = !small;
            initGui();
        } else if (Header.sideAt(height, 0, mouseX, mouseY)) {
            mc.displayGuiScreen(new HudEditorScreen(this));
        } else if (Header.sideAt(height, 1, mouseX, mouseY)) {
            mc.displayGuiScreen(new SettingsScreen(this, Modules.theme));
        } else if (tabAt(mouseX, mouseY) >= 0) {
            tab = TABS[tabAt(mouseX, mouseY)];
            search.setText("");
            scroll = 0;
            filter();
        } else {
            int i = cardAt(mouseX, mouseY);
            if (i < 0) {
                return;
            }
            Module m = shown.get(i);
            boolean options = !m.settings.isEmpty() || m instanceof HudModule;
            if (options && (button == 1 || !onSwitch(i, mouseX, mouseY))) {
                mc.displayGuiScreen(new SettingsScreen(this, m));
            } else if (button == 0) {
                m.setEnabled(!m.enabled());
                filter();
            }
        }
        if (h != Header.MODS) {
            click();
        }
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            scroll = MathHelper.clamp_int(scroll - Integer.signum(wheel) * (cardH() + GAP), 0, maxScroll());
        }
    }

    @Override
    public void updateScreen() {
        search.updateCursorCounter();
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
