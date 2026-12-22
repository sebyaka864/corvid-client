package corvid.theme;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.List;

import corvid.Failures;
import corvid.Modules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiOptionSlider;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.settings.GameSettings;
import org.lwjgl.input.Mouse;

/**
 * The sliders of OptiFine's Quality screen (mipmaps, anisotropic filtering, antialiasing). OptiFine builds that screen
 * again at every click, so the slider pressed was gone before it could be dragged, and most of them reload every texture
 * at each step. Here they follow the mouse and their value is set once, when the mouse lets go.
 */
public final class QualitySliders {
    private static final int[] AA = {0, 2, 4, 6, 8, 12, 16};
    private static List<GuiButton> buttons = Collections.emptyList();
    private static GuiOptionSlider held;
    private static Field value;
    private static boolean failed;

    private QualitySliders() {
    }

    private static boolean here(GuiScreen screen) {
        return !failed && screen != null && screen.getClass().getName().equals("net.optifine.gui.GuiQualitySettingsOF");
    }

    public static void init(GuiScreen screen, List<GuiButton> list) {
        held = null;
        buttons = here(screen) ? list : Collections.<GuiButton>emptyList();
    }

    /** Before the screen gets a mouse event: true when it was for one of these sliders. */
    public static boolean mouse(GuiScreen screen) {
        if (!here(screen) || Mouse.getEventButton() != 0) {
            return false;
        }
        Minecraft mc = Minecraft.getMinecraft();
        return Mouse.getEventButtonState() ? press(Mouse.getEventX() * screen.width / mc.displayWidth,
                screen.height - Mouse.getEventY() * screen.height / mc.displayHeight - 1) : release();
    }

    public static boolean press(int mouseX, int mouseY) {
        for (GuiButton b : buttons) {
            if (b instanceof GuiOptionSlider && b.enabled && b.visible && mouseX >= b.xPosition && mouseY >= b.yPosition
                    && mouseX < b.xPosition + b.getButtonWidth() && mouseY < b.yPosition + 20) {
                held = (GuiOptionSlider) b;
                b.playPressSound(Minecraft.getMinecraft().getSoundHandler());
                drag(mouseX);
                return true;
            }
        }
        return false;
    }

    /** Before the screen is drawn. */
    public static void drag(int mouseX) {
        if (held == null) {
            return;
        }
        try {
            if (value == null) {
                value = ThemedButtons.field(GuiOptionSlider.class, new String[] {"field_146134_p", "sliderValue"});
            }
            value.setFloat(held, Math.max(0, Math.min(1, (mouseX - held.xPosition - 4) / (float) (held.getButtonWidth() - 8))));
            held.displayString = label(option(), number());
        } catch (ReflectiveOperationException | RuntimeException e) {
            failed = true;
            held = null;
            Failures.report(Modules.theme, e);
        }
    }

    public static boolean release() {
        if (held == null) {
            return false;
        }
        GameSettings settings = Minecraft.getMinecraft().gameSettings;
        GuiOptionSlider slider = held;
        try {
            GameSettings.Options option = option();
            float wanted = number();
            held = null;
            if (wanted != settings.getOptionFloatValue(option)) {
                settings.setOptionFloatValue(option, wanted);
                settings.saveOptions();
            }
            value.setFloat(slider, option.normalizeValue(settings.getOptionFloatValue(option)));
            slider.displayString = settings.getKeyBinding(option);
        } catch (ReflectiveOperationException | RuntimeException e) {
            failed = true;
            held = null;
            Failures.report(Modules.theme, e);
        }
        return true;
    }

    private static GameSettings.Options option() throws ReflectiveOperationException {
        return (GameSettings.Options) ThemedButtons.field(GuiOptionSlider.class, new String[] {"field_146133_q", "options"}).get(held);
    }

    /** What the option becomes at the slider's place, as OptiFine rounds it. */
    private static float number() throws ReflectiveOperationException {
        GameSettings.Options option = option();
        int n = (int) option.denormalizeValue(value.getFloat(held));
        if (option.name().equals("AF_LEVEL")) {
            return Integer.highestOneBit(Math.max(1, n));
        }
        if (option.name().equals("AA_LEVEL")) {
            int level = 0;
            for (int a : AA) {
                level = a <= n ? a : level;
            }
            return level;
        }
        return n;
    }

    /** The slider's words for a value not set yet: its field holds it just while they are made. */
    private static String label(GameSettings.Options option, float n) throws ReflectiveOperationException {
        GameSettings settings = Minecraft.getMinecraft().gameSettings;
        String[] names = option.name().equals("AF_LEVEL") ? new String[] {"ofAfLevel"} : option.name().equals("AA_LEVEL") ? new String[] {"ofAaLevel"}
                : option.name().equals("MIPMAP_TYPE") ? new String[] {"ofMipmapType"} : new String[] {"field_151442_I", "mipmapLevels"};
        Field f = ThemedButtons.field(GameSettings.class, names);
        int was = f.getInt(settings);
        f.setInt(settings, (int) n);
        try {
            return settings.getKeyBinding(option);
        } finally {
            f.setInt(settings, was);
        }
    }
}
