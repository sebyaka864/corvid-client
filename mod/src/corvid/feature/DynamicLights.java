package corvid.feature;

import corvid.Module;
import corvid.Setting;

/** OptiFine's Dynamic Lights as a module: torches and glowstone held or dropped light up what is around them. */
public final class DynamicLights extends Module {
    private final Setting fancy = add(Setting.bool("fancy", "Fancy (updates the light more often, slower)", false));

    public DynamicLights() {
        super("dynamiclights", "Dynamic Lights", "Held and dropped light sources light up the blocks around them (needs OptiFine)", false);
    }

    /** OptiFine's ofDynamicLights value: 1 fast, 2 fancy, 3 off. */
    public int optiFineValue() {
        return !enabled() ? 3 : fancy.on() ? 2 : 1;
    }
}
