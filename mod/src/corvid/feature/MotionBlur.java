package corvid.feature;

import corvid.Module;
import corvid.Setting;

/**
 * Leaves a trail behind what moves on screen, with Minecraft's post-processing shaders: Corvid (the phosphor shader,
 * bright things linger) or Accumulation (each frame mixed with the last). Shaders do not run with OptiFine's Fast
 * Render on.
 */
public final class MotionBlur extends Module {
    public final Setting mode = add(Setting.choice("mode", "Type", 0, "Corvid", "Accumulation"));
    public final Setting strength = add(Setting.number("strength", "Strength", 50, 0, 100, 5));

    public MotionBlur() {
        super("motionblur", "Motion Blur", "A trail behind what moves on screen (OptiFine's Fast Render must be off)", false);
        category = "Visual";
    }
}
