package corvid.hud;

import corvid.TextHud;
import net.minecraft.client.multiplayer.ServerData;

public final class ServerHud extends TextHud {
    public ServerHud() {
        super("server", "Server Address", "The server you are on", false, 1.0f, 0.055f);
    }

    @Override
    protected String text(boolean editing) {
        ServerData server = mc.getCurrentServerData();
        if (server == null || mc.isSingleplayer()) {
            return editing ? "play.example.net" : null;
        }
        return server.serverIP;
    }
}
