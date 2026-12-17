package corvid.feature;

import corvid.Module;
import corvid.Setting;

/**
 * Brightness past the slider's end, by raising the gamma: Level 50 is the slider's Bright, 100 full brightness
 * everywhere. The old value comes back when off. A key of its own (Controls, Corvid) switches it.
 */
public final class Fullbright extends Module {
    private final Setting level = add(Setting.number("level", "Level", 100, 50, 100, 1));
    private float before = -1;

    public Fullbright() {
        super("fullbright", "Fullbright", "See in the dark", false);
    }

    private float gamma() {
        return (float) Math.pow(100, (level.get() - 50) / 50);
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

    /** The slider's value, so options.txt never keeps 100. */
    public void beforeSave() {
        if (enabled() && before >= 0) {
            mc.gameSettings.gammaSetting = before;
        }
    }
}
