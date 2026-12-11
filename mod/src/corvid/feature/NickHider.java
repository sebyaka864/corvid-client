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
        String text = message.getFormattedText();
        if (name.isEmpty() || !text.contains(name)) {
            return message;
        }
        return new ChatComponentText(text.replace(name, alias.choices[alias.index()]));
    }
}
