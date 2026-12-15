package corvid;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;

/** Short notices in the bottom-right corner, above the hotbar's height, over the game and menus: they slide in, stay, and fade out. */
public final class Toasts {
    private static final long SHOW = 3500, SLIDE = 220;
    private static final List<Object[]> shown = new ArrayList<Object[]>();

    private Toasts() {
    }

    public static synchronized void show(String title, String text) {
        show(title, text, SHOW);
    }

    /** A notice that stays `ms` milliseconds. */
    public static synchronized void show(String title, String text, long ms) {
        if (shown.size() >= 4) {
            shown.remove(0);
        }
        shown.add(new Object[] {title, text, System.currentTimeMillis(), ms, Float.NaN});
    }

    /** After each frame. */
    public static synchronized void draw() {
        if (shown.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        FontRenderer font = mc.fontRendererObj;
        ScaledResolution res = new ScaledResolution(mc);
        long now = System.currentTimeMillis();
        GlStateManager.disableLighting();
        GlStateManager.disableDepth();
        GlStateManager.enableBlend();
        int y = res.getScaledHeight() - 34;
        for (Iterator<Object[]> it = shown.iterator(); it.hasNext();) {
            Object[] t = it.next();
            long age = now - (Long) t[2], life = (Long) t[3];
            if (age > life) {
                it.remove();
                continue;
            }
            String title = (String) t[0], text = (String) t[1];
            // When one above leaves, the rest glide to their new place.
            float at = (Float) t[4];
            at = Float.isNaN(at) ? y : at + (y - at) * Math.min(1, (now - lastDraw) / 90f);
            t[4] = at;
            int place = Math.round(at);
            int w = Math.max(font.getStringWidth(title), font.getStringWidth(text)) + 16;
            float in = Math.min(1, age / (float) SLIDE), out = Math.min(1, (life - age) / (float) SLIDE);
            float k = corvid.gui.Draw.apple(Math.min(in, out));
            int x = res.getScaledWidth() - 6 - w + Math.round((w + 8) * (1 - k));
            Modules.theme.panel(x, place, x + w, place + 28);
            int accent = Modules.theme.accent();
            Render.rect(x + 1, place + 26, x + 1 + Math.round((w - 2) * (1 - age / (float) life)), place + 27, accent);
            font.drawStringWithShadow(title, x + 8, place + 5, accent);
            font.drawStringWithShadow(text, x + 8, place + 16, 0xFFE8E8EE);
            y -= 33;
        }
        lastDraw = now;
        GlStateManager.enableDepth();
    }

    private static long lastDraw;
}
