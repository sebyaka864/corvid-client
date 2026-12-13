package corvid.feature;

import java.util.IdentityHashMap;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiUtilRenderComponents;
import net.minecraft.util.IChatComponent;

/**
 * A sign's lines are split to its width and turned into formatted text on every frame, for every sign in view. Both
 * are kept here per line (by identity: a sign that changes gets new lines) and worked out again each second, which also
 * picks up a changed font.
 */
public final class SignText {
    private static final IdentityHashMap<IChatComponent, Object[]> SPLIT = new IdentityHashMap<IChatComponent, Object[]>();
    private static final IdentityHashMap<IChatComponent, String> FORMATTED = new IdentityHashMap<IChatComponent, String>();
    private static long clearedAt;
    public static long reused;

    private SignText() {
    }

    private static void expire() {
        long now = Minecraft.getSystemTime();
        if (now - clearedAt > 1000 || SPLIT.size() > 4096 || FORMATTED.size() > 4096) {
            SPLIT.clear();
            FORMATTED.clear();
            clearedAt = now;
        }
    }

    /** TileEntitySignRenderer: GuiUtilRenderComponents.splitText. */
    @SuppressWarnings("rawtypes")
    public static List split(IChatComponent line, int width, FontRenderer font, boolean trim, boolean forceColor) {
        if (line == null) {
            return GuiUtilRenderComponents.splitText(line, width, font, trim, forceColor);
        }
        expire();
        Object[] known = SPLIT.get(line);
        if (known != null && (Integer) known[0] == width && known[1] == font && (Boolean) known[2] == trim && (Boolean) known[3] == forceColor) {
            reused++;
            return (List) known[4];
        }
        List split = GuiUtilRenderComponents.splitText(line, width, font, trim, forceColor);
        SPLIT.put(line, new Object[] {width, font, trim, forceColor, split});
        return split;
    }

    /** TileEntitySignRenderer: IChatComponent.getFormattedText. */
    public static String formatted(IChatComponent c) {
        expire();
        String s = FORMATTED.get(c);
        if (s == null) {
            s = c.getFormattedText();
            FORMATTED.put(c, s);
        }
        return s;
    }
}
