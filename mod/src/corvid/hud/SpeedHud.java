package corvid.hud;

import corvid.TextHud;

public final class SpeedHud extends TextHud {
    public SpeedHud() {
        super("speed", "Speed", "How fast you move, in blocks per second", false, 0.0f, 0.38f);
    }

    @Override
    protected String text(boolean editing) {
        if (mc.thePlayer == null) {
            return editing ? "4.32 m/s" : null;
        }
        double dx = mc.thePlayer.posX - mc.thePlayer.prevPosX, dz = mc.thePlayer.posZ - mc.thePlayer.prevPosZ;
        return String.format("%.2f m/s", Math.sqrt(dx * dx + dz * dz) * 20);
    }
}
