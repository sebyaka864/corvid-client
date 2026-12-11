package corvid;

/** A HUD module that shows one line of text, in the common HUD style. */
public abstract class TextHud extends HudModule {
    private final Setting brackets = add(Setting.bool("brackets", "Brackets [ ]", false));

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
        return brackets.on() ? "[" + text + "]" : text;
    }

    @Override
    public boolean visible() {
        return text(false) != null;
    }

    @Override
    public int width() {
        String text = shown(true);
        return (text == null ? 40 : mc.fontRendererObj.getStringWidth(text)) + (hasBackground() ? 8 : 0);
    }

    @Override
    public int height() {
        return hasBackground() ? 16 : 9;
    }

    @Override
    public void draw(boolean editing) {
        String text = shown(editing);
        if (text == null) {
            return;
        }
        int pad = 0;
        if (hasBackground()) {
            background(width(), height());
            pad = 4;
        }
        text(text, pad, hasBackground() ? 4 : 0, textColor());
    }
}
