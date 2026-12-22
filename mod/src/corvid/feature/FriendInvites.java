package corvid.feature;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import corvid.Module;
import corvid.Modules;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.multiplayer.GuiConnecting;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.server.integrated.IntegratedServer;

/**
 * Friends and world invites, without a Corvid server. Each player has a secret friend code; its ntfy.sh topic is their
 * inbox, so only people who know the code can write to it or read it. That is every friend of yours, so what friends send each
 * other is sealed for the one it is meant for ("x1", see tell), and removing or blocking someone gives you a new code,
 * which the other friends get. Friends are kept as name:code, their public keys as name:key. Invite sends the
 * server you are on, or opens your singleplayer world and lets the friend in through P2p (no port forwarding). All of it
 * is shown in the Friends menu and as notices, never in chat. Invites from anyone not in the list are dropped.
 */
public final class FriendInvites extends Module {
    private static final String INBOX = "https://ntfy.sh/corvid-friends-v1-", PRESENCE = "corvid-presence-v1-";
    private static final long PRESENCE_EVERY = 5 * 60_000, ONLINE_FOR = 390_000;
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{1,16}"), CODE = Pattern.compile("[a-z0-9]{16}"),
            ADDRESS = Pattern.compile("[A-Za-z0-9.\\-]{1,80}(:\\d{1,5})?");
    /** The friend code and list live in their own file, so resetting settings or loading a profile keeps them. */
    private java.util.Properties store;
    private final corvid.Setting share = add(corvid.Setting.bool("presence", "Show friends where you play", true));
    public final corvid.Setting byName = add(corvid.Setting.bool("byname", "Friend requests by name", true));
    public final corvid.Setting dnd = add(corvid.Setting.bool("dnd", "Do not disturb", false));
    public final corvid.Setting sound = add(corvid.Setting.bool("sound", "Notification sound", true));
    public final corvid.Setting onlyFriends = add(corvid.Setting.bool("onlyfriends", "Only friends can join your world", true));
    /** Requests by name not answered yet: [name, public key, "1" when Mojang vouched for it]. */
    private static final List<String[]> nameRequests = new ArrayList<String[]>();
    /** Friends seen lately: name to [where, when (Long)]. */
    private static final Map<String, Object[]> seen = new java.util.concurrent.ConcurrentHashMap<String, Object[]>();
    private static Thread worker;
    /** Invites received: [name, address or "p2p"]. */
    private static final List<String[]> invites = new ArrayList<String[]>();
    /** People who added you and are not your friends yet: [name, code]. */
    private static final List<String[]> requests = new ArrayList<String[]>();
    private static String status = "";
    private static long statusAt;
    /** Until then the inbox is read every 1.5 s instead of 8 s: a join is waiting for the host's answer. */
    static volatile long fastUntil;
    private static volatile long roundAt;

    /** True while the friends round reads (with the Corvid users topic among its topics). */
    static boolean polling() {
        return System.currentTimeMillis() - roundAt < 20_000;
    }

    /** Self-test: messages read from the inbox. */
    public static volatile int received;

