package corvid;

import net.minecraft.client.gui.Gui;

/** A HUD module that shows one line of text, in the common HUD style. */
public abstract class TextHud extends HudModule {
    protected TextHud(String id, String name, String description, boolean on, float x, float y) {
        super(id, name, description, on, x, y);
    }

    /** The line, or null for nothing to show; `editing` asks for a sample instead of null. */
    protected abstract String text(boolean editing);

    private String shown(boolean editing) {
        String text = text(editing);
        if (text == null) {
            return null;
        }
        return Modules.style.brackets.on() ? "[" + text + "]" : text;
    }

    @Override
    public boolean visible() {
        return text(false) != null;
    }

    @Override
    public int width() {
        String text = shown(true);
        return (text == null ? 40 : mc.fontRendererObj.getStringWidth(text)) + (Modules.style.background.on() ? 8 : 0);
    }

    @Override
    public int height() {
        return Modules.style.background.on() ? 16 : 9;
    }

    @Override
    public void draw(boolean editing) {
        String text = shown(editing);
        if (text == null) {
            return;
        }
        int pad = 0;
        if (Modules.style.background.on()) {
            Gui.drawRect(0, 0, width(), height(), Modules.style.backgroundColor());
            pad = 4;
        }
        Modules.style.text(text, pad, Modules.style.background.on() ? 4 : 0, Modules.style.color.color());
    }
}
