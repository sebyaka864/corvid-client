package corvid.feature;

import corvid.Module;
import corvid.Setting;

/** Less (or no) camera shake when you take damage; the damage itself is unchanged. */
public final class HurtCam extends Module {
    private final Setting strength = add(Setting.number("strength", "Shake (%)", 0, 0, 100, 10));
    private int saved = -1;

    public HurtCam() {
        super("hurtcam", "Hurt Cam", "Less or no camera shake when you are hit", false);
        category = "PvP";
    }

    /** Before the frame: the shake follows hurtTime, so scale it for this frame only. */
    public void before() {
        if (mc.thePlayer == null || mc.gameSettings.thirdPersonView != 0 || mc.thePlayer.hurtTime <= 0) {
            return;
        }
        saved = mc.thePlayer.hurtTime;
        mc.thePlayer.hurtTime = (int) Math.round(saved * strength.get() / 100);
    }

    public void after() {
        if (saved >= 0 && mc.thePlayer != null) {
            mc.thePlayer.hurtTime = saved;
        }
        saved = -1;
    }
}
