package corvid.feature;

import java.util.IdentityHashMap;
import java.util.UUID;

import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.client.network.NetworkPlayerInfo;

/**
 * AbstractClientPlayer.isSpectator looks the player up in the tab list on every call, several times per player per
 * frame. Servers fill the tab list with made-up UUIDs that share hash codes, so that map's lookups walk trees of
 * colliding entries (a fiftieth of a lobby frame). Here a player's entry is kept by its UUID object until the tab list
 * changes: entries are only added or removed by the player list packet (handlePlayerListItem calls changed() first), and
 * a game mode change updates the entry kept, so the answer is the same. See corvid.core.ScreenTransformer#playerInfos.
 */
public final class PlayerInfos {
    private static final Object NONE = new Object();
    private static final IdentityHashMap<UUID, Object> KEPT = new IdentityHashMap<UUID, Object>();
    private static volatile int version;
    private static int keptVersion = -1;
    private static NetHandlerPlayClient keptHandler;
    public static long hits, misses;

    private PlayerInfos() {
    }

    public static void changed() {
        version++;
    }

    /** NetHandlerPlayClient.getPlayerInfo(uuid), on the game's thread. */
    public static NetworkPlayerInfo get(NetHandlerPlayClient handler, UUID uuid) {
        if (handler == null || uuid == null || !net.minecraft.client.Minecraft.getMinecraft().isCallingFromMinecraftThread()) {
            return handler.getPlayerInfo(uuid);
        }
        int now = version;
        if (now != keptVersion || handler != keptHandler || KEPT.size() > 4096) {
            KEPT.clear();
            keptVersion = now;
            keptHandler = handler;
        }
        Object kept = KEPT.get(uuid);
        if (kept != null) {
            hits++;
            return kept == NONE ? null : (NetworkPlayerInfo) kept;
        }
        misses++;
        NetworkPlayerInfo info = handler.getPlayerInfo(uuid);
        KEPT.put(uuid, info == null ? NONE : info);
        return info;
    }
}
