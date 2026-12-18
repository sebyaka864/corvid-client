package corvid.feature;

import corvid.Module;
import corvid.Setting;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.IChatComponent;

/** Your name in chat shows as "You", for recordings and screenshots. */
public final class NickHider extends Module {
    private final Setting alias = add(Setting.choice("alias", "Shown as", 0, "You", "Player", "Me"));

    public NickHider() {
        super("nickhider", "Nick Hider", "Hides your name in chat", false);
    }

    public IChatComponent hide(IChatComponent message) {
        if (mc.thePlayer == null) {
            return message;
        }
        String name = mc.thePlayer.getName();
        if (name.isEmpty() || !message.getUnformattedText().contains(name)) {
            return message;
        }
        // Part by part, so clickable parts (party invites, [ACCEPT]) and hover text stay; the name only as a whole word.
        java.util.regex.Pattern whole = java.util.regex.Pattern.compile("(?<![A-Za-z0-9_])" + java.util.regex.Pattern.quote(name) + "(?![A-Za-z0-9_])");
        String shown = java.util.regex.Matcher.quoteReplacement(alias.choices[alias.index()]);
        IChatComponent hidden = new ChatComponentText("");
        for (IChatComponent part : message) {
            ChatComponentText c = new ChatComponentText(whole.matcher(part.getUnformattedTextForChat()).replaceAll(shown));
            c.setChatStyle(part.getChatStyle().createDeepCopy());
            hidden.appendSibling(c);
        }
        return hidden;
    }
}
