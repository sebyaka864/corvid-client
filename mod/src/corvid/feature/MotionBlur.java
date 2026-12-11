package corvid.feature;

import corvid.Module;

/** Leaves a short trail behind moving things (Minecraft's phosphor shader). */
public final class MotionBlur extends Module {
    public MotionBlur() {
        super("motionblur", "Motion Blur", "A short trail behind what moves on screen", false);
        category = "Visual";
    }
}
