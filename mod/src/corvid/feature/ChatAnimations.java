package corvid.feature;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import corvid.Module;
import corvid.Modules;
import corvid.Render;
import corvid.Setting;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.gui.GuiNewChat;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.renderer.GlStateManager;

/**
 * Chat that moves like a phone's: new messages rise in with a little spring and fade in while the older ones slide
 * up, the chat bar slides up when it opens, typed letters pop in, the caret glides and softly blinks, and an empty
 * bar says "Message". Messages need Rounded Chat, which draws the chat here.
 */
public final class ChatAnimations extends Module {
    private final Setting glass = addGlass();
    private final Setting messages = add(Setting.bool("messages", "Smooth chat", true));
    private final Setting typing = add(Setting.bool("typing", "Typing animation", true));
    private final Setting bar = add(Setting.bool("bar", "Chat bar slides up", true));
    private final Setting speed = add(Setting.number("smoothspeed", "Smooth chat speed", 0.25, 0.05, 1, 0.05));

    private Object newest;
    private long arrived;
    private int fresh;

    private GuiChat opened;
    private long openedAt;
    private boolean pushed, hid;
    private String typed = "";
    private final List<Long> born = new ArrayList<Long>();
    private float caret = -1;
    private long lastFrame;

    private static Field drawnLines, inputField, scrollOffset;

    public ChatAnimations() {
        super("chatanimations", "Chat Animations", "Messages rise in, typed letters pop in, a gliding caret", true);
        category = "Chat";
    }

    /** Before 0.11: an animation speed from 0.5 to 2 (1 the default), now 0.05 to 1 (0.25). */
    @Override
    protected void migrate(com.google.gson.JsonObject settings) {
        if (settings.has("speed") && !settings.has("smoothspeed")) {
            settings.addProperty("smoothspeed", Math.max(0.05, Math.min(1, settings.get("speed").getAsDouble() / 4)));
        }
        settings.remove("speed");
    }

    /** iOS-like spring: quick, a small overshoot, then settles at 1. */
    private static float spring(float x) {
        if (x >= 1) {
            return 1;
        }
        return (float) (1 - Math.exp(-7 * x) * Math.cos(9 * x));
    }

    private float duration(float ms) {
        return ms / (float) (speed.get() * 4);
    }

    private static Field field(Class<?> owner, String srg, String name) {
        for (String n : new String[] {srg, name}) {
            try {
                Field f = owner.getDeclaredField(n);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException e) {
                continue;
            }
        }
        return null;
    }

