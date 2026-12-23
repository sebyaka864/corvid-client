package corvid.gui;

import corvid.Render;

/** A page's scrollbar: a thin rounded bar in its track. Dragged by the bar; a press on the track brings the bar there. */
final class Scrollbar {
    private static final int W = 5;
    private int x, top, track, max, bar;
    private float grab;
    private boolean held;

    /** Draws it for a page scrolled by `view` of `max`; nothing when the page fits. */
    void draw(int x, int top, int track, int view, int max, int mouseX, int mouseY) {
        this.x = x;
        this.top = top;
        this.track = track;
        this.max = max;
        if (max <= 0) {
            held = false;
            return;
        }
        bar = Math.max(16, track * track / (track + max));
        float by = top + (track - bar) * Math.min(1, view / (float) max);
        Render.smoothBox(x, top, x + W, top + track, W / 2f, 0x30000000, 0x40FFFFFF, 1);
        int accent = Draw.accent();
        Render.smoothBox(x, by, x + W, by + bar, W / 2f, Render.mix(accent, 0xFFFFFFFF, 0.25f * Draw.motion(this, held || on(mouseX, mouseY))), 0, 0);
    }

    private boolean on(int mouseX, int mouseY) {
        return max > 0 && mouseX >= x - 2 && mouseX < x + W + 2 && mouseY >= top && mouseY < top + track;
    }

    /** A press at the mouse with the page at `view`: true when it took hold of the bar. */
    boolean press(int mouseX, int mouseY, int view) {
        if (!on(mouseX, mouseY)) {
            return false;
        }
        float by = top + (track - bar) * (view / (float) max);
        grab = mouseY >= by && mouseY < by + bar ? mouseY - by : bar / 2f;
        return held = true;
    }

    boolean held() {
        return held;
    }

    void release() {
        held = false;
    }

    /** Where the page belongs with the held bar at the mouse. */
    int scroll(int mouseY) {
        return Math.round(Math.max(0, Math.min(1, (mouseY - grab - top) / Math.max(1, track - bar))) * max);
    }
}
