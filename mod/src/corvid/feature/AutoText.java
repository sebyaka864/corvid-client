package corvid.feature;

import corvid.Keys;
import corvid.Module;
import corvid.Setting;

/** Keys that send a chat message or a command, like /play bedwars_eight_one. */
public final class AutoText extends Module {
    private final Setting[] texts = new Setting[Keys.autoText.length];
    private long last;

    public AutoText() {
        super("autotext", "Auto Text", "Keys that send a chat message or a command", true);
        category = "Chat";
        for (int i = 0; i < texts.length; i++) {
            add(Setting.key("key" + i, "Key " + (i + 1), Keys.autoText[i]));
            texts[i] = add(Setting.text("text" + i, "Message " + (i + 1), ""));
        }
    }

    /** After a key event, with no screen open: sends the message of each key pressed. */
    public void keys() {
        for (int i = 0; i < texts.length; i++) {
            while (Keys.autoText[i].isPressed()) {
                send(i);
            }
        }
    }

    /** Sends message i; false when it is empty or one was sent less than half a second ago (servers kick for spam). */
    public boolean send(int i) {
        String text = texts[i].text().trim();
        long now = System.currentTimeMillis();
        if (text.isEmpty() || mc.thePlayer == null || now - last < 500) {
            return false;
        }
        last = now;
        mc.ingameGUI.getChatGUI().addToSentMessages(text);
        // As the chat box does: another mod's client-side command runs here instead of going to the server.
        if (net.minecraftforge.client.ClientCommandHandler.instance.executeCommand(mc.thePlayer, text) == 0) {
            mc.thePlayer.sendChatMessage(text);
        }
        return true;
    }

    public void setText(int i, String text) {
        texts[i].setText(text);
    }
}
