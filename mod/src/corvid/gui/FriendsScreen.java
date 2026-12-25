package corvid.gui;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import corvid.Modules;
import corvid.Render;
import corvid.Setting;
import corvid.feature.FriendInvites;
import corvid.feature.Groups;
import corvid.feature.WorldHost;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.entity.player.EntityPlayerMP;

/**
 * Friends, in tabs: Friends (adding by name, the list with Message, Join or Ask, Invite, Remove), Messages, Requests
 * (requests and invites with Accept, Join, Block, Ignore; blocked players), Groups (make one, Chat, Leave) and World
 * (who may join your world, and each player's game mode, commands and a kick). Do not disturb sits by the tabs.
 */
public final class FriendsScreen extends GuiScreen {
    private static final String[] TABS = {"Friends", "Messages", "Requests", "Groups", "World"};
    private static final int TAB = 10, DND = 20, DONE = 21, ADD = 23, TOGGLE = 24, SEND = 25, CLEAR = 26, CONV = 500, ROW = 1000, PER_ROW = 4;
    private static int tab;
    private long tabChanged = System.currentTimeMillis();
    /** The open conversation: "f:name" or "g:id". */
    private static String conv = "";
    /** Clear asks once more before it forgets a conversation. */
    private static boolean clearArmed;
    private final List<String> convs = new ArrayList<String>();
    private final GuiScreen parent;
    private GuiTextField first, second;
    /** The current tab's rows: each a list of up to four actions run by its buttons. */
    private final List<Runnable[]> actions = new ArrayList<Runnable[]>();
    private final List<String[]> lines = new ArrayList<String[]>();
    /** Messages: the first conversation listed, and how many lines up the open one is scrolled. */
    private int convTop, back;
    private int scroll, left, top, right, listTop, shownRows, signature;

    public FriendsScreen(GuiScreen parent) {
        this.parent = parent;
    }

    /** Self-test: shows another tab. */
    public static void showTab(int i) {
        tab = i;
        if (net.minecraft.client.Minecraft.getMinecraft().currentScreen instanceof FriendsScreen) {
            ((FriendsScreen) net.minecraft.client.Minecraft.getMinecraft().currentScreen).initGui();
        }
    }

