package corvid.hud;

import java.util.ArrayList;
import java.util.List;

import corvid.Combat;
import corvid.Setting;
import corvid.TextHud;

public final class CpsHud extends TextHud {
    private final Setting mode = add(Setting.choice("mode", "Show", 2, "LMB", "RMB", "LMB | RMB"));
    private final Setting reverse = add(Setting.bool("reverse", "RMB first", false).showIf(() -> mode.index() == 2));
    private final Setting label = add(Setting.bool("label", "\"CPS\" text", true));
    private final Setting separatorColor = add(Setting.color("separatorcolor", "Separator colour", 9).showIf(() -> mode.index() == 2));

    public CpsHud() {
        super("cps", "CPS", "Clicks per second", true, 0.0f, 0.055f);
    }

    private String line() {
        int left = Combat.cps(0), right = Combat.cps(1);
        String text = mode.index() == 0 ? String.valueOf(left) : mode.index() == 1 ? String.valueOf(right)
                : reverse.on() ? right + " | " + left : left + " | " + right;
        return label.on() ? text + " CPS" : text;
    }

    @Override
    protected String text(boolean editing) {
        return line();
    }

    @Override
    protected List<Part> parts(boolean editing) {
        List<Part> parts = new ArrayList<Part>();
        String text = line();
        int bar = mode.index() == 2 ? text.indexOf(" | ") : -1;
        if (bar < 0) {
            parts.add(new Part(text, textColor()));
        } else {
            parts.add(new Part(text.substring(0, bar + 1), textColor()));
            parts.add(new Part("|", separatorColor.color()));
            parts.add(new Part(text.substring(bar + 2), textColor()));
        }
        return parts;
    }
}
