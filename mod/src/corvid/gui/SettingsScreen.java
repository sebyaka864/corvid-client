package corvid.gui;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import corvid.Config;
import corvid.HudModule;
import corvid.Module;
import corvid.Modules;
import corvid.Render;
import corvid.Setting;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

/**
 * One module's page in the Mods window: its sections on the left, its settings under headings that fold (switches,
 * choices, sliders, colours, keys and text), and Reset Mod and its own switch at the bottom.
 */
public class SettingsScreen extends GuiScreen {
    private static final int LIST = Header.TOP + 22, BUTTON = 100;
    private static final String GENERAL = "General", COLOR = "Color", ADVANCED = "Advanced";
    /** Settings of a look, kept apart from what the module does. */
    private static final Set<String> LOOK = new HashSet<String>(Arrays.asList("softedge", "edgesize", "blur", "blurstrength",
            "borderwidth", "textshadow", "textsize", "font", "decimal", "ignorecancelled", "reversetext", "notext"));
    /** Switches of a colour: they go with the colours. */
    private static final Set<String> COLOURED = new HashSet<String>(Arrays.asList("background", "border", "brackets"));
    private final GuiScreen parent;
    private final Module module;
    private final Window window = new Window();
    private final long opened = Header.opened();
    private final List<Setting> all = new ArrayList<Setting>();
    /** The page from top to bottom: a section's name (String) or a setting; some only appear while another has a certain value. */
    private final List<Object> rows = new ArrayList<Object>();
    private final List<String> sections = new ArrayList<String>();
    private final Set<String> folded = new HashSet<String>();
    private final Map<Setting, GuiTextField> fields = new HashMap<Setting, GuiTextField>();
    /** HUD modules get a size row: a slider that is not one of the module's own settings. */
    private final Setting scale = Setting.number("scale", "Size", 1, 0.5, 3, 0.05);
    private GuiTextField search;
    private int scroll, view;
    private boolean closing;
    /** The section last picked on the left, lit until the page is scrolled by hand. */
    private String picked;
    private Setting dragging;
    /** The key setting waiting for a key (or mouse button); Escape clears it. */
    private Setting binding;
    private ColorPicker picker;
    private final Scrollbar bar = new Scrollbar();
    /** Reset Mod was pressed: it asks first. */
    private boolean asking;
    /** The Crosshair's page, with its tabs and pictures; null for any other module. */
    private final CrosshairPage crosshair;

    public SettingsScreen(GuiScreen parent, Module module) {
        this.parent = parent;
        this.module = module;
        crosshair = module == Modules.crosshair ? new CrosshairPage() : null;
        all.addAll(module.settings);
        if (module instanceof HudModule && ((HudModule) module).sizeRow()) {
            scale.set(((HudModule) module).scale);
            all.add(scale);
        }
        refresh();
    }

    /** As Escape or the back arrow: back on the next frame, with no animation, as switching between Mods, Settings and Profiles. */
    public void close() {
        closing = true;
    }

    /** The rows shown now, each setting under its section. */
    private void refresh() {
        if (crosshair != null) {
            rows.clear();
            rows.addAll(crosshair.rows(folded));
            sections.clear();
            for (Object row : rows) {
                if (row instanceof String) {
                    sections.add((String) row);
                }
            }
            return;
        }
        Set<Setting> swatches = new HashSet<Setting>();
        boolean named = false;
        for (Setting s : all) {
            swatches.add(s.swatch);
            named |= s.section != null;
        }
        Map<String, List<Setting>> groups = new LinkedHashMap<String, List<Setting>>();
        for (String s : named ? new String[] {GENERAL} : new String[] {GENERAL, COLOR, ADVANCED}) {
            groups.put(s, new ArrayList<Setting>());
        }
        String section = GENERAL;
        for (Setting s : all) {
            if (s.section != null) {
                section = s.section.isEmpty() ? "Other" : s.section;
            } else if (!named) {
                section = s.kind == Setting.Kind.COLOR || s.choices == Setting.COLOR_NAMES || s.kind == Setting.Kind.BOOLEAN && COLOURED.contains(s.id) ? COLOR : LOOK.contains(s.id) ? ADVANCED : GENERAL;
            }
            if (s.shown() && !swatches.contains(s)) {
                groups.computeIfAbsent(section, k -> new ArrayList<Setting>()).add(s);
            }
        }
        rows.clear();
        sections.clear();
        for (Map.Entry<String, List<Setting>> e : groups.entrySet()) {
            if (e.getValue().isEmpty()) {
                continue;
            }
            sections.add(e.getKey());
            rows.add(e.getKey());
            if (!folded.contains(e.getKey())) {
                rows.addAll(e.getValue());
            }
        }
    }