    /** What the screen shows; when it changes (a request comes, a friend goes online) the screen is laid out again. */
    private int signature() {
        int h = FriendInvites.news() * 31 + corvid.feature.Chats.history(conv).size() * 17 + Modules.friendInvites.friends().hashCode() + Groups.all().size() * 7
                + WorldHost.guests().size() * 13 + Modules.friendInvites.blocked().hashCode();
        for (String f : Modules.friendInvites.friends().keySet()) {
            h = h * 3 + (FriendInvites.online(f) == null ? 0 : FriendInvites.online(f).hashCode());
        }
        return h;
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        left = width / 2 - 170;
        right = left + 340;
        top = Math.max(6, height / 2 - 125);
        buttonList.clear();
        actions.clear();
        lines.clear();
        signature = signature();
        for (int i = 0; i < TABS.length; i++) {
            int n = i == 1 ? corvid.feature.Chats.unread() : i == 2 ? FriendInvites.waiting() : 0;
            GuiButton b = new GuiButton(TAB + i, left + i * 58, top, 56, 18, TABS[i] + (n > 0 ? " \u00a7c" + n : ""));
            b.enabled = tab != i;
            buttonList.add(b);
        }
        buttonList.add(new GuiButton(DND, right - 44, top, 44, 18, Modules.friendInvites.dnd.on() ? "\u00a7cDND" : "DND"));
        buttonList.add(new GuiButton(DONE, width / 2 - 50, height - 24, 100, 20, "Done"));
        String a = first == null ? "" : first.getText(), b = second == null ? "" : second.getText();
        boolean inFirst = first != null && first.isFocused(), inSecond = second != null && second.isFocused();
        first = second = null;
        int y = top + 26;
        if (tab == 0) {
            y += 12;
            first = field(1, left, y - 1, right - left - 66);
            first.setMaxStringLength(16);
            first.setText(a);
            buttonList.add(new GuiButton(ADD, right - 60, y - 1, 60, 20, "Add"));
            listTop = y + 36;
            friendRows();
        } else if (tab == 1) {
            messages(a);
            listTop = height;
        } else if (tab == 2) {
            buttonList.add(new GuiButton(TOGGLE, right - 130, y, 130, 20, "Friend requests: " + (Modules.friendInvites.byName.on() ? "On" : "Off")));
            listTop = y + 36;
            requestRows();
        } else if (tab == 3) {
            fields(y + 10, a, b, 16, 200);
            buttonList.add(new GuiButton(ADD, right - 60, y + 9, 60, 20, "Create"));
            listTop = y + 46;
            groupRows();
        } else {
            buttonList.add(new GuiButton(TOGGLE, right - 160, y, 160, 20, "Only friends can join: "
                    + (Modules.friendInvites.onlyFriends.on() ? "On" : "Off")));
            listTop = y + 36;
            worldRows();
        }
        if (first != null && inFirst) {
            first.setFocused(true);
        }
        if (second != null && inSecond) {
            second.setFocused(true);
        }
        shownRows = Math.max(1, (height - 46 - listTop) / 24);
        scroll = Math.max(0, Math.min(scroll, actions.size() - shownRows));
        for (int i = scroll; i < actions.size() && i < scroll + shownRows; i++) {
            String[] labels = Arrays.copyOfRange(lines.get(i), 2, lines.get(i).length);
            int x = right;
            for (int k = labels.length - 1; k >= 0; k--) {
                if (labels[k] == null) {
                    continue;
                }
                int w = Math.max(44, fontRendererObj.getStringWidth(labels[k]) + 12);
                x -= w;
                GuiButton button = new GuiButton(ROW + i * PER_ROW + k, x, listTop + (i - scroll) * 24, w, 20, labels[k]);
                button.enabled = actions.get(i)[k] != null;
                buttonList.add(button);
                x -= 4;
            }
        }
    }

    private void open(String key) {
        conv = key;
        back = 0;
        tab = 1;
        clearArmed = false;
        corvid.feature.Chats.read(key);
    }

    private String title(String key) {
        if (key.startsWith("g:")) {
            String[] g = Groups.all().get(key.substring(2));
            return g == null ? "?" : g[0];
        }
        for (String f : Modules.friendInvites.friends().keySet()) {
            if (("f:" + f.toLowerCase()).equals(key)) {
                return f;
            }
        }
        return key.substring(2);
    }

    private void messages(String typed) {
        convs.clear();
        for (String f : Modules.friendInvites.friends().keySet()) {
            convs.add("f:" + f.toLowerCase());
        }
        for (String id : Groups.all().keySet()) {
            convs.add("g:" + id);
        }
        if (!convs.contains(conv)) {
            conv = convs.isEmpty() ? "" : convs.get(0);
        }
        corvid.feature.Chats.read(conv);
        int y = top + 26;
        convTop = Math.max(0, Math.min(convTop, convs.size() - (height - 50 - y + 19) / 20));
        for (int i = convTop; i < convs.size() && y < height - 50; i++, y += 20) {
            String key = convs.get(i);
            int n = corvid.feature.Chats.unread(key);
            GuiButton b = new GuiButton(CONV + i, left, y, 96, 18, (key.startsWith("g:") ? "\u00a7d" : "") + title(key) + (n > 0 ? " \u00a7c" + n : ""));
            b.enabled = !key.equals(conv);
            buttonList.add(b);
        }
        if (!conv.isEmpty()) {
            first = field(1, left + 102, height - 57, right - left - 150);
            first.setMaxStringLength(256);
            first.setText(typed);
            first.setFocused(true);
            buttonList.add(new GuiButton(SEND, right - 44, height - 57, 44, 20, "Send"));
            buttonList.add(new GuiButton(CLEAR, right - 40, top + 26, 38, 14, clearArmed ? "\u00a7cSure?" : "Clear"));
        }
    }

