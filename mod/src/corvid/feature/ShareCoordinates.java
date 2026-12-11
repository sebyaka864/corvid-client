package corvid.feature;

import corvid.Module;
import net.minecraft.client.gui.GuiChat;

/** The Share Coordinates key opens chat with your position typed in, ready to send. */
public final class ShareCoordinates extends Module {
    public ShareCoordinates() {
        super("sharecoords", "Share Coordinates", "A key (Controls, Corvid) types your coordinates into chat", true);
        category = "Chat";
    }

    public void press() {
        if (mc.thePlayer != null && mc.currentScreen == null) {
            mc.displayGuiScreen(new GuiChat(String.format("X: %d, Y: %d, Z: %d", (int) Math.floor(mc.thePlayer.posX),
                    (int) Math.floor(mc.thePlayer.posY), (int) Math.floor(mc.thePlayer.posZ))));
        }
    }
}
