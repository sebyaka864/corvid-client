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
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

/**
 * Right Shift: the Mods tab. Categories on the left, every module as a square with its name, an item as its icon and its
 * switch; a click on the switch turns it on or off, anywhere else opens its page in the same window.
 */
public class MenuScreen extends GuiScreen {
    private static final String[] TABS = {"All", "HUD", "PvP", "Visual", "Chat", "Utility"};
    private static final int GAP = 6;
    private static String tab = "All";
    private final GuiScreen parent;
    private final long opened = Header.opened();
    private long tabChanged = opened, tipAt;
    private int tipFor = -1;
    private GuiTextField search;
    private List<Module> shown = new ArrayList<Module>();
    private int scroll, view, columns, cardW;
    private final Scrollbar bar = new Scrollbar();

    /** As Escape: the window plays its closing, then goes back. */
    public void close() {
        window.close();
    }

    public MenuScreen(GuiScreen parent) {
        this.parent = parent;
    }

    GuiScreen parent() {
        return parent;
    }

    /** Back from a mod's page through the search box. */
    void focusSearch() {
        search.setFocused(true);
    }

    @Override
    public void initGui() {
        window.fit(this);
        Keyboard.enableRepeatEvents(true);
        search = Header.search(width, search == null ? "" : search.getText());
        int min = Modules.theme.smallMods.on() ? 54 : 78;
        columns = Math.max(1, (listW() + GAP) / (min + GAP));
        cardW = (listW() - (columns - 1) * GAP) / columns;
        filter();
    }

    /** Self-test: the middle of the square size button. */
    public static int sizeButton(int width) {
        return Header.searchX(width) - 12;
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
        return Math.min(cardW, 74);
    }

