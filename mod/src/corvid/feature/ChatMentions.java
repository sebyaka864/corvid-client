package corvid.feature;

import corvid.Module;
import corvid.Setting;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.ResourceLocation;

/** A message that names you is marked, with a sound, unless you wrote it. */
public final class ChatMentions extends Module {
    /** Chat's colours in the order of Setting.COLOR_NAMES. */
    private static final EnumChatFormatting[] FORMATS = {EnumChatFormatting.WHITE, EnumChatFormatting.RED,
        EnumChatFormatting.GOLD, EnumChatFormatting.YELLOW, EnumChatFormatting.GREEN, EnumChatFormatting.AQUA,
        EnumChatFormatting.BLUE, EnumChatFormatting.DARK_PURPLE, EnumChatFormatting.LIGHT_PURPLE, EnumChatFormatting.GRAY,
        EnumChatFormatting.BLACK};
    private final Setting color = add(Setting.chatColor("color", "Mark colour", 3));
    private final Setting sound = add(Setting.bool("sound", "Sound", true));

    public ChatMentions() {
        super("mentions", "Chat Mentions", "Messages with your name stand out and ping", false);
    }

    public IChatComponent mark(IChatComponent message) {
        if (mc.thePlayer == null) {
            return message;
        }
        if (!mentions(message.getUnformattedText(), mc.thePlayer.getName())) {
            return message;
        }
        if (sound.on()) {
            mc.getSoundHandler().playSound(PositionedSoundRecord.create(new ResourceLocation("note.pling"), 1.5f));
        }
        IChatComponent marked = new ChatComponentText("");
        ChatComponentText bar = new ChatComponentText("▌ ");
        bar.getChatStyle().setColor(FORMATS[color.index()]);
        marked.appendSibling(bar);
        marked.appendSibling(message);
        return marked;
    }

    /** The name as a whole word, and not as the sender ("<Name>" or "Name:"). */
    public static boolean mentions(String text, String name) {
        String lower = text.toLowerCase(), wanted = name.toLowerCase();
        for (int at = lower.indexOf(wanted); at >= 0; at = lower.indexOf(wanted, at + 1)) {
            int end = at + wanted.length();
            boolean word = (at == 0 || !part(lower.charAt(at - 1))) && (end == lower.length() || !part(lower.charAt(end)));
            boolean sender = end < lower.length() && (lower.charAt(end) == '>' || lower.charAt(end) == ':');
            if (word && !sender) {
                return true;
            }
        }
        return false;
    }

    private static boolean part(char c) {
        return Character.isLetterOrDigit(c) || c == '_';
    }
}
