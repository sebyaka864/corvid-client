package corvid;

import java.util.List;

import net.minecraft.client.gui.Gui;

/** A HUD module of several lines, in the common HUD style. */
public abstract class LinesHud extends HudModule {
    protected LinesHud(String id, String name, String description, boolean on, float x, float y) {
        super(id, name, description, on, x, y);
    }

    protected abstract List<String> lines(boolean editing);

    @Override
    public boolean visible() {
        return !lines(false).isEmpty();
    }

    private int pad() {
        return Modules.style.background.on() ? 4 : 0;
    }

    @Override
    public int width() {
        int w = 40;
        for (String line : lines(true)) {
            w = Math.max(w, mc.fontRendererObj.getStringWidth(line));
        }
        return w + 2 * pad();
    }

    @Override
    public int height() {
        return Math.max(1, lines(true).size()) * 10 - 1 + 2 * pad();
    }

    @Override
    public void draw(boolean editing) {
        List<String> lines = lines(editing);
        if (lines.isEmpty()) {
            return;
        }
        if (Modules.style.background.on()) {
            Gui.drawRect(0, 0, width(), height(), Modules.style.backgroundColor());
        }
        int y = pad();
        for (String line : lines) {
            Modules.style.text(line, pad(), y, Modules.style.color.color());
            y += 10;
        }
    }
}