    private void send() {
        String text = first.getText().trim();
        if (text.isEmpty() || conv.isEmpty()) {
            return;
        }
        if (conv.startsWith("g:")) {
            Groups.send(conv.substring(2), text);
        } else {
            Modules.friendInvites.send(title(conv), text);
        }
        first.setText("");
    }

    private void drawConversation() {
        int x = left + 103, w = right - x, bottom = height - 62;
        net.minecraft.client.gui.Gui.drawRect(x - 3, top + 24, right, bottom + 2, 0x40000000);
        if (conv.isEmpty()) {
            fontRendererObj.drawStringWithShadow("Add a friend to start talking", x, top + 30, 0xFF9A9AA4);
            return;
        }
        String own = mc.getSession().getUsername();
        List<String> wrapped = new ArrayList<String>();
        for (String[] m : corvid.feature.Chats.history(conv)) {
            String who = m[0].equalsIgnoreCase(own) ? "\u00a7bYou" : "\u00a7e" + m[0];
            for (Object line : fontRendererObj.listFormattedStringToWidth(who + "\u00a7f: " + m[2], w - 4)) {
                wrapped.add((String) line);
            }
        }
        int y = bottom - 10;
        back = Math.max(0, Math.min(back, wrapped.size() - (y - top - 26 + 9) / 10));
        for (int i = wrapped.size() - 1 - back; i >= 0 && y > top + 26; i--, y -= 10) {
            fontRendererObj.drawStringWithShadow(wrapped.get(i), x, y, 0xFFFFFFFF);
        }
        if (wrapped.isEmpty()) {
            fontRendererObj.drawStringWithShadow("No messages with " + title(conv) + " yet", x, top + 30, 0xFF9A9AA4);
        }
    }

    /** A text field in a box 20 tall, drawn by box(). */
    private GuiTextField field(int id, int x, int y, int w) {
        GuiTextField f = new GuiTextField(id, fontRendererObj, x + 5, y + 6, w - 10, 10);
        f.setEnableBackgroundDrawing(false);
        return f;
    }

    private static void box(GuiTextField f) {
        int x1 = f.xPosition - 5, y1 = f.yPosition - 6, x2 = x1 + f.getWidth() + 10, y2 = y1 + 20;
        int edge = f.isFocused() ? Modules.theme.accent() : 0;
        if (!Modules.theme.clean(x1, y1, x2, y2, 0, edge)) {
            Render.box(x1, y1, x2, y2, 0x70000000, 0x70000000, true);
            Render.outline(x1, y1, x2, y2, edge != 0 ? edge : 0x50FFFFFF, true);
        }
        f.drawTextBox();
    }

    /** The whole box takes the click, not only where the letters are. */
    private static void click(GuiTextField f, int x, int y, int button) {
        int dx = x - f.xPosition, dy = y - f.yPosition, w = f.getWidth();
        if (dx >= -5 && dx < w + 5 && dy >= -6 && dy < 14) {
            x = f.xPosition + Math.max(0, Math.min(w - 1, dx));
            y = f.yPosition;
        }
        f.mouseClicked(x, y, button);
    }

    private void fields(int y, String a, String b, int maxA, int maxB) {
        first = field(1, left, y - 1, 112);
        first.setMaxStringLength(maxA);
        first.setText(a);
        second = field(2, left + 116, y - 1, right - left - 182);
        second.setMaxStringLength(maxB);
        second.setText(b);
    }

    /** A row: its text, a grey second line (or null), and button labels with what each does (null: shown greyed). */
    private void row(String text, String sub, Object... labelsAndActions) {
        String[] line = new String[2 + labelsAndActions.length / 2];
        Runnable[] run = new Runnable[labelsAndActions.length / 2];
        line[0] = text;
        line[1] = sub;
        for (int i = 0; i < run.length; i++) {
            line[2 + i] = (String) labelsAndActions[2 * i];
            run[i] = (Runnable) labelsAndActions[2 * i + 1];
        }
        lines.add(line);
        actions.add(run);
    }

