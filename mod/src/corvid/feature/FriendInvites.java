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
import corvid.Setting;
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
    private static final String INBOX = "https://ntfy.sh/corvid-friends-v1-";
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{1,16}"), CODE = Pattern.compile("[a-z0-9]{16}"),
            ADDRESS = Pattern.compile("[A-Za-z0-9.\\-]{1,80}(:\\d{1,5})?");
    private final Setting code = add(Setting.text("code", "Friend code", "").showIf(() -> false));
    private final Setting list = add(Setting.text("list", "Friends", "").showIf(() -> false));
    private static Thread worker;
    /** Invites received: [name, address]; /corvidjoin takes the number. */
    private static final List<String[]> invites = new ArrayList<String[]>();
    private static Upnp router;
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
    }

    @Override
    public void tick() {
        if (!CODE.matcher(code.text()).matches()) {
            SecureRandom random = new SecureRandom();
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < 16; i++) {
                b.append("abcdefghijklmnopqrstuvwxyz0123456789".charAt(random.nextInt(36)));
            }
            code.setText(b.toString());
            corvid.Config.save();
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

    public String ownCode() {
        return code.text();
    }

    /** Friends as name to code, in the order added. */
    public Map<String, String> friends() {
        Map<String, String> map = new LinkedHashMap<String, String>();
        for (String entry : list.text().split(",")) {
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
        list.setText(b.toString());
        corvid.Config.save();
    }

    private static void run() {
        String since = "1m";
        boolean logged = false;
        while (true) {
            try {
                FriendInvites m = Modules.friendInvites;
                if (m.enabled() && CODE.matcher(m.ownCode()).matches()) {
                    since = poll(m.ownCode(), since);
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
    static String poll(String ownCode, String since) throws java.io.IOException {
        HttpURLConnection c = open(INBOX + ownCode + "/json?poll=1&since=" + since);
        StringBuilder text = new StringBuilder();
        try (InputStream in = c.getInputStream()) {
            byte[] chunk = new byte[8192];
            for (int n; (n = in.read(chunk)) > 0 && text.length() < 1 << 18;) {
                text.append(new String(chunk, 0, n, StandardCharsets.UTF_8));
            }
        }
        for (String line : text.toString().split("\n")) {
            try {
                com.google.gson.JsonObject event = new com.google.gson.JsonParser().parse(line).getAsJsonObject();
                if (!"message".equals(event.get("event").getAsString())) {
                    continue;
                }
                since = event.get("id").getAsString();
                String[] words = event.get("message").getAsString().split(" ");
                received++;
                mc.addScheduledTask(() -> Modules.friendInvites.message(words));
            } catch (RuntimeException e) {
                // Not a message of ours.
            }
        }
        return since;
    }

    static void post(String toCode, String body) throws java.io.IOException {
        HttpURLConnection c = open(INBOX + toCode);
        c.setRequestMethod("POST");
        c.setDoOutput(true);
        try (OutputStream out = c.getOutputStream()) {
            out.write(body.getBytes(StandardCharsets.UTF_8));
        }
        if (c.getResponseCode() != 200) {
            throw new java.io.IOException("ntfy answered " + c.getResponseCode());
        }
    }

    /** A message from the inbox, on the game thread: "add name code" or "invite name code address". */
    void message(String[] w) {
        if (w.length < 3 || !NAME.matcher(w[1]).matches() || !CODE.matcher(w[2]).matches() || !enabled()) {
            return;
        }
        Map<String, String> friends = friends();
        if (w[0].equals("add") && w.length == 3) {
            if (w[2].equals(friends.get(w[1]))) {
                return;
            }
            say(text(w[1] + " added you as a friend. ", EnumChatFormatting.GRAY)
                    .appendSibling(button("[Add back]", "/cfriend add " + w[1] + " " + w[2], "Add " + w[1] + " to your friends")));
            corvid.Toasts.show("Friend request", w[1] + " added you");
        } else if (w[0].equals("invite") && w.length == 4 && ADDRESS.matcher(w[3]).matches() && w[2].equals(friends.get(w[1]))) {
            invites.add(new String[] {w[1], w[3]});
            say(text(w[1] + " invites you to play. ", EnumChatFormatting.GRAY)
                    .appendSibling(button("[Join]", "/corvidjoin " + invites.size(), "Join " + w[3])));
            corvid.Toasts.show("Invite", w[1] + " invites you to play");
        }
    }

    private static IChatComponent text(String s, EnumChatFormatting color) {
        IChatComponent c = new ChatComponentText(s);
        c.getChatStyle().setColor(color);
        return c;
    }

    private static IChatComponent button(String label, String command, String hover) {
        IChatComponent c = new ChatComponentText(label);
        c.setChatStyle(new ChatStyle().setColor(EnumChatFormatting.GREEN).setBold(true)
                .setChatClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command))
                .setChatHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new ChatComponentText(hover))));
        return c;
    }

    private static void say(IChatComponent c) {
        if (mc.thePlayer != null) {
            mc.thePlayer.addChatMessage(text("[Friends] ", EnumChatFormatting.RED).appendSibling(c));
        }
    }

    private static void say(String s) {
        say(text(s, EnumChatFormatting.GRAY));
    }

    private interface Job {
        void run() throws Exception;
    }

    /** Runs network work off the game thread; `done` goes to chat when it worked, the error when not. */
    private static void background(Job job, String done) {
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
            if (i < 0 || i >= invites.size()) {
                throw new CommandException("No such invite");
            }
            join(invites.get(i)[0], invites.get(i)[1]);
        } else if (name.equals("cinvite")) {
            if (a.length != 1 || !friends.containsKey(a[0])) {
                throw new CommandException("/cinvite <friend>; add them first with /cfriend add");
            }
            invite(a[0], friends.get(a[0]));
        } else if (a.length == 3 && a[0].equals("add")) {
            if (!NAME.matcher(a[1]).matches() || !CODE.matcher(a[2]).matches()) {
                throw new CommandException("/cfriend add <name> <their friend code>");
            }
            friends.put(a[1], a[2]);
            save(friends);
            String body = "add " + ownName() + " " + ownCode();
            background(() -> post(a[2], body), a[1] + " added; they were told, with a button to add you back");
        } else if (a.length == 2 && a[0].equals("remove")) {
            if (friends.remove(a[1]) == null) {
                throw new CommandException(a[1] + " is not in your friends");
            }
            save(friends);
            say(a[1] + " removed");
        } else if (a.length == 1 && a[0].equals("list")) {
            say(friends.isEmpty() ? "No friends yet: /cfriend add <name> <code>" : "Friends: " + String.join(", ", friends.keySet()));
            for (String f : friends.keySet()) {
                say(text(f + " ", EnumChatFormatting.WHITE).appendSibling(button("[Invite]", "/cinvite " + f, "Invite " + f)));
            }
        } else if (a.length == 1 && a[0].equals("code")) {
            net.minecraft.client.gui.GuiScreen.setClipboardString(ownCode());
            say("Your friend code (copied): " + ownCode() + ". Friends add you with /cfriend add " + ownName() + " " + ownCode());
        } else {
            throw new CommandException("/cfriend add <name> <code>, /cfriend remove <name>, /cfriend list, /cfriend code");
        }
    }

    private void invite(String friend, String friendCode) {
        String from = ownName() + " " + ownCode();
        IntegratedServer server = mc.getIntegratedServer();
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

    private static void join(String friend, String address) {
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
                return getListOfStringsMatchingLastWord(args, "add", "remove", "list", "code");
            }
            if (name.equals("cinvite") && args.length == 1 || name.equals("cfriend") && args.length == 2 && args[0].equals("remove")) {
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
            Upnp r = Upnp.find();
            System.out.println("[corvid] UPnP router " + (r == null ? "not found" : "found, public address reachable by friends: "
                    + !Upnp.unreachable(r.publicIp())));
        }, null);
    }

    /** Self-test: names and codes kept as text, invites from strangers dropped, a message read back from a real inbox. */
    public static boolean check() {
        FriendInvites m = Modules.friendInvites;
        String saved = m.list.text();
        m.save(new LinkedHashMap<String, String>(java.util.Collections.singletonMap("Steve", "abcdefghij012345")));
        boolean kept = m.friends().equals(java.util.Collections.singletonMap("Steve", "abcdefghij012345"));
        int before = invites.size();
        m.message("invite Alex zzzzzzzzzz012345 1.2.3.4:25565".split(" "));
        m.message("invite Steve zzzzzzzzzz012345 1.2.3.4:25565".split(" "));
        m.message("invite Steve abcdefghij012345 bad/address".split(" "));
        boolean dropped = invites.size() == before;
        m.message("invite Steve abcdefghij012345 1.2.3.4:25565".split(" "));
        boolean taken = invites.size() == before + 1 && Arrays.equals(invites.get(before), new String[] {"Steve", "1.2.3.4:25565"});
        invites.remove(invites.size() - 1);
        m.list.setText(saved);
        return kept && dropped && taken && !Upnp.unreachable("85.120.1.2") && Upnp.unreachable("100.72.3.4") && Upnp.unreachable("192.168.1.5");
    }
}
