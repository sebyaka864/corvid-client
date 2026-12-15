package corvid.gui;

import corvid.Render;
import corvid.theme.Theme;
import net.minecraft.client.renderer.GlStateManager;

/**
 * A screen that opens and closes as an iOS sheet: from 96% about its middle as it fades in and its glass rims grow,
 * and on closing the same backwards before the screen goes.
 */
public final class Sheet {
    private final long opened = System.currentTimeMillis();
    private long closing;

    public void close() {
        if (closing == 0) {
            closing = System.currentTimeMillis();
        }
    }

    public boolean closing() {
        return closing != 0;
    }

    /** Whether the closing has played out: the screen can go now. */
    public boolean closed() {
        return closing != 0 && Draw.ease(closing, 170) >= 1;
    }

    public float in() {
        float in = Draw.ease(opened, 420);
        return closing == 0 ? in : Math.min(in, 1 - Draw.ease(closing, 170));
    }

    /** Scales and fades what is drawn until end() about (cx, cy). */
    public void begin(float cx, float cy) {
        float in = in(), size = 0.96f + 0.04f * in;
        GlStateManager.pushMatrix();
        GlStateManager.translate(cx, cy, 0);
        GlStateManager.scale(size, size, 1);
        GlStateManager.translate(-cx, -cy, 0);
        Theme.materialize = in;
        Render.fade = 0.4f + 0.6f * in;
    }

    public void end() {
        Render.fade = 1;
        Theme.materialize = 1;
        GlStateManager.popMatrix();
    }
}
