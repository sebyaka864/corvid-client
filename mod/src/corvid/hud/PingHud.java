package corvid.hud;

import java.util.ArrayList;
import java.util.List;

import corvid.Setting;
import corvid.TextHud;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.client.network.OldServerPinger;

public final class PingHud extends TextHud {
    private final Setting prefix = add(Setting.bool("prefix", "Prefix (Ping: )", false));
    private final Setting colonColor = add(Setting.color("coloncolor", "Colon color", 0).showIf(() -> prefix.on()));
    private final Setting serverPing = add(Setting.bool("serverping", "Use server ping instead of calculating", true));
    private final OldServerPinger pinger = new OldServerPinger();
    private volatile long measured = -1;
    private long askedAt;
    private volatile String askedFor;

    public PingHud() {
        super("ping", "Ping", "Latency to the server, as the player list shows it", true, 0.0f, 0.11f);
    }

    @Override
    protected String[] layout() {
        return new String[] {"prefix", "rounded", "radius", "coloncolor", "background", "bgcolor", "border", "bordercolor", "brackets",
            "bracketcolor", "textcolor", "textshadow", "serverping", "borderwidth", "textsize"};
    }

    /** Calculating: the server list's ping, every 5 seconds, measured by a connection of its own. */
    @Override
    public void tick() {
        pinger.pingPendingNetworks();
        ServerData server = mc.getCurrentServerData();
        if (server != null && !server.serverIP.equals(askedFor)) {
            askedFor = server.serverIP;
            measured = -1;
            askedAt = 0;
        }
        if (serverPing.on() || server == null || mc.isSingleplayer() || System.currentTimeMillis() - askedAt < 5000) {
            return;
        }
        askedAt = System.currentTimeMillis();
        final ServerData copy = new ServerData(server.serverName, server.serverIP, false);
        Thread thread = new Thread(() -> {
            try {
                pinger.ping(copy);
                long started = System.currentTimeMillis();
                while (copy.pingToServer <= 0 && System.currentTimeMillis() - started < 5000) {
                    Thread.sleep(50);
                }
                if (copy.serverIP.equals(askedFor)) {
                    measured = copy.pingToServer > 0 ? copy.pingToServer : -1;
                }
            } catch (Exception e) {
                measured = -1;
            }
        }, "Corvid ping");
        thread.setDaemon(true);
        thread.start();
    }

    private long ping() {
        if (!serverPing.on()) {
            return measured;
        }
        NetworkPlayerInfo info = mc.getNetHandler().getPlayerInfo(mc.thePlayer.getUniqueID());
        return info == null ? -1 : info.getResponseTime();
    }

    @Override
    protected String text(boolean editing) {
        long ping = mc.isSingleplayer() || mc.getNetHandler() == null || mc.thePlayer == null ? -1 : ping();
        if (ping < 0 && !editing) {
            return null;
        }
        return (prefix.on() ? "Ping: " : "") + (ping < 0 ? 42 : ping) + " ms";
    }

    @Override
    protected List<Part> parts(boolean editing) {
        List<Part> parts = new ArrayList<Part>();
        String text = text(editing);
        if (text == null) {
            return parts;
        }
        if (prefix.on()) {
            parts.add(new Part("Ping", textColor()));
            parts.add(new Part(":", colonColor.color()));
            parts.add(new Part(text.substring(5), textColor()));
        } else {
            parts.add(new Part(text, textColor()));
        }
        return parts;
    }
}
