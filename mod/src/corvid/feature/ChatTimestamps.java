package corvid.feature;

import java.text.SimpleDateFormat;
import java.util.Date;

import corvid.Module;
import corvid.Setting;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.IChatComponent;

/** Chat lines start with the time they arrived. */
public final class ChatTimestamps extends Module {
    /** Chat's colour codes in the order of Setting.COLOR_NAMES. */
    static final String CODES = "fc6ea b95d70".replace(" ", "");
    private final Setting twentyFour = add(Setting.bool("twentyfour", "24 hour", true));
    private final Setting bold = add(Setting.bool("bold", "Bold", false));
    private final Setting color = add(Setting.chatColor("color", "Time colour", 9));
    private final Setting seconds = add(Setting.bool("seconds", "Seconds", false));

    public ChatTimestamps() {
        super("timestamps", "Chat Timestamps", "The time each chat message arrived", false);
    }

    public IChatComponent stamp(IChatComponent message) {
        String pattern = twentyFour.on() ? (seconds.on() ? "HH:mm:ss" : "HH:mm") : (seconds.on() ? "h:mm:ss a" : "h:mm a");
        String time = new SimpleDateFormat(pattern).format(new Date());
        String format = "\u00a7" + CODES.charAt(Math.max(0, Math.min(CODES.length() - 1, color.index()))) + (bold.on() ? "\u00a7l" : "");
        IChatComponent stamped = new ChatComponentText(format + "[" + time + "]\u00a7r ");
        stamped.appendSibling(message);
        return stamped;
    }
}
