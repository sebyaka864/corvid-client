package corvid.hud;

import corvid.HudModule;
import corvid.Render;
import corvid.Setting;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;

/** Recent frame times as bars: spikes are stutters. */
public final class FrameGraphHud extends HudModule {
    private static final int BARS = 100;
    private final long[] times = new long[BARS];
    private final Setting scaleMs = add(Setting.number("ms", "Top of the graph (ms)", 33, 8, 100, 1));
    private int at;
    private long last;

    public FrameGraphHud() {
        super("framegraph", "Frame Graph", "Frame times as a graph; spikes are stutters", false, 0.0f, 0.75f);
    }

    /** Once per frame. */
    public void frame() {
        long now = System.nanoTime();
        if (last != 0) {
            times[at] = now - last;
            at = (at + 1) % BARS;
        }
        last = now;
    }

    @Override
    public int width() {
        return BARS + 4;
    }

    @Override
    public int height() {
        return 34;
    }

    @Override
    public void draw(boolean editing) {
        background(width(), height());
        double top = scaleMs.get() * 1e6;
        long worst = 0;
        // All the bars in one draw.
        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        Tessellator tessellator = Tessellator.getInstance();
        WorldRenderer w = tessellator.getWorldRenderer();
        w.begin(7, DefaultVertexFormats.POSITION_COLOR);
        for (int i = 0; i < BARS; i++) {
            long t = editing && times[i] == 0 ? (long) (top * (0.3 + 0.2 * Math.sin(i * 0.4))) : times[(at + i) % BARS];
            worst = Math.max(worst, t);
            float f = (float) Math.min(1, t / top);
            int h = Math.max(1, Math.round(f * 24));
            int color = Render.mix(0xFF40D060, 0xFFFF3030, Math.min(1, f * 1.3f));
            int r = color >> 16 & 0xFF, g = color >> 8 & 0xFF, b = color & 0xFF, a = color >>> 24;
            w.pos(2 + i, 31, 0).color(r, g, b, a).endVertex();
            w.pos(3 + i, 31, 0).color(r, g, b, a).endVertex();
            w.pos(3 + i, 31 - h, 0).color(r, g, b, a).endVertex();
            w.pos(2 + i, 31 - h, 0).color(r, g, b, a).endVertex();
        }
        tessellator.draw();
        GlStateManager.enableTexture2D();
        GlStateManager.disableBlend();
        text(String.format("%.1f ms max", worst / 1e6), 3, 2, textColor());
    }
}
