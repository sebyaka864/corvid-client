package corvid.feature;

import corvid.Module;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumChatFormatting;

/** The Toggle Chat key hides chat on screen and shows it again; opening chat still shows it. */
public final class ChatToggle extends Module {
    private boolean hidden;

    public ChatToggle() {
        super("chattoggle", "Toggle Chat", "A key (Controls, Corvid) hides and shows chat", true);
        category = "Chat";
    }

    public void press() {
        hidden = !hidden;
        if (mc.thePlayer != null) {
            ChatComponentText text = new ChatComponentText(hidden ? "Chat hidden" : "Chat shown");
            text.getChatStyle().setColor(EnumChatFormatting.GRAY);
            mc.ingameGUI.setRecordPlaying(text.getFormattedText(), false);
        }
    }

    public boolean hides() {
        return hidden && !(mc.currentScreen instanceof GuiChat);
    }

    @Override
    protected void onDisable() {
        hidden = false;
    }
}
