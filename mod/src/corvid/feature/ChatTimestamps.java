package corvid.feature;

import java.text.SimpleDateFormat;
import java.util.Date;

import corvid.Module;
import corvid.Setting;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.IChatComponent;

/** Chat lines start with the time they arrived. */
public final class ChatTimestamps extends Module {
    private final Setting seconds = add(Setting.bool("seconds", "Seconds", false));

    public ChatTimestamps() {
        super("timestamps", "Chat Timestamps", "The time each chat message arrived", false);
    }

    public IChatComponent stamp(IChatComponent message) {
        String time = new SimpleDateFormat(seconds.on() ? "HH:mm:ss" : "HH:mm").format(new Date());
        IChatComponent stamped = new ChatComponentText("§7[" + time + "]§r ");
        stamped.appendSibling(message);
        return stamped;
    }
}