    private void filter() {
        String query = search == null ? "" : search.getText().trim().toLowerCase();
        shown = new ArrayList<Module>();
        for (Module m : Modules.all) {
            if (!m.listed) {
                continue;
            }
            boolean inTab = tab.equals("All") || m.category.equals(tab);
            boolean matches = query.isEmpty() || m.name.toLowerCase().contains(query)
                    || m.description.toLowerCase().contains(query);
            if (query.isEmpty() ? inTab : matches) {
                shown.add(m);
            }
        }
        boolean byState = Modules.theme.sorting.on();
        java.util.Collections.sort(shown, (a, b) -> a.favourite != b.favourite ? Boolean.compare(b.favourite, a.favourite)
                : byState && a.enabled() != b.enabled() ? Boolean.compare(b.enabled(), a.enabled())
                : String.CASE_INSENSITIVE_ORDER.compare(a.name, b.name));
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
        return Header.TOP + i / columns * (cardH() + GAP) - view;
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

    /** The switch of a square, at its bottom middle. */
    private boolean onSwitch(int i, int mouseX, int mouseY) {
        int x = cardX(i), y = cardY(i);
        int sx = x + cardW / 2 - 10, sy = y + cardH() - 17;
        return mouseX >= sx - 3 && mouseX < sx + 23 && mouseY >= sy - 3 && mouseY < sy + 14;
    }

    /** A five-pointed star around (cx, cy), filled or as an outline. */
    private static void star(float cx, float cy, boolean filled, int color) {
        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.color((color >> 16 & 0xFF) / 255f, (color >> 8 & 0xFF) / 255f, (color & 0xFF) / 255f,
                (color >>> 24) / 255f * Render.fade);
        GL11.glEnable(GL11.GL_LINE_SMOOTH);
        GL11.glLineWidth(1.5f);
        GL11.glBegin(filled ? GL11.GL_TRIANGLE_FAN : GL11.GL_LINE_LOOP);
        if (filled) {
            GL11.glVertex2f(cx, cy);
        }
        for (int k = 0; k <= (filled ? 10 : 9); k++) {
            // Counter-clockwise on screen, as Minecraft's GUI draws: the other way round the filled star is culled.
            double a = -Math.PI / 2 - k * Math.PI / 5, r = k % 2 == 0 ? 5 : 2.1;
            GL11.glVertex2f(cx + (float) (Math.cos(a) * r), cy + (float) (Math.sin(a) * r));
        }
        GL11.glEnd();
        GL11.glDisable(GL11.GL_LINE_SMOOTH);
        GlStateManager.color(1, 1, 1, 1);
        GlStateManager.enableTexture2D();
    }

    /** The favourite star of a square, in its bottom right corner, away from the name and the switch; a wide target. */
    private boolean onStar(int i, int mouseX, int mouseY) {
        int x = cardX(i) + cardW - 18, y = cardY(i) + cardH() - 18;
        return mouseX >= x && mouseX < x + 18 && mouseY >= y && mouseY < y + 18;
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

    /** Closer together in a low window, to leave the buttons under them free. */
    private int tabY(int i) {
        return Header.TOP + 14 + i * Math.min(19, (height - 88 - Header.TOP - 14) / TABS.length);
    }

    private final Window window = new Window();

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        if (window.closed()) {
            mc.displayGuiScreen(parent);
            return;
        }
        if (mc.theWorld == null) {
            window.full(this);
            drawDefaultBackground();
            window.inner(this);
        }
        window.begin(this, mc.theWorld != null, Draw.ease(opened, 420));
        try {
            drawWindow(mouseX - window.x, mouseY - window.y, partialTicks);
        } finally {
            window.end();
        }
    }

    private void drawWindow(int mouseX, int mouseY, float partialTicks) {
        view = Math.round(Draw.glide(this, scroll, 0.5f, bar.held() ? 50 : 1));
        float in = Draw.ease(opened, 340);
        int a = Math.round((1 - in) * 10);
        GlStateManager.pushMatrix();
        GlStateManager.translate(0, a, 0);
        mouseY -= a;
        int accent = Draw.accent();
        Header.draw(width, mouseX, mouseY, Header.MODS, search, "Search " + Modules.all.stream().filter(m -> m.listed).count() + " mods...");

        boolean onSize = Header.onSize(width, mouseX, mouseY);
        Header.size(width, onSize);
        Draw.centered("Filter", 12 + Header.SIDE / 2, Header.TOP + 2, Draw.WEAK);
        int hoveredTab = tabAt(mouseX, mouseY);
        int selectedTab = search.getText().isEmpty() ? java.util.Arrays.asList(TABS).indexOf(tab) : -1;
        if (selectedTab >= 0) {
            float[] drop = Draw.droplet("menu-tab", tabY(selectedTab), 16);
            Draw.highlight(12 + drop[2], drop[0], 12 + Header.SIDE - drop[2], drop[1]);
        }
        for (int i = 0; i < TABS.length; i++) {
            int y = tabY(i);
            float lit = Draw.motion(TABS[i] + "-tab", i == hoveredTab && i != selectedTab);
            if (lit > 0) {
                Render.box(12, y, 12 + Header.SIDE, y + 16, Render.alpha(0x30FFFFFF, lit), Render.alpha(0x30FFFFFF, lit), true);
            }
            Icons.draw("+" + TABS[i], 23, y + 8, 10);
            Draw.text(TABS[i], 32 + Math.round(2 * Draw.motion(TABS[i] + "-tab-in", i == hoveredTab || i == selectedTab)), y + 4, Draw.TEXT);
        }
        Header.side(height, 0, "Edit HUD", mouseX, mouseY);
        Header.side(height, 1, "Theme", mouseX, mouseY);
        if (Modules.friendInvites.enabled()) {
            Header.side(height, 2, "Friends", mouseX, mouseY);
        }

        int hovered = cardAt(mouseX, mouseY);
        window.scissor(listX() - 2, Header.TOP + a, listW() + 4, listH());
        for (int i = 0; i < shown.size(); i++) {
            int x = cardX(i), y = cardY(i), h = cardH();
            if (y + h < Header.TOP || y > Header.TOP + listH()) {
                continue;
            }
            // Cards pop in one after another when the tab or the search changes.
            float pop = Draw.ease(tabChanged + Math.min(i, 24) * 20L, 320);
            y += Math.round((1 - pop) * 10);
            // Scroll edge: cards passing under the window's edges shrink and dissolve into it.
            float edge = Math.max(0, Math.min(1, Math.min(y + h - Header.TOP, Header.TOP + listH() - y) / (float) h * 1.6f));
            float shrink = 0.92f + 0.08f * edge;
            GlStateManager.pushMatrix();
            GlStateManager.translate(x + cardW / 2f, y + h / 2f, 0);
            GlStateManager.scale(shrink, shrink, 1);
            GlStateManager.translate(-x - cardW / 2f, -y - h / 2f, 0);
            Render.fade = 0.25f + 0.75f * edge;
            Module m = shown.get(i);
            float hover = Draw.motion(m.name, i == hovered);
            if (!Modules.theme.clean(x, y, x + cardW, y + h, hover, m.enabled() ? Render.alpha(accent, 0.45f + 0.45f * hover) : 0)) {
                Render.box(x, y, x + cardW, y + h, Render.mix(0x40000000, 0x58FFFFFF, hover), Render.mix(0x50000000, 0x48FFFFFF, hover), true);
                Render.outline(x, y, x + cardW, y + h, Render.mix(m.enabled() ? Render.alpha(accent, 0.35f) : 0x20FFFFFF,
                        Render.alpha(accent, 0.9f), hover), true);
            }
            if (Modules.theme.smallMods.on()) {
                float k = Math.min(0.75f, (cardW - 4f) / Draw.width(m.name));
                GlStateManager.pushMatrix();
                GlStateManager.translate(x + (cardW - Draw.width(m.name) * k) / 2, y + 5 + 4 * (1 - k), 0);
                GlStateManager.scale(k, k, 1);
                Draw.text(m.name, 0, 0, Draw.TEXT);
                GlStateManager.popMatrix();
            } else {
                Draw.centered(Draw.fit(m.name, cardW - 6), x + cardW / 2, y + 5, Draw.TEXT);
            }
            if (m.favourite || i == hovered) {
                boolean onIt = i == hovered && onStar(i, mouseX, mouseY);
                star(x + cardW - 9, y + h - 9, m.favourite, m.favourite ? accent : onIt ? Draw.TEXT : Draw.WEAK);
            }
            int size = Math.max(16, Math.min(32, h - 44)), cy = y + 16 + (h - 36) / 2;
            Icons.draw(m.id, x + cardW / 2, cy, size);
            Draw.toggle(m, x + cardW / 2 - 10, y + h - 17, m.enabled());
            Render.fade = 1;
            GlStateManager.popMatrix();
        }
        if (shown.isEmpty()) {
            Draw.text("Nothing matches \"" + search.getText() + "\"", listX(), Header.TOP + 4, Draw.WEAK);
        }
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        bar.draw(width - 10, Header.TOP, listH(), view, maxScroll(), mouseX, mouseY);
        int tipOf = onSize ? -2 : hovered;
        if (tipOf != tipFor) {
            tipFor = tipOf;
            tipAt = System.currentTimeMillis();
        }
        if (tipOf != -1) {
            // The description fades in after the mouse rests a moment, as macOS tooltips do.
            float tip = Draw.ease(tipAt + 150, 180);
            String d = onSize ? "Toggle Mod Square Sizes" : shown.get(hovered).description;
            int w = Math.min(Draw.width(d), width / 2);
            // Moving to another card, the bubble glides there instead of jumping.
            int tx = Math.round(Draw.glide("menu-tip-x", Math.min(mouseX + 8, width - w - 10), 0.5f));
            int ty = Math.round(Draw.glide("menu-tip-y", mouseY + 12, 0.5f)) + Math.round((1 - tip) * 3);
            if (tip > 0.02f) {
                Render.box(tx - 3, ty - 3, tx + w + 3, ty + 11, Render.alpha(0xF0101014, tip), Render.alpha(0xF0101014, tip), true);
                GlStateManager.enableBlend();
                Draw.text(Draw.fit(d, w), tx, ty, Render.withAlpha(Draw.TEXT, Math.max(5, Math.round(tip * 255))));
            }
        }
        GlStateManager.popMatrix();
    }

    private void click() {
        mc.getSoundHandler().playSound(PositionedSoundRecord.create(new ResourceLocation("gui.button.press"), 1.0F));
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        window.inner(this);
        mouseX -= window.x;
        mouseY -= window.y;
        mouseY -= Math.round((1 - Draw.ease(opened, 340)) * 10);
        if (window.closing()) {
            return;
        }
        search.mouseClicked(mouseX, mouseY, button);
        int h = Header.at(width, mouseX, mouseY);
        if (h == Header.CLOSE) {
            window.close();
        } else if (h == Header.SETTINGS || h == Header.PROFILES) {
            Header.switchTo(() -> new OptionsScreen(parent, h == Header.PROFILES));
        } else if (Header.onSize(width, mouseX, mouseY)) {
            Modules.theme.smallMods.set(Modules.theme.smallMods.on() ? 0 : 1);
            tabChanged = System.currentTimeMillis();
            initGui();
        } else if (bar.press(mouseX, mouseY, view)) {
            scroll = bar.scroll(mouseY);
            return;
        } else if (Modules.friendInvites.enabled() && Header.sideAt(height, 2, mouseX, mouseY)) {
            mc.displayGuiScreen(new FriendsScreen(this));
        } else if (Header.sideAt(height, 0, mouseX, mouseY)) {
            mc.displayGuiScreen(new HudEditorScreen(this));
        } else if (Header.sideAt(height, 1, mouseX, mouseY)) {
            Header.switchTo(() -> OptionsScreen.theme(parent));
        } else if (tabAt(mouseX, mouseY) >= 0) {
            tab = TABS[tabAt(mouseX, mouseY)];
            tabChanged = System.currentTimeMillis();
            search.setText("");
            scroll = 0;
            filter();
        } else {
            int i = cardAt(mouseX, mouseY);
            if (i < 0) {
                return;
            }
            Module m = shown.get(i);
            if (button == 0 && onStar(i, mouseX, mouseY)) {
                m.favourite = !m.favourite;
                filter();
                click();
                return;
            }
            boolean options = !m.settings.isEmpty() || m instanceof HudModule;
            if (options && (button == 1 || !onSwitch(i, mouseX, mouseY))) {
                Header.switchTo(() -> new SettingsScreen(this, m));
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
    protected void mouseClickMove(int mouseX, int mouseY, int button, long time) {
        window.inner(this);
        if (bar.held()) {
            scroll = bar.scroll(mouseY - window.y);
        }
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        window.inner(this);
        bar.release();
    }

    @Override
    public void handleMouseInput() {
        window.full(this);
        try {
            super.handleMouseInput();
        } finally {
            window.inner(this);
        }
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
        if (window.closing()) {
            return;
        }
        if (key == Keyboard.KEY_ESCAPE) {
            close();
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
