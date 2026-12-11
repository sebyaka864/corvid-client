package corvid.hud;

import java.util.ArrayList;
import java.util.List;

import corvid.LinesHud;
import corvid.Setting;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MathHelper;

public final class CoordinatesHud extends LinesHud {
    private static final String[] FACING = {"South +Z", "West -X", "North -Z", "East +X"};
    private final Setting direction = add(Setting.bool("direction", "Direction", true));
    private final Setting biome = add(Setting.bool("biome", "Biome", false));

    public CoordinatesHud() {
        super("coords", "Coordinates", "Position, direction and biome", true, 0.0f, 0.20f);
    }

    @Override
    protected List<String> lines(boolean editing) {
        List<String> lines = new ArrayList<String>();
        if (mc.thePlayer == null || mc.theWorld == null) {
            if (editing) {
                lines.add("X: 120");
                lines.add("Y: 64");
                lines.add("Z: -48");
                if (direction.on()) {
                    lines.add("North -Z");
                }
            }
            return lines;
        }
        lines.add("X: " + MathHelper.floor_double(mc.thePlayer.posX));
        lines.add("Y: " + MathHelper.floor_double(mc.thePlayer.getEntityBoundingBox().minY));
        lines.add("Z: " + MathHelper.floor_double(mc.thePlayer.posZ));
        if (direction.on()) {
            lines.add(FACING[MathHelper.floor_double(mc.thePlayer.rotationYaw * 4.0F / 360.0F + 0.5D) & 3]);
        }
        if (biome.on()) {
            BlockPos pos = new BlockPos(mc.thePlayer.posX, mc.thePlayer.posY, mc.thePlayer.posZ);
            lines.add(mc.theWorld.getBiomeGenForCoords(pos).biomeName);
        }
        return lines;
    }
}
