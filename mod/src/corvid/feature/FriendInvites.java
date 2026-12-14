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
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.event.ClickEvent;
import net.minecraft.event.HoverEvent;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatStyle;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IChatComponent;

/**
 * Friends and world invites, without a Corvid server. Each player has a secret friend code; its ntfy.sh topic is their
 * inbox, so only people who know the code can write to it or read it. Friends are kept as name:code. /cinvite opens a
 * singleplayer world to the internet (LAN, then the router's port forwarded with UPnP) and sends its address, or sends
 * the server you are on; the friend gets a toast and a [Join] in chat. Invites from anyone not in the list are dropped.
 */
public final class FriendInvites extends Module {
    private static final String INBOX = "https://ntfy.sh/corvid-friends-v1-", PRESENCE = "corvid-presence-v1-";
    private static final long PRESENCE_EVERY = 60_000, ONLINE_FOR = 150_000;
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
    /** Invites received: [name, address]; /corvidjoin takes the number. */
    private static final List<String[]> invites = new ArrayList<String[]>();
    /** People who added you and are not your friends yet: [name, code]. */
    private static final List<String[]> requests = new ArrayList<String[]>();
    private static Upnp router;
    private static String status = "";
    private static long statusAt;
    private static int forwarded;
    /** Self-test: messages read from the inbox. */
    public static volatile int received;

    public FriendInvites() {
        super("invites", "Friend Invites", "Friends by code and world invites: /cfriend, /cinvite", true);
        category = "Utility";
    }

    public static void registerCommands() {
        net.minecraftforge.client.ClientCommandHandler.instance.registerCommand(new Command("cfriend", "/cfriend <add|remove|list|code>"));
        net.minecraftforge.client.ClientCommandHandler.instance.registerCommand(new Command("cinvite", "/cinvite <name>"));
        net.minecraftforge.client.ClientCommandHandler.instance.registerCommand(new Command("corvidjoin", "/corvidjoin <number>"));
        net.minecraftforge.client.ClientCommandHandler.instance.registerCommand(new Command("cmsg", "/cmsg <friend> <message>"));
        net.minecraftforge.client.ClientCommandHandler.instance.registerCommand(new Command("cgroup", "/cgroup <create|add|leave|list>"));
        net.minecraftforge.client.ClientCommandHandler.instance.registerCommand(new Command("cg", "/cg <group> <message>"));
    }

