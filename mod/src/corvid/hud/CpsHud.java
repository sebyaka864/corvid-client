package corvid.hud;

import java.util.ArrayList;
import java.util.List;

import corvid.Combat;
import corvid.Setting;
import corvid.TextHud;

public final class CpsHud extends TextHud {
    private final Setting mode = add(Setting.choice("mode", "CPS Type", 2, "LMB", "RMB", "LMB / RMB"));
    private final Setting separatorColor = add(Setting.color("separatorcolor", "Separator", 9).showIf(() -> mode.index() == 2));
    private final Setting decimal = add(Setting.bool("decimal", "Show Decimal", false));
    private final Setting ignoreCancelled = add(Setting.bool("ignorecancelled", "Ignore Cancelled Clicks", true)
            .about("Clicks another mod took for itself are not counted"));
    private final Setting reversed = add(Setting.bool("reversetext", "Reverse Text", true).about("\"5 CPS\" instead of \"CPS: 5\""));
    private final Setting bare = add(Setting.bool("notext", "Remove CPS Text", false));

    public CpsHud() {
        super("cps", "CPS", "Display your clicks per second", true, 0.0f, 0.055f);
    }

    @Override
    protected String[] layout() {
        return new String[] {"mode", "rounded", "radius", "background", "bgcolor", "border", "bordercolor", "brackets", "bracketcolor",
            "textcolor", "separatorcolor", "decimal", "ignorecancelled", "reversetext", "notext", "textshadow", "borderwidth", "textsize"};
    }

    /** Whether a click, `cancelled` by another mod or not, counts. */
    public boolean counts(boolean cancelled) {
        return !cancelled || !ignoreCancelled.on();
    }

    private String cps(int button) {
        return decimal.on() ? String.format(java.util.Locale.ROOT, "%.1f", Combat.rate(button)) : String.valueOf(Combat.cps(button));
    }

    /** Corners were off by default here, and stayed so in old configs. */
    @Override
    protected void migrate(com.google.gson.JsonObject settings) {
        super.migrate(settings);
        if (!settings.has("font") && settings.has("rounded") && settings.get("rounded").getAsDouble() == 0) {
            settings.addProperty("rounded", 1);
        }
    }

    @Override
    protected String text(boolean editing) {
        String cps = mode.index() == 2 ? cps(0) + " | " + cps(1) : cps(mode.index());
        return bare.on() ? cps : reversed.on() ? cps + " CPS" : "CPS: " + cps;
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
