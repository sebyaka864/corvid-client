package corvid.hud;

import corvid.Setting;
import corvid.TextHud;

public final class SpeedHud extends TextHud {
    public SpeedHud() {
        super("speed", "Speed", "How fast you move, in blocks per second", false, 0.0f, 0.38f);
    }

    private final Setting unit = add(Setting.choice("unit", "Unit", 0, "m/s", "km/h", "blocks/tick"));
    private final Setting vertical = add(Setting.bool("vertical", "Count falling and jumping", false));

    @Override
    protected String text(boolean editing) {
        return text(editing, mc.thePlayer == null ? 0 : mc.thePlayer.posX - mc.thePlayer.prevPosX,
                mc.thePlayer == null ? 0 : mc.thePlayer.posY - mc.thePlayer.prevPosY, mc.thePlayer == null ? 0 : mc.thePlayer.posZ - mc.thePlayer.prevPosZ);
    }

    /** Blocks moved in the last tick, in the chosen unit. */
    public String text(boolean editing, double dx, double dy, double dz) {
        if (mc.thePlayer == null && !editing) {
            return null;
        }
        double perTick = Math.sqrt(dx * dx + (vertical.on() ? dy * dy : 0) + dz * dz);
        if (mc.thePlayer == null) {
            perTick = 0.216;
        }
        switch (unit.index()) {
            case 1:
                return String.format("%.1f km/h", perTick * 20 * 3.6);
            case 2:
                return String.format("%.3f b/t", perTick);
            default:
                return String.format("%.2f m/s", perTick * 20);
        }
    }
}
