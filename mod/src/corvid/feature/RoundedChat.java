package corvid.feature;

import java.util.ArrayList;
import java.util.List;

import corvid.Failures;
import corvid.Module;
import corvid.Modules;
import corvid.Render;
import corvid.Setting;
import corvid.theme.Menus;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;

/**
 * Chat on one rounded panel instead of a dark strip per line. Minecraft's chat drawing is routed here (see
 * corvid.core.ScreenTransformer): its line backgrounds, text and scroll bar are collected, then drawn panel first.
 */
public final class RoundedChat extends Module {
    private final Setting opacity = add(Setting.number("opacity", "Background opacity (%)", 100, 0, 200, 10));
    private final Setting radius = add(Setting.number("radius", "Corner radius", 4, 0, 10, 1));
    private final Setting padding = add(Setting.number("padding", "Padding", 2, 0, 6, 1));
    private final Setting outline = add(Setting.bool("outline", "Accent outline", false));
    private final Setting shadow = add(Setting.bool("shadow", "Text shadow", true));

    private static final List<float[]> texts = new ArrayList<float[]>();
    private static final List<String> strings = new ArrayList<String>();
    private static final List<int[]> others = new ArrayList<int[]>();
    private static float left = Float.MAX_VALUE, top = Float.MAX_VALUE, right = -Float.MAX_VALUE, bottom = -Float.MAX_VALUE;
    private static int alpha;
    /** Panels drawn so far; the self test checks the hook works. */
    public static int drawn;

    public RoundedChat() {
        super("roundedchat", "Rounded Chat", "Chat on one rounded panel; opacity, corners, padding, outline", true);
        category = "Chat";
    }

    private static boolean active() {
        return Menus.ready && Modules.roundedChat.enabled();
    }

    public static void rect(int x1, int y1, int x2, int y2, int color) {
        if (!active()) {
            Gui.drawRect(x1, y1, x2, y2, color);
        } else if (x2 - x1 > 4) {
            left = Math.min(left, x1);
            top = Math.min(top, y1);
            right = Math.max(right, x2);
            bottom = Math.max(bottom, y2);
            alpha = Math.max(alpha, color >>> 24);
        } else {
            others.add(new int[] {x1, y1, x2, y2, color});
        }
    }

    public static int text(FontRenderer font, String text, float x, float y, int color) {
        if (!active()) {
            return font.drawStringWithShadow(text, x, y, color);
        }
        texts.add(new float[] {x, y, color});
        strings.add(text);
        return font.getStringWidth(text);
    }

    /** Before the chat's matrix is popped: the panel, then the lines and the scroll bar. */
    public static void flush() {
        if (!active()) {
            return;
        }
        try {
            RoundedChat m = Modules.roundedChat;
            FontRenderer font = mc.fontRendererObj;
            if (right > left) {
                // Timestamps and "(x2)" are added after Minecraft fitted a line to the chat's width, and a smooth
                // font's letters reach a little past Minecraft's: the panel grows to hold all of the text.
                for (int i = 0; i < texts.size(); i++) {
                    float[] t = texts.get(i);
                    left = Math.min(left, t[0]);
                    right = Math.max(right, t[0] + font.getStringWidth(strings.get(i)) + 1);
                    top = Math.min(top, t[1] - 1);
                    bottom = Math.max(bottom, t[1] + 9);
                }
                drawn++;
                float pad = (float) m.padding.get();
                int a = Math.min(255, (int) Math.round(alpha * m.opacity.get() / 100));
                Render.roundRect(left - pad, top - pad, right + pad, bottom + pad, (float) m.radius.get(), a << 24);
                if (m.outline.on() && a > 0) {
                    int accent = Render.withAlpha(Modules.theme.accent(), Math.min(255, a * 2));
                    Render.gradient((int) (left - pad + m.radius.get()), (int) (bottom + pad - 1),
                            (int) (right + pad - m.radius.get()), (int) (bottom + pad), accent, accent);
                }
            }
            for (int i = 0; i < texts.size(); i++) {
                float[] t = texts.get(i);
                GlStateManager.enableBlend();
                font.drawString(strings.get(i), t[0], t[1], (int) t[2], m.shadow.on());
                GlStateManager.disableAlpha();
                GlStateManager.disableBlend();
            }
            for (int[] r : others) {
                Gui.drawRect(r[0], r[1], r[2], r[3], r[4]);
            }
        } catch (RuntimeException e) {
            Failures.report(Modules.roundedChat, e);
        } finally {
            texts.clear();
            strings.clear();
            others.clear();
            left = top = Float.MAX_VALUE;
            right = bottom = -Float.MAX_VALUE;
            alpha = 0;
        }
    }
}
