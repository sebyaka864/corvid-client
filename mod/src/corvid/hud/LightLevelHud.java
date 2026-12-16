package corvid.hud;

import corvid.Setting;
import corvid.TextHud;
import net.minecraft.util.BlockPos;
import net.minecraft.world.EnumSkyBlock;

public final class LightLevelHud extends TextHud {
    public LightLevelHud() {
        super("light", "Light Level", "Block and sky light where you stand", false, 0.0f, 0.65f);
    }

    private final Setting sky = add(Setting.bool("sky", "Sky light", true));
    private final Setting warn = add(Setting.bool("warn", "Red where mobs can spawn", true));

    @Override
    protected String text(boolean editing) {
        if (mc.theWorld == null || mc.thePlayer == null) {
            return editing ? "Light 15 (sky 15)" : null;
        }
        BlockPos pos = new BlockPos(mc.thePlayer.posX, mc.thePlayer.getEntityBoundingBox().minY, mc.thePlayer.posZ);
        int block = mc.theWorld.getLightFor(EnumSkyBlock.BLOCK, pos);
        // Mobs spawn at block light 7 and below.
        return "Light " + (warn.on() && block <= 7 ? "§c" : "") + block + "§r" + (sky.on() ? " (sky " + mc.theWorld.getLightFor(EnumSkyBlock.SKY, pos) + ")" : "");
    }
}
