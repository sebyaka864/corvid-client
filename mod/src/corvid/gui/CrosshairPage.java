package corvid.gui;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import corvid.Modules;
import corvid.Render;
import corvid.Setting;
import corvid.Toasts;
import corvid.feature.Crosshair;
import corvid.feature.CrosshairPicture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;

/** What the Crosshair's page has beside settings: its tabs, the crosshair over a picture, the presets and the canvas to draw on. */
final class CrosshairPage {
    /** PICTURE is as high as the settings beside it, which END closes; the others are rows of their own. */
    enum Part { TABS, PICTURE, END, STRIP, FILES, PRESETS }

    private static final int CANVAS = 128, STRIP = 64, CELL = 32, STEP = 37;
    private static final String GENERAL = "General", PRESETS = "Presets", ADVANCED = "Advanced";
    private final Crosshair crosshair = Modules.crosshair;
    private final List<Object> rows = new ArrayList<Object>();
    private Setting[] beside = {};
    /** Picking a preset puts it on the canvas instead of using it. */
    private boolean loading;
    /** The button the canvas is drawn on with: 0 colours, 1 clears; -1 when it is not. */
    private int drawing = -1;
    private int lastX, lastY;
    /** Where the parts were last drawn. */
    private int x, w, tabsY, pictureY, filesY, presetsY;
    /** What the button under the mouse does, or null. */
    String tip;

    CrosshairPage() {
        CrosshairPicture.reload();
    }

    boolean beside(Object row) {
        return row == Part.FILES || Arrays.asList(beside).contains(row);
    }

    private int mode() {
        return crosshair.mode.index();
    }

    List<Object> rows(Set<String> folded) {
        rows.clear();
        rows.add(Part.TABS);
        if (mode() == Crosshair.PRESET) {
            beside = new Setting[0];
            rows.add(Part.STRIP);
            section(GENERAL, folded, crosshair.presetRows);
            rows.add(PRESETS);
            if (!folded.contains(PRESETS)) {
                rows.add(Part.PRESETS);
            }
            section(ADVANCED, folded, crosshair.advanced);
            return rows;
        }
        boolean canvas = mode() == Crosshair.CANVAS;
        beside = canvas ? crosshair.canvasRows : crosshair.customRows;
        rows.add(Part.PICTURE);
        shown(beside);
        if (canvas) {
            rows.add(Part.FILES);
        }
        rows.add(Part.END);
        section(ADVANCED, folded, canvas ? new Setting[0] : crosshair.customAdvanced, crosshair.advanced);
        return rows;
    }

    private void section(String name, Set<String> folded, Setting[]... groups) {
        rows.add(name);
        for (Setting[] settings : groups) {
            if (!folded.contains(name)) {
                shown(settings);
            }
        }
    }

    private void shown(Setting[] settings) {
        for (Setting s : settings) {
            if (s.shown()) {
                rows.add(s);
            }
        }
    }

    private int besideH() {
        int h = mode() == Crosshair.CANVAS ? 22 : 0;
        for (Setting s : beside) {
            h += !s.shown() ? 0 : s.kind == Setting.Kind.NUMBER ? Draw.ROW : Draw.rowH(s);
        }
        return h;
    }

    private int pictureH() {
        return Math.max(CANVAS, besideH());
    }

    private static int columns(int w) {
        return Math.max(1, (w + STEP - CELL) / STEP);
    }

    int height(Part part, int w) {
        switch (part) {
            case TABS:
                return 24;
            case STRIP:
                return STRIP + 4;
            case FILES:
                return 22;
            case END:
                return pictureH() - besideH() + 4;
            case PRESETS:
                int n = CrosshairPicture.OWN.size() + CrosshairPicture.saved().size(), columns = columns(w);
                return (n + columns - 1) / columns * STEP + 4;
            default:
                return 0;
        }
    }

    /** Before a frame's parts: those scrolled out of view are not drawn, and must leave no text or place to press behind. */
    void begin() {
        tip = null;
        tabsY = filesY = presetsY = pictureY = Integer.MIN_VALUE / 2;
    }

    /** Draws a part at x, y; the page shows only from `top`, `tall` high. */
    void draw(Part part, int x, int y, int w, int mouseX, int mouseY, Window window, int top, int tall) {
        this.x = x;
        this.w = w;
        boolean inside = mouseY >= top && mouseY < top + tall;
        switch (part) {
            case TABS:
                tabsY = y;
                for (int i = 0; i < 3; i++) {
                    int from = x + w * i / 3, to = x + w * (i + 1) / 3;
                    if (i == mode()) {
                        Draw.highlight(from, y + 2, to, y + 20);
                    } else {
                        Header.pane(from, y + 2, to, y + 20, Draw.motion("crosshair-tab" + i, inside && tabAt(mouseX, mouseY) == i));
                    }
                    Draw.centered(crosshair.mode.choices[i], (from + to) / 2, y + 7, Draw.TEXT);
                }
                break;
            case STRIP:
                scene(x, y, w, STRIP, window, top, tall);
                break;
            case PICTURE:
                pictureY = y;
                if (mode() == Crosshair.CANVAS) {
                    canvas(x, y + 2, inside, mouseX, mouseY);
                } else {
                    scene(x, y + 2, w / 2 - 6, pictureH() - 2, window, top, tall);
                    button("+save", "Save to presets", x + 3, y + 5, inside, mouseX, mouseY);
                }
                break;
            case FILES:
                filesY = y;
                button("+save", "Save to presets", x + w - 48, y + 3, inside, mouseX, mouseY);
                button("+folder", "Load a preset to draw on", x + w - 24, y + 3, inside, mouseX, mouseY);
                break;
            case PRESETS:
                presetsY = y;
                presets(x, y + 2, w, inside, mouseX, mouseY);
                break;
            default:
                break;
        }
    }

