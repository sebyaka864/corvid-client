package corvid.theme;

import java.util.Map;
import java.util.WeakHashMap;

import corvid.gui.Draw;
import net.minecraft.client.gui.ServerSelectionList;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;

/**
 * Minecraft's lists (Controls, Language, worlds, servers, statistics) and Forge's mod list: they scroll smoothly instead
 * of jumping, and Minecraft's draw only the rows in view (see corvid.core.ScreenTransformer).
 */
public final class Lists {
    /** By list: where it is going and the place last given to it. */
    private static final Map<Object, float[]> SCROLL = new WeakHashMap<Object, float[]>();

    /** How far a notch of the wheel goes, in Minecraft's lists and Corvid's. */
    public static final int STEP = 60;

    private Lists() {
    }

    /**
     * A notch of the wheel, given as Minecraft's half a row (10 pixels in Controls, which has some 1500). It goes straight to
     * where the list is going and the list itself is not moved here: NineFix, which smooths Minecraft's lists too, took each
     * notch for its own and gave up after a frame, once Corvid had moved the list, so a notch was worth a few pixels.
     */
    public static int wheel(int half, Object list) {
        int step = Integer.signum(half) * Math.max(STEP, Math.abs(half));
        float[] s = SCROLL.get(list);
        if (s == null) {
            return step;
        }
        s[0] += step;
        return 0;
    }

    /**
     * Each frame, once the list has its limits: the place to draw it at. Whatever moved the list since the last frame
     * (wheel, a drag, a button) moved it from the place given then, so that much is added to where it is going.
     */
    public static float scroll(Object list, float amount, int max) {
        float[] s = SCROLL.get(list);
        if (s == null) {
            SCROLL.put(list, s = new float[] {amount, amount});
        }
        if (amount != s[1]) {
            // Rounded: a list resting at 39.99999 is drawn a pixel off.
            s[0] = Math.round((s[0] + amount - s[1]) * 256) / 256f;
        }
        s[0] = limit(s[0], max);
        return s[1] = limit(Draw.glide(list, s[0], 0.1f), max);
    }

    /** GuiScrollingList.applyScrollLimits: how far it scrolls; below 0 for a list shorter than its box, which it centres. */
    public static int limit(int content, int top, int bottom) {
        int max = content - (bottom - top - 4);
        return max < 0 ? max / 2 : max;
    }

    private static float limit(float amount, int max) {
        return Math.min(Math.max(amount, 0), max);
    }

    /** Before the rows: Minecraft puts them on whole GUI pixels, two or more of the screen's; this adds the rest. */
    public static void push(float amount) {
        int scale = new ScaledResolution(Minecraft.getMinecraft()).getScaleFactor();
        GlStateManager.pushMatrix();
        GlStateManager.translate(0, -(float) (int) ((amount - (int) amount) * scale) / scale, 0);
    }

    /**
     * Minecraft draws the rows out of view too: in Controls two buttons for every key there is. Other mods' lists may
     * count on that, and servers are pinged when first drawn, so those are left alone.
     */
    public static boolean skips(Object list) {
        return list.getClass().getName().startsWith("net.minecraft.") && !(list instanceof ServerSelectionList);
    }
}
