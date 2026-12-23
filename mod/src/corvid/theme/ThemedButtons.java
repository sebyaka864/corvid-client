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
import net.minecraftforge.fml.client.config.GuiUnicodeGlyphButton;
import net.minecraftforge.fml.client.config.GuiUtils;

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
    private static final String SHADER_SLIDER = "net.optifine.shaders.gui.GuiSliderShaderOption";

    private ThemedButtons() {
    }

    /** 0: not drawn, draw it as usual; 1: drawn; 2: drawn, the mouse is over it. */
    public static int draw(GuiButton button, int mouseX, int mouseY, int width, int height) {
        if (failed || !button.visible || !Menus.ready || button instanceof GuiUnicodeGlyphButton && icon(button) == null) {
            return 0;
        }
        Class<?> type = button.getClass();
        boolean language = type == GuiButtonLanguage.class;
        // OptiFine's video settings sliders are GuiOptionSlider's subclass: drawn as plain buttons, they never got dragged.
        boolean slider = GuiOptionSlider.class.isAssignableFrom(type) || type == GuiSlider.class || type.getName().equals(SOUND_SLIDER)
                || type.getName().equals(FORGE_SLIDER) || type.getName().equals(SHADER_SLIDER);
        try {
            if (!Modules.theme.styleButtons()) {
                return 0;
            }
            Minecraft mc = Minecraft.getMinecraft();
            boolean hover = mouseX >= button.xPosition && mouseY >= button.yPosition
                    && mouseX < button.xPosition + width && mouseY < button.yPosition + height;
            float in = appear(mc, button);
            boolean down = hover && button.enabled && org.lwjgl.input.Mouse.isButtonDown(0);
            if (down) {
                pressX = button.xPosition + width / 2f;
                pressY = button.yPosition + height / 2f;
                pressTime = System.currentTimeMillis();
            }
            Object pressKey = PRESS_KEYS.computeIfAbsent(button, b -> new Object());
            // Pressed, a button sinks a little, as on iOS.
            float size = 1 - 0.04f * corvid.gui.Draw.motion(pressKey, down);
            float cx = button.xPosition + width / 2f, cy = button.yPosition + height / 2f;
            GlStateManager.pushMatrix();
            GlStateManager.translate(cx, cy + (1 - in) * 4, 0);
            GlStateManager.scale(size, size, 1);
            GlStateManager.translate(-cx, -cy, 0);
            float big = TitleScreen.big(button);
            if (big != 1) {
                GlStateManager.translate(button.xPosition, button.yPosition, 0);
                GlStateManager.scale(big, big, 1);
                GlStateManager.translate(-button.xPosition, -button.yPosition, 0);
                width = Math.round(width / big);
                height = Math.round(height / big);
            }
            // From partly there, not from nothing: the screen never looks empty.
            corvid.Render.fade = 0.35f + 0.65f * in;
            try {
                drawThemed(mc, button, slider, language, hover, mouseX, mouseY, width, height);
            } finally {
                corvid.Render.fade = 1;
                GlStateManager.popMatrix();
            }
            drawn++;
            return hover ? 2 : 1;
        } catch (ReflectiveOperationException | RuntimeException e) {
            failed = true;
            Failures.report(Modules.theme, e);
            return 0;
        }
    }

    /** Pixel art in half GUI pixels (one screen pixel at GUI scale 2): # lock, k keyhole, h the body's lit top edge. */
    private static final String[] LOCKED = {
        "....######....", "...########...", "..###....###..", "..##......##..", "..##......##..", "..##......##..",
        "..##......##..", "..##......##..", "hhhhhhhhhhhhhh", "##############", "######kk######", "#####kkkk#####",
        "#####kkkk#####", "######kk######", "######kk######", "######kk######", "##############", ".############."};
    private static final String[] OPEN = {
        "....######....", "...########...", "..###....###..", "..##......##..", "..##......##..", "..##......##..",
        "..........##..", "..........##..", "hhhhhhhhhhhhhh", "##############", "######kk######", "#####kkkk#####",
        "#####kkkk#####", "######kk######", "######kk######", "######kk######", "##############", ".############."};

    private static void padlock(int cx, int cy, boolean locked, int color) {
        String[] art = locked ? LOCKED : OPEN;
        int lit = corvid.Render.mix(color, 0xFFFFFFFF, 0.5f);
        // Each pixel of the picture a whole number of screen pixels, on the screen's grid: at half a GUI pixel, GUI scale 3
        // made some 1 pixel wide and some 2, so the shackle's sides differed.
        int gui = new net.minecraft.client.gui.ScaledResolution(Minecraft.getMinecraft()).getScaleFactor(), px = Math.max(1, gui / 2);
        float left = Math.round(cx * gui - art[0].length() * px / 2f), top = Math.round(cy * gui - art.length * px / 2f);
        GlStateManager.pushMatrix();
        GlStateManager.translate(left / gui, top / gui, 0);
        GlStateManager.scale((float) px / gui, (float) px / gui, 1);
        for (int y = 0; y < art.length; y++) {
            for (int x = 0; x < art[y].length(); x++) {
                char c = art[y].charAt(x);
                if (c != '.') {
                    corvid.Render.rect(x, y, x + 1, y + 1, c == 'k' ? 0xFF202026 : c == 'h' ? lit : color);
                }
            }
        }
        GlStateManager.popMatrix();
    }

    private static final Map<Object, Long> OPENED = new java.util.WeakHashMap<Object, Long>();
    /** Where and when a button was last pressed, so a window it opens can grow out of it. */
    public static float pressX, pressY;
    public static long pressTime;
    private static final Map<GuiButton, Object> PRESS_KEYS = new java.util.WeakHashMap<GuiButton, Object>();

    /** 0 to 1 as a screen's buttons appear when it opens: a short rise and a fade, top ones first. */
    private static float appear(Minecraft mc, GuiButton button) {
        Object screen = mc.currentScreen;
        if (screen == null) {
            return 0;
        }
        Long opened = OPENED.get(screen);
        if (opened == null) {
            opened = System.currentTimeMillis();
            OPENED.put(screen, opened);
        }
        int height = Math.max(1, mc.currentScreen.height);
        long delay = Math.max(0, Math.min(90, button.yPosition * 90L / height));
        return corvid.gui.Draw.ease(opened + delay, 320);
    }

    private static void drawThemed(Minecraft mc, GuiButton button, boolean slider, boolean language, boolean hover, int mouseX,
            int mouseY, int width, int height) throws ReflectiveOperationException {
        {
            if (slider) {
                float value = slide(button, mc, mouseX, mouseY);
                Modules.theme.slider(mc.fontRendererObj, button.xPosition, button.yPosition, width, height, hover,
                        button.enabled, button.displayString, value);
            } else if (language) {
                Modules.theme.globe(button.xPosition, button.yPosition, width, height, hover, button.enabled);
            } else if (button instanceof net.minecraft.client.gui.GuiLockIconButton) {
                // Minecraft's lock picture has its own grey button around it: the theme's button with a drawn padlock instead.
                Modules.theme.button(mc.fontRendererObj, button.xPosition, button.yPosition, width, height,
                        corvid.gui.Draw.motion(button, hover), button.enabled, "");
                padlock(button.xPosition + width / 2, button.yPosition + height / 2, ((net.minecraft.client.gui.GuiLockIconButton) button).func_175230_c(),
                        button.enabled ? 0xFFF2F2F2 : 0xFF8A8A92);
            } else if (ownDrag(button.getClass())) {
                // Another mod's slider: it moves and draws its knob in there, between the box and the words.
                Modules.theme.button(mc.fontRendererObj, button.xPosition, button.yPosition, width, height,
                        corvid.gui.Draw.motion(button, hover), button.enabled, "");
                GlStateManager.color(1, 1, 1, 1);
                drag().invoke(button, mc, mouseX, mouseY);
                Modules.theme.label(mc.fontRendererObj, button.displayString, button.xPosition, button.yPosition, width, height, button.enabled);
            } else if (icon(button) != null) {
                Modules.theme.iconButton(mc.fontRendererObj, button.xPosition, button.yPosition, width, height, corvid.gui.Draw.motion(button, hover),
                        button.enabled, icon(button), button instanceof GuiUnicodeGlyphButton ? button.displayString : "");
            } else {
                Modules.theme.button(mc.fontRendererObj, button.xPosition, button.yPosition, width, height,
                        corvid.gui.Draw.motion(button, hover), button.enabled, button.displayString);
            }
        }
    }

    /** Forge's config pages write Undo and Reset to Default as odd characters of the font (reset is a comet): Corvid's icons instead. */
    private static String icon(GuiButton button) {
        String sign = button instanceof GuiUnicodeGlyphButton ? ((GuiUnicodeGlyphButton) button).glyph : button.displayString;
        return GuiUtils.RESET_CHAR.equals(sign) ? "+reset" : GuiUtils.UNDO_CHAR.equals(sign) ? "+undo" : null;
    }

    private static Method drag() throws NoSuchMethodException {
        if (dragged == null) {
            dragged = method(GuiButton.class, new String[] {"func_146119_b", "mouseDragged"}, Minecraft.class, int.class, int.class);
        }
        return dragged;
    }

    private static final Map<Class<?>, Boolean> OWN_DRAG = new HashMap<Class<?>, Boolean>();

    private static boolean ownDrag(Class<?> type) {
        return OWN_DRAG.computeIfAbsent(type, t -> {
            for (Class<?> c = t; c != GuiButton.class; c = c.getSuperclass()) {
                for (Method m : c.getDeclaredMethods()) {
                    if (m.getName().equals("func_146119_b") || m.getName().equals("mouseDragged")) {
                        return true;
                    }
                }
            }
            return false;
        });
    }

    /**
     * A slider moves in its mouseDragged, which also draws Minecraft's knob: it runs with drawing masked, so the value
     * follows the mouse as before and only the themed knob shows.
     */
    private static float slide(GuiButton button, Minecraft mc, int mouseX, int mouseY) throws ReflectiveOperationException {
        GlStateManager.colorMask(false, false, false, false);
        try {
            drag().invoke(button, mc, mouseX, mouseY);
        } finally {
            GlStateManager.colorMask(true, true, true, true);
        }
        Field value = VALUES.get(button.getClass());
        if (value == null) {
            Class<?> type = button.getClass();
            String[] names = GuiOptionSlider.class.isAssignableFrom(type) || type.getName().equals(FORGE_SLIDER) || type.getName().equals(SHADER_SLIDER)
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

    public static Field field(Class<?> type, String[] names) throws NoSuchFieldException {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            for (String name : names) {
                try {
                    Field f = c.getDeclaredField(name);
                    f.setAccessible(true);
                    return f;
                } catch (NoSuchFieldException e) {
                    continue;
                }
            }
        }
        throw new NoSuchFieldException(type.getName() + "." + names[names.length - 1]);
    }
}