    private void friendRows() {
        FriendInvites f = Modules.friendInvites;
        boolean inWorld = mc.theWorld != null;
        List<String> names = new ArrayList<String>(f.friends().keySet());
        names.sort((x, y) -> Boolean.compare(FriendInvites.online(x) == null, FriendInvites.online(y) == null));
        for (String name : names) {
            String where = FriendInvites.online(name);
            long last = FriendInvites.lastSeen(name);
            String sub = where == null ? (last > 0 ? "last seen " + FriendInvites.ago(last) : "offline") : where.equals("menu") ? "online" : where.equals("singleplayer") ? "in singleplayer" : "on " + where;
            if (!f.verified(name)) {
                sub += " \u00b7 not verified";
            }
            boolean onServer = where != null && !where.equals("menu") && !where.equals("singleplayer");
            row((where == null ? "\u00a77" : "\u00a7a") + name, sub,
                    "Message", (Runnable) () -> open("f:" + name.toLowerCase()),
                    onServer || where == null ? "Join" : "Ask", onServer ? (Runnable) () -> FriendInvites.joinFriend(name)
                            : where == null ? null : (Runnable) () -> f.askToJoin(name),
                    "Invite", inWorld ? (Runnable) () -> f.invite(name) : null,
                    "Remove", (Runnable) () -> f.remove(name));
        }
    }

    private void requestRows() {
        FriendInvites f = Modules.friendInvites;
        boolean inWorld = mc.theWorld != null;
        for (String name : FriendInvites.asks()) {
            row(name + " wants to join you", inWorld ? "invite them to where you play" : "join a world or server first",
                    "Ignore", (Runnable) () -> FriendInvites.dismissAsk(name), "Invite", inWorld ? (Runnable) () -> f.invite(name) : null);
        }
        for (String[] inv : FriendInvites.invites()) {
            int i = Integer.parseInt(inv[2]);
            row(inv[0] + " invites you", inv[1], "Ignore", (Runnable) () -> FriendInvites.dismiss(i), "Join", (Runnable) () -> FriendInvites.join(i));
        }
        for (String[] r : FriendInvites.nameRequests()) {
            row(r[0] + " wants to be friends", "1".equals(r[2]) ? "verified with Mojang" : "not verified",
                    "Block", (Runnable) () -> f.block(r[0]), "Accept", (Runnable) () -> f.accept(r[0]));
        }
        for (String[] r : FriendInvites.requests()) {
            row(r[0] + " added you", "wants to be friends", "Block", (Runnable) () -> f.block(r[0]), "Add back", (Runnable) () -> f.add(r[0], r[1]));
        }
        for (String name : f.blocked()) {
            row("\u00a78" + name, "blocked", "Unblock", (Runnable) () -> f.unblock(name));
        }
    }

    private void groupRows() {
        boolean inWorld = mc.theWorld != null;
        for (Map.Entry<String, String[]> g : Groups.all().entrySet()) {
            String id = g.getKey(), name = g.getValue()[0];
            List<String[]> recent = corvid.feature.Chats.history("g:" + id);
            String sub = recent.isEmpty() ? g.getValue()[1].replace("|", ", ")
                    : recent.get(recent.size() - 1)[0] + ": " + recent.get(recent.size() - 1)[2];
            row("\u00a7d" + name, sub, "Chat", (Runnable) () -> open("g:" + id),
                    "Add", (Runnable) () -> Groups.add(id, Arrays.asList(second.getText().split("[,\\s]+"))),
                    Groups.muted(id) ? "Unmute" : "Mute", (Runnable) () -> Groups.mute(id, !Groups.muted(id)),
                    "Leave", (Runnable) () -> Groups.leave(id));
        }
    }

    private void worldRows() {
        for (EntityPlayerMP p : WorldHost.guests()) {
            row(p.getName(), WorldHost.op(p) ? "can use commands" : "no commands",
                    WorldHost.mode(p), (Runnable) () -> WorldHost.cycleMode(p),
                    WorldHost.op(p) ? "Take op" : "Give op", (Runnable) () -> WorldHost.toggleOp(p),
                    "Kick", (Runnable) () -> WorldHost.kick(p));
        }
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
    }