    public FriendInvites() {
        super("invites", "Friend Invites", "Friends by code and world invites: /cfriend, /cinvite", true);
        category = "Utility";
    }
    private static String newCode() {
        SecureRandom random = new SecureRandom();
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 16; i++) {
            b.append("abcdefghijklmnopqrstuvwxyz0123456789".charAt(random.nextInt(36)));
        }
        return b.toString();
    }

    @Override
    public void tick() {
        if (!CODE.matcher(stored("code")).matches()) {
            if (unreadable) {
                return;
            }
            store("code", newCode());
        }
        if (worker == null) {
            worker = new Thread(FriendInvites::run, "Corvid friends");
            worker.setDaemon(true);
            worker.start();
        }
    }

    /**
     * Each account has its own friends file: accounts playing from one folder (a cracked alt and a Microsoft account)
     * shared one code and key pair before, so each overwrote the other's requests. The old shared file goes to the
     * first account that is not on its own lists, with the chats.
     */
    java.io.File file() {
        java.io.File dir = new java.io.File(mc.mcDataDir, "config");
        String own = ownName().toLowerCase();
        java.io.File mine = new java.io.File(dir, "corvid-friends-" + own + ".properties"), old = new java.io.File(dir, "corvid-friends.properties");
        if (!mine.exists() && old.exists() && !onLists(old, own) && old.renameTo(mine)) {
            new java.io.File(dir, "corvid-chats.txt").renameTo(new java.io.File(dir, "corvid-chats-" + own + ".txt"));
        }
        return mine;
    }

    private static boolean onLists(java.io.File f, String name) {
        java.util.Properties p = new java.util.Properties();
        try (java.io.Reader in = new java.io.InputStreamReader(new java.io.FileInputStream(f), StandardCharsets.UTF_8)) {
            p.load(in);
        } catch (java.io.IOException e) {
            return true;
        }
        for (String key : new String[] {"list", "asked", "accepted", "blocked"}) {
            for (String entry : p.getProperty(key, "").split(",")) {
                if (entry.split(":")[0].equalsIgnoreCase(name)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** The friends file is there but could not be read: nothing is written over it until the next start. */
    private boolean unreadable;

    synchronized String stored(String key) {
        if (store == null) {
            store = new java.util.Properties();
            java.io.File file = file();
            if (file.exists()) {
                try (java.io.Reader in = new java.io.InputStreamReader(new java.io.FileInputStream(file), StandardCharsets.UTF_8)) {
                    store.load(in);
                } catch (java.io.IOException | RuntimeException e) {
                    unreadable = true;
                    System.out.println("[corvid] friends not read, left as they are: " + e);
                }
            }
        }
        return store.getProperty(key, "");
    }

    synchronized void store(String key, String value) {
        stored(key);
        store.setProperty(key, value);
        if (unreadable) {
            return;
        }
        java.io.File file = file(), temp = new java.io.File(file.getPath() + ".tmp");
        file.getParentFile().mkdirs();
        try (java.io.Writer out = new java.io.OutputStreamWriter(new java.io.FileOutputStream(temp), StandardCharsets.UTF_8)) {
            store.store(out, "Corvid friends: your friend code and friends as name:code");
        } catch (java.io.IOException e) {
            System.out.println("[corvid] friends not saved: " + e);
            return;
        }
        corvid.Config.replace(temp, file);
    }

    /** Friends' public keys, by lower-case name. */
    private Map<String, String> keysOf() {
        Map<String, String> map = new LinkedHashMap<String, String>();
        for (String entry : stored("keys").split(",")) {
            int colon = entry.indexOf(':');
            if (colon > 0) {
                map.put(entry.substring(0, colon), entry.substring(colon + 1));
            }
        }
        return map;
    }

    /** Keeps a friend's public key, or forgets it when null. */
    private void key(String name, String key) {
        Map<String, String> map = keysOf();
        if (key == null) {
            map.remove(name.toLowerCase());
        } else {
            map.put(name.toLowerCase(), key);
        }
        StringBuilder b = new StringBuilder();
        for (Map.Entry<String, String> e : map.entrySet()) {
            b.append(b.length() == 0 ? "" : ",").append(e.getKey()).append(':').append(e.getValue());
        }
        store("keys", b.toString());
    }

    /**
     * Posts to a friend's inbox, sealed when their key is known. Without it (a Corvid older than 0.11.224) it goes as
     * those versions send and read it.
     */
    static void tell(String friend, String code, String body) throws Exception {
        FriendInvites m = Modules.friendInvites;
        String key = m.keysOf().get(friend.toLowerCase());
        post(code, key == null ? body : "x1 " + NameRequests.box(m.keys().getPrivate(), NameRequests.publicKey(key), m.ownName() + ">" + friend, body));
    }

    /** What proves in a key message that its sender knows the code they are a friend by, without showing it. */
    private static String proof(String code) {
        return ProfileMarket.sha256(code);
    }

    /** Friends sent your key since the game started. */
    private static final java.util.Set<String> keyed = java.util.concurrent.ConcurrentHashMap.newKeySet();
    /** When friends owed your new code were last sent it. */
    private static final Map<String, Long> told = new java.util.concurrent.ConcurrentHashMap<String, Long>();

    private void sendKey(String name, String code) {
        if (keyed.add(name.toLowerCase())) {
            quietly(() -> post(code, "key " + ownName() + " " + proof(ownCode()) + " " + NameRequests.b64(keys().getPublic().getEncoded())));
        }
    }

    /** A friend is online: they get your key if you have none of theirs, and your new code if you changed it. */
    private void greet(String name) {
        String code = friends().get(name);
        if (code == null) {
            return;
        }
        boolean known = keysOf().containsKey(name.toLowerCase());
        if (!known) {
            sendKey(name, code);
        }
        Long last = told.get(name);
        if (names("owed").contains(name.toLowerCase()) && (last == null || System.currentTimeMillis() - last > ONLINE_FOR)) {
            told.put(name, System.currentTimeMillis());
            // An older Corvid shows this as a request to add you back.
            String body = (known ? "moved " : "add ") + ownName() + " " + ownCode();
            quietly(() -> {
                tell(name, code, body);
                if (!known) {
                    mc.addScheduledTask(() -> settled(name));
                }
            });
        }
    }

    /** A friend has your new code; once all do, your old inbox is no longer read. */
    private void settled(String name) {
        java.util.Set<String> owed = names("owed");
        if (owed.remove(name.toLowerCase())) {
            names("owed", owed);
            if (owed.isEmpty()) {
                store("oldcode", "");
            }
        }
    }

    /**
     * A new code, so someone no longer a friend cannot read your inbox or see where you play. The friends left get it
     * when they are next online; until then the old inbox is read too, for what they still send there.
     */
    private void changeCode() {
        if (friends().isEmpty()) {
            store("owed", "");
            store("oldcode", "");
        } else {
            java.util.Set<String> owed = new java.util.LinkedHashSet<String>();
            for (String f : friends().keySet()) {
                owed.add(f.toLowerCase());
            }
            names("owed", owed);
            store("oldcode", ownCode());
        }
        store("code", newCode());
        told.clear();
        for (String f : friends().keySet()) {
            if (online(f) != null) {
                greet(f);
            }
        }
    }

    public String ownCode() {
        return stored("code");
    }

    /** Friends as name to code, in the order added. */
    public Map<String, String> friends() {
        Map<String, String> map = new LinkedHashMap<String, String>();
        for (String entry : stored("list").split(",")) {
            String[] p = entry.split(":");
            if (p.length == 2 && NAME.matcher(p[0]).matches() && CODE.matcher(p[1]).matches()) {
                map.put(p[0], p[1]);
            }
        }
        return map;
    }

    private void save(Map<String, String> map) {
        StringBuilder b = new StringBuilder();
        for (Map.Entry<String, String> e : map.entrySet()) {
            b.append(b.length() == 0 ? "" : ",").append(e.getKey()).append(':').append(e.getValue());
        }
        store("list", b.toString());
    }

    private static void run() {
        String posted = null;
        long postedAt = 0, start = System.currentTimeMillis() / 1000;
        boolean logged = false, first = true;
        while (true) {
            try {
                FriendInvites m = Modules.friendInvites;
                if (m.enabled() && CODE.matcher(m.ownCode()).matches()) {
                    round(m, start, first);
                    first = false;
                    long now = System.currentTimeMillis();
                    String where = where();
                    if (m.share.on() && !m.friends().isEmpty() && (!where.equals(posted) || now - postedAt > PRESENCE_EVERY)) {
                        // Before the post: one refused (ntfy.sh takes 250 a day from an address) is not tried again every round.
                        posted = where;
                        postedAt = now;
                        post(PRESENCE, m.ownCode(), "here " + where);
                    }
                }
            } catch (Exception e) {
                if (!logged) {
                    System.out.println("[corvid] friends inbox not reached: " + e);
                    logged = true;
                }
            }
            try {
                Thread.sleep(System.currentTimeMillis() < fastUntil ? 1500 : 8000);
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    private static HttpURLConnection open(String url) throws java.io.IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10_000);
        c.setReadTimeout(15_000);
        c.setRequestProperty("User-Agent", "Corvid");
        return c;
    }

    /** Reads the inbox from `since` (a message id or a time); returns where to read from next. */
    private static void post(String toCode, String body) throws java.io.IOException {
        post(INBOX.substring("https://ntfy.sh/".length()), toCode, body);
    }

    static void post(String topicStart, String code, String body) throws java.io.IOException {
        HttpURLConnection c = open("https://ntfy.sh/" + topicStart + code);
        c.setRequestMethod("POST");
        c.setDoOutput(true);
        try (OutputStream out = c.getOutputStream()) {
            out.write(body.getBytes(StandardCharsets.UTF_8));
        }
        if (c.getResponseCode() != 200) {
            throw new java.io.IOException("ntfy answered " + c.getResponseCode());
        }
    }

    /** Where you are, for friends: the server's address, "singleplayer" or "menu". */
    private static String where() {
        if (mc.getIntegratedServer() != null) {
            return "singleplayer";
        }
        ServerData data = mc.getCurrentServerData();
        return data != null && mc.theWorld != null && ADDRESS.matcher(data.serverIP).matches() ? data.serverIP.toLowerCase() : "menu";
    }

    /** A friend's status post: where they play, with the notice when they come online (not on the first round). */
    private static void presence(String name, String msg, long when, boolean first) {
        if (!msg.startsWith("here ")) {
            return;
        }
        String where = msg.substring(5);
        if (!where.equals("singleplayer") && !where.equals("menu") && !ADDRESS.matcher(where).matches()) {
            return;
        }
        boolean wasOnline = online(name) != null;
        Object[] old = seen.get(name);
        if (old == null || (Long) old[1] <= when) {
            seen.put(name, new Object[] {where, when});
        }
        mc.addScheduledTask(() -> {
            if (when > lastSeen(name) + 60_000) {
                saveLastSeen(name, when);
            }
            if (online(name) != null) {
                Modules.friendInvites.greet(name);
            }
        });
        if (!first && !wasOnline && online(name) != null) {
            mc.addScheduledTask(() -> {
                if (!Modules.friendInvites.dnd.on()) {
                    corvid.Toasts.show("Friend online", name + (where.equals("menu") ? " is online" : " is playing " + where));
                }
            });
        }
    }

    /** Up to about 1 MB of UTF-8, decoded whole: a letter such as \u0219 can be cut in two by a read. */
    static String text(InputStream in) throws java.io.IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] chunk = new byte[8192];
        for (int n; (n = in.read(chunk)) > 0 && out.size() < 1 << 20;) {
            out.write(chunk, 0, n);
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    /** Ids of posts already handled, since rounds overlap. */
    private static final java.util.Set<String> handled = java.util.Collections.newSetFromMap(new java.util.LinkedHashMap<String, Boolean>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Boolean> e) {
            return size() > 2000;
        }
    });
    /** Unix seconds the next round reads from; 0 before the first. */
    private static long since;

    /**
     * One request a round for your inbox, your name's topic, your friends' status and your groups: ntfy.sh allows an
     * address about one request every 5 seconds, so separate requests for each ran out after a few minutes (HTTP 429).
     */
    private static void round(FriendInvites m, long start, boolean first) throws java.io.IOException {
        String own = mc.getSession().getUsername(), inbox = INBOX.substring("https://ntfy.sh/".length()) + m.ownCode();
        boolean byName = m.byName.on() || !m.names("asked").isEmpty() || !m.names("accepted").isEmpty();
        String nameTopic = byName ? NameRequests.topic(own) : null;
        long nameFloor;
        try {
            nameFloor = Long.parseLong(m.stored("nameSince"));
        } catch (NumberFormatException e) {
            nameFloor = start - 12 * 3600;
        }
        Map<String, String> byCode = new java.util.HashMap<String, String>();
        StringBuilder topics = new StringBuilder(inbox);
        if (nameTopic != null) {
            topics.append(',').append(nameTopic);
        }
        String old = CODE.matcher(m.stored("oldcode")).matches() ? INBOX.substring("https://ntfy.sh/".length()) + m.stored("oldcode") : null;
        if (old != null) {
            topics.append(',').append(old);
        }
        for (Map.Entry<String, String> f : m.friends().entrySet()) {
            byCode.put(f.getValue(), f.getKey());
            topics.append(',').append(PRESENCE).append(f.getValue());
        }
        Map<String, String[]> groups = Groups.all();
        for (String id : groups.keySet()) {
            topics.append(',').append(Groups.TOPIC).append(id);
        }
        boolean users = Modules.corvidUsers.enabled();
        if (users) {
            topics.append(',').append(CorvidUsers.TOPIC_NAME);
        }
        long from = since != 0 ? since : Math.min(nameTopic != null ? nameFloor : start, start - 600);
        HttpURLConnection c = open("https://ntfy.sh/" + topics + "/json?poll=1&since=" + from);
        String text;
        try (InputStream in = c.getInputStream()) {
            text = text(in);
        }
        long newest = 0;
        for (String line : text.split("\n")) {
            try {
                com.google.gson.JsonObject e = new com.google.gson.JsonParser().parse(line).getAsJsonObject();
                if (!"message".equals(e.get("event").getAsString()) || !handled.add(e.get("id").getAsString())) {
                    continue;
                }
                long t = e.get("time").getAsLong();
                newest = Math.max(newest, t);
                String topic = e.get("topic").getAsString(), message = e.get("message").getAsString();
                if (topic.equals(inbox) || topic.equals(old)) {
                    if (t >= start - 60) {
                        received++;
                        mc.addScheduledTask(() -> Modules.friendInvites.inbox(message));
                    }
                } else if (topic.equals(nameTopic)) {
                    String[] words = message.split(" ");
                    if (t > nameFloor && words.length >= 3 && NAME.matcher(words[1]).matches()) {
                        boolean vouched = NameRequests.vouched(words[1], message);
                        received++;
                        mc.addScheduledTask(() -> {
                            Modules.friendInvites.nameMessage(words, vouched);
                            Modules.friendInvites.store("nameSince", String.valueOf(t));
                        });
                    }
                } else if (topic.startsWith(PRESENCE)) {
                    String name = byCode.get(topic.substring(PRESENCE.length()));
                    if (name != null && t * 1000 >= System.currentTimeMillis() - ONLINE_FOR) {
                        presence(name, message, t * 1000, first);
                    }
                } else if (topic.equals(CorvidUsers.TOPIC_NAME)) {
                    CorvidUsers.heard(message);
                } else if (topic.startsWith(Groups.TOPIC) && t >= start - 600) {
                    Groups.handle(groups, topic.substring(Groups.TOPIC.length()), message);
                }
            } catch (RuntimeException ex) {
            }
        }
        roundAt = users ? System.currentTimeMillis() : 0;
        // shortcut: with no posts the server's clock is unknown, so the next round reads 5 minutes back (ids skip repeats).
        since = Math.max(from, newest > 0 ? newest - 30 : System.currentTimeMillis() / 1000 - 300);
    }

    /** When a friend was last seen online (ms), kept across restarts; 0 when never. */
    public static long lastSeen(String friend) {
        for (String entry : Modules.friendInvites.stored("lastseen").split(",")) {
            int colon = entry.indexOf(':');
            if (colon > 0 && entry.substring(0, colon).equalsIgnoreCase(friend)) {
                try {
                    return Long.parseLong(entry.substring(colon + 1));
                } catch (NumberFormatException e) {
                    return 0;
                }
            }
        }
        return 0;
    }

    static void saveLastSeen(String friend, long when) {
        StringBuilder b = new StringBuilder(friend.toLowerCase() + ":" + when);
        for (String entry : Modules.friendInvites.stored("lastseen").split(",")) {
            int colon = entry.indexOf(':');
            if (colon > 0 && !entry.substring(0, colon).equalsIgnoreCase(friend)) {
                b.append(',').append(entry);
            }
        }
        Modules.friendInvites.store("lastseen", b.toString());
    }

    /** "5 min ago", "3 h ago", "2 days ago". */
    public static String ago(long when) {
        long min = (System.currentTimeMillis() - when) / 60_000;
        return min < 1 ? "just now" : min < 60 ? min + " min ago" : min < 48 * 60 ? min / 60 + " h ago" : min / 1440 + " days ago";
    }

    /** Where a friend is playing ("menu" when online but not in a world), or null when not seen lately. */
    public static String online(String friend) {
        Object[] s = seen.get(friend);
        return s == null || System.currentTimeMillis() - (Long) s[1] > ONLINE_FOR ? null : (String) s[0];
    }

    /** A post in the inbox, on the game thread. A sealed one opens with the key of the friend who sent it, and no other. */
    void inbox(String post) {
        if (!post.startsWith("x1 ")) {
            message(post.split(" "), false);
            return;
        }
        for (Map.Entry<String, String> k : keysOf().entrySet()) {
            try {
                String[] w = NameRequests.unbox(keys().getPrivate(), NameRequests.publicKey(k.getValue()), k.getKey() + ">" + ownName(),
                        post.substring(3)).split(" ");
                // shortcut: a friend who reads your inbox can post a sealed message again; it only shows twice. Number them if that is abused.
                if (w.length > 2 && w[1].equalsIgnoreCase(k.getKey())) {
                    message(w, true);
                }
                return;
            } catch (java.security.GeneralSecurityException | RuntimeException e) {
                continue;
            }
        }
    }

    void message(String[] w) {
        message(w, false);
    }

    /** A message from the inbox: "add name code" or "invite name code address"; `sealed` when only `name` can have sent it. */
    private void message(String[] w, boolean sealed) {
        if (w.length < 3 || !NAME.matcher(w[1]).matches() || !enabled() || names("blocked").contains(w[1].toLowerCase())) {
            return;
        }
        Map<String, String> friends = friends();
        boolean known = keysOf().containsKey(w[1].toLowerCase());
        if (w[0].equals("key") && w.length == 4 && !known && friends.containsKey(w[1]) && proof(friends.get(w[1])).equals(w[2])) {
            try {
                NameRequests.publicKey(w[3]);
            } catch (java.security.GeneralSecurityException | RuntimeException e) {
                return;
            }
            key(w[1], w[3]);
            sendKey(w[1], friends.get(w[1]));
            return;
        }
        if (!CODE.matcher(w[2]).matches()) {
            return;
        }
        if (sealed && friends.containsKey(w[1]) && !w[2].equals(friends.get(w[1]))) {
            friends.put(w[1], w[2]);
            save(friends);
        }
        if (sealed && w[0].equals("moved")) {
            background(() -> tell(w[1], w[2], "heard " + ownName() + " " + ownCode()), null);
            return;
        }
        if (sealed && w[0].equals("heard")) {
            settled(w[1]);
            return;
        }
        if (known && !sealed && (!w[0].equals("add") || names("accepted").contains(w[1].toLowerCase()))) {
            return;
        }
        // Every friend knows your inbox, so an open message never changes a friend's code: a new code comes as a request to add back.
        if (w[0].equals("add") && w.length == 3) {
            if (w[2].equals(friends.get(w[1]))) {
                return;
            }
            java.util.Set<String> accepted = names("accepted");
            if (accepted.remove(w[1].toLowerCase())) {
                names("accepted", accepted);
                friends.put(w[1], w[2]);
                save(friends);
                notify("New friend", w[1] + " is now your friend", 6000);
                return;
            }
            requests.removeIf(r -> r[0].equals(w[1]));
            requests.add(new String[] {w[1], w[2]});
            notify("Friend request", w[1] + " added you: Add back in Friends", 10_000);
        } else if (w[0].equals("ask") && w.length == 3 && w[2].equals(friends.get(w[1]))) {
            asks.remove(w[1]);
            asks.add(w[1]);
            notify(w[1] + " wants to join", "Invite them from the Friends menu", 12_000);
        } else if (w[0].equals("group") && w.length == 6 && w[2].equals(friends.get(w[1]))) {
            Groups.invited(w[1], w[3], w[4], w[5]);
        } else if (w[0].equals("msg") && w.length >= 4 && w[2].equals(friends.get(w[1]))) {
            String text = String.join(" ", Arrays.copyOfRange(w, 3, w.length)).replace("\u00a7", "");
            if (text.length() > 256) {
                text = text.substring(0, 256);
            }
            Chats.add("f:" + w[1].toLowerCase(), w[1], text, true);
            notify(w[1], text.length() > 40 ? text.substring(0, 40) + "..." : text, 8000);
        } else if (w[0].equals("invite") && w.length == 4 && ADDRESS.matcher(w[3]).matches() && w[2].equals(friends.get(w[1]))) {
            invites.add(new String[] {w[1], w[3]});
            notify("Invite from " + w[1], "Join from the Friends menu", 15_000);
        } else if (w[0].equals("punch") && w.length == 6 && w[2].equals(friends.get(w[1])) && w[3].matches("[0-9a-f]{16}")
                && w[4].length() < 400) {
            hostJoin(w[1], w[2], w[3], w[4], w[5].equals("m"));
        } else if (w[0].equals("punched") && w.length == 5 && w[2].equals(friends.get(w[1]))) {
            java.util.concurrent.BlockingQueue<String> answer = P2p.answers.get(w[3]);
            if (answer != null) {
                answer.offer(w[4]);
            }
        }
    }

    /** A notice with a sound, unless Do not disturb is on (what came in stays in the Friends menu). */
    void notify(String title, String text, long ms) {
        if (!dnd.on()) {
            corvid.Toasts.show(title, text, ms);
            ding();
        }
    }

    /** A set of lower-case names kept in the friends file: "blocked", "asked" (you asked them), "accepted" (you said yes). */
    java.util.Set<String> names(String key) {
        java.util.Set<String> set = new java.util.LinkedHashSet<String>();
        for (String n : stored(key).split(",")) {
            if (NAME.matcher(n).matches()) {
                set.add(n.toLowerCase());
            }
        }
        return set;
    }

    void names(String key, java.util.Set<String> set) {
        store(key, String.join(",", set));
    }

    private java.security.KeyPair keys() throws java.security.GeneralSecurityException {
        if (stored("pub").isEmpty() || stored("priv").isEmpty()) {
            java.security.KeyPair k = NameRequests.newKeys();
            store("priv", NameRequests.b64(k.getPrivate().getEncoded()));
            store("pub", NameRequests.b64(k.getPublic().getEncoded()));
        }
        return new java.security.KeyPair(NameRequests.publicKey(stored("pub")), NameRequests.privateKey(stored("priv")));
    }

    /** Asks a player by name; when they accept, their answer brings their code and you are friends both ways. */
    public void request(String name) {
        if (!NAME.matcher(name).matches() || name.equalsIgnoreCase(ownName())) {
            say(name.equalsIgnoreCase(ownName()) ? "That is you" : "A name is 1 to 16 letters, digits or _");
            return;
        }
        String body;
        try {
            // With its padding, which older versions read too: it says the answer may bring a key with the code.
            body = "request " + ownName() + " " + java.util.Base64.getUrlEncoder().encodeToString(keys().getPublic().getEncoded());
        } catch (java.security.GeneralSecurityException e) {
            say("Failed: " + e);
            return;
        }
        java.util.Set<String> asked = names("asked"), blocked = names("blocked");
        asked.add(name.toLowerCase());
        names("asked", asked);
        if (blocked.remove(name.toLowerCase())) {
            names("blocked", blocked);
        }
        background(() -> {
            NameRequests.vouch(body);
            post(NameRequests.TOPIC, name.toLowerCase(), body);
        }, "Friend request sent to " + name);
    }

    /** Says yes to a request by name: your code goes back sealed for their key. */
    public void accept(String name) {
        String[] r = null;
        for (String[] n : nameRequests) {
            r = n[0].equalsIgnoreCase(name) ? n : r;
        }
        if (r == null) {
            return;
        }
        String key = r[1];
        mark(name, "1".equals(r[2]));
        nameRequests.remove(r);
        java.util.Set<String> accepted = names("accepted");
        accepted.add(name.toLowerCase());
        names("accepted", accepted);
        String own = ownName(), code = ownCode();
        boolean seals = key.endsWith("=");
        key(name, seals ? key : null);
        background(() -> {
            String body = "accept " + own + " " + name + " " + NameRequests.seal(NameRequests.publicKey(key),
                    seals ? code + " " + NameRequests.b64(keys().getPublic().getEncoded()) : code);
            NameRequests.vouch(body);
            post(NameRequests.TOPIC, name.toLowerCase(), body);
        }, "You accepted " + name + "; they become your friend when their game answers");
    }

    /**
     * Cracked (offline) accounts cannot be vouched for by Mojang, so friendships made by name with them still happen,
     * and the friend shows as not verified: anyone could have used that name.
     */
    private void mark(String name, boolean vouched) {
        java.util.Set<String> set = names("unverified");
        if (vouched ? set.remove(name.toLowerCase()) : set.add(name.toLowerCase())) {
            names("unverified", set);
        }
    }

    public List<String> blocked() {
        return new ArrayList<String>(names("blocked"));
    }

    public boolean verified(String friend) {
        return !names("unverified").contains(friend.toLowerCase());
    }

    private void friendFromAnswer(String name, String code, String key) {
        java.util.Set<String> asked = names("asked");
        asked.remove(name.toLowerCase());
        names("asked", asked);
        key(name, key);
        add(name, code);
        notify("New friend", name + " accepted your request", 6000);
    }

    /** Leaves out everything from a player: requests, invites, messages; they stop being a friend. */
    public void block(String name) {
        java.util.Set<String> blocked = names("blocked");
        blocked.add(name.toLowerCase());
        names("blocked", blocked);
        for (String key : new String[] {"asked", "accepted"}) {
            java.util.Set<String> set = names(key);
            set.remove(name.toLowerCase());
            names(key, set);
        }
        Map<String, String> friends = friends();
        boolean friend = friends.keySet().removeIf(n -> n.equalsIgnoreCase(name));
        save(friends);
        key(name, null);
        if (friend) {
            changeCode();
        }
        nameRequests.removeIf(r -> r[0].equalsIgnoreCase(name));
        requests.removeIf(r -> r[0].equalsIgnoreCase(name));
        invites.replaceAll(r -> r != null && r[0].equalsIgnoreCase(name) ? null : r);
        say(name + " blocked");
    }

    public void unblock(String name) {
        java.util.Set<String> blocked = names("blocked");
        blocked.remove(name.toLowerCase());
        names("blocked", blocked);
        say(name + " unblocked");
    }

    public static List<String[]> nameRequests() {
        return new ArrayList<String[]>(nameRequests);
    }


    /** A message on your name's topic, read and checked with Mojang off the game thread. */
    void nameMessage(String[] w, boolean vouched) {
        if (w.length < 3 || !NAME.matcher(w[1]).matches() || !enabled() || names("blocked").contains(w[1].toLowerCase())
                || w[1].equalsIgnoreCase(ownName())) {
            return;
        }
        if (w[0].equals("request") && w.length == 3) {
            try {
                NameRequests.publicKey(w[2]);
            } catch (Exception e) {
                return;
            }
            nameRequests.removeIf(r -> r[0].equalsIgnoreCase(w[1]));
            nameRequests.add(new String[] {w[1], w[2], vouched ? "1" : "0"});
            if (names("asked").contains(w[1].toLowerCase())) {
                accept(w[1]);
            } else if (byName.on()) {
                notify("Friend request", w[1] + " wants to be friends" + (vouched ? "" : " (not verified)"), 10_000);
            } else {
                nameRequests.removeIf(r -> r[0].equalsIgnoreCase(w[1]));
            }
        } else if (w[0].equals("accept") && w.length == 4 && w[2].equalsIgnoreCase(ownName()) && names("asked").contains(w[1].toLowerCase())) {
            String code;
            try {
                code = NameRequests.open(keys().getPrivate(), w[3]);
            } catch (Exception e) {
                return;
            }
            String[] codeAndKey = code.split(" ");
            if (!CODE.matcher(codeAndKey[0]).matches()) {
                return;
            }
            try {
                if (codeAndKey.length > 1) {
                    NameRequests.publicKey(codeAndKey[1]);
                }
            } catch (java.security.GeneralSecurityException | RuntimeException e) {
                return;
            }
            mark(w[1], vouched);
            friendFromAnswer(w[1], codeAndKey[0], codeAndKey.length > 1 ? codeAndKey[1] : null);
        }
    }

    /** Sends a message to a friend; it is kept in Messages. */
    public void send(String friend, String text) {
        String friendCode = friends().get(friend);
        String clean = text.replace("\u00a7", "").trim();
        if (friendCode == null || clean.isEmpty()) {
            return;
        }
        String body = "msg " + ownName() + " " + ownCode() + " " + (clean.length() > 256 ? clean.substring(0, 256) : clean);
        Chats.add("f:" + friend.toLowerCase(), ownName(), clean, false);
        background(() -> tell(friend, friendCode, body), null);
    }

    /** What happened goes to the line at the bottom of the Friends menu, never to chat. */
    private static void say(String s) {
        status(s);
    }

    interface Job {
        void run() throws Exception;
    }

    /** Runs network work off the game thread; `done` goes to the menu when it worked, the error to the menu and a notice. */
    static void background(Job job, String done) {
        Thread t = new Thread(() -> {
            try {
                job.run();
                if (done != null) {
                    mc.addScheduledTask(() -> say(done));
                }
            } catch (Exception e) {
                mc.addScheduledTask(() -> {
                    say("Failed: " + e.getMessage());
                    corvid.Toasts.show("Friends", "Failed: " + e.getMessage(), 8000);
                });
            }
        }, "Corvid friends");
        t.setDaemon(true);
        t.start();
    }

    /** Work nobody asked for (keys, a new code): a failure is only logged, and tried again when the friend is next online. */
    private static void quietly(Job job) {
        Thread t = new Thread(() -> {
            try {
                job.run();
            } catch (Exception e) {
                System.out.println("[corvid] friends: " + e);
            }
        }, "Corvid friends");
        t.setDaemon(true);
        t.start();
    }

    private String ownName() {
        return mc.getSession().getUsername();
    }
    /** Adds a friend and tells them, with a button to add you back; false when the name or code is not valid. */
    public boolean add(String name, String friendCode) {
        if (!NAME.matcher(name).matches() || !CODE.matcher(friendCode).matches()) {
            say("A name is 1 to 16 letters, digits or _; a code is 16 letters and digits");
            return false;
        }
        if (friendCode.equals(ownCode())) {
            say("That is your own code");
            return false;
        }
        Map<String, String> friends = friends();
        if (friends.containsKey(name) && !friendCode.equals(friends.get(name))) {
            // Asked to be added again with a new code: their game made new keys too.
            key(name, null);
        }
        friends.put(name, friendCode);
        save(friends);
        requests.removeIf(r -> r[0].equals(name));
        String body = "add " + ownName() + " " + ownCode();
        background(() -> tell(name, friendCode, body), name + " added; they were told, with a button to add you back");
        return true;
    }

    public void remove(String name) {
        Map<String, String> friends = friends();
        friends.remove(name);
        save(friends);
        key(name, null);
        changeCode();
        say(name + " removed");
    }

    /** Friends who asked to join you, oldest first. */
    private static final List<String> asks = new java.util.concurrent.CopyOnWriteArrayList<String>();

    public static List<String> asks() {
        return new ArrayList<String>(asks);
    }

    public static void dismissAsk(String friend) {
        asks.remove(friend);
    }

    public void askToJoin(String friend) {
        String friendCode = friends().get(friend);
        if (friendCode != null) {
            String body = "ask " + ownName() + " " + ownCode();
            background(() -> tell(friend, friendCode, body), "Asked " + friend + " to invite you");
        }
    }

    /** Leaves an invite unanswered: it goes from the list. */
    public static void dismiss(int i) {
        if (i >= 0 && i < invites.size()) {
            invites.set(i, null);
        }
    }

    /** Requests and invites waiting for you, for the Friends button. */
    public static int waiting() {
        return invites().size() + requests.size() + nameRequests.size() + asks.size();
    }

    /** What the Friends button counts: waiting requests and invites, and unread messages. */
    public static int news() {
        return waiting() + Chats.unread();
    }

    /** Friend requests not answered yet, oldest first: name and code. */
    public static List<String[]> requests() {
        return new ArrayList<String[]>(requests);
    }

    /** Invites received, oldest first: name and address. */
    public static List<String[]> invites() {
        List<String[]> open = new ArrayList<String[]>();
        for (int i = 0; i < invites.size(); i++) {
            if (invites.get(i) != null) {
                open.add(new String[] {invites.get(i)[0], invites.get(i)[1], String.valueOf(i)});
            }
        }
        return open;
    }

    /** The last thing done or received, for the Friends screen; empty after 8 seconds. */
    public static String status() {
        return System.currentTimeMillis() - statusAt < 8000 ? status : "";
    }

    public static void status(String s) {
        status = s;
        statusAt = System.currentTimeMillis();
    }

    private static void ding() {
        if (!Modules.friendInvites.sound.on()) {
            return;
        }
        mc.getSoundHandler().playSound(net.minecraft.client.audio.PositionedSoundRecord.create(
                new net.minecraft.util.ResourceLocation("random.orb"), 1.2f));
    }

    public void invite(String friend) {
        String friendCode = friends().get(friend);
        if (friendCode == null) {
            return;
        }
        asks.remove(friend);
        String from = ownName() + " " + ownCode();
        IntegratedServer server = mc.getIntegratedServer();
        if (server != null) {
            WorldHost.invited.add(friend.toLowerCase());
        }
        if (server == null) {
            ServerData data = mc.getCurrentServerData();
            if (data == null || !ADDRESS.matcher(data.serverIP).matches()) {
                say("Join a world or a server first");
                return;
            }
            background(() -> tell(friend, friendCode, "invite " + from + " " + data.serverIP), friend + " invited to " + data.serverIP);
            return;
        }
        if (lanPort(server) <= 0 && server.shareToLAN(mc.playerController.getCurrentGameType(), false) == null) {
            say("The world could not be opened");
            return;
        }
        background(() -> tell(friend, friendCode, "invite " + from + " p2p"), friend + " invited to your world");
    }

    /** A friend asks for a path into your world: let in when it is open and they were invited (or anyone friendly may join). */
    private void hostJoin(String friend, String code, String session, String theirs, boolean premium) {
        IntegratedServer server = mc.getIntegratedServer();
        int port = server == null ? -1 : lanPort(server);
        if (port <= 0 || onlyFriends.on() && !WorldHost.allowed(friend)) {
            asks.remove(friend);
            asks.add(friend);
            notify(friend + " wants to join", "Invite them from the Friends menu", 12_000);
            return;
        }
        if (!premium) {
            WorldHost.offlineFor(server, friend);
        }
        String own = ownName(), ownCode = ownCode();
        say(friend + " is joining your world");
        background(() -> P2p.host(friend, code, own, ownCode, session, theirs, port), null);
    }

    /** The port the world is open on, or -1: ThreadLanServerPing keeps it as text, found by type to need no names. */
    private static int lanPort(IntegratedServer server) {
        if (!server.getPublic()) {
            return -1;
        }
        try {
            for (java.lang.reflect.Field f : IntegratedServer.class.getDeclaredFields()) {
                if (f.getType() == net.minecraft.client.multiplayer.ThreadLanServerPing.class) {
                    f.setAccessible(true);
                    Object ping = f.get(server);
                    for (java.lang.reflect.Field s : f.getType().getDeclaredFields()) {
                        if (s.getType() == String.class) {
                            s.setAccessible(true);
                            String v = (String) s.get(ping);
                            if (v != null && v.matches("\\d{1,5}")) {
                                return Integer.parseInt(v);
                            }
                        }
                    }
                }
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            System.out.println("[corvid] LAN port not found: " + e);
        }
        return -1;
    }

    public static void joinFriend(String friend) {
        String where = online(friend);
        if (where == null || where.equals("menu") || where.equals("singleplayer") || !ADDRESS.matcher(where).matches()) {
            return;
        }
        if (mc.theWorld != null) {
            mc.theWorld.sendQuittingDisconnectingPacket();
            mc.loadWorld(null);
        }
        mc.displayGuiScreen(new GuiConnecting(new GuiMainMenu(), mc, new ServerData(friend + "'s server", where, false)));
    }

    public static void join(int i) {
        if (i < 0 || i >= invites.size() || invites.get(i) == null) {
            return;
        }
        String friend = invites.get(i)[0], address = invites.get(i)[1];
        invites.set(i, null);
        if (address.equals("p2p")) {
            FriendInvites m = Modules.friendInvites;
            String code = m.friends().get(friend), own = m.ownName(), ownCode = m.ownCode();
            if (code == null) {
                return;
            }
            say("Connecting to " + friend + "...");
            background(() -> {
                int port = P2p.join(friend, code, own, ownCode, NameRequests.vouch("corvid-p2p " + P2p.newSession()));
                mc.addScheduledTask(() -> connect(friend + "'s world", "127.0.0.1:" + port));
            }, null);
            return;
        }
        connect(friend + "'s world", address);
    }

    private static void connect(String title, String address) {
        if (mc.theWorld != null) {
            mc.theWorld.sendQuittingDisconnectingPacket();
            mc.loadWorld(null);
        }
        mc.displayGuiScreen(new GuiConnecting(new GuiMainMenu(), mc, new ServerData(title, address, false)));
    }
    /**
     * Self-test, offline: a sealed message from a friend is taken and brings their new code, an open one in their name is
     * dropped, a key comes only from who knows the code, and removing a friend changes your code.
     */
    public static String sealCheck() throws Exception {
        FriendInvites m = Modules.friendInvites;
        String[] kept = {"list", "keys", "code", "owed", "oldcode", "lastseen"}, was = new String[kept.length];
        for (int i = 0; i < kept.length; i++) {
            was[i] = m.stored(kept[i]);
        }
        boolean on = m.enabled();
        m.setEnabled(true);
        try {
            m.store("list", "Steve:abcdefghij012345,Alex:bcdefghij0123456");
            m.store("keys", "");
            java.security.KeyPair steve = NameRequests.newKeys(), other = NameRequests.newKeys();
            String own = m.ownName(), key = NameRequests.b64(steve.getPublic().getEncoded());
            keyed.add("steve");
            m.inbox("key Steve " + proof("zzzzzzzzzzzzzzzz") + " " + NameRequests.b64(other.getPublic().getEncoded()));
            boolean forged = m.keysOf().isEmpty();
            m.inbox("key Steve " + proof("abcdefghij012345") + " " + key);
            boolean taken = key.equals(m.keysOf().get("steve"));
            asks.remove("Steve");
            m.inbox("ask Steve abcdefghij012345");
            boolean open = !asks.contains("Steve");
            m.inbox("x1 " + NameRequests.box(other.getPrivate(), m.keys().getPublic(), "Steve>" + own, "ask Steve abcdefghij012345"));
            open &= !asks.contains("Steve");
            String sealed = "x1 " + NameRequests.box(steve.getPrivate(), m.keys().getPublic(), "Steve>" + own, "ask Steve cdefghij01234567");
            m.inbox(sealed);
            boolean heard = asks.remove("Steve") && "cdefghij01234567".equals(m.friends().get("Steve")) && !sealed.contains("Steve");
            String code = m.ownCode();
            m.remove("Alex");
            boolean changed = !m.ownCode().equals(code) && m.stored("oldcode").equals(code) && m.names("owed").equals(java.util.Collections.singleton("steve"));
            m.inbox("x1 " + NameRequests.box(steve.getPrivate(), m.keys().getPublic(), "Steve>" + own, "heard Steve cdefghij01234567"));
            boolean settled = m.names("owed").isEmpty() && m.stored("oldcode").isEmpty();
            return "forged key refused " + forged + ", key taken " + taken + ", open one dropped " + open + ", sealed one read " + heard
                    + ", new code on removal " + changed + ", old inbox closed " + settled;
        } finally {
            m.setEnabled(on);
            for (int i = 0; i < kept.length; i++) {
                m.store(kept[i], was[i]);
            }
        }
    }

    /** Self-test: a friend request posted to your own inbox, read back by the inbox thread. */
    public static void testPost() {
        background(() -> {
            post(Modules.friendInvites.ownCode(), "add Tester abcdefghij012345");
            String key = NameRequests.b64(NameRequests.newKeys().getPublic().getEncoded());
            post(NameRequests.TOPIC, mc.getSession().getUsername().toLowerCase(), "request Namer " + key);
        }, null);
    }

    private static String savedList, savedGroups, savedUnverified;
    private static boolean groupsMade, groupsWorld, chatSaved;

    /** Self-test: a conversation kept, with its unread message counted. */
    public static boolean chatSaved() {
        return chatSaved;
    }

    /** Self-test: the group was made (and the bad ones refused), and the message posted to its room was read back. */
    public static boolean groupHeard() {
        String id = Groups.byName("Squad");
        return id != null && Chats.history("g:" + id).stream().anyMatch(r -> r[0].equals("Steve") && r[2].equals("hello squad"));
    }

    public static boolean groupsMade() {
        return groupsMade;
    }

    /** Self-test, offline: asks to join and adding to a group (posts go to topics nobody reads). */
    public static boolean askCheck() {
        FriendInvites m = Modules.friendInvites;
        m.message("ask Steve abcdefghij012345".split(" "));
        m.message("ask Mallory zzzzzzzzzzzzzzzz".split(" "));
        boolean listed = asks.contains("Steve") && !asks.contains("Mallory");
        asks.remove("Steve");
        String id = Groups.byName("Squad");
        String before = Groups.all().get(id)[1];
        Groups.add(id, Arrays.asList("Alex", "Stranger"));
        boolean same = Groups.all().get(id)[1].equals(before);
        Groups.invited("Steve", id, "Squad", before + "|Zed");
        Groups.mute(id, true);
        boolean muted = Groups.muted(id);
        Groups.mute(id, false);
        String seenBefore = m.stored("lastseen");
        saveLastSeen("Steve", System.currentTimeMillis() - 5 * 60_000 - 1000);
        boolean last = ago(lastSeen("steve")).equals("5 min ago");
        m.store("lastseen", seenBefore);
        Chats.add("f:selftest2", "Tester", "to be cleared", true);
        Chats.clear("f:selftest2");
        boolean cleared = Chats.history("f:selftest2").isEmpty() && Chats.unread("f:selftest2") == 0;
        return listed && same && Groups.all().get(id)[1].endsWith("|Zed") && Groups.all().size() == 1 && muted && !Groups.muted(id)
                && last && cleared;
    }

    /** Self-test: a host answer to a join request whose guest cannot be reached (TEST-NET address); fails after 25 s. */
    public static void failedHost(int lanPort) {
        FriendInvites m = Modules.friendInvites;
        background(() -> P2p.host(m.ownName(), m.ownCode(), m.ownName(), m.ownCode(), P2p.newSession(), "203.0.113.7:9", lanPort), null);
    }

    public static boolean p2pCheck(double loss) {
        return P2p.selfTest(loss);
    }

    /** Self-test: a game that reads 3 s late gets every byte, and the tunnel held packets back meanwhile. */
    public static boolean p2pHoldCheck() {
        P2p.held = 0;
        return P2p.selfTest(0, 3000) && P2p.held > 0;
    }

    public static boolean waitsForAnswer() throws Exception {
        return P2p.waitsForAnswer();
    }

    /** Self-test: text read one byte at a time comes out whole. */
    public static boolean textCheck() throws java.io.IOException {
        String sent = "\u0219i \u021b\u0103r\u0103";
        return text(new java.io.ByteArrayInputStream(sent.getBytes(StandardCharsets.UTF_8)) {
            @Override
            public synchronized int read(byte[] b, int off, int len) {
                return super.read(b, off, Math.min(len, 1));
            }
        }).equals(sent);
    }

    public static String stunCheck() {
        return P2p.stunCheck();
    }

    /** Self-test: a stranger may not join your world, a friend and you may. */
    public static boolean worldGate() {
        return groupsWorld;
    }

    /** Self-test: a friend and their invite (with its notice), then the Friends screen; screenDone() puts things back. */
    public static void testScreen() {
        FriendInvites m = Modules.friendInvites;
        savedList = m.stored("list");
        savedGroups = m.stored("groups");
        savedUnverified = m.stored("unverified");
        m.store("list", "Steve:abcdefghij012345,Alex:bcdefghij0123456");
        m.store("unverified", "alex");
        m.message("invite Steve abcdefghij012345 play.example.net".split(" "));
        m.store("groups", "");
        groupsMade = Groups.create("Squad", Arrays.asList("Steve", "alex", "Nobody")) && !Groups.create("Squad", Arrays.asList("Steve"))
                && !Groups.create("Lonely", Arrays.asList("Nobody"));
        Groups.invited("Steve", "BAD", "Evil", "Steve");
        groupsMade &= Groups.all().size() == 1 && Groups.all().values().iterator().next()[1].equals(m.ownName() + "|Steve|Alex");
        String id = Groups.byName("Squad");
        background(() -> post(Groups.TOPIC, id, "gmsg Steve hello squad"), null);
        groupsWorld = !WorldHost.allowed("Stranger") && WorldHost.allowed("steve") && WorldHost.allowed(m.ownName());
        seen.put("Steve", new Object[] {"mc.hypixel.net", System.currentTimeMillis()});
        if (Chats.history("f:steve").isEmpty()) {
            Chats.add("f:steve", "Steve", "gg, want to play bedwars after this?", true);
            Chats.add("f:steve", m.ownName(), "yes, invite me when you are in a lobby", false);
        }
        String probe = "probe " + System.nanoTime();
        Chats.add("f:selftest", "Tester", probe, true);
        List<String[]> h = Chats.history("f:selftest");
        chatSaved = h.get(h.size() - 1)[2].equals(probe) && Chats.unread("f:selftest") == 1;
        Chats.read("f:selftest");
        mc.displayGuiScreen(new corvid.gui.FriendsScreen(null));
    }

    /** Self-test: the request posted to your own name's topic came back through Mojang's check (as not verified). */
    public static boolean nameRequestArrived() {
        for (String[] r : nameRequests) {
            if (r[0].equals("Namer")) {
                return true;
            }
        }
        return false;
    }

    /**
     * Self-test, offline: an answer sealed for your key makes a friend; a request from a blocked player is dropped; Do
     * not disturb keeps notices quiet but the request in the menu.
     */
    public static boolean nameCheck() {
        FriendInvites m = Modules.friendInvites;
        String saved = m.stored("list"), asked = m.stored("asked"), blocked = m.stored("blocked");
        boolean dnd = m.dnd.on();
        try {
            m.names("asked", new java.util.LinkedHashSet<String>(Arrays.asList("alex")));
            String sealed = NameRequests.seal(m.keys().getPublic(), "bcdefghij0123456");
            m.nameMessage(new String[] {"accept", "Alex", m.ownName(), sealed}, true);
            boolean answered = "bcdefghij0123456".equals(m.friends().get("Alex")) && !m.names("asked").contains("alex");
            m.nameMessage(new String[] {"accept", "Bob", m.ownName(), sealed}, true);
            boolean unasked = !m.friends().containsKey("Bob");
            m.block("Eve");
            String key = NameRequests.b64(NameRequests.newKeys().getPublic().getEncoded());
            m.nameMessage(new String[] {"request", "Eve", key}, true);
            boolean blockedDropped = nameRequests.stream().noneMatch(r -> r[0].equals("Eve"));
            m.dnd.set(1);
            m.nameMessage(new String[] {"request", "Quiet", key}, true);
            boolean quietKept = nameRequests.stream().anyMatch(r -> r[0].equals("Quiet"));
            nameRequests.removeIf(r -> r[0].equals("Quiet"));
            return NameRequests.check() && answered && unasked && blockedDropped && quietKept;
        } catch (java.security.GeneralSecurityException e) {
            return false;
        } finally {
            m.dnd.set(dnd ? 1 : 0);
            m.store("list", saved);
            m.store("asked", asked);
            m.store("blocked", blocked);
        }
    }

    public static boolean screenDone() {
        boolean shown = mc.currentScreen instanceof corvid.gui.FriendsScreen && invites.size() > 0
                && invites.get(invites.size() - 1)[1].equals("play.example.net");
        if (!invites.isEmpty()) {
            invites.remove(invites.size() - 1);
        }
        requests.removeIf(r -> r[0].equals("Tester"));
        nameRequests.removeIf(r -> r[0].equals("Namer"));
        seen.remove("Steve");
        Modules.friendInvites.store("list", savedList);
        Modules.friendInvites.store("groups", savedGroups);
        Modules.friendInvites.store("unverified", savedUnverified);
        mc.displayGuiScreen(null);
        return shown;
    }

    /** Self-test: names and codes kept as text, invites from strangers dropped, a message read back from a real inbox. */
    public static boolean check() {
        FriendInvites m = Modules.friendInvites;
        String saved = m.stored("list");
        m.save(new LinkedHashMap<String, String>(java.util.Collections.singletonMap("Steve", "abcdefghij012345")));
        boolean kept = m.friends().equals(java.util.Collections.singletonMap("Steve", "abcdefghij012345"))
                && m.file().getName().equals("corvid-friends-" + m.ownName().toLowerCase() + ".properties") && m.file().exists();
        int before = invites.size();
        m.message("invite Alex zzzzzzzzzz012345 1.2.3.4:25565".split(" "));
        m.message("invite Steve abcdefghij012345 bad/address".split(" "));
        boolean dropped = invites.size() == before;
        m.message("invite Steve abcdefghij012345 1.2.3.4:25565".split(" "));
        boolean taken = invites.size() == before + 1 && Arrays.equals(invites.get(before), new String[] {"Steve", "1.2.3.4:25565"});
        m.message("invite Steve zzzzzzzzzz012345 5.6.7.8:25565".split(" "));
        boolean moved = invites.size() == before + 1 && "abcdefghij012345".equals(m.friends().get("Steve"));
        invites.remove(invites.size() - 1);
        String session = P2p.newSession();
        java.util.concurrent.BlockingQueue<String> answer = new java.util.concurrent.ArrayBlockingQueue<String>(1);
        P2p.answers.put(session, answer);
        m.message(("punched Steve abcdefghij012345 " + session + " 1.2.3.4:5000").split(" "));
        boolean answered = "1.2.3.4:5000".equals(answer.poll());
        P2p.answers.remove(session);
        asks.remove("Steve");
        m.message(("punch Steve abcdefghij012345 " + session + " 1.2.3.4:5000 o").split(" "));
        boolean heard = asks.remove("Steve");
        m.store("list", saved);
        return kept && dropped && taken && moved && answered && heard;
    }
}