    /** Called by Rounded Chat before it draws: how far the chat is still below its place, and how many lines are new. */
    float[] messageMotion() {
        if (!messages.on()) {
            return new float[] {0, 0, 1};
        }
        try {
            if (drawnLines == null) {
                drawnLines = field(GuiNewChat.class, "field_146253_i", "drawnChatLines");
            }
            List<?> lines = (List<?>) drawnLines.get(mc.ingameGUI.getChatGUI());
            Object first = lines.isEmpty() ? null : lines.get(0);
            if (first != newest) {
                int added = 0;
                while (added < lines.size() && added < 20 && lines.get(added) != newest) {
                    added++;
                }
                long now = System.currentTimeMillis();
                boolean animating = now - arrived < duration(450);
                fresh = newest == null ? 0 : animating ? Math.min(20, fresh + added) : added;
                arrived = now;
                newest = first;
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            return new float[] {0, 0, 1};
        }
        float p = spring((System.currentTimeMillis() - arrived) / duration(450));
        if (p >= 1) {
            fresh = 0;
        }
        float alpha = Math.min(1, (System.currentTimeMillis() - arrived) / duration(220));
        return new float[] {(1 - p) * 9 * fresh, fresh, alpha};
    }

    /** GuiChat is about to draw: the bar slides up, and Minecraft's own text field is hidden for this frame. */
    public void before(GuiChat chat) {
        pushed = false;
        if (chat != opened) {
            opened = chat;
            openedAt = System.currentTimeMillis();
            typed = null;
            caret = -1;
        }
        if (bar.on()) {
            float p = spring((System.currentTimeMillis() - openedAt) / duration(320));
            GlStateManager.pushMatrix();
            GlStateManager.translate(0, (1 - p) * 16, 0);
            pushed = true;
        }
        GuiTextField field = input(chat);
        if (typing.on() && field != null && field.getVisible()) {
            field.setVisible(false);
            hid = true;
        }
    }

    public void after(GuiChat chat) {
        GuiTextField field = input(chat);
        if (hid && field != null) {
            hid = false;
            field.setVisible(true);
            try {
                drawField(field);
            } catch (ReflectiveOperationException | RuntimeException e) {
                corvid.Failures.report(this, e);
            }
        }
        if (glassy()) {
            // Liquid Glass's light over Minecraft's dark input bar.
            corvid.Modules.theme.glassTinted(2, chat.height - 14, chat.width - 2, chat.height - 2, 0);
        }
        if (pushed) {
            GlStateManager.popMatrix();
            pushed = false;
        }
    }

    private static GuiTextField input(GuiChat chat) {
        try {
            if (inputField == null) {
                inputField = field(GuiChat.class, "field_146415_a", "inputField");
            }
            return (GuiTextField) inputField.get(chat);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** Keeps when each letter was typed: letters kept from before keep their time, new ones get now. */
    private void track(String text) {
        long now = System.currentTimeMillis();
        if (typed == null) {
            born.clear();
            for (int i = 0; i < text.length(); i++) {
                born.add(now);
            }
            typed = text;
            return;
        }
        if (text.equals(typed)) {
            return;
        }
        int prefix = 0;
        while (prefix < text.length() && prefix < typed.length() && text.charAt(prefix) == typed.charAt(prefix)) {
            prefix++;
        }
        int suffix = 0;
        while (suffix < text.length() - prefix && suffix < typed.length() - prefix
                && text.charAt(text.length() - 1 - suffix) == typed.charAt(typed.length() - 1 - suffix)) {
            suffix++;
        }
        List<Long> next = new ArrayList<Long>(born.subList(0, prefix));
        for (int i = prefix; i < text.length() - suffix; i++) {
            next.add(now);
        }
        next.addAll(born.subList(born.size() - suffix, born.size()));
        born.clear();
        born.addAll(next);
        typed = text;
    }

    private void drawField(GuiTextField field) throws ReflectiveOperationException {
        FontRenderer font = mc.fontRendererObj;
        String text = field.getText();
        track(text);
        if (scrollOffset == null) {
            scrollOffset = field(GuiTextField.class, "field_146225_q", "lineScrollOffset");
        }
        int scroll = Math.max(0, Math.min(text.length(), scrollOffset.getInt(field)));
        int x = field.xPosition, y = field.yPosition, w = field.getWidth();
        String shown = font.trimStringToWidth(text.substring(scroll), w);
        long now = System.currentTimeMillis();
        int accent = Modules.theme.accent();

        int cursor = field.getCursorPosition(), selection = field.getSelectionEnd();
        if (cursor != selection) {
            int a = Math.max(scroll, Math.min(cursor, selection)), b = Math.min(scroll + shown.length(), Math.max(cursor, selection));
            if (b > a) {
                int sx = x + font.getStringWidth(text.substring(scroll, a)), ex = x + font.getStringWidth(text.substring(scroll, b));
                Render.box(sx, y - 1, ex, y + 9, Render.withAlpha(accent, 0x70), Render.withAlpha(accent, 0x70), false);
            }
        }
        if (text.isEmpty()) {
            font.drawStringWithShadow("Message", x, y, 0xFF6A6A72);
        }
        float cx = x;
        for (int i = 0; i < shown.length(); i++) {
            char c = shown.charAt(i);
            String s = String.valueOf(c);
            int index = scroll + i;
            float age = index < born.size() ? now - born.get(index) : 1000;
            float rise = 1 - spring(age / duration(260));
            int alpha = (int) (255 * Math.min(1, age / duration(140)));
            if (alpha > 8) {
                GlStateManager.enableBlend();
                font.drawStringWithShadow(s, cx, y + rise * 5, alpha << 24 | 0xE0E0E0);
            }
            cx += font.getStringWidth(s);
        }

        if (field.isFocused() && cursor >= scroll && cursor <= scroll + shown.length()) {
            float target = x + font.getStringWidth(text.substring(scroll, cursor)) - 1;
            float dt = lastFrame == 0 ? 1 : Math.min(1, (now - lastFrame) / 1000f);
            caret = caret < 0 ? target : caret + (target - caret) * Math.min(1, dt * 22);
            float blink = 0.6f + 0.4f * (float) Math.cos(now / 1000.0 * Math.PI * 1.6);
            int alpha = Math.round(255 * Math.max(0, Math.min(1, blink)));
            Render.box(Math.round(caret), y - 1, Math.round(caret) + 1, y + 9, Render.withAlpha(accent, alpha),
                    Render.withAlpha(accent, alpha), false);
        }
        lastFrame = now;
    }
}
