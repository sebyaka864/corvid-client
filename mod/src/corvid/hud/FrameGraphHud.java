package corvid.hud;

import corvid.HudModule;
import corvid.Modules;
import corvid.Render;
import corvid.Setting;
import net.minecraft.client.gui.Gui;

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
        if (Modules.style.background.on()) {
            Gui.drawRect(0, 0, width(), height(), Modules.style.backgroundColor());
        }
        double top = scaleMs.get() * 1e6;
        long worst = 0;
        for (int i = 0; i < BARS; i++) {
            long t = editing && times[i] == 0 ? (long) (top * (0.3 + 0.2 * Math.sin(i * 0.4))) : times[(at + i) % BARS];
            worst = Math.max(worst, t);
            float f = (float) Math.min(1, t / top);
            int h = Math.max(1, Math.round(f * 24));
            int color = Render.mix(0xFF40D060, 0xFFFF3030, Math.min(1, f * 1.3f));
            Gui.drawRect(2 + i, 31 - h, 3 + i, 31, color);
        }
        Modules.style.text(String.format("%.1f ms max", worst / 1e6), 3, 2, Modules.style.color.color());
    }
}
