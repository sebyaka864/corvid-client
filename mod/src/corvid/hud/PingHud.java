package corvid.hud;

import corvid.TextHud;
import net.minecraft.client.network.NetworkPlayerInfo;

public final class PingHud extends TextHud {
    public PingHud() {
        super("ping", "Ping", "Latency to the server, as the player list shows it", true, 0.0f, 0.11f);
    }

    @Override
    protected String text(boolean editing) {
        if (mc.isSingleplayer() || mc.getNetHandler() == null || mc.thePlayer == null) {
            return editing ? "42 ms" : null;
        }
        NetworkPlayerInfo info = mc.getNetHandler().getPlayerInfo(mc.thePlayer.getUniqueID());
        return info == null ? (editing ? "42 ms" : null) : info.getResponseTime() + " ms";
    }
}
