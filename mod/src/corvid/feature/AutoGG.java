package corvid.feature;

import corvid.Module;
import corvid.Setting;
import net.minecraft.util.EnumChatFormatting;

/** Says gg in chat when a game ends: a server message holding one of the end words starts it. */
public final class AutoGG extends Module {
    private final Setting message = add(Setting.text("message", "Message", "gg"));
    private final Setting delay = add(Setting.number("delay", "Delay (seconds)", 1, 0, 5, 0.5));
    private final Setting words = add(Setting.text("words", "Game end words (comma separated)",
            "1st Killer,Winner -,Winner:,Winners -,WINNER!,VICTORY,You won,won the game,Reward Summary"));
    private long due = -1, last;
    private net.minecraft.world.World dueIn;

    public AutoGG() {
        super("autogg", "AutoGG", "Says gg in chat when a game ends", false);
        category = "Chat";
    }

    /** A chat message arrived. */
    public void chat(String formatted) {
        long now = System.currentTimeMillis();
        if (due < 0 && now - last > 10_000 && ends(EnumChatFormatting.getTextWithoutFormattingCodes(formatted))) {
            due = now + Math.round(delay.get() * 1000);
            dueIn = mc.theWorld;
        }
    }

    /** True when a server line (not a player's own words) holds an end word. */
    public boolean ends(String text) {
        if (text == null || text.startsWith("<") && text.contains("> ")) {
            return false;
        }
        // "Name: words" is a player talking: only words before the colon count.
        int colon = text.indexOf(": ");
        for (String word : words.text().split(",")) {
            word = word.trim();
            int at = word.isEmpty() ? -1 : text.indexOf(word);
            if (at >= 0 && (colon < 0 || at < colon)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void tick() {
        if (due >= 0 && System.currentTimeMillis() >= due) {
            due = -1;
            net.minecraft.world.World in = dueIn;
            dueIn = null;
            last = System.currentTimeMillis();
            String text = message.text().trim();
            // Left the game before the delay was up: not said in the next lobby or server.
            if (!text.isEmpty() && mc.thePlayer != null && mc.theWorld == in) {
                mc.thePlayer.sendChatMessage(text);
            }
        }
    }
}
