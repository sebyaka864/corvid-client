package corvid.feature;

import corvid.Module;
import corvid.Setting;
import net.minecraft.init.Items;

/** The field of view stays put: speed, slowness and sprinting no longer stretch it. */
public final class StaticFov extends Module {
    private final Setting bow = add(Setting.bool("bow", "Keep the bow's zoom", true));

    public StaticFov() {
        super("staticfov", "Static FOV", "Speed effects and sprinting no longer change your field of view", false);
    }

    public float fov(float changed) {
        if (bow.on() && mc.thePlayer != null && mc.thePlayer.isUsingItem() && mc.thePlayer.getItemInUse().getItem() == Items.bow) {
            return changed;
        }
        return 1.0f;
    }
}
