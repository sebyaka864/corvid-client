package corvid.feature;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import corvid.Modules;
import net.minecraft.client.Minecraft;
import net.minecraft.event.ClickEvent;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatStyle;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IChatComponent;

/**
 * Group chats between friends. A group is a secret id; its ntfy topic is the group's room, which only members know:
 * the one who makes it sends the id to each member's inbox. Members are kept in the friends file as id:name:a|b|c.
 */
public final class Groups {
    static final String TOPIC = "corvid-group-v1-";
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{1,16}"), ID = Pattern.compile("[a-z0-9]{16}");
    private static final java.util.Set<String> seenIds = java.util.Collections.newSetFromMap(new LinkedHashMap<String, Boolean>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Boolean> e) {
            return size() > 500;
        }
    });
    private static long since = System.currentTimeMillis() / 1000 - 600;

    private Groups() {
    }

    /** Your groups: id to [name, members joined by |]. */
    public static Map<String, String[]> all() {
        Map<String, String[]> map = new LinkedHashMap<String, String[]>();
        for (String entry : Modules.friendInvites.stored("groups").split(";")) {
            String[] p = entry.split(":");
            if (p.length == 3 && ID.matcher(p[0]).matches() && NAME.matcher(p[1]).matches()) {
                map.put(p[0], new String[] {p[1], p[2]});
            }
        }
        return map;
    }

    private static void save(Map<String, String[]> map) {
        StringBuilder b = new StringBuilder();
        for (Map.Entry<String, String[]> e : map.entrySet()) {
            b.append(b.length() == 0 ? "" : ";").append(e.getKey()).append(':').append(e.getValue()[0]).append(':').append(e.getValue()[1]);
        }
        Modules.friendInvites.store("groups", b.toString());
    }

    /** The id of your group called `name` (any case), or null. */
    public static String byName(String name) {
        for (Map.Entry<String, String[]> e : all().entrySet()) {
            if (e.getValue()[0].equalsIgnoreCase(name)) {
                return e.getKey();
            }
        }
        return null;
    }

    /** Makes a group with some of your friends and tells each of them; false when the name or members are not valid. */
    public static boolean create(String name, List<String> members) {
        FriendInvites m = Modules.friendInvites;
        Map<String, String> friends = m.friends();
        List<String> in = new ArrayList<String>();
        for (String member : members) {
            for (String f : friends.keySet()) {
                if (f.equalsIgnoreCase(member.trim()) && !in.contains(f)) {
                    in.add(f);
                }
            }
        }
        if (!NAME.matcher(name).matches() || in.isEmpty() || byName(name) != null) {
            FriendInvites.status(byName(name) != null ? "You already have a group called " + name
                    : "A group needs a name (letters, digits, _) and at least one friend");
            return false;
        }
        SecureRandom random = new SecureRandom();
        StringBuilder id = new StringBuilder();
        for (int i = 0; i < 16; i++) {
            id.append("abcdefghijklmnopqrstuvwxyz0123456789".charAt(random.nextInt(36)));
        }
        String own = Minecraft.getMinecraft().getSession().getUsername();
        List<String> everyone = new ArrayList<String>(in);
        everyone.add(0, own);
        Map<String, String[]> groups = all();
        groups.put(id.toString(), new String[] {name, String.join("|", everyone)});
        save(groups);
        String body = "group " + own + " " + m.ownCode() + " " + id + " " + name + " " + String.join("|", everyone);
        for (String f : in) {
            String code = friends.get(f);
            FriendInvites.background(() -> FriendInvites.post(code, body), null);
        }
        FriendInvites.status("Group " + name + " made with " + String.join(", ", in));
        return true;
    }

    /** An invitation to a group from a friend (already checked): joins it and says so. */
    static void invited(String from, String id, String name, String members) {
        if (!ID.matcher(id).matches() || !NAME.matcher(name).matches() || !members.matches("[A-Za-z0-9_|]{1,400}")) {
            return;
        }
        Map<String, String[]> groups = all();
        if (groups.containsKey(id)) {
            groups.get(id)[1] = members;
            save(groups);
            return;
        }
        String shown = name;
        for (int i = 2; byName(shown) != null; i++) {
            shown = name + i;
        }
        groups.put(id, new String[] {shown, members});
        save(groups);
        Modules.friendInvites.notify("Group chat", from + " added you to " + shown, 8000);
    }

    /** Adds friends to a group you are in: they get the room, the others learn the new members. */
    public static void add(String id, List<String> names) {
        Map<String, String[]> groups = all();
        String[] g = groups.get(id);
        Map<String, String> friends = Modules.friendInvites.friends();
        List<String> members = new ArrayList<String>(java.util.Arrays.asList(g[1].split("\\|")));
        List<String> added = new ArrayList<String>();
        for (String n : names) {
            for (String f : friends.keySet()) {
                if (f.equalsIgnoreCase(n.trim()) && members.stream().noneMatch(f::equalsIgnoreCase)) {
                    members.add(f);
                    added.add(f);
                }
            }
        }
        if (added.isEmpty()) {
            FriendInvites.status("No new friends to add to " + g[0]);
            return;
        }
        g[1] = String.join("|", members);
        save(groups);
        String own = Minecraft.getMinecraft().getSession().getUsername();
        String body = "group " + own + " " + Modules.friendInvites.ownCode() + " " + id + " " + g[0] + " " + g[1];
        for (String f : added) {
            String code = friends.get(f);
            FriendInvites.background(() -> FriendInvites.post(code, body), null);
        }
        String note = "gadd " + own + " " + g[1];
        FriendInvites.background(() -> FriendInvites.post(TOPIC, id, note), null);
        FriendInvites.status(String.join(", ", added) + " added to " + g[0]);
    }

    public static void leave(String id) {
        Map<String, String[]> groups = all();
        String[] g = groups.remove(id);
        save(groups);
        if (g != null) {
            String own = Minecraft.getMinecraft().getSession().getUsername();
            FriendInvites.background(() -> FriendInvites.post(TOPIC, id, "gleave " + own), "You left " + g[0]);
        }
    }

    public static void send(String id, String text) {
        String[] g = all().get(id);
        String clean = text.replace("\u00a7", "").trim();
        if (g == null || clean.isEmpty()) {
            return;
        }
        String own = Minecraft.getMinecraft().getSession().getUsername();
        String body = "gmsg " + own + " " + (clean.length() > 256 ? clean.substring(0, 256) : clean);
        Chats.add("g:" + id, own, clean, false);
        show(g[0], "You", clean);
        FriendInvites.background(() -> FriendInvites.post(TOPIC, id, body), null);
    }


    private static void show(String group, String from, String text) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null || Modules.friendInvites.dnd.on()) {
            return;
        }
        IChatComponent line = new ChatComponentText("[" + group + "] ");
        line.getChatStyle().setColor(EnumChatFormatting.LIGHT_PURPLE);
        IChatComponent who = new ChatComponentText(from + ": ");
        who.getChatStyle().setColor(EnumChatFormatting.AQUA);
        IChatComponent reply = new ChatComponentText(" [Reply]");
        reply.setChatStyle(new ChatStyle().setColor(EnumChatFormatting.GREEN).setBold(true)
                .setChatClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, "/cg " + group + " ")));
        mc.thePlayer.addChatMessage(line.appendSibling(who).appendSibling(new ChatComponentText(text)).appendSibling(reply));
    }

    /** Reads every group's room at once (worker thread). */
    static void poll() throws java.io.IOException {
        Map<String, String[]> groups = all();
        if (groups.isEmpty()) {
            return;
        }
        StringBuilder topics = new StringBuilder();
        for (String id : groups.keySet()) {
            topics.append(topics.length() == 0 ? "" : ",").append(TOPIC).append(id);
        }
        HttpURLConnection c = (HttpURLConnection) new URL("https://ntfy.sh/" + topics + "/json?poll=1&since=" + since).openConnection();
        c.setConnectTimeout(10_000);
        c.setReadTimeout(15_000);
        c.setRequestProperty("User-Agent", "Corvid");
        StringBuilder text = new StringBuilder();
        try (InputStream in = c.getInputStream()) {
            byte[] chunk = new byte[8192];
            for (int n; (n = in.read(chunk)) > 0 && text.length() < 1 << 18;) {
                text.append(new String(chunk, 0, n, StandardCharsets.UTF_8));
            }
        }
        String own = Minecraft.getMinecraft().getSession().getUsername();
        for (String line : text.toString().split("\\n")) {
            try {
                com.google.gson.JsonObject e = new com.google.gson.JsonParser().parse(line).getAsJsonObject();
                if (!"message".equals(e.get("event").getAsString()) || !seenIds.add(e.get("id").getAsString())) {
                    continue;
                }
                since = Math.max(since, e.get("time").getAsLong() - 30);
                String id = e.get("topic").getAsString().substring(TOPIC.length());
                String[] g = groups.get(id);
                String[] w = e.get("message").getAsString().split(" ", 3);
                if (g == null || w.length < 2 || !NAME.matcher(w[1]).matches() || w[1].equalsIgnoreCase(own)
                        || Modules.friendInvites.names("blocked").contains(w[1].toLowerCase())) {
                    continue;
                }
                if (w[0].equals("gmsg") && w.length == 3) {
                    String msg = w[2].replace("\u00a7", "");
                    String body = msg.length() > 256 ? msg.substring(0, 256) : msg;
                    Chats.add("g:" + id, w[1], body, true);
                    Minecraft.getMinecraft().addScheduledTask(() -> {
                        show(g[0], w[1], body);
                        Modules.friendInvites.notify(g[0], w[1] + ": " + (body.length() > 34 ? body.substring(0, 34) + "..." : body), 7000);
                    });
                } else if (w[0].equals("gadd") && w.length == 3 && w[2].matches("[A-Za-z0-9_|]{1,400}")) {
                    Map<String, String[]> now = all();
                    if (now.containsKey(id)) {
                        now.get(id)[1] = w[2];
                        save(now);
                    }
                } else if (w[0].equals("gleave")) {
                    Minecraft.getMinecraft().addScheduledTask(() -> FriendInvites.status(w[1] + " left " + g[0]));
                }
            } catch (RuntimeException ex) {
                // Not a message of ours.
            }
        }
    }
}
