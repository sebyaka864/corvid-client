package corvid.feature;

import corvid.Module;
import corvid.Setting;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatStyle;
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
    private final Setting bold = add(Setting.bool("bold", "Username bold effect", true));
    private final Setting underline = add(Setting.bool("underline", "Username underline effect", false));
    private final Setting italic = add(Setting.bool("italic", "Username italic effect", false));
    private final Setting sound = add(Setting.bool("sound", "Notification sound", true));
    private final Setting color = add(Setting.chatColor("color", "Username colour", 3));

    public ChatMentions() {
        super("mentions", "Highlight Username In Chat", "Your name stands out in chat, and a message that names you pings", false);
    }

    public IChatComponent mark(IChatComponent message) {
        if (mc.thePlayer == null) {
            return message;
        }
        String name = mc.thePlayer.getName();
        if (sound.on() && mentions(message.getUnformattedText(), name)) {
            mc.getSoundHandler().playSound(PositionedSoundRecord.create(new ResourceLocation("note.pling"), 1.5f));
        }
        if (message.getUnformattedText().toLowerCase().indexOf(name.toLowerCase()) < 0) {
            return message;
        }
        ChatStyle nameStyle = new ChatStyle().setColor(FORMATS[color.index()]);
        nameStyle.setBold(bold.on()).setUnderlined(underline.on()).setItalic(italic.on());
        String wanted = name.toLowerCase();
        IChatComponent marked = new ChatComponentText("");
        for (IChatComponent part : message) {
            String text = part.getUnformattedTextForChat(), lower = text.toLowerCase();
            int from = 0;
            for (int at = lower.indexOf(wanted); at >= 0; at = lower.indexOf(wanted, from)) {
                piece(marked, codes(text, from) + text.substring(from, at), part.getChatStyle());
                ChatStyle style = nameStyle.createShallowCopy();
                style.setChatClickEvent(part.getChatStyle().getChatClickEvent());
                style.setChatHoverEvent(part.getChatStyle().getChatHoverEvent());
                piece(marked, text.substring(at, at + wanted.length()), style);
                from = at + wanted.length();
            }
            piece(marked, codes(text, from) + text.substring(from), part.getChatStyle());
        }
        return marked;
    }

    /** The colour and format codes written in text before `end`, so a piece cut from the middle keeps them. */
    private static String codes(String text, int end) {
        return end == 0 ? "" : net.minecraft.client.gui.FontRenderer.getFormatFromString(text.substring(0, end));
    }

    private static void piece(IChatComponent to, String text, ChatStyle style) {
        if (text.isEmpty()) {
            return;
        }
        ChatComponentText c = new ChatComponentText(text);
        // Deep: the piece is appended to a new parent, so a colour it only inherited would be lost.
        c.setChatStyle(style.createDeepCopy());
        to.appendSibling(c);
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
