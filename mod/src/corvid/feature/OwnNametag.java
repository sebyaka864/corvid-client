package corvid.feature;

import corvid.Labels;
import corvid.Module;

/** Your own name above your head in third person, as others see it. */
public final class OwnNametag extends Module {
    public OwnNametag() {
        super("ownnametag", "Own Nametag", "See your name above your head in third person", false);
        category = "Visual";
    }

    public void render(float partialTicks) {
        if (mc.gameSettings.thirdPersonView == 0 || mc.thePlayer.isInvisible() || mc.gameSettings.hideGUI) {
            return;
        }
        double x = mc.thePlayer.lastTickPosX + (mc.thePlayer.posX - mc.thePlayer.lastTickPosX) * partialTicks;
        double y = mc.thePlayer.lastTickPosY + (mc.thePlayer.posY - mc.thePlayer.lastTickPosY) * partialTicks
                + mc.thePlayer.height + (mc.thePlayer.isSneaking() ? 0.25 : 0.5);
        double z = mc.thePlayer.lastTickPosZ + (mc.thePlayer.posZ - mc.thePlayer.lastTickPosZ) * partialTicks;
        Labels.draw(mc.thePlayer.getDisplayName().getFormattedText(), x, y, z, 0xFFFFFFFF, false, false);
    }
}