    private static void toggle(Setting s) {
        s.set(s.on() ? 0 : 1);
        corvid.Config.save();
    }

    private final Sheet sheet = new Sheet();
    private GuiScreen after;

    /** Closes with the sheet's animation, then shows `to`. */
    public void close(GuiScreen to) {
        after = to;
        sheet.close();
    }

    @Override
    protected void actionPerformed(GuiButton b) {
        FriendInvites f = Modules.friendInvites;
        if (b.id == DONE) {
            close(parent);
            return;
        }
        if (b.id >= TAB && b.id < TAB + TABS.length) {
            tab = b.id - TAB;
            tabChanged = System.currentTimeMillis();
            scroll = 0;
            first = second = null;
        } else if (b.id == DND) {
            toggle(f.dnd);
        } else if (b.id == TOGGLE) {
            toggle(tab == 2 ? f.byName : f.onlyFriends);
        } else if (b.id == CLEAR) {
            if (clearArmed) {
                corvid.feature.Chats.clear(conv);
            }
            clearArmed = !clearArmed;
        } else if (b.id == SEND) {
            send();
        } else if (b.id >= CONV && b.id < ROW) {
            int i = b.id - CONV;
            if (i < convs.size()) {
                open(convs.get(i));
            }
        } else if (b.id == ADD && tab == 0) {
            f.request(first.getText().trim());
            first.setText("");
        } else if (b.id == ADD && tab == 3) {
            if (Groups.create(first.getText().trim(), Arrays.asList(second.getText().split("[,\\s]+")))) {
                first.setText("");
                second.setText("");
            }
        } else if (b.id >= ROW) {
            int i = (b.id - ROW) / PER_ROW, k = (b.id - ROW) % PER_ROW;
            Runnable run = i < actions.size() ? actions.get(i)[k] : null;
            if (run != null) {
                GuiScreen before = mc.currentScreen;
                run.run();
                if (mc.currentScreen != before) {
                    return;
                }
            }
        }
        initGui();
    }

    @Override
    protected void keyTyped(char c, int key) {
        if (sheet.closing()) {
            return;
        }
        if (key == Keyboard.KEY_ESCAPE) {
            close(null);
            return;
        }
        if (tab == 1 && first != null && key == Keyboard.KEY_RETURN) {
            send();
            return;
        }
        if (tab == 1 && first != null) {
            if (!first.textboxKeyTyped(c, key)) {
                super.keyTyped(c, key);
            }
            return;
        }
        if (second != null && key == Keyboard.KEY_TAB) {
            boolean toSecond = first.isFocused();
            first.setFocused(!toSecond);
            second.setFocused(toSecond);
            return;
        }
        if (first != null && key == Keyboard.KEY_RETURN && (first.isFocused() || second != null && second.isFocused())) {
            for (GuiButton b : new ArrayList<GuiButton>(buttonList)) {
                if (b.id == ADD) {
                    actionPerformed(b);
                }
            }
            return;
        }
        if (first == null || !first.textboxKeyTyped(c, key) && (second == null || !second.textboxKeyTyped(c, key))) {
            super.keyTyped(c, key);
        }
    }

