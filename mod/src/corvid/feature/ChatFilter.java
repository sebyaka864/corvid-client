package corvid.feature;

import corvid.Module;
import corvid.Setting;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;

/** Hides chat messages with words you list, and optionally join and leave messages. */
public final class ChatFilter extends Module {
    private final Setting words = add(Setting.text("words", "Hide messages with (comma separated)", ""));
    private final Setting joinLeave = add(Setting.bool("joinleave", "Hide join and leave messages", false));

    public ChatFilter() {
        super("chatfilter", "Chat Filter", "Hides messages with words you choose, and join/leave spam", false);
        category = "Chat";
    }

    public boolean hides(IChatComponent message) {
        if (joinLeave.on() && message instanceof ChatComponentTranslation) {
            String key = ((ChatComponentTranslation) message).getKey();
            if (key.startsWith("multiplayer.player.joined") || key.startsWith("multiplayer.player.left")) {
                return true;
            }
        }
        String text = message.getUnformattedText().toLowerCase();
        boolean player = text.startsWith("<") || text.contains(": ");
        if (joinLeave.on() && !player && (text.endsWith(" joined the lobby!") || text.matches(".* (joined|left)\\.?$"))) {
            return true;
        }
        for (String word : words.text().split(",")) {
            String w = word.trim().toLowerCase();
            if (!w.isEmpty() && text.contains(w)) {
                return true;
            }
        }
        return false;
    }
}
