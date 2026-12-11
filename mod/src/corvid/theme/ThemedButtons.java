package corvid.theme;

import corvid.Failures;
import corvid.Modules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiOptionButton;

/**
 * Called first thing in GuiButton.drawButton (see corvid.core.ButtonTransformer). Only plain buttons are themed:
 * subclasses that draw themselves (sliders, mods' own buttons) keep their look.
 */
public final class ThemedButtons {
    private static boolean failed;
    /** Buttons drawn in the theme so far; the self test checks the hook works. */
    public static int drawn;

    private ThemedButtons() {
    }

    /** 0: not drawn, draw it as usual; 1: drawn; 2: drawn, the mouse is over it. */
    public static int draw(GuiButton button, int mouseX, int mouseY, int width, int height) {
        if (failed || !button.visible) {
            return 0;
        }
        Class<?> type = button.getClass();
        if (type != GuiButton.class && type != GuiOptionButton.class) {
            return 0;
        }
        try {
            if (!Modules.theme.styleButtons()) {
                return 0;
            }
            boolean hover = mouseX >= button.xPosition && mouseY >= button.yPosition
                    && mouseX < button.xPosition + width && mouseY < button.yPosition + height;
            Modules.theme.button(Minecraft.getMinecraft().fontRendererObj, button.xPosition, button.yPosition, width, height,
                    hover, button.enabled, button.displayString);
            drawn++;
            return hover ? 2 : 1;
        } catch (RuntimeException e) {
            failed = true;
            Failures.report(Modules.theme, e);
            return 0;
        }
    }
}
