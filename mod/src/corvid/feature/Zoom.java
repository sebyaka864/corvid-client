package corvid.feature;

import corvid.Keys;
import corvid.Module;
import corvid.Setting;
import net.minecraft.client.settings.KeyBinding;

/** Zooms in while a key is held or toggled, the scroll wheel zooming further; or leaves zooming to OptiFine and its key. */
public final class Zoom extends Module {
    private final KeyBinding ofKey = optifineKey();
    private final Setting key = add(Setting.key("key", "Corvid Zoom keybind", Keys.zoom));
    private final Setting optifine = add(Setting.bool("optifine", "Use OptiFine Zoom", true).showIf(() -> ofKey != null));
    private final Setting toggle = add(Setting.bool("toggle", "Toggle zoom", false).showIf(() -> !optifine()));
    private final Setting scrollZoom = add(Setting.bool("scroll", "Scroll to zoom in farther", true).showIf(() -> !optifine()));
    private final Setting smooth = add(Setting.bool("smooth", "Smooth camera movement", true).showIf(() -> !optifine()));
    private final Setting animate = add(Setting.bool("animate", "Smooth zoom", true).showIf(() -> !optifine()));
    private final Setting scrollSpeed = add(Setting.number("scrollspeed", "Scroll zoom in speed", 1, 0.1, 10, 0.1).showIf(() -> !optifine() && scrollZoom.on()));
    private final Setting factor = add(Setting.number("factor", "Default zoom", 4, 1, 20, 0.1).showIf(() -> !optifine()));
    private final Setting sensitivity = add(Setting.number("sensitivity", "Zoom mouse sensitivity", 1, 0.05, 2, 0.01).showIf(() -> !optifine()));
    private float target = 1, current = 1;
    private Boolean smoothBefore;
    private float sensitivityBefore = -1;
    private long lastFrame;
    private boolean toggled;
    private int optifineKey = -1;
    /** Whether OptiFine's zoom was used last tick (null at start), and whether the settings are from before that choice. */
    private Boolean usedOptifine;
    private boolean old;
    public static boolean testZoom;

    public Zoom() {
        super("zoom", "Zoom", "Hold a key to zoom, with Corvid's zoom or OptiFine's", true);
        if (ofKey != null) {
            add(Setting.key("optifinekey", "OptiFine Zoom keybind", ofKey).showIf(this::optifine));
        }
    }

    /** OptiFine does the zooming. */
    private boolean optifine() {
        return ofKey != null && optifine.on();
    }

    @Override
    protected void migrate(com.google.gson.JsonObject settings) {
        old = !settings.has("optifine");
    }

    /** The zoom key went down (key events): Toggle zoom flips it. */
    public void pressed() {
        while (Keys.zoom.isPressed()) {
            if (toggle.on() && mc.currentScreen == null) {
                toggled = !toggled;
            }
        }
    }

    public boolean zooming() {
        if (!enabled()) {
            return false;
        }
        return testZoom || !optifine() && mc.currentScreen == null && (toggle.on() ? toggled : Keys.zoom.isKeyDown());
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

    /** With Corvid's zoom OptiFine's key does nothing: unbound, and kept to give back for OptiFine's zoom or when this is off. */
    @Override
    public void tick() {
        if (ofKey == null) {
            return;
        }
        if (usedOptifine == null && old && Keys.zoom.getKeyCode() != 0) {
            // Someone who already zooms with Corvid's key keeps doing so.
            optifine.set(0);
        }
        if (optifine.on()) {
            if (Boolean.FALSE.equals(usedOptifine)) {
                giveBack();
            }
        } else if (ofKey.getKeyCode() != 0) {
            optifineKey = ofKey.getKeyCode();
            bind(0);
        }
        usedOptifine = optifine.on();
    }

    private void giveBack() {
        if (ofKey.getKeyCode() == 0) {
            // After a restart the key it had is no longer known.
            bind(optifineKey > 0 ? optifineKey : ofKey.getKeyCodeDefault());
        }
    }

    private void bind(int code) {
        ofKey.setKeyCode(code);
        KeyBinding.resetKeyBindingArrayAndHash();
        mc.gameSettings.saveOptions();
    }

    /** OptiFine's zoom key, or null without OptiFine. */
    private static KeyBinding optifineKey() {
        try {
            return (KeyBinding) net.minecraft.client.settings.GameSettings.class.getField("ofKeyBindZoom").get(mc.gameSettings);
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
        if (ofKey != null && !optifine.on()) {
            giveBack();
        }
        usedOptifine = null;
        optifineKey = -1;
    }
}
