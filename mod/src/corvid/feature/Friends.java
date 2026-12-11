package corvid.feature;

import corvid.Module;
import corvid.Setting;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IChatComponent;

/** Messages from or about your friends get a coloured mark in chat. */
public final class Friends extends Module {
    private static final EnumChatFormatting[] FORMATS = {EnumChatFormatting.WHITE, EnumChatFormatting.RED,
        EnumChatFormatting.GOLD, EnumChatFormatting.YELLOW, EnumChatFormatting.GREEN, EnumChatFormatting.AQUA,
        EnumChatFormatting.BLUE, EnumChatFormatting.DARK_PURPLE, EnumChatFormatting.LIGHT_PURPLE, EnumChatFormatting.GRAY,
        EnumChatFormatting.BLACK};
    private final Setting names = add(Setting.text("names", "Friends (comma separated)", ""));
    private final Setting color = add(Setting.chatColor("color", "Mark colour", 4));

    public Friends() {
        super("friends", "Friends", "Chat messages from or about friends get a mark", false);
        category = "Chat";
    }

    public boolean isFriend(String text) {
        for (String n : names.text().split(",")) {
            String name = n.trim();
            if (name.length() > 1 && words(text, name)) {
                return true;
            }
        }
        return false;
    }

    private static boolean words(String text, String name) {
        String lower = text.toLowerCase(), wanted = name.toLowerCase();
        for (int at = lower.indexOf(wanted); at >= 0; at = lower.indexOf(wanted, at + 1)) {
            int end = at + wanted.length();
            if ((at == 0 || !part(lower.charAt(at - 1))) && (end == lower.length() || !part(lower.charAt(end)))) {
                return true;
            }
        }
        return false;
    }

    private static boolean part(char c) {
        return Character.isLetterOrDigit(c) || c == '_';
    }

    public IChatComponent mark(IChatComponent message) {
        if (!isFriend(message.getUnformattedText())) {
            return message;
        }
        IChatComponent marked = new ChatComponentText("");
        ChatComponentText star = new ChatComponentText("★ ");
        star.getChatStyle().setColor(FORMATS[color.index()]);
        marked.appendSibling(star);
        marked.appendSibling(message);
        return marked;
    }
}