    private void scene(int x, int y, int w, int h, Window window, int top, int tall) {
        corvid.theme.Menus.picture(x, y, w, h);
        int from = Math.max(top, y), to = Math.min(top + tall, y + h);
        window.scissor(x, from, w, to - from);
        crosshair.paint(x + w / 2f, y + h / 2f, 0, 0);
        window.scissor(x - 2, top, this.w + 14, tall);
        Render.smoothBox(x, y, x + w, y + h, 0, 0, 0x60FFFFFF, 1);
    }

    private void button(String icon, String about, int x, int y, boolean inside, int mouseX, int mouseY) {
        boolean on = inside && at(x, y, mouseX, mouseY);
        Header.pane(x, y, x + 18, y + 18, Draw.motion(icon + "-crosshair", on));
        Icons.draw(icon, x + 9, y + 9, 14);
        if (on) {
            tip = about;
        }
    }

    private static boolean at(int x, int y, int mouseX, int mouseY) {
        return mouseX >= x && mouseX < x + 18 && mouseY >= y && mouseY < y + 18;
    }

    private void canvas(int x, int y, boolean inside, int mouseX, int mouseY) {
        CrosshairPicture p = crosshair.canvas();
        int n = p.size, cell = CANVAS / n;
        float line = 1f / new ScaledResolution(Minecraft.getMinecraft()).getScaleFactor();
        Render.beginRects();
        Draw.rect(x, y, x + CANVAS, y + CANVAS, 0x40FFFFFF);
        Draw.rect(x + CANVAS / 2 - cell, y + CANVAS / 2 - cell, x + CANVAS / 2 + cell, y + CANVAS / 2 + cell, 0x40000000);
        for (int i = 0; i < p.argb.length; i++) {
            if (p.argb[i] >>> 24 != 0) {
                Draw.rect(x + i % n * cell, y + i / n * cell, x + i % n * cell + cell, y + i / n * cell + cell, p.argb[i]);
            }
        }
        Render.endRects();
        for (int i = 0; i <= n; i++) {
            Render.roundRect(x + i * cell, y, x + i * cell + line, y + CANVAS, 0, 0x90000000);
            Render.roundRect(x, y + i * cell, x + CANVAS, y + i * cell + line, 0, 0x90000000);
        }
        int cx = Math.floorDiv(mouseX - x, cell), cy = Math.floorDiv(mouseY - y, cell);
        if (inside && cx >= 0 && cy >= 0 && cx < n && cy < n) {
            Render.smoothBox(x + cx * cell, y + cy * cell, x + cx * cell + cell, y + cy * cell + cell, 0, 0, Draw.accent(), 1);
        }
    }

    private void presets(int x, int y, int w, boolean inside, int mouseX, int mouseY) {
        int over = inside ? presetAt(mouseX, mouseY) : -1, own = CrosshairPicture.OWN.size();
        List<CrosshairPicture.Saved> saved = CrosshairPicture.saved();
        CrosshairPicture used = crosshair.presetPicture();
        int gui = new ScaledResolution(Minecraft.getMinecraft()).getScaleFactor();
        for (int i = 0; i < own + saved.size(); i++) {
            int px = x + i % columns(w) * STEP, py = y + i / columns(w) * STEP;
            CrosshairPicture p = i < own ? CrosshairPicture.OWN.get(i) : saved.get(i - own).picture;
            float lit = Draw.motion("crosshair-preset" + i, i == over);
            Render.smoothBox(px, py, px + CELL, py + CELL, 2, Render.mix(0x60000000, 0x50FFFFFF, lit), p == used && p != null ? Draw.accent() : 0x40FFFFFF, 1);
            float cx = px + CELL / 2f, cy = py + CELL / 2f;
            if (p != null) {
                double fit = 24.0 * gui / p.size;
                Crosshair.picture(p, cx, cy, fit < 1 ? fit : Math.floor(fit), gui, 0, false);
            } else {
                custom(saved.get(i - own).custom, cx, cy);
            }
            if (i >= own && i == over) {
                boolean del = removes(mouseX, mouseY, i);
                Draw.centered("×", px + CELL - 6, py + 2, del ? 0xFFFF5555 : Draw.WEAK);
                tip = del ? "Delete" : p != null ? "Your drawing" : "Your Custom crosshair";
            }
        }
    }

