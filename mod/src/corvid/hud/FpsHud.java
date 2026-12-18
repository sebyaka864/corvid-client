package corvid.hud;

import corvid.Setting;
import corvid.TextHud;
import net.minecraft.client.Minecraft;

public final class FpsHud extends TextHud {
    private final Setting order = add(Setting.choice("order", "Format", 0, "60 FPS", "FPS: 60"));

    public FpsHud() {
        super("fps", "FPS", "Frames per second", true, 0.0f, 0.0f);
    }

    @Override
    protected String[] layout() {
        return new String[] {"rounded", "order", "background", "bgcolor", "glass", "border", "bordercolor", "brackets", "bracketcolor",
            "textcolor", "textshadow", "borderwidth", "textsize"};
    }

    @Override
    protected String text(boolean editing) {
        int fps = Minecraft.getDebugFPS();
        return order.index() == 1 ? "FPS: " + fps : fps + " FPS";
    }
}
