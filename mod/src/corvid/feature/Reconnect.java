package corvid.feature;

import java.util.List;

import corvid.Module;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiDisconnected;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiMultiplayer;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.multiplayer.GuiConnecting;
import net.minecraft.client.multiplayer.ServerData;

/** A Reconnect button when a server disconnects you; you still press it yourself. */
public final class Reconnect extends Module {
    private static final int ID = 0x6d1891;
    private ServerData last;

    public Reconnect() {
        super("reconnect", "Reconnect", "A Reconnect button on the disconnected screen", true);
        category = "Utility";
    }

    public void remember() {
        if (mc.getCurrentServerData() != null) {
            last = mc.getCurrentServerData();
        }
    }

    public void init(GuiScreen screen, List<GuiButton> buttons) {
        if (!(screen instanceof GuiDisconnected) || last == null) {
            return;
        }
        int y = screen.height / 2 + 40;
        for (GuiButton b : buttons) {
            y = Math.max(y, b.yPosition + 24);
        }
        buttons.add(new GuiButton(ID, screen.width / 2 - 100, Math.min(y, screen.height - 24),
                "Reconnect to " + last.serverName));
    }

    public boolean clicked(GuiScreen screen, GuiButton button) {
        if (!(screen instanceof GuiDisconnected) || button.id != ID || last == null) {
            return false;
        }
        mc.displayGuiScreen(new GuiConnecting(new GuiMultiplayer(new GuiMainMenu()), mc, last));
        return true;
    }
}
