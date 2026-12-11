package corvid.theme;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;

import corvid.Failures;
import corvid.Modules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiButtonLanguage;
import net.minecraft.client.gui.GuiOptionButton;
import net.minecraft.client.gui.GuiOptionSlider;
import net.minecraft.client.gui.GuiSlider;
import net.minecraft.client.renderer.GlStateManager;

/**
 * Called first thing in GuiButton, GuiButtonLanguage and Forge's GuiButtonExt drawButton (see
 * corvid.core.ScreenTransformer): every button drawn by those is themed, sliders (Minecraft's and Forge's) with their
 * knob. Buttons that draw themselves without them keep their look.
 */
public final class ThemedButtons {
    private static final String SOUND_SLIDER = "net.minecraft.client.gui.GuiScreenOptionsSounds$Button";
    private static final Map<Class<?>, Field> VALUES = new HashMap<Class<?>, Field>();
    private static Method dragged;
    private static boolean failed;
    /** Buttons drawn in the theme so far; the self test checks the hook works. */
    public static int drawn;
    private static final String FORGE_SLIDER = "net.minecraftforge.fml.client.config.GuiSlider";

    private ThemedButtons() {
    }

    /** 0: not drawn, draw it as usual; 1: drawn; 2: drawn, the mouse is over it. */
    public static int draw(GuiButton button, int mouseX, int mouseY, int width, int height) {
        if (failed || !button.visible || !Menus.ready) {
            return 0;
        }
        Class<?> type = button.getClass();
        boolean language = type == GuiButtonLanguage.class;
        boolean slider = type == GuiOptionSlider.class || type == GuiSlider.class || type.getName().equals(SOUND_SLIDER)
                || type.getName().equals(FORGE_SLIDER);
        try {
            if (!Modules.theme.styleButtons()) {
                return 0;
            }
            Minecraft mc = Minecraft.getMinecraft();
            boolean hover = mouseX >= button.xPosition && mouseY >= button.yPosition
                    && mouseX < button.xPosition + width && mouseY < button.yPosition + height;
            if (slider) {
                float value = slide(button, mc, mouseX, mouseY);
                Modules.theme.slider(mc.fontRendererObj, button.xPosition, button.yPosition, width, height, hover,
                        button.enabled, button.displayString, value);
            } else if (language) {
                Modules.theme.globe(button.xPosition, button.yPosition, width, height, hover, button.enabled);
            } else {
                Modules.theme.button(mc.fontRendererObj, button.xPosition, button.yPosition, width, height, hover,
                        button.enabled, button.displayString);
            }
            drawn++;
            return hover ? 2 : 1;
        } catch (ReflectiveOperationException | RuntimeException e) {
            failed = true;
            Failures.report(Modules.theme, e);
            return 0;
        }
    }

    /**
     * A slider moves in its mouseDragged, which also draws Minecraft's knob: it runs with drawing masked, so the value
     * follows the mouse as before and only the themed knob shows.
     */
    private static float slide(GuiButton button, Minecraft mc, int mouseX, int mouseY) throws ReflectiveOperationException {
        if (dragged == null) {
            dragged = method(GuiButton.class, new String[] {"func_146119_b", "mouseDragged"}, Minecraft.class, int.class, int.class);
        }
        GlStateManager.colorMask(false, false, false, false);
        try {
            dragged.invoke(button, mc, mouseX, mouseY);
        } finally {
            GlStateManager.colorMask(true, true, true, true);
        }
        Field value = VALUES.get(button.getClass());
        if (value == null) {
            Class<?> type = button.getClass();
            String[] names = type == GuiOptionSlider.class || type.getName().equals(FORGE_SLIDER)
                    ? new String[] {"field_146134_p", "sliderValue"}
                    : type == GuiSlider.class ? new String[] {"field_175227_p", "sliderPosition"}
                    : new String[] {"field_146156_o", "volume"};
            value = field(type, names);
            VALUES.put(type, value);
        }
        return ((Number) value.get(button)).floatValue();
    }

    private static Method method(Class<?> type, String[] names, Class<?>... args) throws NoSuchMethodException {
        for (String name : names) {
            try {
                Method m = type.getDeclaredMethod(name, args);
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException e) {
                continue;
            }
        }
        throw new NoSuchMethodException(type.getName() + "." + names[1]);
    }

    private static Field field(Class<?> type, String[] names) throws NoSuchFieldException {
        for (String name : names) {
            try {
                Field f = type.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException e) {
                continue;
            }
        }
        throw new NoSuchFieldException(type.getName() + "." + names[1]);
    }
}
