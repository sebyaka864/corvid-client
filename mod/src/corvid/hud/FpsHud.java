package corvid.hud;

import corvid.Setting;
import corvid.TextHud;
import net.minecraft.client.Minecraft;

public final class FpsHud extends TextHud {
    private final Setting reversed = add(Setting.bool("reversed", "Reversed Order", true));

    public FpsHud() {
        super("fps", "FPS", "Frames per second", true, 0.0f, 0.0f);
    }

    @Override
    protected String[] layout() {
        return new String[] {"rounded", "reversed", "background", "bgcolor", "border", "bordercolor", "brackets", "bracketcolor",
            "textcolor", "borderwidth", "textsize"};
    }

    @Override
    protected void styled() {
        rounded.name = "Rounded Corners";
        border.name = "Background Border";
        brackets.name = "Brackets";
        textColor.name = "Text";
        textColor.hideCode = true;
        borderWidth.name = "Border Width";
        textSize.name = "Text Size";
        background.swatch(backgroundColor);
        border.swatch(borderColor);
        brackets.swatch(bracketColor);
        borderWidth.showIf(() -> true);
        for (Setting s : settings) {
            if (s.id.equals("textshadow") || s.id.equals("glass")) {
                s.showIf(() -> false);
            }
        }
    }

    @Override
    public boolean sizeRow() {
        return false;
    }

    /** Format was a choice, "60 FPS" first. */
    @Override
    protected void migrate(com.google.gson.JsonObject settings) {
        super.migrate(settings);
        if (!settings.has("reversed")) {
            if (settings.has("order")) {
                settings.addProperty("reversed", settings.get("order").getAsDouble() == 0 ? 1 : 0);
            }
            // The old default colours (red border, gray brackets) give way to the new white ones.
            if (settings.has("bordercolor") && settings.get("bordercolor").getAsDouble() == 0xFFE8303AL) {
                settings.remove("bordercolor");
            }
            if (settings.has("bracketcolor") && settings.get("bracketcolor").getAsDouble() == 0xFFAAAAAAL) {
                settings.remove("bracketcolor");
            }
        }
    }

    @Override
    protected int borderDefault() {
        return 0xFFFFFFFF;
    }

    @Override
    protected int backgroundDefault() {
        return 0x80000000;
    }

    @Override
    protected int bracketDefault() {
        return 0;
    }

    @Override
    protected double textStep() {
        return 0.1;
    }

    @Override
    protected boolean sizesTextOnly() {
        return true;
    }

    @Override
    protected String text(boolean editing) {
        int fps = Minecraft.getDebugFPS();
        return reversed.on() ? fps + " FPS" : "FPS: " + fps;
    }
}
