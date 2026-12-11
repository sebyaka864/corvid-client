package corvid.feature;

import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import corvid.Module;
import corvid.Setting;
import corvid.Version;

/**
 * Discord Rich Presence from the game itself, so it follows you from the menus to a world or a server whatever
 * started the game. Talks to Discord's local pipe on its own thread; the texts come from the Corvid launcher
 * (-Dcorvid.presence) or are the defaults, the application ID from the launcher or the one built into the jar.
 */
public final class DiscordPresence extends Module {
    private final Setting server = add(Setting.bool("server", "Show the server you play on", true));
    private final Setting time = add(Setting.bool("time", "Show the time played", true));

    /** Discord shows a picture from a link, so the application needs no uploaded art. */
    private static final String LOGO =
            "https://raw.githubusercontent.com/sebyaka864/corvid-client/main/mod/resources/assets/corvid/textures/gui/emblem.png";
    private static final long STARTED = System.currentTimeMillis() / 1000;
    private volatile String place;
    private Thread thread;

    public DiscordPresence() {
        super("discord", "Discord Presence", "Shows Corvid Client and where you play on your Discord profile", true);
        category = "Utility";
    }

    /** Every client tick, in a world or not (modules only tick in a world), from corvid.Events. */
    public void update() {
        if (!enabled() && (thread == null || !thread.isAlive())) {
            return;
        }
        String now;
        if (mc.theWorld == null) {
            now = "";
        } else if (mc.isSingleplayer()) {
            now = "Singleplayer";
        } else {
            now = mc.getCurrentServerData() == null ? "a server" : mc.getCurrentServerData().serverIP;
        }
        place = now;
        if ((thread == null || !thread.isAlive()) && System.getProperty("os.name", "").startsWith("Windows")
                && !"off".equals(System.getProperty("corvid.discord"))) {
            thread = new Thread(this::run, "Corvid Discord");
            thread.setDaemon(true);
            thread.start();
        }
    }

    private static String appId() {
        String id = System.getProperty("corvid.discord.app", "").trim();
        if (!id.isEmpty()) {
            return id;
        }
        try (InputStream in = DiscordPresence.class.getResourceAsStream("/assets/corvid/discord.txt")) {
            return in == null ? "" : new String(readAll(in), StandardCharsets.UTF_8).trim();
        } catch (java.io.IOException e) {
            return "";
        }
    }