    @Override
    public void tick() {
        if (!CODE.matcher(stored("code")).matches()) {
            SecureRandom random = new SecureRandom();
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < 16; i++) {
                b.append("abcdefghijklmnopqrstuvwxyz0123456789".charAt(random.nextInt(36)));
            }
            store("code", b.toString());
        }
        if (worker == null) {
            worker = new Thread(FriendInvites::run, "Corvid friends");
            worker.setDaemon(true);
            worker.start();
        }
        IntegratedServer server = mc.getIntegratedServer();
        if (forwarded > 0 && (server == null || !server.getPublic())) {
            int port = forwarded;
            forwarded = 0;
            Upnp r = router;
            background(() -> r.close(port), "port " + port + " closed on the router");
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

    String stored(String key) {
        if (store == null) {
            store = new java.util.Properties();
            try (java.io.Reader in = new java.io.InputStreamReader(new java.io.FileInputStream(file()), StandardCharsets.UTF_8)) {
                store.load(in);
            } catch (java.io.IOException e) {
                // No friends saved yet.
            }
        }
        return store.getProperty(key, "");
    }

    void store(String key, String value) {
        stored(key);
        store.setProperty(key, value);
        file().getParentFile().mkdirs();
        try (java.io.Writer out = new java.io.OutputStreamWriter(new java.io.FileOutputStream(file()), StandardCharsets.UTF_8)) {
            store.store(out, "Corvid friends: your friend code and friends as name:code");
        } catch (java.io.IOException e) {
            System.out.println("[corvid] friends not saved: " + e);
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
                        post(PRESENCE, m.ownCode(), "here " + where);
                        posted = where;
                        postedAt = now;
                    }
                }
            } catch (Exception e) {
                if (!logged) {
                    System.out.println("[corvid] friends inbox not reached: " + e);
                    logged = true;
                }
            }
            try {
                Thread.sleep(8000);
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
    static void post(String toCode, String body) throws java.io.IOException {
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
        if (when > lastSeen(name) + 60_000) {
            mc.addScheduledTask(() -> saveLastSeen(name, when));
        }
        if (!first && !wasOnline && online(name) != null) {
            mc.addScheduledTask(() -> {
                if (!Modules.friendInvites.dnd.on()) {
                    corvid.Toasts.show("Friend online", name + (where.equals("menu") ? " is online" : " is playing " + where));
                }
            });
        }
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
        for (Map.Entry<String, String> f : m.friends().entrySet()) {
            byCode.put(f.getValue(), f.getKey());
            topics.append(',').append(PRESENCE).append(f.getValue());
        }
        Map<String, String[]> groups = Groups.all();
        for (String id : groups.keySet()) {
            topics.append(',').append(Groups.TOPIC).append(id);
        }
        long from = since != 0 ? since : Math.min(nameTopic != null ? nameFloor : start, start - 600);
        HttpURLConnection c = open("https://ntfy.sh/" + topics + "/json?poll=1&since=" + from);
        StringBuilder text = new StringBuilder();
        try (InputStream in = c.getInputStream()) {
            byte[] chunk = new byte[8192];
            for (int n; (n = in.read(chunk)) > 0 && text.length() < 1 << 20;) {
                text.append(new String(chunk, 0, n, StandardCharsets.UTF_8));
            }
        }
        long newest = 0;
        for (String line : text.toString().split("\n")) {
            try {
                com.google.gson.JsonObject e = new com.google.gson.JsonParser().parse(line).getAsJsonObject();
                if (!"message".equals(e.get("event").getAsString()) || !handled.add(e.get("id").getAsString())) {
                    continue;
                }
                long t = e.get("time").getAsLong();
                newest = Math.max(newest, t);
                String topic = e.get("topic").getAsString(), message = e.get("message").getAsString();
                if (topic.equals(inbox)) {
                    if (t >= start - 60) {
                        String[] words = message.split(" ");
                        received++;
                        mc.addScheduledTask(() -> Modules.friendInvites.message(words));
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
                    if (name != null && t >= start - 180) {
                        presence(name, message, t * 1000, first);
                    }
                } else if (topic.startsWith(Groups.TOPIC) && t >= start - 600) {
                    Groups.handle(groups, topic.substring(Groups.TOPIC.length()), message);
                }
            } catch (RuntimeException ex) {
                // Not a post of ours.
            }
        }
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

    /** Where a friend is playing ("menu" when online but not in a world), or null when not seen in the last 2.5 minutes. */
    public static String online(String friend) {
        Object[] s = seen.get(friend);
        return s == null || System.currentTimeMillis() - (Long) s[1] > ONLINE_FOR ? null : (String) s[0];
    }

    /** A message from the inbox, on the game thread: "add name code" or "invite name code address". */
    void message(String[] w) {
        if (w.length < 3 || !NAME.matcher(w[1]).matches() || !CODE.matcher(w[2]).matches() || !enabled()) {
            return;
        }
        if (names("blocked").contains(w[1].toLowerCase())) {
            return;
        }
        Map<String, String> friends = friends();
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
            say(text(w[1] + " added you as a friend. ", EnumChatFormatting.GRAY)
                    .appendSibling(button("[Add back]", "/cfriend add " + w[1] + " " + w[2], "Add " + w[1] + " to your friends")));
            notify("Friend request", w[1] + " added you: Add back in Friends", 10_000);
        } else if (w[0].equals("ask") && w.length == 3 && w[2].equals(friends.get(w[1]))) {
            asks.remove(w[1]);
            asks.add(w[1]);
            say(text(w[1] + " wants to join you. ", EnumChatFormatting.GRAY)
                    .appendSibling(button("[Invite]", "/cinvite " + w[1], "Invite " + w[1] + " to where you play")));
            notify(w[1] + " wants to join", "Invite them from chat or the Friends menu", 12_000);
        } else if (w[0].equals("group") && w.length == 6 && w[2].equals(friends.get(w[1]))) {
            Groups.invited(w[1], w[3], w[4], w[5]);
        } else if (w[0].equals("msg") && w.length >= 4 && w[2].equals(friends.get(w[1]))) {
            String text = String.join(" ", Arrays.copyOfRange(w, 3, w.length)).replace("\u00a7", "");
            if (text.length() > 256) {
                text = text.substring(0, 256);
            }
            Chats.add("f:" + w[1].toLowerCase(), w[1], text, true);
            if (mc.thePlayer != null && !dnd.on()) {
                mc.thePlayer.addChatMessage(text("[Friends] ", EnumChatFormatting.RED).appendSibling(text(w[1] + ": ", EnumChatFormatting.AQUA))
                        .appendSibling(text(text + " ", EnumChatFormatting.WHITE)).appendSibling(suggest("[Reply]", "/cmsg " + w[1] + " ")));
            }
            notify(w[1], text.length() > 40 ? text.substring(0, 40) + "..." : text, 8000);
        } else if (w[0].equals("invite") && w.length == 4 && ADDRESS.matcher(w[3]).matches() && w[2].equals(friends.get(w[1]))) {
            invites.add(new String[] {w[1], w[3]});
            say(text(w[1] + " invites you to play. ", EnumChatFormatting.GRAY)
                    .appendSibling(button("[Join]", "/corvidjoin " + invites.size(), "Join " + w[3])));
            notify("Invite from " + w[1], "Join from chat or the Friends menu", 15_000);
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
        if (!NAME.matcher(name).matches() || name.equalsIgnoreCase(ownName()) || friends().containsKey(name)) {
            say(text(name.equalsIgnoreCase(ownName()) ? "That is you" : friends().containsKey(name) ? name + " is already your friend"
                    : "A name is 1 to 16 letters, digits or _", EnumChatFormatting.RED));
            return;
        }
        String body;
        try {
            body = "request " + ownName() + " " + NameRequests.b64(keys().getPublic().getEncoded());
        } catch (java.security.GeneralSecurityException e) {
            say(text("Failed: " + e, EnumChatFormatting.RED));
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
        background(() -> {
            String body = "accept " + own + " " + name + " " + NameRequests.seal(NameRequests.publicKey(key), code);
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

    private void friendFromAnswer(String name, String code) {
        java.util.Set<String> asked = names("asked");
        asked.remove(name.toLowerCase());
        names("asked", asked);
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
        friends.keySet().removeIf(n -> n.equalsIgnoreCase(name));
        save(friends);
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
            if (friends().containsKey(w[1])) {
                return;
            }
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
            if (!CODE.matcher(code).matches()) {
                return;
            }
            mark(w[1], vouched);
            friendFromAnswer(w[1], code);
        }
    }

    /** Reads your name's topic from `since`; returns where to read from next. */
    private static IChatComponent text(String s, EnumChatFormatting color) {
        IChatComponent c = new ChatComponentText(s);
        c.getChatStyle().setColor(color);
        return c;
    }

    private static IChatComponent suggest(String label, String command) {
        IChatComponent c = new ChatComponentText(label);
        c.setChatStyle(new ChatStyle().setColor(EnumChatFormatting.GREEN).setBold(true)
                .setChatClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, command)));
        return c;
    }

    /** Sends a message to a friend; it shows in your chat too. */
    public void send(String friend, String text) {
        String friendCode = friends().get(friend);
        String clean = text.replace("\u00a7", "").trim();
        if (friendCode == null || clean.isEmpty()) {
            return;
        }
        String body = "msg " + ownName() + " " + ownCode() + " " + (clean.length() > 256 ? clean.substring(0, 256) : clean);
        Chats.add("f:" + friend.toLowerCase(), ownName(), clean, false);
        if (mc.thePlayer != null) {
            mc.thePlayer.addChatMessage(text("[Friends] ", EnumChatFormatting.RED).appendSibling(text("You to " + friend + ": ", EnumChatFormatting.AQUA))
                    .appendSibling(text(clean, EnumChatFormatting.WHITE)));
        }
        background(() -> post(friendCode, body), null);
    }

    private static IChatComponent button(String label, String command, String hover) {
        IChatComponent c = new ChatComponentText(label);
        c.setChatStyle(new ChatStyle().setColor(EnumChatFormatting.GREEN).setBold(true)
                .setChatClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command))
                .setChatHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new ChatComponentText(hover))));
        return c;
    }

