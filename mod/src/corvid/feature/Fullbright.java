package corvid.feature;

import corvid.Module;

/** Full brightness everywhere, by raising the gamma past the slider's end; the old value comes back when off. */
public final class Fullbright extends Module {
    private float before = -1;

    public Fullbright() {
        super("fullbright", "Fullbright", "See in the dark", false);
    }

    @Override
    protected void onEnable() {
        if (mc.gameSettings.gammaSetting <= 1f) {
            before = mc.gameSettings.gammaSetting;
        }
        mc.gameSettings.gammaSetting = 100f;
    }

    @Override
    protected void onDisable() {
        mc.gameSettings.gammaSetting = before >= 0 ? before : 1f;
    }

    /**
     * Menus that may save options.txt (Options, the pause menu) get the slider's value back, so the file never keeps
     * 100; inventories and chat keep full brightness.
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
        if (mc.gameSettings.gammaSetting < 100f) {
            if (mc.gameSettings.gammaSetting <= 1f) {
                before = mc.gameSettings.gammaSetting;
            }
            mc.gameSettings.gammaSetting = 100f;
        }
    }

    /** The slider's value, so options.txt never keeps 100. */
    public void beforeSave() {
        if (enabled() && before >= 0) {
            mc.gameSettings.gammaSetting = before;
        }
    }
}