    @Override
    public void initGui() {
        window.fit(this);
        Keyboard.enableRepeatEvents(true);
        search = Header.search(width, "");
        for (Setting s : all) {
            if (s.kind == Setting.Kind.TEXT) {
                GuiTextField field = fields.get(s);
                if (field == null) {
                    field = new GuiTextField(0, fontRendererObj, 0, 0, Math.min(150, contentW() / 2), 12);
                    field.setMaxStringLength(200);
                    field.setEnableBackgroundDrawing(false);
                    field.setText(s.text());
                    fields.put(s, field);
                }
                field.xPosition = contentX() + contentW() - 10 - field.getWidth();
            }
        }
        scroll = MathHelper.clamp_int(scroll, 0, maxScroll());
    }

    private int contentX() {
        return 12 + Header.SIDE + 10;
    }

    private int contentW() {
        return width - contentX() - 14;
    }

    private int listH() {
        return height - 32 - LIST;
    }

    private boolean beside(Object row) {
        return crosshair != null && crosshair.beside(row);
    }

    private int rowH(Object row) {
        return row instanceof String ? Draw.HEADING : row instanceof CrosshairPage.Part ? crosshair.height((CrosshairPage.Part) row, contentW())
                : beside(row) && ((Setting) row).kind == Setting.Kind.NUMBER ? Draw.ROW : Draw.rowH((Setting) row);
    }

    private int choiceW(Setting s) {
        return beside(s) ? 88 : Draw.CHOICE;
    }

    /** Left edge and width of a row: all of the page, or its right half beside a picture. */
    private int rowX(Object row) {
        return contentX() + (beside(row) ? contentW() / 2 : 0);
    }

    private int rowW(Object row) {
        return contentX() + contentW() - rowX(row);
    }

    /** Where a row is in the window now; with a row that is not there, the end of the page. */
    private int rowY(Object row) {
        int y = LIST - view;
        for (Object r : rows) {
            if (r == row) {
                break;
            }
            y += rowH(r);
        }
        return y;
    }

    private int maxScroll() {
        return Math.max(0, rowY(null) + view - LIST - listH());
    }

    /** The row under the mouse, or null. */
    private Object rowAt(int mouseX, int mouseY) {
        if (mouseX < contentX() || mouseX >= contentX() + contentW() || mouseY < LIST || mouseY >= LIST + listH()) {
            return null;
        }
        int y = LIST - view;
        for (Object r : rows) {
            if (mouseY >= y && mouseY < y + rowH(r)) {
                return mouseX < rowX(r) ? CrosshairPage.Part.PICTURE : r;
            }
            y += rowH(r);
        }
        return null;
    }

    private int sectionY(int i) {
        return Header.TOP + i * 19;
    }

    /** The section the page is at. */
    private int section() {
        if (picked != null && sections.contains(picked)) {
            return sections.indexOf(picked);
        }
        int at = 0;
        for (int i = 0; i < sections.size(); i++) {
            if (rowY(sections.get(i)) <= LIST + Draw.HEADING) {
                at = i;
            }
        }
        return at;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        if (closing || window.closed()) {
            mc.displayGuiScreen(closing ? parent : outside());
            return;
        }
        if (mc.theWorld == null) {
            window.full(this);
            drawDefaultBackground();
            window.inner(this);
        }
        window.begin(this, mc.theWorld != null, Draw.ease(opened, 420));
        try {
            drawWindow(mouseX - window.x, mouseY - window.y);
        } finally {
            window.end();
        }
    }

    /** What is under the whole menu: where the window's X goes. */
    private GuiScreen outside() {
        return parent instanceof MenuScreen ? ((MenuScreen) parent).parent() : parent;
    }

