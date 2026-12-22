package corvid.hud;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

import corvid.Combat;
import corvid.HudModule;
import corvid.Render;
import corvid.Setting;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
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
        if (background.on() && edge() > 0) {
            softPanel(edge(), backgroundArgb());
        }
        KeyBinding[] bindings = {s.keyBindForward, s.keyBindLeft, s.keyBindBack, s.keyBindRight, s.keyBindAttack, s.keyBindUseItem, s.keyBindJump};
        int[][] keys = keys();
        for (int i = 0; i < 7; i++) {
            int[] k = keys[i];
            if (k != null) {
                key(i, bindings[i], k[0], k[1], k[2], k[3], step, i < 4 ? null : i == 6 ? "" : cps.on() ? Combat.cps(i - 4) + " CPS" : null);
            }
        }
    }

    /** x, y, width and height of each key, null for one not shown. */
    private int[][] keys() {
        int next = KEY + GAP, half = (width() - GAP) / 2;
        int[][] keys = {{next, 0, KEY, KEY}, {0, next, KEY, KEY}, {next, next, KEY, KEY}, {2 * next, next, KEY, KEY}, null, null, null};
        if (mouse.on()) {
            keys[4] = new int[] {0, 2 * next, half, KEY};
            keys[5] = new int[] {half + GAP, 2 * next, width() - half - GAP, KEY};
        }
        if (space.on()) {
            keys[6] = new int[] {0, height() - 12, width(), 12};
        }
        return keys;
    }

    private net.minecraft.client.renderer.texture.DynamicTexture shape;
    private String shapeOf;

    /** All the keys' background as one shape with a soft edge: an edge around each key would darken the keys next to it. */
    private void softPanel(int size, int color) {
        int w = width() + 2 * size, h = height() + 2 * size;
        String of = size + " " + w + " " + h + " " + mouse.on();
        if (!of.equals(shapeOf)) {
            shapeOf = of;
            if (shape != null) {
                shape.deleteGlTexture();
            }
            shape = new net.minecraft.client.renderer.texture.DynamicTexture(w * 2, h * 2);
            int[] pixels = shape.getTextureData();
            int[][] keys = keys();
            for (int i = 0; i < pixels.length; i++) {
                float x = (i % (w * 2) + 0.5f) / 2 - size, y = (i / (w * 2) + 0.5f) / 2 - size, near = size;
                for (int[] k : keys) {
                    if (k != null) {
                        near = Math.min(near, (float) Math.hypot(Math.max(0, Math.max(k[0] - x, x - k[0] - k[2])),
                                Math.max(0, Math.max(k[1] - y, y - k[1] - k[3]))));
                    }
                }
                pixels[i] = Math.round(255 * Render.softness(near, size)) << 24 | 0xFFFFFF;
            }
            shape.updateDynamicTexture();
        }
        GlStateManager.bindTexture(shape.getGlTextureId());
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GlStateManager.enableBlend();
        GlStateManager.disableAlpha();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.color((color >> 16 & 0xFF) / 255f, (color >> 8 & 0xFF) / 255f, (color & 0xFF) / 255f, (color >>> 24) / 255f * Render.fade);
        Gui.drawModalRectWithCustomSizedTexture(-size, -size, 0, 0, w, h, w, h);
        GlStateManager.color(1, 1, 1, 1);
        GlStateManager.enableAlpha();
    }

    private void key(int i, KeyBinding binding, int x, int y, int w, int h, float step, String sub) {
        boolean down = binding.isKeyDown();
        fade[i] += (down ? 1 : -1) * step;
        fade[i] = Math.max(0, Math.min(1, fade[i]));
        int base = background.on() ? backgroundArgb() : 0;
        int hi = pressed.color() & 0xFFFFFF;
        int alpha = (int) (((base >>> 24) & 0xFF) + (0xC0 - ((base >>> 24) & 0xFF)) * fade[i]);
        int rgb = mix(base & 0xFFFFFF, hi, fade[i]);
        boolean soft = background.on() && edge() > 0;
        if (soft) {
            // softPanel drew the background; only the highlight goes over it.
            alpha = (int) (0xC0 * fade[i]);
            rgb = hi;
        }
        if (alpha > 0 || soft) {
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
