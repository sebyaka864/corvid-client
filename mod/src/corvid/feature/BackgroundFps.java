package corvid.feature;

import org.lwjgl.opengl.Display;

import corvid.Module;
import corvid.Setting;

/** While the game window is in the background, a low frame rate leaves the computer to what you are doing. */
public final class BackgroundFps extends Module {
    private final Setting limit = add(Setting.number("limit", "Frames per second", 15, 5, 60, 5));
    private int saved = -1;

    public BackgroundFps() {
        super("backgroundfps", "Background FPS", "Lower frame rate while the game is not the active window", true);
    }

    @Override
    public void tick() {
        boolean active = Display.isActive();
        if (!active && saved < 0) {
            saved = mc.gameSettings.limitFramerate;
            mc.gameSettings.limitFramerate = (int) limit.get();
        } else if (active) {
            restore();
        }
    }

    @Override
    protected void onDisable() {
        restore();
    }

    private void restore() {
        if (saved >= 0) {
            mc.gameSettings.limitFramerate = saved;
            saved = -1;
        }
    }
}
