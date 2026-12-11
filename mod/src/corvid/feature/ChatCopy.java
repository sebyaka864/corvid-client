package corvid.feature;

import java.lang.reflect.Field;
import java.util.List;

import org.lwjgl.input.Mouse;

import corvid.Module;
import corvid.Toasts;
import net.minecraft.client.gui.ChatLine;
import net.minecraft.client.gui.GuiNewChat;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.MathHelper;

/** With chat open, Ctrl + left click copies the line under the mouse. */
public final class ChatCopy extends Module {
    private Field lines, scroll;

    public ChatCopy() {
        super("chatcopy", "Chat Copy", "Ctrl + click a chat line to copy it", true);
        category = "Chat";
    }

    private static Field field(String srg, String name) throws NoSuchFieldException {
        for (String n : new String[] {srg, name}) {
            try {
                Field f = GuiNewChat.class.getDeclaredField(n);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException e) {
                continue;
            }
        }
        throw new NoSuchFieldException("GuiNewChat." + name);
    }

    /** True when the click copied a line (and should go no further). */
    public boolean click() throws ReflectiveOperationException {
        if (Mouse.getEventButton() != 0 || !Mouse.getEventButtonState() || !GuiScreen.isCtrlKeyDown()) {
            return false;
        }
        if (lines == null) {
            lines = field("field_146253_i", "drawnChatLines");
            scroll = field("field_146250_j", "scrollPos");
        }
        GuiNewChat chat = mc.ingameGUI.getChatGUI();
        @SuppressWarnings("unchecked")
        List<ChatLine> drawn = (List<ChatLine>) lines.get(chat);
        int factor = new ScaledResolution(mc).getScaleFactor();
        float scale = chat.getChatScale();
        int x = MathHelper.floor_float((Mouse.getX() / factor - 3) / scale);
        int y = MathHelper.floor_float((Mouse.getY() / factor - 27) / scale);
        int shown = Math.min(chat.getLineCount(), drawn.size());
        int height = mc.fontRendererObj.FONT_HEIGHT;
        if (x < 0 || y < 0 || x > MathHelper.floor_float(chat.getChatWidth() / scale) || y >= height * shown + shown) {
            return false;
        }
        int index = y / height + scroll.getInt(chat);
        if (index < 0 || index >= drawn.size()) {
            return false;
        }
        String text = EnumChatFormatting.getTextWithoutFormattingCodes(drawn.get(index).getChatComponent().getUnformattedText());
        GuiScreen.setClipboardString(text);
        Toasts.show("Copied from chat", text.length() > 40 ? text.substring(0, 40) + "..." : text);
        return true;
    }
}