    @Override
    protected void mouseClicked(int x, int y, int button) {
        if (sheet.closing()) {
            return;
        }
        super.mouseClicked(x, y, button);
        if (first != null) {
            click(first, x, y, button);
        }
        if (second != null) {
            click(second, x, y, button);
        }
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0 && tab == 1 && Mouse.getEventX() * width / mc.displayWidth >= left + 100) {
            back += wheel > 0 ? 3 : -3;
        } else if (wheel != 0) {
            convTop += wheel > 0 ? -2 : 2;
            scroll += wheel > 0 ? -2 : 2;
            initGui();
        }
    }

    @Override
    public void updateScreen() {
        if (first != null) {
            first.updateCursorCounter();
        }
        if (mc.thePlayer == null || mc.thePlayer.ticksExisted % 10 == 0 || mc.theWorld == null) {
            if (signature() != signature) {
                initGui();
            }
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        if (sheet.closed()) {
            mc.displayGuiScreen(after);
            return;
        }
        drawDefaultBackground();
        sheet.begin(width / 2f, (top + height - 30) / 2f);
        try {
            drawSheet(mouseX, mouseY, partialTicks);
        } finally {
            sheet.end();
        }
    }

    private void drawSheet(int mouseX, int mouseY, float partialTicks) {
        Modules.theme.window(left - 8, top - 6, right + 8, height - 30);
        int accent = Modules.theme.accent(), grey = 0xFF9A9AA4, hint = 0xFF707078;
        int y = top + 26;
        if (tab == 0) {
            fontRendererObj.drawStringWithShadow("Add a friend by their Minecraft name", left, y, grey);
            placeholders("Name", null);
            heading(actions.isEmpty() ? "No friends yet" : "Friends (" + actions.size() + ")");
        } else if (tab == 1) {
            drawConversation();
            if (first != null) {
                box(first);
            }
        } else if (tab == 2) {
            fontRendererObj.drawStringWithShadow(Draw.fit("Requests, invites and blocked", right - left - 136), left, y + 6, grey);
            heading(actions.isEmpty() ? "Nothing waiting" : "Waiting for you");
        } else if (tab == 3) {
            fontRendererObj.drawStringWithShadow("A name, then friends: Steve, Alex", left, y, grey);
            placeholders("Group name", "Friends");
            heading(actions.isEmpty() ? "No groups yet" : "Groups");
        } else {
            {
                String text = WorldHost.server() != null ? "Players in your world" : mc.getIntegratedServer() != null
                        ? "Invite a friend to open it" : "Only in singleplayer worlds";
                fontRendererObj.drawStringWithShadow(Draw.fit(text, right - left - 166), left, y + 6, grey);
            }
            heading(WorldHost.server() == null ? "" : actions.isEmpty() ? "Nobody else is here yet" : "Players");
        }
        for (int i = scroll; i < lines.size() && i < scroll + shownRows; i++) {
            int ry = listTop + (i - scroll) * 24;
            String[] line = lines.get(i);
            // Rows slide in one after another when the tab changes.
            int slide = Math.round((1 - Draw.ease(tabChanged + (i - scroll) * 25L, 200)) * 16);
            // The text stops short of the row's buttons.
            int room = right - left;
            for (GuiButton b : buttonList) {
                if (b.visible && b.yPosition < ry + 22 && b.yPosition + 18 > ry && b.xPosition > left) {
                    room = Math.min(room, b.xPosition - left - slide - 4);
                }
            }
            fontRendererObj.drawStringWithShadow(fontRendererObj.trimStringToWidth(line[0], room), left + slide, ry + (line[1] == null ? 6 : 1), 0xFFFFFFFF);
            if (line[1] != null) {
                fontRendererObj.drawString(fontRendererObj.trimStringToWidth(line[1], room), left + slide, ry + 11, grey);
            }
        }
        String status = FriendInvites.status();
        if (!status.isEmpty() && tab != 1) {
            drawCenteredString(fontRendererObj, fontRendererObj.trimStringToWidth(status, right - left), width / 2, height - 40, grey);
        } else if (tab == 0 && mc.theWorld == null && !actions.isEmpty()) {
            drawCenteredString(fontRendererObj, "Join a world or a server to invite", width / 2, height - 40, hint);
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    private void heading(String text) {
        if (tab == 1) {
            return;
        }
        fontRendererObj.drawStringWithShadow(text, left, listTop - 11, Modules.theme.accent());
    }

    private void placeholders(String a, String b) {
        box(first);
        if (first.getText().isEmpty() && !first.isFocused()) {
            fontRendererObj.drawString(a, first.xPosition, first.yPosition, 0xFF707078);
        }
        if (second == null) {
            return;
        }
        box(second);
        if (second.getText().isEmpty() && !second.isFocused()) {
            fontRendererObj.drawString(b, second.xPosition, second.yPosition, 0xFF707078);
        }
    }
}
