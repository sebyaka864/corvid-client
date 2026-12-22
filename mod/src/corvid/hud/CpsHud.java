package corvid.hud;

import java.util.ArrayList;
import java.util.List;

import corvid.Combat;
import corvid.Setting;
import corvid.TextHud;

public final class CpsHud extends TextHud {
    private final Setting mode = add(Setting.choice("mode", "CPS type", 2, "LMB", "RMB", "LMB/RMB"));
    private final Setting separatorColor = add(Setting.color("separatorcolor", "Separator color", 9).showIf(() -> mode.index() == 2));

    public CpsHud() {
        super("cps", "CPS", "Clicks per second", true, 0.0f, 0.055f);
    }

    @Override
    protected String[] layout() {
        return new String[] {"mode", "radius", "background", "bgcolor", "border", "bordercolor", "brackets", "bracketcolor",
            "textcolor", "textshadow", "separatorcolor", "borderwidth", "textsize"};
    }

    /** Corners were off by default here, and stayed square when the switch became a slider. */
    @Override
    protected void migrate(com.google.gson.JsonObject settings) {
        super.migrate(settings);
        if (!settings.has("font") && settings.has("radius") && settings.get("radius").getAsDouble() == 0) {
            settings.addProperty("radius", 3);
        }
    }

    @Override
    protected String text(boolean editing) {
        int left = Combat.cps(0), right = Combat.cps(1);
        return (mode.index() == 0 ? String.valueOf(left) : mode.index() == 1 ? String.valueOf(right) : left + " | " + right) + " CPS";
    }

    @Override
    protected List<Part> parts(boolean editing) {
        List<Part> parts = new ArrayList<Part>();
        String text = text(editing);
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
