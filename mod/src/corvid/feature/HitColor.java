package corvid.feature;

import corvid.Module;
import corvid.Modules;
import corvid.Setting;

/** The colour an entity flashes when it is hit (vanilla red at 30%). */
public final class HitColor extends Module {
    private final Setting color = add(Setting.colorArgb("color", "Hit colour", 0x4DFF0000));

    public HitColor() {
        super("hitcolor", "Hit Color", "The colour an entity flashes when it is hit", false);
    }

    /** RendererLivingEntity.setBrightness: channel 0 red, 1 green, 2 blue, 3 alpha of the hurt colour. */
    public static float channel(int channel) {
        if (!Modules.hitColor.enabled()) {
            return channel == 0 ? 1 : channel == 3 ? 0.3f : 0;
        }
        int c = Modules.hitColor.color.color();
        int v = channel == 0 ? c >> 16 & 0xFF : channel == 1 ? c >> 8 & 0xFF : channel == 2 ? c & 0xFF : c >>> 24;
        return v / 255f;
    }
}