    private void drawWindow(int mouseX, int mouseY) {
        refresh();
        scroll = MathHelper.clamp_int(scroll, 0, maxScroll());
        view = Math.round(Draw.glide(this, scroll, 0.5f, bar.held() ? 50 : 1));
        int accent = Draw.accent(), x = contentX(), w = contentW(), top = Header.TOP;
        Header.draw(width, mouseX, mouseY, Header.MODS, search, "Search mods...");

        if (!sections.isEmpty()) {
            float[] drop = Draw.droplet("mod-section", sectionY(section()), 16);
            Draw.highlight(12 + drop[2], drop[0], 12 + Header.SIDE - drop[2], drop[1]);
        }
        for (int i = 0; i < sections.size(); i++) {
            int y = sectionY(i);
            float lit = Draw.motion(sections.get(i) + "-section", i == sectionAt(mouseX, mouseY) && i != section());
            if (lit > 0) {
                Render.smoothBox(12, y, 12 + Header.SIDE, y + 16, Modules.theme.corner(), Render.alpha(0x30FFFFFF, lit), 0, 0);
            }
            int wide = Math.min(Header.SIDE - 12, Draw.width(sections.get(i)));
            Draw.fitted(sections.get(i), 12 + (Header.SIDE - wide) / 2, y + 4, wide, Draw.TEXT);
        }
        Header.side(height, 0, "Edit HUD", mouseX, mouseY);

        Header.pane(x, top, x + 16, top + 16, Draw.motion("mod-back", onBack(mouseX, mouseY)));
        Render.line(x + 9.5f, top + 4.5f, x + 6, top + 8, Draw.TEXT);
        Render.line(x + 6, top + 8, x + 9.5f, top + 11.5f, Draw.TEXT);
        Draw.text(module.name, x + 22, top + 4, Draw.TEXT);
        int help = x + w - 16, about = x + 28 + Draw.width(module.name);
        Draw.text(Draw.fit("| " + module.description, help - about - 6), about, top + 4, Draw.WEAK);
        boolean onHelp = mouseX >= help && mouseX < help + 16 && mouseY >= top && mouseY < top + 16;
        Header.pane(help, top, help + 16, top + 16, Draw.motion("mod-help", onHelp));
        Draw.centered("?", help + 8, top + 4, Draw.TEXT);

        Object hovered = rowAt(mouseX, mouseY);
        String cut = null;
        window.scissor(x - 2, LIST, w + 14, listH());
        if (crosshair != null) {
            crosshair.begin();
        }
        int y = LIST - view;
        for (Object row : rows) {
            int h = rowH(row);
            if ((y + h > LIST || row == CrosshairPage.Part.PICTURE) && y < LIST + listH()) {
                if (row instanceof String) {
                    Draw.heading(module.id + row, (String) row, !folded.contains(row), x, y);
                } else if (row instanceof CrosshairPage.Part) {
                    crosshair.draw((CrosshairPage.Part) row, x, y, w, mouseX, mouseY, window, LIST, listH());
                    window.scissor(x - 2, LIST, w + 14, listH());
                } else {
                    String full = drawRow((Setting) row, rowX(row), y, rowW(row), row == hovered, accent);
                    cut = row == hovered ? full : cut;
                }
            }
            y += h;
        }
        if (rows.isEmpty()) {
            Draw.text("Nothing to set here.", x + 4, LIST + 4, Draw.WEAK);
        }
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        bar.draw(width - 10, LIST, listH(), view, maxScroll(), mouseX, mouseY);

        int by = height - 26, reset = resetX(), on = enabledX();
        Header.pane(reset, by, reset + BUTTON, by + 18, Draw.motion("mod-reset", bottomAt(mouseX, mouseY) == 1));
        Draw.centered("Reset Mod", reset + BUTTON / 2, by + 5, Draw.TEXT);
        if (module.enabled()) {
            Draw.highlight(on, by, on + BUTTON, by + 18);
        } else {
            red(on, by, on + BUTTON, by + 18, Draw.motion("mod-enabled", bottomAt(mouseX, mouseY) == 0));
        }
        Draw.centered(module.enabled() ? "Enabled" : "Disabled", on + BUTTON / 2, by + 5, Draw.TEXT);

        if (asking) {
            drawAsking(mouseX, mouseY);
            return;
        }
        if (picker != null) {
            picker.draw(mouseX, mouseY);
        } else if (onHelp) {
            Draw.tip(module, null, module.description, mouseX, mouseY, width);
        } else if (crosshair != null && crosshair.tip != null) {
            Draw.tip(crosshair.tip, null, crosshair.tip, mouseX, mouseY, width);
        } else if (hovered instanceof Setting && dragging == null) {
            Draw.tip(hovered, cut, ((Setting) hovered).description(), mouseX, mouseY, width);
        } else {
            Draw.tip(null, null, null, mouseX, mouseY, width);
        }
    }

