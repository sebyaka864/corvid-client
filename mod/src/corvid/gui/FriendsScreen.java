package corvid.gui;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import corvid.Modules;
import corvid.Setting;
import corvid.feature.FriendInvites;
import corvid.feature.Groups;
import corvid.feature.WorldHost;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.entity.player.EntityPlayerMP;

/**
 * Friends, in four tabs: Friends (your code, adding by name or code, the list with Message, Invite, Remove), Requests
 * (requests and invites with Accept, Join, Block, Ignore; blocked players), Groups (make one, Chat, Leave) and World
 * (who may join your world, and each player's game mode, commands and a kick). Do not disturb sits by the tabs.
 */
public final class FriendsScreen extends GuiScreen {
    private static final String[] TABS = {"Friends", "Requests", "Groups", "World"};
    private static final int TAB = 10, DND = 20, DONE = 21, COPY = 22, ADD = 23, TOGGLE = 24, ROW = 1000, PER_ROW = 4;
    private static int tab;
    private final GuiScreen parent;
    private GuiTextField first, second;
    /** The current tab's rows: each a list of up to four actions run by its buttons. */
    private final List<Runnable[]> actions = new ArrayList<Runnable[]>();
    private final List<String[]> lines = new ArrayList<String[]>();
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
        int h = FriendInvites.waiting() * 31 + Modules.friendInvites.friends().hashCode() + Groups.all().size() * 7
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
            String label = TABS[i] + (i == 1 && FriendInvites.waiting() > 0 ? " (" + FriendInvites.waiting() + ")" : "");
            GuiButton b = new GuiButton(TAB + i, left + i * 72, top, 70, 18, label);
            b.enabled = tab != i;
            buttonList.add(b);
        }
        buttonList.add(new GuiButton(DND, right - 50, top, 50, 18, Modules.friendInvites.dnd.on() ? "\u00a7cDND" : "DND"));
        buttonList.add(new GuiButton(DONE, width / 2 - 50, height - 24, 100, 20, "Done"));
        String a = first == null ? "" : first.getText(), b = second == null ? "" : second.getText();
        first = second = null;
        int y = top + 26;
        if (tab == 0) {
            buttonList.add(new GuiButton(COPY, right - 60, y, 60, 20, "Copy code"));
            y += 30;
            fields(y, a, b, 16, 16);
            buttonList.add(new GuiButton(ADD, right - 60, y - 1, 60, 20, "Add"));
            listTop = y + 36;
            friendRows();
        } else if (tab == 1) {
            buttonList.add(new GuiButton(TOGGLE, right - 130, y, 130, 20, "Requests by name: " + (Modules.friendInvites.byName.on() ? "On" : "Off")));
            listTop = y + 36;
            requestRows();
        } else if (tab == 2) {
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

    private void fields(int y, String a, String b, int maxA, int maxB) {
        first = new GuiTextField(1, fontRendererObj, left + 1, y, 110, 18);
        first.setMaxStringLength(maxA);
        first.setText(a);
        second = new GuiTextField(2, fontRendererObj, left + 117, y, right - left - 184, 18);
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
        for (String name : f.friends().keySet()) {
            String where = FriendInvites.online(name);
            String sub = where == null ? "offline" : where.equals("menu") ? "online" : where.equals("singleplayer") ? "in singleplayer" : "on " + where;
            if (!f.verified(name)) {
                sub += " \u00b7 not verified";
            }
            row((where == null ? "\u00a77" : "\u00a7a") + name, sub,
                    "Message", inWorld ? (Runnable) () -> mc.displayGuiScreen(new GuiChat("/cmsg " + name + " ")) : null,
                    "Invite", inWorld ? (Runnable) () -> f.invite(name) : null,
                    "Remove", (Runnable) () -> f.remove(name));
        }
    }

    private void requestRows() {
        FriendInvites f = Modules.friendInvites;
        for (String[] inv : FriendInvites.invites()) {
            int i = Integer.parseInt(inv[2]);
            row(inv[0] + " invites you", inv[1], "Ignore", (Runnable) () -> FriendInvites.dismiss(i), "Join", (Runnable) () -> FriendInvites.join(i));
        }
        for (String[] r : FriendInvites.nameRequests()) {
            row(r[0] + " wants to be friends", "1".equals(r[2]) ? "verified with Mojang" : "not verified",
                    "Block", (Runnable) () -> f.block(r[0]), "Accept", (Runnable) () -> f.accept(r[0]));
        }
        for (String[] r : FriendInvites.requests()) {
            row(r[0] + " added you", "with your friend code", "Block", (Runnable) () -> f.block(r[0]), "Add back", (Runnable) () -> f.add(r[0], r[1]));
        }
        for (String name : f.blocked()) {
            row("\u00a78" + name, "blocked", "Unblock", (Runnable) () -> f.unblock(name));
        }
    }

    private void groupRows() {
        boolean inWorld = mc.theWorld != null;
        for (Map.Entry<String, String[]> g : Groups.all().entrySet()) {
            String id = g.getKey(), name = g.getValue()[0];
            List<String[]> recent = Groups.recent(id);
            String sub = recent.isEmpty() ? g.getValue()[1].replace("|", ", ")
                    : recent.get(recent.size() - 1)[0] + ": " + recent.get(recent.size() - 1)[1];
            row("\u00a7d" + name, sub, "Chat", inWorld ? (Runnable) () -> mc.displayGuiScreen(new GuiChat("/cg " + name + " ")) : null,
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

    @Override
    protected void actionPerformed(GuiButton b) {
        FriendInvites f = Modules.friendInvites;
        if (b.id == DONE) {
            mc.displayGuiScreen(parent);
            return;
        }
        if (b.id >= TAB && b.id < TAB + TABS.length) {
            tab = b.id - TAB;
            scroll = 0;
            first = second = null;
        } else if (b.id == DND) {
            toggle(f.dnd);
        } else if (b.id == TOGGLE) {
            toggle(tab == 1 ? f.byName : f.onlyFriends);
        } else if (b.id == COPY) {
            setClipboardString(f.ownCode());
            FriendInvites.status("Code copied: send it to your friend");
        } else if (b.id == ADD && tab == 0) {
            String n = first.getText().trim(), c = second.getText().trim().toLowerCase();
            if (c.isEmpty()) {
                f.request(n);
                first.setText("");
            } else if (f.add(n, c)) {
                first.setText("");
                second.setText("");
            }
        } else if (b.id == ADD && tab == 2) {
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
        if (first != null && key == Keyboard.KEY_TAB) {
            boolean toSecond = first.isFocused();
            first.setFocused(!toSecond);
            second.setFocused(toSecond);
            return;
        }
        if (first != null && key == Keyboard.KEY_RETURN && (first.isFocused() || second.isFocused())) {
            for (GuiButton b : new ArrayList<GuiButton>(buttonList)) {
                if (b.id == ADD) {
                    actionPerformed(b);
                }
            }
            return;
        }
        if (first == null || !first.textboxKeyTyped(c, key) && !second.textboxKeyTyped(c, key)) {
            super.keyTyped(c, key);
        }
    }

    @Override
    protected void mouseClicked(int x, int y, int button) {
        super.mouseClicked(x, y, button);
        if (first != null) {
            first.mouseClicked(x, y, button);
            second.mouseClicked(x, y, button);
        }
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            scroll += wheel > 0 ? -1 : 1;
            initGui();
        }
    }

    @Override
    public void updateScreen() {
        if (first != null) {
            first.updateCursorCounter();
            second.updateCursorCounter();
        }
        if (mc.thePlayer == null || mc.thePlayer.ticksExisted % 10 == 0 || mc.theWorld == null) {
            if (signature() != signature) {
                initGui();
            }
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        Modules.theme.panel(left - 8, top - 6, right + 8, height - 30);
        int accent = Modules.theme.accent(), grey = 0xFF9A9AA4, hint = 0xFF707078;
        int y = top + 26;
        if (tab == 0) {
            fontRendererObj.drawStringWithShadow("Your friend code", left, y, grey);
            fontRendererObj.drawStringWithShadow(Modules.friendInvites.ownCode(), left, y + 11, 0xFFFFFFFF);
            fontRendererObj.drawStringWithShadow("Add a friend by name, or with their code", left, y + 21, grey);
            placeholders("Name", "Code (optional)");
            heading(actions.isEmpty() ? "No friends yet" : "Friends (" + actions.size() + ")");
        } else if (tab == 1) {
            fontRendererObj.drawStringWithShadow("Requests, invites and blocked players", left, y + 6, grey);
            heading(actions.isEmpty() ? "Nothing waiting" : "Waiting for you");
        } else if (tab == 2) {
            fontRendererObj.drawStringWithShadow("New group: a name and friends (Steve, Alex)", left, y, grey);
            placeholders("Group name", "Friends");
            heading(actions.isEmpty() ? "No groups yet" : "Groups");
        } else {
            {
                String text = WorldHost.server() != null ? "Players in your world" : mc.getIntegratedServer() != null
                        ? "Invite a friend to open your world" : "Only in your own singleplayer world";
                fontRendererObj.drawStringWithShadow(text, left, y + 6, grey);
            }
            heading(WorldHost.server() == null ? "" : actions.isEmpty() ? "Nobody else is here yet" : "Players");
        }
        for (int i = scroll; i < lines.size() && i < scroll + shownRows; i++) {
            int ry = listTop + (i - scroll) * 24;
            String[] line = lines.get(i);
            fontRendererObj.drawStringWithShadow(fontRendererObj.trimStringToWidth(line[0], 150), left, ry + (line[1] == null ? 6 : 1), 0xFFFFFFFF);
            if (line[1] != null) {
                fontRendererObj.drawString(fontRendererObj.trimStringToWidth(line[1], 160), left, ry + 11, grey);
            }
        }
        String status = FriendInvites.status();
        if (!status.isEmpty()) {
            drawCenteredString(fontRendererObj, fontRendererObj.trimStringToWidth(status, right - left), width / 2, height - 40, grey);
        } else if (tab == 0 && mc.theWorld == null && !actions.isEmpty()) {
            drawCenteredString(fontRendererObj, "Join a world or a server to message and invite", width / 2, height - 40, hint);
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    private void heading(String text) {
        fontRendererObj.drawStringWithShadow(text, left, listTop - 11, Modules.theme.accent());
    }

    private void placeholders(String a, String b) {
        first.drawTextBox();
        second.drawTextBox();
        if (first.getText().isEmpty() && !first.isFocused()) {
            fontRendererObj.drawString(a, first.xPosition + 4, first.yPosition + 5, 0xFF707078);
        }
        if (second.getText().isEmpty() && !second.isFocused()) {
            fontRendererObj.drawString(b, second.xPosition + 4, second.yPosition + 5, 0xFF707078);
        }
    }
}