    private static void say(IChatComponent c) {
        status(c.getUnformattedText().replace("[Add back]", "").replace("[Join]", "").trim());
        if (mc.thePlayer != null && !Modules.friendInvites.dnd.on()) {
            mc.thePlayer.addChatMessage(text("[Friends] ", EnumChatFormatting.RED).appendSibling(c));
        }
    }

    private static void say(String s) {
        say(text(s, EnumChatFormatting.GRAY));
    }

    interface Job {
        void run() throws Exception;
    }

    /** Runs network work off the game thread; `done` goes to chat when it worked, the error when not. */
    static void background(Job job, String done) {
        Thread t = new Thread(() -> {
            try {
                job.run();
                if (done != null) {
                    mc.addScheduledTask(() -> say(done));
                }
            } catch (Exception e) {
                mc.addScheduledTask(() -> say(text("Failed: " + e.getMessage(), EnumChatFormatting.RED)));
            }
        }, "Corvid friends");
        t.setDaemon(true);
        t.start();
    }

    private String ownName() {
        return mc.getSession().getUsername();
    }

    void command(String name, String[] a) throws CommandException {
        Map<String, String> friends = friends();
        if (name.equals("corvidjoin")) {
            int i = a.length == 1 ? CommandBase.parseInt(a[0], 1, Math.max(1, invites.size())) - 1 : -1;
            if (i < 0 || i >= invites.size() || invites.get(i) == null) {
                throw new CommandException("No such invite");
            }
            join(i);
        } else if (name.equals("cg")) {
            String id = a.length >= 2 ? Groups.byName(a[0]) : null;
            if (id == null) {
                throw new CommandException("/cg <group> <message>");
            }
            Groups.send(id, String.join(" ", Arrays.copyOfRange(a, 1, a.length)));
        } else if (name.equals("cgroup")) {
            if (a.length >= 3 && a[0].equals("create")) {
                if (!Groups.create(a[1], Arrays.asList(Arrays.copyOfRange(a, 2, a.length)))) {
                    throw new CommandException(status());
                }
                say(status());
            } else if (a.length >= 3 && a[0].equals("add") && Groups.byName(a[1]) != null) {
                Groups.add(Groups.byName(a[1]), Arrays.asList(Arrays.copyOfRange(a, 2, a.length)));
                say(status());
            } else if (a.length == 2 && a[0].equals("leave") && Groups.byName(a[1]) != null) {
                Groups.leave(Groups.byName(a[1]));
            } else if (a.length == 1 && a[0].equals("list")) {
                for (String[] g : Groups.all().values()) {
                    say(text(g[0] + ": " + g[1].replace("|", ", ") + " ", EnumChatFormatting.WHITE).appendSibling(suggest("[Chat]", "/cg " + g[0] + " ")));
                }
                if (Groups.all().isEmpty()) {
                    say("No groups yet: /cgroup create <name> <friend> [friend...]");
                }
            } else {
                throw new CommandException("/cgroup create <name> <friend> [friend...], /cgroup add <name> <friend> [friend...], /cgroup leave <name>, /cgroup list");
            }
        } else if (name.equals("cmsg")) {
            if (a.length < 2 || !friends.containsKey(a[0])) {
                throw new CommandException("/cmsg <friend> <message>");
            }
            send(a[0], String.join(" ", Arrays.copyOfRange(a, 1, a.length)));
        } else if (name.equals("cinvite")) {
            if (a.length != 1 || !friends.containsKey(a[0])) {
                throw new CommandException("/cinvite <friend>; add them first with /cfriend add");
            }
            invite(a[0]);
        } else if (a.length == 2 && a[0].equals("add")) {
            request(a[1]);
        } else if (a.length == 2 && (a[0].equals("accept") || a[0].equals("block") || a[0].equals("unblock"))) {
            if (a[0].equals("accept")) {
                accept(a[1]);
            } else if (a[0].equals("block")) {
                block(a[1]);
            } else {
                unblock(a[1]);
            }
        } else if (a.length == 1 && a[0].equals("dnd")) {
            dnd.set(dnd.on() ? 0 : 1);
            corvid.Config.save();
            status("Do not disturb " + (dnd.on() ? "on" : "off"));
            if (mc.thePlayer != null) {
                mc.thePlayer.addChatMessage(text("[Friends] Do not disturb " + (dnd.on() ? "on" : "off"), EnumChatFormatting.GRAY));
            }
        } else if (a.length == 3 && a[0].equals("add")) {
            if (!add(a[1], a[2])) {
                throw new CommandException("/cfriend add <name>");
            }
        } else if (a.length == 2 && a[0].equals("remove")) {
            if (!friends.containsKey(a[1])) {
                throw new CommandException(a[1] + " is not in your friends");
            }
            remove(a[1]);
        } else if (a.length == 1 && a[0].equals("list")) {
            say(friends.isEmpty() ? "No friends yet: /cfriend add <name>" : "Friends: " + String.join(", ", friends.keySet()));
            for (String f : friends.keySet()) {
                say(text(f + " ", EnumChatFormatting.WHITE).appendSibling(button("[Invite]", "/cinvite " + f, "Invite " + f)));
            }
        } else {
            throw new CommandException("/cfriend add, accept, block, unblock, remove <name>; /cfriend list, dnd");
        }
    }