    private static byte[] readAll(InputStream in) throws java.io.IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[256];
        for (int n; (n = in.read(buffer)) > 0; ) {
            out.write(buffer, 0, n);
        }
        return out.toByteArray();
    }

    /** Connects, then sends the activity whenever where you play changes; reconnects after Discord restarts. */
    private void run() {
        String app = appId();
        if (app.isEmpty()) {
            System.out.println("[corvid] Discord presence: no application ID");
            return;
        }
        RandomAccessFile pipe = null;
        String sent = null;
        boolean wasOn = false;
        while (true) {
            try {
                boolean on = enabled();
                if (on != wasOn) {
                    sent = null;
                }
                wasOn = on;
                if (!on) {
                    close(pipe);
                    pipe = null;
                } else {
                    if (pipe == null) {
                        pipe = connect(app);
                        sent = null;
                    }
                    String key = place + "|" + server.on() + "|" + time.on();
                    if (pipe != null && !key.equals(sent)) {
                        JsonObject command = new JsonObject();
                        command.addProperty("cmd", "SET_ACTIVITY");
                        command.addProperty("nonce", Long.toString(System.nanoTime()));
                        JsonObject args = new JsonObject();
                        args.addProperty("pid", pid());
                        args.add("activity", activity(place));
                        command.add("args", args);
                        write(pipe, 1, command.toString());
                        String reply = read(pipe);
                        System.out.println(reply.contains("\"evt\":\"ERROR\"") ? "[corvid] Discord presence refused: " + reply
                                : "[corvid] Discord presence shown: " + (place.isEmpty() ? "menus" : place));
                        sent = key;
                    }
                }
            } catch (java.io.IOException | RuntimeException e) {
                close(pipe);
                pipe = null;
                sent = null;
            }
            try {
                Thread.sleep(pipe == null && wasOn ? 20000 : 2000);
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    private static RandomAccessFile connect(String app) throws java.io.IOException {
        for (int i = 0; i < 10; i++) {
            RandomAccessFile pipe;
            try {
                pipe = new RandomAccessFile("\\\\.\\pipe\\discord-ipc-" + i, "rw");
            } catch (java.io.IOException e) {
                continue;
            }
            JsonObject hello = new JsonObject();
            hello.addProperty("v", 1);
            hello.addProperty("client_id", app);
            write(pipe, 0, hello.toString());
            String reply = read(pipe);
            if (reply.contains("\"evt\":\"READY\"")) {
                System.out.println("[corvid] Discord presence connected");
                return pipe;
            }
            System.out.println("[corvid] Discord presence: " + reply);
            close(pipe);
        }
        return null;
    }

    private static int pid() {
        String name = java.lang.management.ManagementFactory.getRuntimeMXBean().getName();
        try {
            return Integer.parseInt(name.substring(0, name.indexOf('@')));
        } catch (RuntimeException e) {
            return 0;
        }
    }

    private static void write(RandomAccessFile pipe, int op, String json) throws java.io.IOException {
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        byte[] frame = new byte[8 + body.length];
        java.nio.ByteBuffer.wrap(frame).order(java.nio.ByteOrder.LITTLE_ENDIAN).putInt(op).putInt(body.length).put(body);
        pipe.write(frame);
    }

    private static String read(RandomAccessFile pipe) throws java.io.IOException {
        byte[] header = new byte[8];
        pipe.readFully(header);
        int length = java.nio.ByteBuffer.wrap(header).order(java.nio.ByteOrder.LITTLE_ENDIAN).getInt(4);
        byte[] body = new byte[Math.max(0, Math.min(length, 1 << 20))];
        pipe.readFully(body);
        return new String(body, StandardCharsets.UTF_8);
    }

    private static void close(RandomAccessFile pipe) {
        if (pipe != null) {
            try {
                pipe.close();
            } catch (java.io.IOException e) {
                System.out.println("[corvid] Discord pipe: " + e);
            }
        }
    }

    /** The launcher's texts (see launcher/src/discord.rs), or Corvid's defaults. */
    private JsonObject activity(String where) {
        JsonObject texts = new JsonObject();
        try {
            String given = System.getProperty("corvid.presence");
            if (given != null) {
                texts = new JsonParser().parse(given).getAsJsonObject();
            }
        } catch (RuntimeException e) {
            System.out.println("[corvid] Discord presence texts: " + e);
        }
        String details = text(texts, "details", "Playing Minecraft 1.8.9");
        String menu = text(texts, "state_menu", "In the menus");
        String onServer = text(texts, "state_server", "On {server}");
        boolean showServer = server.on() && (!texts.has("show_server") || texts.get("show_server").getAsBoolean());
        String state = where.isEmpty() ? menu : where.equals("Singleplayer") ? "In singleplayer"
                : showServer ? onServer : "In multiplayer";
        JsonObject activity = new JsonObject();
        put(activity, "details", fill(details, where));
        put(activity, "state", fill(state, where));
        if (time.on() && (!texts.has("show_time") || texts.get("show_time").getAsBoolean())) {
            JsonObject stamps = new JsonObject();
            stamps.addProperty("start", STARTED);
            activity.add("timestamps", stamps);
        }
        if (!texts.has("show_logo") || texts.get("show_logo").getAsBoolean()) {
            JsonObject assets = new JsonObject();
            assets.addProperty("large_image", LOGO);
            assets.addProperty("large_text", fill(text(texts, "logo_text", "Corvid Client {version}"), where));
            activity.add("assets", assets);
        }
        String label = text(texts, "button_label", "").trim(), url = text(texts, "button_url", "").trim();
        if (!label.isEmpty() && (url.startsWith("https://") || url.startsWith("http://"))) {
            JsonObject button = new JsonObject();
            button.addProperty("label", label);
            button.addProperty("url", url);
            JsonArray buttons = new JsonArray();
            buttons.add(button);
            activity.add("buttons", buttons);
        }
        return activity;
    }

    private static String text(JsonObject texts, String key, String fallback) {
        return texts.has(key) && texts.get(key).isJsonPrimitive() ? texts.get(key).getAsString() : fallback;
    }

    private String fill(String text, String where) {
        String name = mc.getSession() == null ? "" : mc.getSession().getUsername();
        return text.replace("{server}", where).replace("{name}", name).replace("{version}", Version.VALUE).trim();
    }

    private static void put(JsonObject o, String key, String value) {
        if (value.length() >= 2) {
            o.addProperty(key, value.length() > 128 ? value.substring(0, 128) : value);
        }
    }
}
