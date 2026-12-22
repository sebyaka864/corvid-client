package corvid.hud;

import org.lwjgl.input.Keyboard;

import corvid.Combat;
import corvid.HudModule;
import corvid.Setting;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;

public final class KeystrokesHud extends HudModule {
    private static final int KEY = 22, GAP = 2;
    private final Setting mouse = add(Setting.bool("mouse", "Mouse buttons", true));
    private final Setting space = add(Setting.bool("space", "Space bar", true));
    private final Setting cps = add(Setting.bool("cps", "CPS on mouse buttons", true));
    private final Setting pressed = add(Setting.color("pressed", "Pressed color", 0));
    /** How far each key's highlight has faded in: W A S D LMB RMB Space. */
    private final float[] fade = new float[7];
    private long lastFrame;

    public KeystrokesHud() {
        super("keystrokes", "Keystrokes", "The movement keys and mouse buttons you press", true, 1.0f, 0.25f);
    }

    @Override
    protected boolean softEdges() {
        return false;
    }

    @Override
    public int width() {
        return 3 * KEY + 2 * GAP;
    }

    @Override
    public int height() {
        return KEY + GAP + KEY + (mouse.on() ? GAP + KEY : 0) + (space.on() ? GAP + 12 : 0);
    }

    @Override
    public void draw(boolean editing) {
        long now = System.nanoTime();
        float step = lastFrame == 0 ? 1 : Math.min(1, (now - lastFrame) / 80_000_000f);
        lastFrame = now;
        GameSettings s = mc.gameSettings;
        key(0, s.keyBindForward, KEY + GAP, 0, KEY, KEY, step, null);
        key(1, s.keyBindLeft, 0, KEY + GAP, KEY, KEY, step, null);
        key(2, s.keyBindBack, KEY + GAP, KEY + GAP, KEY, KEY, step, null);
        key(3, s.keyBindRight, 2 * (KEY + GAP), KEY + GAP, KEY, KEY, step, null);
        int y = 2 * (KEY + GAP);
        if (mouse.on()) {
            int w = (width() - GAP) / 2;
            key(4, s.keyBindAttack, 0, y, w, KEY, step, cps.on() ? Combat.cps(0) + " CPS" : null);
            key(5, s.keyBindUseItem, w + GAP, y, width() - w - GAP, KEY, step, cps.on() ? Combat.cps(1) + " CPS" : null);
            y += KEY + GAP;
        }
        if (space.on()) {
            key(6, s.keyBindJump, 0, y, width(), 12, step, "");
        }
    }

    private void key(int i, KeyBinding binding, int x, int y, int w, int h, float step, String sub) {
        boolean down = binding.isKeyDown();
        fade[i] += (down ? 1 : -1) * step;
        fade[i] = Math.max(0, Math.min(1, fade[i]));
        int base = background.on() ? backgroundArgb() : 0;
        int hi = pressed.color() & 0xFFFFFF;
        int alpha = (int) (((base >>> 24) & 0xFF) + (0xC0 - ((base >>> 24) & 0xFF)) * fade[i]);
        int rgb = mix(base & 0xFFFFFF, hi, fade[i]);
        if (background.on()) {
            float r = (float) rounded.get();
            blur(x, y, x + w, y + h, r, r, 0, true);
        }
        if (alpha > 0) {
            box(x, y, x + w, y + h, alpha << 24 | rgb);
        }
        int text = fade[i] > 0.5f ? 0xFF000000 | mix(0xFFFFFF, 0x000000, fade[i]) & 0xFFFFFF
                : textColor();
        if (h < 16) {
            Gui.drawRect(x + w / 2 - 10, y + h / 2, x + w / 2 + 10, y + h / 2 + 1, text);
            return;
        }
        String name = name(binding.getKeyCode());
        float tw = mc.fontRendererObj.getStringWidth(name) - 1 + 2 * corvid.feature.HdFont.inkShift(name);
        if (sub == null) {
            text(name, x + (w - tw) / 2f, y + (h - 7) / 2f, text);
        } else {
            text(name, x + (w - tw) / 2f, y + 3, text);
            float small = 0.5f;
            int sw = mc.fontRendererObj.getStringWidth(sub) - 1;
            net.minecraft.client.renderer.GlStateManager.pushMatrix();
            net.minecraft.client.renderer.GlStateManager.translate(x + (w - sw * small) / 2f, y + h - 7, 0);
            net.minecraft.client.renderer.GlStateManager.scale(small, small, 1);
            text(sub, 0, 0, text);
            net.minecraft.client.renderer.GlStateManager.popMatrix();
        }
    }

    private static int mix(int a, int b, float t) {
        int r = (int) (((a >> 16) & 0xFF) * (1 - t) + ((b >> 16) & 0xFF) * t);
        int g = (int) (((a >> 8) & 0xFF) * (1 - t) + ((b >> 8) & 0xFF) * t);
        int bl = (int) ((a & 0xFF) * (1 - t) + (b & 0xFF) * t);
        return r << 16 | g << 8 | bl;
    }

    private static String name(int code) {
        if (code == -100) {
            return "LMB";
        }
        if (code == -99) {
            return "RMB";
        }
        if (code < 0) {
            return "M" + (code + 101);
        }
        String name = Keyboard.getKeyName(code);
        return name == null ? "?" : name.length() > 4 ? name.substring(0, 4) : name;
    }
}