    private int resetX() {
        return contentX() + contentW() / 4 - BUTTON / 2;
    }

    private int enabledX() {
        return contentX() + contentW() * 3 / 4 - BUTTON / 2;
    }

    private static void red(int x1, int y1, int x2, int y2, float hover) {
        Render.smoothBox(x1, y1, x2, y2, Modules.theme.corner(), Render.mix(0xFFD93C3C, 0xFFF05050, hover), 0x60FFFFFF, 1);
    }

    private static final int ASK_W = 250, ASK_H = 74;

    private void drawAsking(int mouseX, int mouseY) {
        Draw.tip(null, null, null, mouseX, mouseY, width);
        Render.smoothBox(0, 0, width, height, Modules.theme.windowCorner(), 0xA0000000, 0, 0);
        int x = (width - ASK_W) / 2, y = (height - ASK_H) / 2, at = askAt(mouseX, mouseY);
        Render.smoothBox(x, y, x + ASK_W, y + ASK_H, Modules.theme.corner() + 1, 0xF0121217, 0x60FFFFFF, 1);
        Draw.text("Reset Mod", x + 6, y + 8, Draw.TEXT);
        Header.pane(x + ASK_W - 21, y + 4, x + ASK_W - 5, y + 20, Draw.motion("ask-close", at == 2));
        Draw.centered("x", x + ASK_W - 13, y + 8, Draw.TEXT);
        Draw.text(Draw.fit("Are you sure you want to reset " + module.name, ASK_W - 12), x + 6, y + 33, Draw.TEXT);
        red(x + 27, y + 52, x + 102, y + 69, Draw.motion("ask-reset", at == 0));
        Draw.centered("Reset", x + 64, y + 57, Draw.TEXT);
        Render.smoothBox(x + 148, y + 52, x + 223, y + 69, Modules.theme.corner(), Render.mix(0xFF4A4A4E, 0xFF66666C, Draw.motion("ask-cancel", at == 1)), 0x60FFFFFF, 1);
        Draw.centered("Cancel", x + 185, y + 57, Draw.TEXT);
    }

    /** What of the question is under the mouse: 0 Reset, 1 Cancel, 2 its X, 3 the rest of it, -1 outside. */
    private int askAt(int mouseX, int mouseY) {
        int x = mouseX - (width - ASK_W) / 2, y = mouseY - (height - ASK_H) / 2;
        if (x < 0 || y < 0 || x >= ASK_W || y >= ASK_H) {
            return -1;
        }
        return y >= 52 && y < 69 ? x >= 27 && x < 102 ? 0 : x >= 148 && x < 223 ? 1 : 3 : y >= 4 && y < 20 && x >= ASK_W - 21 && x < ASK_W - 5 ? 2 : 3;
    }

