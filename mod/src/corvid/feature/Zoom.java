package corvid.feature;

import corvid.Keys;
import corvid.Module;
import corvid.Setting;
import net.minecraft.client.settings.KeyBinding;

/** The zoom key (C) zooms in, held or toggled; the scroll wheel zooms further while zooming. */
public final class Zoom extends Module {
    private final Setting toggle = add(Setting.bool("toggle", "Toggle zoom", false));
    private final Setting scrollZoom = add(Setting.bool("scroll", "Scroll to zoom in farther", true));
    private final Setting smooth = add(Setting.bool("smooth", "Smooth camera movement", true));
    private final Setting animate = add(Setting.bool("animate", "Smooth zoom", true));
    private final Setting scrollSpeed = add(Setting.number("scrollspeed", "Scroll zoom in speed", 1, 0.1, 10, 0.1).showIf(() -> scrollZoom.on()));
    private final Setting factor = add(Setting.number("factor", "Default zoom", 4, 1, 20, 0.5));
    private final Setting sensitivity = add(Setting.number("sensitivity", "Zoom mouse sensitivity", 1, 0.05, 2, 0.05));
    private final Setting optifine = add(Setting.bool("optifine", "Use OptiFine zoom", false));
    private float target = 1, current = 1;
    private Boolean smoothBefore;
    private float sensitivityBefore = -1;
    private long lastFrame;
    private boolean toggled;
    private int optifineKey = -1;
    public static boolean testZoom;

    public Zoom() {
        super("zoom", "Zoom", "Hold C to zoom, scroll to zoom further", true);
    }

    /** The zoom key went down (key events): Toggle zoom flips it. */
    public void pressed() {
        while (Keys.zoom.isPressed()) {
            if (toggle.on() && mc.currentScreen == null && !optifine.on()) {
                toggled = !toggled;
            }
        }
    }

    public boolean zooming() {
        if (!enabled() || optifine.on()) {
            return false;
        }
        return testZoom || mc.currentScreen == null && (toggle.on() ? toggled : Keys.zoom.isKeyDown());
    }

    /** Scroll while zooming changes how far; true when the wheel was used for that (and not the hotbar). */
    public boolean scroll(int wheel) {
        if (!zooming() || wheel == 0 || !scrollZoom.on()) {
            return false;
        }
        float step = 1 + 0.25f * (float) scrollSpeed.get();
        target = Math.max(1f, Math.min(50f, wheel > 0 ? target * step : target / step));
        return true;
    }

    /** Use OptiFine zoom off: OptiFine's zoom key does nothing (unbound while this is on, its key kept to give back). */
    @Override
    public void tick() {
        KeyBinding of = optifineKey();
        if (of == null) {
            return;
        }
        if (!optifine.on() && of.getKeyCode() != 0) {
            optifineKey = of.getKeyCode();
            of.setKeyCode(0);
            KeyBinding.resetKeyBindingArrayAndHash();
        } else if (optifine.on() && optifineKey > 0 && of.getKeyCode() == 0) {
            of.setKeyCode(optifineKey);
            optifineKey = -1;
            KeyBinding.resetKeyBindingArrayAndHash();
        }
    }

    private KeyBinding optifineKey() {
        try {
            java.lang.reflect.Field f = mc.gameSettings.getClass().getField("ofKeyBindZoom");
            return (KeyBinding) f.get(mc.gameSettings);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    public float fov(float fov) {
        boolean on = zooming();
        if (on && smoothBefore == null) {
            target = (float) factor.get();
            smoothBefore = mc.gameSettings.smoothCamera;
            if (smooth.on()) {
                mc.gameSettings.smoothCamera = true;
            }
            sensitivityBefore = mc.gameSettings.mouseSensitivity;
            mc.gameSettings.mouseSensitivity = sensitivityBefore * (float) sensitivity.get();
        } else if (!on && smoothBefore != null) {
            restore();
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

    private void restore() {
        if (smoothBefore != null) {
            mc.gameSettings.smoothCamera = smoothBefore;
            smoothBefore = null;
        }
        if (sensitivityBefore >= 0) {
            mc.gameSettings.mouseSensitivity = sensitivityBefore;
            sensitivityBefore = -1;
        }
    }

    @Override
    protected void onDisable() {
        restore();
        toggled = false;
        current = 1;
        KeyBinding of = optifineKey();
        if (of != null && optifineKey > 0 && of.getKeyCode() == 0) {
            of.setKeyCode(optifineKey);
            KeyBinding.resetKeyBindingArrayAndHash();
        }
        optifineKey = -1;
    }
}
