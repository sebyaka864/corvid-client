package corvid.feature;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import corvid.Config;
import net.minecraft.client.Minecraft;

/**
 * The profile marketplace. Sharing posts the profile (only what differs from how Corvid starts, see Config.shareable)
 * to an ntfy topic; a GitHub workflow (tools/market.py) keeps every valid one for good on the repository's market
 * branch, whose index everyone reads. Profiles shared in the last hours come straight from the topic, so yours shows
 * at once. Everything read is checked again by Config.filtered before it is saved.
 */
public final class ProfileMarket {
    static final String TOPIC = "https://ntfy.sh/corvid-profiles-v1";
    static final String MARKET = "https://raw.githubusercontent.com/sebyaka864/corvid-client/market/";
    /** ntfy keeps a message body up to 4096 bytes. */
    private static final int LIMIT = 4000;

    /** A shared profile: its id (ntfy's), name, who shared it, when (seconds), and the profile if it came with it. */
    public static final class Entry {
        public final String id, name, author;
        public final long time;
        /** From the market branch, whose posts are checked against the author's account; ntfy posts can name anyone. */
        public boolean verified;
        public JsonObject profile;

        Entry(String id, String name, String author, long time, JsonObject profile) {
            this.id = id;
            this.name = name;
            this.author = author;
            this.time = time;
            this.profile = profile;
        }
    }

    public static volatile List<Entry> entries = Collections.emptyList();
    public static volatile String status = "";
    private static volatile boolean busy;

    private ProfileMarket() {
    }

    /** Reads the market in the background; entries and status change when it is done. */
    public static void refresh() {
        if (busy) {
            return;
        }
        busy = true;
        status = "Loading the marketplace...";
        Thread t = new Thread(() -> {
            try {
                Map<String, Entry> all = new LinkedHashMap<String, Entry>();
                try {
                    for (JsonElement e : new JsonParser().parse(get(MARKET + "index.json")).getAsJsonArray()) {
                        Entry entry = entry(e.getAsJsonObject(), null);
                        if (entry != null) {
                            entry.verified = true;
                            all.put(entry.author.toLowerCase() + "/" + entry.name.toLowerCase(), entry);
                        }
                    }
                } catch (Exception e) {
                    System.out.println("[corvid] marketplace index: " + e);
                }
                for (String line : get(TOPIC + "/json?poll=1&since=12h").split("\n")) {
                    Entry entry = fromMessage(line);
                    Entry known = entry == null ? null : all.get(entry.author.toLowerCase() + "/" + entry.name.toLowerCase());
                    if (entry != null && (known == null || !known.verified)) {
                        all.put(entry.author.toLowerCase() + "/" + entry.name.toLowerCase(), entry);
                    }
                }
                List<Entry> list = new ArrayList<Entry>(all.values());
                Collections.sort(list, (a, b) -> Long.compare(b.time, a.time));
                entries = list;
                status = list.isEmpty() ? "Nobody has shared a profile yet: be the first (Share on a profile)." : list.size() + " shared profiles";
            } catch (Exception e) {
                status = "Could not reach the marketplace: " + e.getMessage();
            } finally {
                busy = false;
            }
        }, "Corvid marketplace");
        t.setDaemon(true);
        t.start();
    }

    /** A line of ntfy's poll: a shared profile, or null when it is anything else or not valid. */
    public static Entry fromMessage(String line) {
        try {
            if (line.trim().isEmpty()) {
                return null;
            }
            JsonObject m = new JsonParser().parse(line).getAsJsonObject();
            if (!m.has("message") || !"message".equals(m.get("event").getAsString())) {
                return null;
            }
            JsonObject body = new JsonParser().parse(decode(m.get("message").getAsString())).getAsJsonObject();
            body.addProperty("id", m.get("id").getAsString());
            body.addProperty("time", m.get("time").getAsLong());
            return entry(body, body.get("profile"));
        } catch (Exception e) {
            return null;
        }
    }

    private static Entry entry(JsonObject o, JsonElement profile) {
        String id = o.get("id").getAsString(), name = Config.profileName(o.get("name").getAsString()), author = o.get("author").getAsString();
        if (!id.matches("[A-Za-z0-9]{1,24}") || name == null || !author.matches("[A-Za-z0-9_]{1,16}")) {
            return null;
        }
        return new Entry(id, name, author, o.get("time").getAsLong(), profile != null && profile.isJsonObject() ? profile.getAsJsonObject() : null);
    }