    /** Adds a friend and tells them, with a button to add you back; false when the name or code is not valid. */
    public boolean add(String name, String friendCode) {
        if (!NAME.matcher(name).matches() || !CODE.matcher(friendCode).matches()) {
            say(text("A name is 1 to 16 letters, digits or _; a code is 16 letters and digits", EnumChatFormatting.RED));
            return false;
        }
        if (friendCode.equals(ownCode())) {
            say(text("That is your own code", EnumChatFormatting.RED));
            return false;
        }
        Map<String, String> friends = friends();
        friends.put(name, friendCode);
        save(friends);
        requests.removeIf(r -> r[0].equals(name));
        String body = "add " + ownName() + " " + ownCode();
        background(() -> post(friendCode, body), name + " added; they were told, with a button to add you back");
        return true;
    }

    public void remove(String name) {
        Map<String, String> friends = friends();
        friends.remove(name);
        save(friends);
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

    /** Asks a friend to invite you to where they play. */
    public void askToJoin(String friend) {
        String friendCode = friends().get(friend);
        if (friendCode != null) {
            String body = "ask " + ownName() + " " + ownCode();
            background(() -> post(friendCode, body), "Asked " + friend + " to invite you");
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
                say(text("Join a world or a server first", EnumChatFormatting.RED));
                return;
            }
            background(() -> post(friendCode, "invite " + from + " " + data.serverIP), friend + " invited to " + data.serverIP);
            return;
        }
        int port = lanPort(server);
        if (port <= 0) {
            String opened = server.shareToLAN(mc.playerController.getCurrentGameType(), false);
            port = opened == null ? -1 : Integer.parseInt(opened);
            if (port <= 0) {
                say(text("The world could not be opened", EnumChatFormatting.RED));
                return;
            }
            say("World opened on port " + port);
        }
        int p = port;
        say("Opening the port on your router...");
        background(() -> {
            if (router == null) {
                router = Upnp.find();
            }
            if (router == null) {
                throw new java.io.IOException("no router answered UPnP; forward TCP port " + p + " yourself, or turn UPnP on in the router");
            }
            router.open(p);
            forwarded = p;
            String ip = router.publicIp();
            if (Upnp.unreachable(ip)) {
                throw new java.io.IOException("your internet provider shares your address (" + ip + "), so friends cannot reach the world");
            }
            post(friendCode, "invite " + from + " " + ip + ":" + p);
        }, friend + " invited to your world");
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

    /** Joins the server a friend is playing on (from their status). */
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
        String friend = invites.get(i)[0], address = invites.get(i)[1];
        invites.set(i, null);
        if (mc.theWorld != null) {
            mc.theWorld.sendQuittingDisconnectingPacket();
            mc.loadWorld(null);
        }
        mc.displayGuiScreen(new GuiConnecting(new GuiMainMenu(), mc, new ServerData(friend + "'s world", address, false)));
    }

