package corvid.feature;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import com.mojang.authlib.GameProfile;

import corvid.Modules;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.server.management.ServerConfigurationManager;
import net.minecraft.world.WorldSettings;

/**
 * The host's say over a world opened to friends: who may join (only friends and the players you invited, unless turned
 * off), and for each player their game mode, operator rights (commands) and a kick. All of it runs on the world's own
 * server thread.
 */
public final class WorldHost {
    /** Players invited to your world this session, lower case. */
    static final Set<String> invited = ConcurrentHashMap.newKeySet();
    private static final WorldSettings.GameType[] MODES = {WorldSettings.GameType.SURVIVAL, WorldSettings.GameType.CREATIVE,
        WorldSettings.GameType.ADVENTURE, WorldSettings.GameType.SPECTATOR};
    /** Cracked friends let in over P2P whose join is still to come: lower-case name to when the wait ends. */
    private static final java.util.Map<String, Long> offlineGuests = new ConcurrentHashMap<String, Long>();
    private static final long OFFLINE_WAIT_MS = 120_000;
    /** The world was put in offline mode by us (for a cracked friend), not by its own settings. */
    private static volatile boolean madeOffline;
    /** Self-test: players turned away. */
    public static int turnedAway;

    private WorldHost() {
    }

    /** Your world when it is open to others, else null. */
    public static IntegratedServer server() {
        IntegratedServer s = Minecraft.getMinecraft().getIntegratedServer();
        return s != null && s.getPublic() ? s : null;
    }

    /** True when `name` may join: the host, a friend, or someone you invited; anyone when the setting is off. */
    static boolean allowed(String name) {
        FriendInvites m = Modules.friendInvites;
        if (!m.enabled() || !m.onlyFriends.on() || name.equalsIgnoreCase(Minecraft.getMinecraft().getSession().getUsername())
                || invited.contains(name.toLowerCase())) {
            return true;
        }
        for (String f : m.friends().keySet()) {
            if (f.equalsIgnoreCase(name)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Mojang cannot vouch for a cracked friend, so the world goes offline just for their join: until then only that name,
     * coming through the P2P tunnel (loopback), gets in; once they are in, or the wait ends, Mojang checks everyone again.
     */
    static void offlineFor(IntegratedServer server, String friend) {
        offlineGuests.put(friend.toLowerCase(), System.currentTimeMillis() + OFFLINE_WAIT_MS);
        server.addScheduledTask(() -> {
            if (server.isServerInOnlineMode()) {
                madeOffline = true;
                server.setOnlineMode(false);
            }
        });
        Thread t = new Thread(() -> {
            try {
                Thread.sleep(OFFLINE_WAIT_MS + 1000);
            } catch (InterruptedException e) {
                return;
            }
            server.addScheduledTask(() -> backOnline(server));
        }, "Corvid world offline wait");
        t.setDaemon(true);
        t.start();
    }

    private static void backOnline(IntegratedServer server) {
        long now = System.currentTimeMillis();
        offlineGuests.values().removeIf(until -> until < now);
        if (madeOffline && offlineGuests.isEmpty()) {
            madeOffline = false;
            server.setOnlineMode(true);
        }
    }

    private static boolean throughTunnel(EntityPlayerMP p) {
        java.net.SocketAddress a = p.playerNetServerHandler.netManager.getRemoteAddress();
        return a instanceof java.net.InetSocketAddress && ((java.net.InetSocketAddress) a).getAddress() != null
                && ((java.net.InetSocketAddress) a).getAddress().isLoopbackAddress();
    }

    /** A player has just joined your world (server thread): turned away unless allowed. */
    public static void joined(Object player) {
        if (!(player instanceof EntityPlayerMP) || server() == null) {
            return;
        }
        EntityPlayerMP p = (EntityPlayerMP) player;
        String name = p.getName();
        GameProfile host = Minecraft.getMinecraft().getSession().getProfile();
        boolean hostName = name.equalsIgnoreCase(host.getName());
        String refused = null;
        if (hostName && host.getId() != null && !host.getId().equals(p.getUniqueID())) {
            refused = "That name is the host's";
        } else if (madeOffline && !hostName) {
            Long until = offlineGuests.remove(name.toLowerCase());
            if (until == null || until < System.currentTimeMillis() || !throughTunnel(p)) {
                refused = "This world lets in only the friend it is waiting for; try again in a moment";
            } else {
                backOnline(server());
            }
        }
        if (refused != null) {
            turnedAway++;
            p.playerNetServerHandler.kickPlayerFromServer(refused);
            Minecraft.getMinecraft().addScheduledTask(() -> FriendInvites.status(name + " tried to join and was turned away"));
            return;
        }
        if (!allowed(name)) {
            turnedAway++;
            p.playerNetServerHandler.kickPlayerFromServer("This world is open to the host's friends only");
            Minecraft.getMinecraft().addScheduledTask(() -> {
                FriendInvites.status(name + " tried to join and was turned away");
                Modules.friendInvites.notify("Turned away", name + " is not your friend", 6000);
            });
        } else if (!name.equalsIgnoreCase(Minecraft.getMinecraft().getSession().getUsername())) {
            Minecraft.getMinecraft().addScheduledTask(() -> Modules.friendInvites.notify("Your world", name + " joined", 5000));
        }
    }

    /** Everyone in your world but you. */
    public static List<EntityPlayerMP> guests() {
        List<EntityPlayerMP> list = new ArrayList<EntityPlayerMP>();
        IntegratedServer s = server();
        if (s == null) {
            return list;
        }
        String host = Minecraft.getMinecraft().getSession().getUsername();
        for (EntityPlayerMP p : new ArrayList<EntityPlayerMP>(s.getConfigurationManager().getPlayerList())) {
            if (!p.getName().equalsIgnoreCase(host)) {
                list.add(p);
            }
        }
        return list;
    }

    public static boolean op(EntityPlayerMP p) {
        IntegratedServer s = server();
        return s != null && s.getConfigurationManager().canSendCommands(p.getGameProfile());
    }

    /** Next game mode: survival, creative, adventure, spectator. */
    public static void cycleMode(EntityPlayerMP p) {
        IntegratedServer s = server();
        if (s == null) {
            return;
        }
        s.addScheduledTask(() -> {
            WorldSettings.GameType now = p.theItemInWorldManager.getGameType();
            int i = 0;
            while (i < MODES.length && MODES[i] != now) {
                i++;
            }
            WorldSettings.GameType next = MODES[(i + 1) % MODES.length];
            p.setGameType(next);
        });
    }

    public static void toggleOp(EntityPlayerMP p) {
        IntegratedServer s = server();
        if (s == null) {
            return;
        }
        s.addScheduledTask(() -> {
            ServerConfigurationManager list = s.getConfigurationManager();
            GameProfile profile = p.getGameProfile();
            if (list.canSendCommands(profile)) {
                list.removeOp(profile);
            } else {
                list.addOp(profile);
            }
        });
    }

    public static void kick(EntityPlayerMP p) {
        IntegratedServer s = server();
        if (s != null) {
            invited.remove(p.getName().toLowerCase());
            s.addScheduledTask(() -> p.playerNetServerHandler.kickPlayerFromServer("Kicked by the host"));
        }
    }

    public static String mode(EntityPlayerMP p) {
        String n = p.theItemInWorldManager.getGameType().getName();
        return n.isEmpty() ? "Survival" : Character.toUpperCase(n.charAt(0)) + n.substring(1);
    }
}
