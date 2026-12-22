package corvid.feature;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * Ranks players were given (dev, tester, legend, vip), only a word by the name. The market workflow (tools/ranks.py)
 * keeps the ones signed by the owner or a developer in ranks.json on the market branch.
 */
public final class Ranks {
    private static final long REFRESH_MS = 10 * 60_000L;
    private static final int MAX = 2 << 20;
    private static volatile Map<UUID, String> ranks = Collections.emptyMap();
    private static long fetched;

    private Ranks() {
    }

    static void tick() {
        long now = System.currentTimeMillis();
        if (now - fetched > REFRESH_MS) {
            fetched = now;
            SharedCapes.start(() -> {
                try {
                    String text = new String(SharedCapes.get(ProfileMarket.MARKET + "ranks.json", MAX), StandardCharsets.UTF_8);
                    // {} is what a missing file reads as.
                    ranks = text.equals("{}") ? Collections.<UUID, String>emptyMap() : read(text);
                } catch (Exception e) {
                    System.out.println("[corvid] ranks: " + e);
                }
            });
        }
    }

    /** By Mojang's UUID and by the one offline servers give the name. */
    private static Map<UUID, String> read(String text) {
        Map<UUID, String> out = new HashMap<UUID, String>();
        for (JsonElement e : new JsonParser().parse(text).getAsJsonArray()) {
            JsonObject o = e.getAsJsonObject();
            String rank = o.get("rank").getAsString();
            if (color(rank) == 0) {
                continue;
            }
            out.put(CorvidUsers.offline(o.get("name").getAsString()), rank);
            String id = o.has("uuid") ? o.get("uuid").getAsString() : "";
            if (id.matches("[0-9a-f]{32}")) {
                out.put(new UUID(Long.parseUnsignedLong(id.substring(0, 16), 16), Long.parseUnsignedLong(id.substring(16), 16)), rank);
            }
        }
        return out;
    }

    /** The player's rank, or null. */
    static String of(UUID id) {
        return ranks.get(id);
    }

    /** The word's colour; 0 for a rank this version does not know. */
    static int color(String rank) {
        switch (rank) {
            case "dev":
                return 0xFFFFAA00;
            case "tester":
                return 0xFF55FFFF;
            case "legend":
                return 0xFFFF55FF;
            case "vip":
                return 0xFF55FF55;
            default:
                return 0;
        }
    }

    /** The same colour as Minecraft's formatting code. */
    static String code(String rank) {
        return rank.equals("dev") ? "\u00a76" : rank.equals("tester") ? "\u00a7b" : rank.equals("legend") ? "\u00a7d" : "\u00a7a";
    }

    /** Self-test: the ranks of a ranks.json text instead of the market branch's. */
    public static void offer(String text) {
        fetched = System.currentTimeMillis();
        ranks = read(text);
    }
}