    private static final class Command extends CommandBase {
        private final String name, usage;

        Command(String name, String usage) {
            this.name = name;
            this.usage = usage;
        }

        @Override
        public String getCommandName() {
            return name;
        }

        @Override
        public String getCommandUsage(ICommandSender sender) {
            return usage;
        }

        @Override
        public boolean canCommandSenderUseCommand(ICommandSender sender) {
            return true;
        }

        @Override
        public int getRequiredPermissionLevel() {
            return 0;
        }

        @Override
        public List<String> addTabCompletionOptions(ICommandSender sender, String[] args, net.minecraft.util.BlockPos pos) {
            if (name.equals("cfriend") && args.length == 1) {
                return getListOfStringsMatchingLastWord(args, "add", "accept", "block", "unblock", "remove", "list", "dnd");
            }
            if ((name.equals("cinvite") || name.equals("cmsg")) && args.length == 1 || name.equals("cfriend") && args.length == 2 && args[0].equals("remove")) {
                return getListOfStringsMatchingLastWord(args, new ArrayList<String>(Modules.friendInvites.friends().keySet()));
            }
            return null;
        }

        @Override
        public void processCommand(ICommandSender sender, String[] args) throws CommandException {
            Modules.friendInvites.command(name, args);
        }
    }

    /** Self-test: a friend request posted to your own inbox (read back by the inbox thread), and the router asked. */
    public static void testPost() {
        background(() -> {
            post(Modules.friendInvites.ownCode(), "add Tester abcdefghij012345");
            String key = NameRequests.b64(NameRequests.newKeys().getPublic().getEncoded());
            post(NameRequests.TOPIC, mc.getSession().getUsername().toLowerCase(), "request Namer " + key);
            Upnp r = Upnp.find();
            System.out.println("[corvid] UPnP router " + (r == null ? "not found" : "found, public address reachable by friends: "
                    + !Upnp.unreachable(r.publicIp())));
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
        return id != null && Chats.history("g:" + id).stream().anyMatch(r -> r[0].equals("Tester") && r[2].equals("hello squad"));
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
        background(() -> post(Groups.TOPIC, id, "gmsg Tester hello squad"), null);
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
        m.message("invite Steve zzzzzzzzzz012345 1.2.3.4:25565".split(" "));
        m.message("invite Steve abcdefghij012345 bad/address".split(" "));
        boolean dropped = invites.size() == before;
        m.message("invite Steve abcdefghij012345 1.2.3.4:25565".split(" "));
        boolean taken = invites.size() == before + 1 && Arrays.equals(invites.get(before), new String[] {"Steve", "1.2.3.4:25565"});
        invites.remove(invites.size() - 1);
        m.store("list", saved);
        return kept && dropped && taken && !Upnp.unreachable("85.120.1.2") && Upnp.unreachable("100.72.3.4") && Upnp.unreachable("192.168.1.5");
    }
}
