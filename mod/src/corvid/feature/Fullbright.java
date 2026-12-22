package corvid.feature;

import corvid.Module;
import corvid.Setting;

/**
 * The brightness, in place of the video settings slider: Level 100, where it starts, is full brightness; 0 is Moody, 50
 * Bright (the slider's end). Off, the brightness options.txt keeps comes back. Its key, none at
 * first, switches it.
 */
public final class Fullbright extends Module {
    private final Setting level = add(Setting.number("amount", "Level (0 Moody, 50 Bright, 100 Fullbright)", 100, 0, 100, 1));
    private final Setting key = add(Setting.key("key", "Toggle key", corvid.Keys.fullbright));
    private float before = -1;

    public Fullbright() {
        super("fullbright", "Fullbright", "Full brightness everywhere, or any level down to Moody", true);
    }

    /** Before 0.11.221 it was "level" and started at 50: only a level someone picked is kept. */
    @Override
    protected void migrate(com.google.gson.JsonObject settings) {
        com.google.gson.JsonElement level = settings.remove("level");
        if (level != null && level.getAsDouble() != 50) {
            settings.add("amount", level);
        }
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
