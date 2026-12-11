package corvid.feature;

import corvid.Keys;
import corvid.Module;
import corvid.Setting;

/** Hold the zoom key (C) to zoom in; the scroll wheel zooms further while it is held. */
public final class Zoom extends Module {
    private final Setting factor = add(Setting.number("factor", "Zoom", 4, 2, 10, 0.5));
    private final Setting smooth = add(Setting.bool("smooth", "Smooth camera", true));
    private final Setting animate = add(Setting.bool("animate", "Animation", true));
    private float target = 1, current = 1;
    private Boolean smoothBefore;
    private long lastFrame;
    public static boolean testZoom;

    public Zoom() {
        super("zoom", "Zoom", "Hold C to zoom, scroll to zoom further", true);
    }

    public boolean zooming() {
        return enabled() && (testZoom || mc.currentScreen == null && Keys.zoom.isKeyDown());
    }

    /** Scroll while zooming changes how far; true when the wheel was used for that (and not the hotbar). */
    public boolean scroll(int wheel) {
        if (!zooming() || wheel == 0) {
            return false;
        }
        target = Math.max(1.5f, Math.min(30f, target * (wheel > 0 ? 1.25f : 0.8f)));
        return true;
    }

    public float fov(float fov) {
        boolean on = zooming();
        if (on && smoothBefore == null) {
            target = (float) factor.get();
            if (smooth.on()) {
                smoothBefore = mc.gameSettings.smoothCamera;
                mc.gameSettings.smoothCamera = true;
            } else {
                smoothBefore = Boolean.FALSE;
            }
        } else if (!on && smoothBefore != null) {
            if (smooth.on()) {
                mc.gameSettings.smoothCamera = smoothBefore;
            }
            smoothBefore = null;
        }
        float goal = on ? target : 1;
        long now = System.nanoTime();
        float dt = lastFrame == 0 ? 1 : Math.min(1, (now - lastFrame) / 1e9f * 12);
        lastFrame = now;
        current = animate.on() ? current + (goal - current) * dt : goal;
        if (Math.abs(current - goal) < 0.01f) {
            current = goal;
        }
        return fov / current;
    }

    @Override
    protected void onDisable() {
        if (smoothBefore != null) {
            mc.gameSettings.smoothCamera = smoothBefore;
            smoothBefore = null;
        }
        current = 1;
    }
}
