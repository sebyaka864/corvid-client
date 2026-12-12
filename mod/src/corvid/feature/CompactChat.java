package corvid.feature;

import corvid.Module;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.IChatComponent;

/** The same message again replaces the last line with a count: "Welcome! (x3)" instead of three lines. */
public final class CompactChat extends Module {
    private static final int FIRST_ID = 0x6d189100;
    private String last;
    private int count, id = FIRST_ID;

    public CompactChat() {
        super("compactchat", "Anti Spam / Hide Duplicate Messages", "Repeated messages stack as (x2), (x3) ...", true);
    }

    /** Prints the message itself; false leaves it to the game (a message with no text). */
    public boolean print(IChatComponent message) {
        String text = message.getFormattedText();
        if (text.trim().isEmpty()) {
            return false;
        }
        if (text.equals(last)) {
            count++;
            IChatComponent stacked = message.createCopy();
            stacked.appendSibling(new ChatComponentText(" §7(x" + count + ")"));
            mc.ingameGUI.getChatGUI().printChatMessageWithOptionalDeletion(stacked, id);
        } else {
            last = text;
            count = 1;
            id = id == FIRST_ID + 1000 ? FIRST_ID : id + 1;
            mc.ingameGUI.getChatGUI().printChatMessageWithOptionalDeletion(message, id);
        }
        return true;
    }
}