    /** Saves a shared profile under its name (with " 2" and so on if you have one by that name) and loads it. */
    public static void get(Entry entry, java.util.function.Consumer<String> done) {
        Thread t = new Thread(() -> {
            try {
                JsonObject profile = entry.profile;
                if (profile == null) {
                    profile = new JsonParser().parse(get(MARKET + "profiles/" + entry.id + ".json")).getAsJsonObject();
                    entry.profile = profile;
                }
                String name = entry.name;
                for (int i = 2; Config.profiles().contains(name); i++) {
                    name = Config.profileName(entry.name.substring(0, Math.min(entry.name.length(), 28)) + " " + i);
                }
                String saved = name;
                JsonObject p = profile;
                Minecraft.getMinecraft().addScheduledTask(() -> done.accept(Config.saveShared(saved, p) ? "Got " + saved + " by " + entry.author
                        : "Could not save " + entry.name));
            } catch (Exception e) {
                Minecraft.getMinecraft().addScheduledTask(() -> done.accept("Could not get " + entry.name + ": " + e.getMessage()));
            }
        }, "Corvid marketplace get");
        t.setDaemon(true);
        t.start();
    }

    /** The body shared for one of your profiles: name, you, and the profile (gzipped when long). Null when too big. */
    public static String body(String name, JsonObject profile) {
        JsonObject o = new JsonObject();
        o.addProperty("v", 1);
        o.addProperty("name", name);
        o.addProperty("author", Minecraft.getMinecraft().getSession().getUsername());
        o.add("profile", profile);
        String text = o.toString();
        if (text.length() > LIMIT) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (OutputStream gz = new GZIPOutputStream(bytes)) {
                gz.write(text.getBytes(StandardCharsets.UTF_8));
            } catch (java.io.IOException e) {
                return null;
            }
            text = "gz:" + Base64.getEncoder().encodeToString(bytes.toByteArray());
        }
        return text.length() > LIMIT ? null : text;
    }

    static String decode(String body) throws java.io.IOException {
        if (!body.startsWith("gz:")) {
            return body;
        }
        byte[] zipped = Base64.getDecoder().decode(body.substring(3));
        try (InputStream in = new GZIPInputStream(new ByteArrayInputStream(zipped))) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            for (int n; (n = in.read(buf)) > 0;) {
                out.write(buf, 0, n);
                if (out.size() > 64 * 1024) {
                    throw new java.io.IOException("too big");
                }
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    /** Shares one of your saved profiles. */
    public static void share(String name, java.util.function.Consumer<String> done) {
        JsonObject profile = Config.shareable(name);
        String body = profile == null ? null : body(name, profile);
        if (profile == null) {
            done.accept("Could not read " + name);
            return;
        }
        if (body == null) {
            done.accept(name + " is too big to share");
            return;
        }
        Thread t = new Thread(() -> {
            String result;
            try {
                HttpURLConnection c = open(TOPIC);
                c.setRequestMethod("POST");
                c.setDoOutput(true);
                try (OutputStream out = c.getOutputStream()) {
                    out.write(body.getBytes(StandardCharsets.UTF_8));
                }
                result = c.getResponseCode() == 200 ? "Shared " + name + " on the marketplace" : "Could not share " + name + " (" + c.getResponseCode() + ")";
            } catch (Exception e) {
                result = "Could not share " + name + ": " + e.getMessage();
            }
            String r = result;
            Minecraft.getMinecraft().addScheduledTask(() -> {
                done.accept(r);
                refresh();
            });
        }, "Corvid marketplace share");
        t.setDaemon(true);
        t.start();
    }

    private static String get(String url) throws java.io.IOException {
        HttpURLConnection c = open(url);
        if (c.getResponseCode() != 200) {
            throw new java.io.IOException("HTTP " + c.getResponseCode());
        }
        StringBuilder s = new StringBuilder();
        try (InputStreamReader in = new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8)) {
            char[] buf = new char[8192];
            for (int n; (n = in.read(buf)) > 0;) {
                s.append(buf, 0, n);
                if (s.length() > 4 * 1024 * 1024) {
                    throw new java.io.IOException("too big");
                }
            }
        }
        return s.toString();
    }

    private static HttpURLConnection open(String url) throws java.io.IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10_000);
        c.setReadTimeout(15_000);
        c.setRequestProperty("User-Agent", "Corvid");
        return c;
    }
}
