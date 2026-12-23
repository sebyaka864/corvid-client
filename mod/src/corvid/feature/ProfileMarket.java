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
        /** SHA-256 (hex) of the secret key kept by whoever shared it, needed to delete it; null for older shares. */
        public String owner;
        /** Whether you can delete it, worked out once: the page asks on every frame. */
        Boolean yours;
        /** The key of the share this one takes the place of; null for a first share. */
        String key;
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
                boolean kept = false;
                try {
                    for (JsonElement e : new JsonParser().parse(get(MARKET + "index.json")).getAsJsonArray()) {
                        Entry entry = entry(e.getAsJsonObject(), null);
                        if (entry != null) {
                            all.put(entry.author.toLowerCase() + "/" + entry.name.toLowerCase(), entry);
                        }
                    }
                    kept = true;
                    show(all);
                } catch (Exception e) {
                    System.out.println("[corvid] marketplace index: " + e);
                }
                String recent;
                try {
                    recent = recent();
                } catch (java.io.IOException e) {
                    // ntfy.sh goes quiet now and then: the kept profiles still show.
                    if (!kept) {
                        throw e;
                    }
                    System.out.println("[corvid] marketplace, last hours: " + e);
                    status = all.size() + " shared profiles (the newest could not be loaded, try again later)";
                    return;
                }
                for (String line : recent.split("\n")) {
                    String[] delete = deleteMessage(line);
                    if (delete != null) {
                        // In the order posted: a profile deleted and then shared again stays.
                        applyDeletes(all, Collections.singletonList(delete));
                        continue;
                    }
                    Entry entry = fromMessage(line);
                    if (entry != null) {
                        put(all, entry);
                    }
                }
                List<Entry> list = show(all);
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

    private static List<Entry> show(Map<String, Entry> all) {
        List<Entry> list = new ArrayList<Entry>(all.values());
        Collections.sort(list, (a, b) -> Long.compare(b.time, a.time));
        entries = list;
        return list;
    }

    /** The topic's last hours, asked for once more when ntfy does not answer. */
    private static String recent() throws java.io.IOException {
        try {
            return get(topicRead + "/json?poll=1&since=12h");
        } catch (java.net.SocketTimeoutException e) {
            return get(topicRead + "/json?poll=1&since=12h");
        }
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
        Entry e = new Entry(id, name, author, o.get("time").getAsLong(), profile != null && profile.isJsonObject() ? profile.getAsJsonObject() : null);
        String owner = o.has("owner") ? o.get("owner").getAsString() : null;
        e.owner = owner != null && owner.matches("[0-9a-f]{64}") ? owner : null;
        e.key = o.has("key") ? o.get("key").getAsString() : null;
        return e;
    }

    /**
     * Adds a share. One with the same author and name gives way only to a later one that brings its key (as in
     * tools/market.py): anyone can post under any name.
     */
    public static void put(Map<String, Entry> all, Entry e) {
        String at = e.author.toLowerCase() + "/" + e.name.toLowerCase();
        Entry known = all.get(at);
        if (known == null || e.time > known.time && (known.owner == null || e.key != null && known.owner.equals(sha256(e.key)))) {
            all.put(at, e);
        }
    }

    /** A line of ntfy's poll that deletes a shared profile: author, name, key, time; null for anything else. */
    public static String[] deleteMessage(String line) {
        try {
            JsonObject m = new JsonParser().parse(line).getAsJsonObject();
            if (!m.has("message") || !"message".equals(m.get("event").getAsString())) {
                return null;
            }
            JsonObject body = new JsonParser().parse(decode(m.get("message").getAsString())).getAsJsonObject();
            if (!body.has("delete") || !body.has("author")) {
                return null;
            }
            String key = body.has("key") ? body.get("key").getAsString() : "";
            return new String[] {body.get("author").getAsString(), body.get("delete").getAsString(), key, String.valueOf(m.get("time").getAsLong())};
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Takes out the profiles deleted since they were shared. A share that came with an owner goes only with the key whose
     * hash it is; an older one, shared before keys, goes with its author's name, as the share itself was only that.
     */
    public static void applyDeletes(Map<String, Entry> all, List<String[]> deletes) {
        for (String[] d : deletes) {
            String at = d[0].toLowerCase() + "/" + d[1].toLowerCase();
            Entry e = all.get(at);
            if (e != null && e.time <= Long.parseLong(d[3]) && (e.owner == null || e.owner.equals(sha256(d[2])))) {
                all.remove(at);
            }
        }
    }

    public static String sha256(String text) {
        try {
            byte[] hash = java.security.MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder s = new StringBuilder();
            for (byte b : hash) {
                s.append(String.format("%02x", b & 0xFF));
            }
            return s.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** config/corvid-market-keys.json: the last secret keys of each profile you shared, newest last, by lower-case name. */
    private static java.io.File keysFile() {
        return new java.io.File(Minecraft.getMinecraft().mcDataDir, "config/corvid-market-keys.json");
    }

    private static JsonObject keys;

    /** Read once; the marketplace page asks for every row on every frame. */
    private static synchronized JsonObject keys() {
        if (keys == null) {
            try (java.io.Reader in = new InputStreamReader(new java.io.FileInputStream(keysFile()), StandardCharsets.UTF_8)) {
                keys = new JsonParser().parse(in).getAsJsonObject();
            } catch (Exception e) {
                keys = new JsonObject();
            }
        }
        return keys;
    }

    /**
     * The key of yours that the share with this owner asks for, else the newest, or null. More than one is kept: when
     * ntfy does not answer a share, it may or may not have been posted, so either key can be the one that counts.
     */
    static String pick(String kept, String owner) {
        if (kept == null || kept.isEmpty()) {
            return null;
        }
        String[] all = kept.split(" ");
        for (String key : all) {
            if (sha256(key).equals(owner)) {
                return key;
            }
        }
        return all[all.length - 1];
    }

    private static synchronized String kept(String name) {
        JsonElement e = keys().get(name.toLowerCase());
        return e == null ? null : e.getAsString();
    }

    /** Adds a key, keeping the 4 newest; null forgets them all. */
    private static synchronized void keepKey(String name, String key) {
        JsonObject all = keys();
        if (key != null && kept(name) != null) {
            String[] keys = (kept(name) + " " + key).split(" ");
            key = String.join(" ", java.util.Arrays.copyOfRange(keys, Math.max(0, keys.length - 4), keys.length));
        }
        if (key == null) {
            all.remove(name.toLowerCase());
        } else {
            all.addProperty(name.toLowerCase(), key);
        }
        java.io.File temp = new java.io.File(keysFile().getPath() + ".tmp");
        try (java.io.Writer out = new java.io.OutputStreamWriter(new java.io.FileOutputStream(temp), StandardCharsets.UTF_8)) {
            out.write(all.toString());
        } catch (java.io.IOException e) {
            System.out.println("[corvid] marketplace keys: " + e);
            return;
        }
        Config.replace(temp, keysFile());
    }

    /** Whether you can delete it: you shared it, and it is an older share or you have its key. */
    public static boolean yours(Entry e) {
        if (!e.author.equalsIgnoreCase(Minecraft.getMinecraft().getSession().getUsername())) {
            return false;
        }
        if (e.yours == null) {
            String key = pick(kept(e.name), e.owner);
            e.yours = e.owner == null || key != null && e.owner.equals(sha256(key));
        }
        return e.yours;
    }

    /** Deletes one of your shared profiles: a delete message on the topic, which the market workflow applies for good. */
    public static void delete(Entry entry, java.util.function.Consumer<String> done) {
        String saved = pick(kept(entry.name), entry.owner);
        JsonObject o = new JsonObject();
        o.addProperty("v", 1);
        o.addProperty("delete", entry.name);
        o.addProperty("author", Minecraft.getMinecraft().getSession().getUsername());
        o.addProperty("key", saved == null ? "" : saved);
        Thread t = new Thread(() -> {
            String result;
            try {
                HttpURLConnection c = open(TOPIC);
                c.setRequestMethod("POST");
                c.setDoOutput(true);
                try (OutputStream out = c.getOutputStream()) {
                    out.write(o.toString().getBytes(StandardCharsets.UTF_8));
                }
                boolean ok = c.getResponseCode() == 200;
                if (ok) {
                    keepKey(entry.name, null);
                    List<Entry> left = new ArrayList<Entry>(entries);
                    left.remove(entry);
                    entries = left;
                }
                result = ok ? "Deleted " + entry.name + " from the marketplace" : "Could not delete " + entry.name + " (" + c.getResponseCode() + ")";
            } catch (Exception e) {
                result = "Could not delete " + entry.name + ": " + e.getMessage();
            }
            String r = result;
            Minecraft.getMinecraft().addScheduledTask(() -> done.accept(r));
        }, "Corvid marketplace delete");
        t.setDaemon(true);
        t.start();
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
                for (int i = 2; Config.profiles().stream().anyMatch(name::equalsIgnoreCase); i++) {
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
        return body(name, profile, null);
    }

    static String body(String name, JsonObject profile, String key) {
        JsonObject o = new JsonObject();
        o.addProperty("v", 1);
        o.addProperty("name", name);
        o.addProperty("author", Minecraft.getMinecraft().getSession().getUsername());
        if (key != null) {
            o.addProperty("owner", sha256(key));
            String owner = null;
            for (Entry e : entries) {
                if (e.name.equalsIgnoreCase(name) && e.author.equalsIgnoreCase(Minecraft.getMinecraft().getSession().getUsername())) {
                    owner = e.owner;
                }
            }
            String last = pick(kept(name), owner);
            if (last != null) {
                // Shared before: its key shows this one may take its place.
                o.addProperty("key", last);
            }
        }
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

    /** Self-test: with two keys kept, the one the owner names is picked, else the newest. */
    public static boolean pickCheck() {
        return "a".equals(pick("a b", sha256("a"))) && "b".equals(pick("a b", sha256("b"))) && "b".equals(pick("a b", null))
                && "a".equals(pick("a", sha256("x"))) && pick(null, null) == null;
    }

    /** Self-test: where the last hours are read from; an address that never answers stands in for ntfy being down. */
    public static String topicRead = TOPIC;

    public static void share(String name, java.util.function.Consumer<String> done) {
        JsonObject profile = Config.shareable(name);
        byte[] secret = new byte[16];
        new java.security.SecureRandom().nextBytes(secret);
        StringBuilder hex = new StringBuilder();
        for (byte b : secret) {
            hex.append(String.format("%02x", b & 0xFF));
        }
        String key = hex.toString();
        if (profile == null) {
            done.accept("Could not read " + name);
            return;
        }
        String body = body(name, profile, key), left = "";
        if (body == null && profile.has("crosshair") && profile.getAsJsonObject("crosshair").has("settings")) {
            com.google.gson.JsonObject crosshair = profile.getAsJsonObject("crosshair").getAsJsonObject("settings");
            if (crosshair.remove("drawing") != null | crosshair.remove(Crosshair.PRESET_PICTURE) != null) {
                body = body(name, profile, key);
                left = " without its crosshair's picture, which is too big";
            }
        }
        if (body == null) {
            done.accept(name + " is too big to share");
            return;
        }
        String sent = body, without = left;
        Thread t = new Thread(() -> {
            String result;
            keepKey(name, key);
            try {
                HttpURLConnection c = open(TOPIC);
                c.setRequestMethod("POST");
                c.setDoOutput(true);
                try (OutputStream out = c.getOutputStream()) {
                    out.write(sent.getBytes(StandardCharsets.UTF_8));
                }
                boolean ok = c.getResponseCode() == 200;
                result = ok ? "Shared " + name + " on the marketplace" + without : "Could not share " + name + " (" + c.getResponseCode() + ")";
            } catch (java.net.SocketTimeoutException e) {
                result = "No answer: " + name + " may not have been shared, check the list";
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
