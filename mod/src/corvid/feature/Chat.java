package corvid.feature;

import java.util.ArrayList;
import java.util.List;

import corvid.Module;
import corvid.Modules;
import corvid.Setting;
import net.minecraft.client.gui.GuiChat;

/**
 * Every chat feature in one module: a switch for each (timestamps, compact, rounded panel, mentions, filter, toggle
 * key, copy) followed by its own options.
 */
public final class Chat extends Module {
    private final List<Module> parts = new ArrayList<Module>();
    private final List<Setting> switches = new ArrayList<Setting>();
    private final List<Boolean> last = new ArrayList<Boolean>();
    private final Setting infinite = add(Setting.bool("infinite", "Infinite history", false));
    private final Setting history = add(Setting.number("history", "History length", 100, 10, 500, 10).showIf(() -> !infinite.on()));
    private final Setting font = add(HdFont.own());
    private final Setting aboveHearts = add(Setting.bool("abovehearts", "Move chat above hearts", false));
    private final Setting noClose = add(Setting.bool("noclose", "No close my chat", false));
    private final Setting hypixelLength = add(Setting.bool("hypixellength", "1.11 chat length on 1.8.9 (Hypixel only)", false));
    private final Setting longLength = add(Setting.bool("longlength", "Super long chat length (singleplayer only)", false));
    /** The menu's order (ids as prefixed by their part); the rest follow in their own order. */
    private static final String[] ORDER = {"timestamps", "timestamps.twentyfour", "timestamps.bold", "compactchat", "infinite", "history",
        "roundedchat.bgcolor", "roundedchat.softedge", "roundedchat.edgesize", "roundedchat.blur", "roundedchat.blurstrength",
        "timestamps.color", "mentions", "mentions.bold", "mentions.underline", "mentions.italic", "mentions.sound",
        "mentions.color", "font", "abovehearts", "noclose", "chatanimations", "chatanimations.messages", "chatanimations.smoothspeed",
        "hypixellength", "longlength"};

    public Chat(Module... parts) {
        super("chat", "Chat", "Everything for chat: rounded panel, timestamps, stacking, mentions, filter, copy, toggle key", true);
        category = "Chat";
        for (Module part : parts) {
            Setting on = add(Setting.bool(part.id, part.name, part.enabledByDefault()));
            for (Setting s : part.settings) {
                s.prefix(part.id, part.name);
                add(s);
            }
            part.partOf(this, on);
            this.parts.add(part);
            switches.add(on);
            last.add(null);
        }
        List<Setting> ordered = new ArrayList<Setting>();
        for (String id : ORDER) {
            for (Setting s : settings) {
                if (s.id.equals(id)) {
                    ordered.add(s);
                }
            }
        }
        for (Setting s : settings) {
            if (!ordered.contains(s)) {
                ordered.add(s);
            }
        }
        settings.clear();
        settings.addAll(ordered);
    }

    /** Each part converts its own saved settings (kept here under "part.id"). */
    @Override
    protected void migrate(com.google.gson.JsonObject settings) {
        com.google.gson.JsonElement vanilla = settings.remove("vanillafont");
        if (vanilla != null && vanilla.getAsDouble() > 0) {
            settings.addProperty("font", 1);
        }
        for (Module part : parts) {
            String prefix = part.id + ".";
            com.google.gson.JsonObject own = new com.google.gson.JsonObject();
            for (java.util.Map.Entry<String, com.google.gson.JsonElement> e : new ArrayList<java.util.Map.Entry<String, com.google.gson.JsonElement>>(settings.entrySet())) {
                if (e.getKey().startsWith(prefix)) {
                    own.add(e.getKey().substring(prefix.length()), e.getValue());
                    settings.remove(e.getKey());
                }
            }
            part.migrateSettings(own);
            for (java.util.Map.Entry<String, com.google.gson.JsonElement> e : own.entrySet()) {
                settings.add(prefix + e.getKey(), e.getValue());
            }
        }
    }

    private static Chat m() {
        return Modules.chat;
    }

    /** GuiNewChat.setChatLine: how many lines chat keeps (vanilla 100). */
    public static int history() {
        return !m().enabled() ? 100 : m().infinite.on() ? Integer.MAX_VALUE : (int) m().history.get();
    }

    /** GuiChat's input and C01PacketChatMessage: the longest message (vanilla 100). */
    public static int maxLength() {
        if (!m().enabled()) {
            return 100;
        }
        if (m().longLength.on() && mc.isSingleplayer()) {
            return 32000;
        }
        net.minecraft.client.multiplayer.ServerData server = mc.getCurrentServerData();
        if (m().hypixelLength.on() && server != null && !mc.isSingleplayer() && server.serverIP != null
                && server.serverIP.toLowerCase().replaceAll(":\\d+$", "").endsWith("hypixel.net")) {
            return 256;
        }
        return 100;
    }

    /** GuiNewChat.drawChat and setChatLine begin (true) and end (false). */
    public static void drawing(boolean now) {
        HdFont.use(now && m().enabled() ? m().font : null);
    }

    /** A new frame: nothing is drawing chat (in case a drawing ended in an exception). */
    public static void frame() {
        HdFont.use(null);
    }

    /** EntityPlayerSP.closeScreenAndDropStack (a server closing the open screen): true keeps chat open. */
    public static boolean keepOpen() {
        return m().enabled() && m().noClose.on() && mc.currentScreen instanceof GuiChat;
    }

    /** How far up chat was last drawn, in GUI pixels. */
    public static int lifted;

    /** GuiNewChat.getChatComponent's mouse height (from the bottom, in screen pixels): links are where the lifted chat draws them. */
    public static int mouse(int y) {
        return lifted == 0 ? y : y - lifted * new net.minecraft.client.gui.ScaledResolution(mc).getScaleFactor();
    }

    /** How far up chat moves so it starts above the hearts and armour bar. */
    public int lift(int chatBottom, int screenHeight) {
        if (!enabled() || !aboveHearts.on() || mc.thePlayer == null || mc.playerController == null
                || !mc.playerController.shouldDrawHUD()) {
            return 0;
        }
        float health = mc.thePlayer.getMaxHealth() + mc.thePlayer.getAbsorptionAmount();
        int rows = (int) Math.ceil(health / 2 / 10), rowHeight = Math.max(10 - (rows - 2), 3);
        int top = screenHeight - 39 - (rows - 1) * rowHeight - (mc.thePlayer.getTotalArmorValue() > 0 ? 10 : 0);
        return Math.max(0, chatBottom - (top - 2));
    }

    private int fontWas = -1;

    @Override
    public void tick() {
        if (fontWas != font.index()) {
            if (fontWas >= 0) {
                HdFont.rewrapChat();
            }
            fontWas = font.index();
        }
        for (int i = 0; i < parts.size(); i++) {
            Module part = parts.get(i);
            boolean on = part.enabled();
            Boolean before = last.get(i);
            if (before != null && before != on) {
                part.partChanged(on);
            }
            last.set(i, on);
            if (on) {
                try {
                    part.tick();
                } catch (RuntimeException e) {
                    corvid.Failures.report(part, e);
                }
            }
        }
    }

    @Override
    protected void onDisable() {
        for (int i = 0; i < parts.size(); i++) {
            if (switches.get(i).on()) {
                parts.get(i).partChanged(false);
            }
            last.set(i, false);
        }
    }
}