    /** Draws a setting; its whole name when the row cuts it short, else null. */
    private String drawRow(Setting s, int x, int y, int w, boolean hover, int accent) {
        float lit = Draw.motion(module.id + s.id + "-row", hover);
        if (lit > 0) {
            Render.box(x, y, x + w, y + rowH(s) - 1, Render.alpha(0x18FFFFFF, lit), Render.alpha(0x18FFFFFF, lit), true);
        }
        int right = x + w - 6, from = x + 4, room, line = y + (rowH(s) == Draw.ROW ? 4 : 5);
        switch (s.kind) {
            case NUMBER:
                room = w - 20 - Draw.width(s.display());
                Draw.slider(s, beside(s) ? s.name : Draw.fit(Draw.title(s.name), room), x, y, w, beside(s));
                return Draw.width(s.name) > room ? s.name : null;
            case BOOLEAN:
                Draw.toggle(s, x + 4, y + 3, s.on());
                if (!s.on() && !s.allowed()) {
                    Render.box(x + 4, y + 3, x + 24, y + 13, 0xA0101014, 0xA0101014, true);
                }
                from = x + 30;
                room = right - from;
                if (s.swatch != null && s.on()) {
                    Draw.swatch(s.swatch, right, y, hover || picker != null && picker.setting == s.swatch);
                    room -= Draw.SWATCH + 6;
                }
                break;
            case CHOICE:
                int wide = choiceW(s);
                Draw.choice(s, right - wide, y, wide);
                room = w - 16 - wide;
                if (s.choices == Setting.COLOR_NAMES) {
                    Draw.rect(right - wide - 16, y + 4, right - wide - 6, y + 14, s.color());
                    room -= 16;
                }
                break;
            case COLOR:
                String v = s.effect() != 0 ? Setting.EFFECTS[s.effect()] : s.hideCode ? "" : s.display();
                Draw.swatch(s, right, y, hover || picker != null && picker.setting == s);
                Draw.text(v, right - Draw.SWATCH - 6 - Draw.width(v), line, Draw.WEAK);
                room = w - Draw.SWATCH - 22 - Draw.width(v);
                break;
            case KEY:
                Draw.key(s.display(), right, y, s == binding);
                room = w - 16 - Math.max(70, Draw.width(s == binding ? "> press a key <" : s.display()) + 12);
                break;
            default:
                GuiTextField field = fields.get(s);
                field.yPosition = y + 5;
                int fx = field.xPosition - 4;
                if (!Modules.theme.clean(fx, y + 1, right, y + 17, 0, field.isFocused() ? accent : 0)) {
                    Render.box(fx, y + 1, right, y + 17, 0x60000000, 0x60000000, true);
                    Render.outline(fx, y + 1, right, y + 17, field.isFocused() ? accent : 0x40FFFFFF, true);
                }
                field.drawTextBox();
                room = fx - from - 6;
        }
        String name = Draw.title(s.name), label = Draw.fit(name, room);
        Draw.text(label, from, line, Draw.TEXT);
        return label.equals(name) ? null : name;
    }

    private boolean onBack(int mouseX, int mouseY) {
        return mouseX >= contentX() && mouseX < contentX() + 16 && mouseY >= Header.TOP && mouseY < Header.TOP + 16;
    }

    private int sectionAt(int mouseX, int mouseY) {
        for (int i = 0; i < sections.size(); i++) {
            if (mouseX >= 12 && mouseX < 12 + Header.SIDE && mouseY >= sectionY(i) && mouseY < sectionY(i) + 16) {
                return i;
            }
        }
        return -1;
    }

    /** The bottom buttons: 0 the module's switch, 1 Reset Mod, -1 neither. */
    private int bottomAt(int mouseX, int mouseY) {
        int on = enabledX(), reset = resetX();
        if (mouseY < height - 26 || mouseY >= height - 8) {
            return -1;
        }
        return mouseX >= on && mouseX < on + BUTTON ? 0 : mouseX >= reset && mouseX < reset + BUTTON ? 1 : -1;
    }

    private void slide(int mouseX) {
        Draw.slide(dragging, rowX(dragging), rowW(dragging), mouseX, beside(dragging));
        if (dragging == scale) {
            ((HudModule) module).scale = (float) scale.get();
        }
    }

    private void click() {
        mc.getSoundHandler().playSound(PositionedSoundRecord.create(new ResourceLocation("gui.button.press"), 1.0F));
    }

