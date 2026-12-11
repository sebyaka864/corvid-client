package corvid.hud;

import corvid.TextHud;
import net.minecraft.util.BlockPos;
import net.minecraft.world.EnumSkyBlock;

public final class LightLevelHud extends TextHud {
    public LightLevelHud() {
        super("light", "Light Level", "Block and sky light where you stand", false, 0.0f, 0.65f);
    }

    @Override
    protected String text(boolean editing) {
        if (mc.theWorld == null || mc.thePlayer == null) {
            return editing ? "Light 15 (sky 15)" : null;
        }
        BlockPos pos = new BlockPos(mc.thePlayer.posX, mc.thePlayer.getEntityBoundingBox().minY, mc.thePlayer.posZ);
        return "Light " + mc.theWorld.getLightFor(EnumSkyBlock.BLOCK, pos) + " (sky "
                + mc.theWorld.getLightFor(EnumSkyBlock.SKY, pos) + ")";
    }
}