    /** A saved Custom crosshair, small enough for its cell: drawn with its settings, which are put back. */
    private void custom(java.util.Properties settings, float cx, float cy) {
        java.util.Properties now = crosshair.custom();
        crosshair.custom(settings);
        try {
            crosshair.custom(cx, cy, Math.min(1, 14 / crosshair.reach()), 0, 0);
        } finally {
            crosshair.custom(now);
        }
    }

    private int tabAt(int mouseX, int mouseY) {
        return mouseY >= tabsY + 2 && mouseY < tabsY + 20 && mouseX >= x && mouseX < x + w ? (mouseX - x) * 3 / w : -1;
    }

    private int presetAt(int mouseX, int mouseY) {
        int column = Math.floorDiv(mouseX - x, STEP), row = Math.floorDiv(mouseY - presetsY - 2, STEP);
        if (column < 0 || row < 0 || column >= columns(w) || (mouseX - x) % STEP >= CELL || (mouseY - presetsY - 2) % STEP >= CELL) {
            return -1;
        }
        int i = row * columns(w) + column;
        return i < CrosshairPicture.OWN.size() + CrosshairPicture.saved().size() ? i : -1;
    }

    private boolean removes(int mouseX, int mouseY, int preset) {
        return preset >= CrosshairPicture.OWN.size() && (mouseX - x) % STEP >= CELL - 12 && (mouseY - presetsY - 2) % STEP < 12;
    }

    /** A press inside the page's list, on none of its settings; false when there was nothing there. */
    boolean press(int mouseX, int mouseY, int button) {
        int tab = tabAt(mouseX, mouseY);
        if (tab >= 0) {
            crosshair.mode.set(tab);
            loading = false;
            return true;
        }
        if (mode() == Crosshair.PRESET) {
            int i = presetAt(mouseX, mouseY);
            if (i >= 0) {
                pick(i, removes(mouseX, mouseY, i));
            }
            return i >= 0;
        }
        if (mode() == Crosshair.CUSTOM) {
            return at(x + 3, pictureY + 5, mouseX, mouseY) && saved(CrosshairPicture.save(null, crosshair.custom()));
        }
        if (at(x + w - 48, filesY + 3, mouseX, mouseY)) {
            return saved(CrosshairPicture.save(crosshair.canvas(), null));
        }
        if (at(x + w - 24, filesY + 3, mouseX, mouseY)) {
            crosshair.mode.set(Crosshair.PRESET);
            loading = true;
            Toasts.show("Crosshair", "Pick a preset to draw on");
            return true;
        }
        if (mouseX >= x && mouseX < x + CANVAS && mouseY >= pictureY + 2 && mouseY < pictureY + 2 + CANVAS && button <= 1) {
            drawing = button;
            lastX = mouseX;
            lastY = mouseY;
            drag(mouseX, mouseY);
        }
        return false;
    }

    private static boolean saved(boolean done) {
        Toasts.show("Crosshair", done ? "Saved to presets" : "Could not be saved");
        return true;
    }

    private void pick(int i, boolean delete) {
        int own = CrosshairPicture.OWN.size();
        CrosshairPicture.Saved s = i < own ? null : CrosshairPicture.saved().get(i - own);
        CrosshairPicture p = s == null ? CrosshairPicture.OWN.get(i) : s.picture;
        if (delete) {
            CrosshairPicture.delete(s);
        } else if (p == null) {
            crosshair.custom(s.custom);
            crosshair.mode.set(Crosshair.CUSTOM);
            loading = false;
        } else if (loading) {
            int size = p.size <= 16 ? 0 : p.size <= 32 ? 1 : 2;
            crosshair.canvasSize.set(size);
            crosshair.canvas(p.placed(16 << size));
            crosshair.mode.set(Crosshair.CANVAS);
            loading = false;
        } else {
            crosshair.presetFile.setText(s == null ? "" : s.file.getName());
            crosshair.preset.set(s == null ? i : crosshair.preset.get());
        }
    }

    /** The pencil from where it was to the mouse, with no gaps however fast it moved. */
    void drag(int mouseX, int mouseY) {
        if (drawing < 0) {
            return;
        }
        CrosshairPicture p = crosshair.canvas();
        int cell = CANVAS / p.size, steps = Math.max(1, Math.max(Math.abs(mouseX - lastX), Math.abs(mouseY - lastY)));
        for (int i = 0; i <= steps; i++) {
            p.paint(Math.floorDiv(lastX + (mouseX - lastX) * i / steps - x, cell), Math.floorDiv(lastY + (mouseY - lastY) * i / steps - pictureY - 2, cell),
                    drawing == 0 ? crosshair.pencil.color() : 0, crosshair.mirror.index());
        }
        lastX = mouseX;
        lastY = mouseY;
    }

    void release() {
        if (drawing >= 0) {
            drawing = -1;
            crosshair.canvas(crosshair.canvas());
        }
    }
}