    private void reset() {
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

    /** The Mods page, as it was left; a new one when this page was opened from elsewhere (the HUD editor). */
    private MenuScreen mods() {
        return parent instanceof MenuScreen ? (MenuScreen) parent : new MenuScreen(parent);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        window.inner(this);
        mouseX -= window.x;
        mouseY -= window.y;
        if (closing || window.closing()) {
            return;
        }
        if (asking) {
            int at = askAt(mouseX, mouseY);
            if (at == 0) {
                reset();
            }
            if (at != 3) {
                asking = false;
                click();
            }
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
        if (bar.press(mouseX, mouseY, view)) {
            picked = null;
            scroll = bar.scroll(mouseY);
            return;
        }
        Object row = rowAt(mouseX, mouseY);
        for (Map.Entry<Setting, GuiTextField> e : fields.entrySet()) {
            if (e.getKey() == row) {
                e.getValue().mouseClicked(mouseX, mouseY, button);
            } else {
                e.getValue().setFocused(false);
            }
        }
        int h = Header.at(width, mouseX, mouseY), section = sectionAt(mouseX, mouseY), bottom = bottomAt(mouseX, mouseY);
        if (h == Header.CLOSE) {
            window.close();
        } else if (h == Header.MODS) {
            Header.switchTo(this::mods);
        } else if (h == Header.SETTINGS || h == Header.PROFILES) {
            Header.switchTo(() -> new OptionsScreen(outside(), h == Header.PROFILES));
        } else if (mouseX >= Header.searchX(width) && mouseX < width - 10 && mouseY >= 29 && mouseY < 46) {
            MenuScreen mods = mods();
            Header.switchTo(() -> mods);
            mods.focusSearch();
        } else if (onBack(mouseX, mouseY)) {
            close();
        } else if (Header.sideAt(height, 0, mouseX, mouseY)) {
            mc.displayGuiScreen(parent instanceof HudEditorScreen ? parent : new HudEditorScreen(this));
        } else if (section >= 0) {
            picked = sections.get(section);
            folded.remove(picked);
            refresh();
            scroll = MathHelper.clamp_int(rowY(picked) + view - LIST, 0, maxScroll());
        } else if (bottom == 0) {
            module.setEnabled(!module.enabled());
        } else if (bottom == 1) {
            asking = true;
        } else if (row instanceof String) {
            if (!folded.remove(row)) {
                folded.add((String) row);
            }
        } else if (row instanceof CrosshairPage.Part) {
            if (!crosshair.press(mouseX, mouseY, button)) {
                return;
            }
        } else if (row != null) {
            rowClicked((Setting) row, mouseX, button);
        } else {
            return;
        }
        click();
    }

    private void rowClicked(Setting s, int mouseX, int button) {
        int right = contentX() + contentW() - 6;
        if (s.kind == Setting.Kind.NUMBER) {
            dragging = s;
            slide(mouseX);
        } else if (s.kind == Setting.Kind.COLOR || s.swatch != null && s.on() && mouseX >= right - Draw.SWATCH - 2) {
            int[] at = ColorPicker.place(right - ColorPicker.W, rowY(s), rowH(s), width, height);
            picker = new ColorPicker(s.kind == Setting.Kind.COLOR ? s : s.swatch, at[0], at[1], null);
        } else if (s.kind == Setting.Kind.KEY) {
            binding = s;
        } else if (s.kind == Setting.Kind.CHOICE) {
            s.cycle(button == 1 || mouseX >= right - choiceW(s) && mouseX < right - choiceW(s) / 2);
        } else if (s.kind == Setting.Kind.BOOLEAN) {
            s.cycle(false);
        }
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int button, long time) {
        window.inner(this);
        if (picker != null) {
            picker.drag(mouseX - window.x, mouseY - window.y);
        }
        if (dragging != null) {
            slide(mouseX - window.x);
        }
        if (bar.held()) {
            scroll = bar.scroll(mouseY - window.y);
        }
        if (crosshair != null) {
            crosshair.drag(mouseX - window.x, mouseY - window.y);
        }
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        window.inner(this);
        if (picker != null) {
            picker.release();
        }
        dragging = null;
        bar.release();
        if (crosshair != null) {
            crosshair.release();
        }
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
        if (wheel != 0 && picker == null && !asking) {
            picked = null;
            scroll = MathHelper.clamp_int(scroll - Integer.signum(wheel) * corvid.theme.Lists.STEP, 0, maxScroll());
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
    protected void keyTyped(char typed, int key) {
        if (closing || window.closing()) {
            return;
        }
        if (asking) {
            asking = key != Keyboard.KEY_ESCAPE;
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
