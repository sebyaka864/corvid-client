package corvid.feature;

import corvid.Module;
import corvid.Setting;

/**
 * The brightness, in place of the video settings slider: Level 0 is Moody, 50 Bright (the slider's end), past that the
 * gamma rises to full brightness everywhere at 100. Off, the brightness options.txt keeps comes back. A key of its own
 * (Controls, Corvid) switches it.
 */
public final class Fullbright extends Module {
    private final Setting level = add(Setting.number("level", "Level (0 Moody, 50 Bright, 100 Fullbright)", 50, 0, 100, 1));
    private float before = -1;

    public Fullbright() {
        super("fullbright", "Brightness", "Brightness from Moody to Fullbright", true);
    }

    private float gamma() {
        double l = level.get();
        return (float) (l <= 50 ? l / 50 : Math.pow(100, (l - 50) / 50));
    }

    @Override
    protected void onEnable() {
        if (mc.gameSettings.gammaSetting <= 1f) {
            before = mc.gameSettings.gammaSetting;
        }
        mc.gameSettings.gammaSetting = gamma();
    }

    @Override
    protected void onDisable() {
        mc.gameSettings.gammaSetting = before >= 0 ? before : 1f;
    }

    /**
     * Menus that may save options.txt (Options, the pause menu) get the slider's value back, so the file never keeps
     * the raised value; inventories and chat keep full brightness.
     */
    public static boolean savingScreen(Object screen) {
        return screen != null && !(screen instanceof net.minecraft.client.gui.inventory.GuiContainer)
                && !(screen instanceof net.minecraft.client.gui.GuiChat);
    }

    public void screen(Object screen) {
        if (savingScreen(screen)) {
            beforeSave();
        } else {
            tick();
        }
    }

    @Override
    public void tick() {
        if (savingScreen(mc.currentScreen)) {
            return;
        }
        if (mc.gameSettings.gammaSetting != gamma()) {
            // A value the slider can give is the player's latest choice, kept for the menus; not only the first one.
            if (mc.gameSettings.gammaSetting <= 1f) {
                before = mc.gameSettings.gammaSetting;
            }
            mc.gameSettings.gammaSetting = gamma();
        }
    }

    /** A level the slider could give stays (options.txt keeps it); past Bright, the slider's value, so the file never keeps 100. */
    public void beforeSave() {
        if (!enabled()) {
            return;
        }
        if (gamma() <= 1f) {
            mc.gameSettings.gammaSetting = gamma();
        } else if (before >= 0) {
            mc.gameSettings.gammaSetting = before;
        }
    }
}
