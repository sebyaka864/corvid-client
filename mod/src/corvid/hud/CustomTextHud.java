package corvid.hud;

import corvid.Setting;
import corvid.TextHud;

public final class CustomTextHud extends TextHud {
    private final Setting text = add(Setting.text("text", "Text", "Corvid Client"));

    public CustomTextHud() {
        super("customtext", "Custom Text", "Any text you write, on the HUD", false, 0.5f, 0.02f);
    }

    @Override
    protected String text(boolean editing) {
        String t = text.text().trim();
        return t.isEmpty() ? (editing ? "Custom Text" : null) : t.replace('&', '§');
    }
}
