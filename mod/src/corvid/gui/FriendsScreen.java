package corvid.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import corvid.Modules;
import corvid.feature.FriendInvites;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;

/**
 * Friends: your code, adding a friend (by name, or with their code), requests and invites (Accept, Add back, Join,
 * Block), your friends with where they play (Invite, Remove; click a name to message them) and Do not disturb.
 */
public final class FriendsScreen extends GuiScreen {
    private static final int COPY = 1, ADD = 2, DONE = 3, DND = 4, PENDING = 100, BLOCK = 150, INVITE = 200, REMOVE = 300;
    private final GuiScreen parent;
    private GuiTextField name, code;
    private final List<String> rows = new ArrayList<String>();
    /** Newest first: [text, kind (invite, code, name, doubt), name, invite index]. */
    private List<String[]> pending = new ArrayList<String[]>();
    private int scroll, left, top, listTop, shownRows, pendingCount;

    public FriendsScreen(GuiScreen parent) {
        this.parent = parent;
    }

    private static int count() {
        return FriendInvites.invites().size() + FriendInvites.requests().size() + FriendInvites.nameRequests().size()
                + FriendInvites.doubtful().size();
    }

    private static List<String[]> pending() {
        List<String[]> all = new ArrayList<String[]>();
        List<String[]> invites = FriendInvites.invites();
        for (int i = invites.size() - 1; i >= 0 && all.size() < 2; i--) {
            all.add(new String[] {invites.get(i)[0] + " invites you", "invite", invites.get(i)[0], String.valueOf(i)});
        }
        for (String[] r : FriendInvites.nameRequests()) {
            all.add(new String[] {r[0] + ("1".equals(r[2]) ? " wants to be friends" : " asks (not verified)"), "name", r[0], null});
        }
        for (String[] r : FriendInvites.doubtful()) {
            all.add(new String[] {r[0] + " accepted (not verified)", "doubt", r[0], null});
        }
        for (String[] r : FriendInvites.requests()) {
            all.add(new String[] {r[0] + " added you", "code", r[0], r[1]});
        }
        return all.size() > 4 ? new ArrayList<String[]>(all.subList(0, 4)) : all;
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        left = width / 2 - 150;
        top = Math.max(8, height / 2 - 130);
        buttonList.clear();
        buttonList.add(new GuiButton(DND, left + 240, top - 2, 60, 16, Modules.friendInvites.dnd.on() ? "DND: On" : "DND: Off"));
        buttonList.add(new GuiButton(COPY, left + 240, top + 22, 60, 20, "Copy"));
        String typedName = name == null ? "" : name.getText(), typedCode = code == null ? "" : code.getText();
        name = new GuiTextField(1, fontRendererObj, left + 1, top + 62, 98, 18);
        name.setMaxStringLength(16);
        name.setText(typedName);
        code = new GuiTextField(2, fontRendererObj, left + 105, top + 62, 128, 18);
        code.setMaxStringLength(16);
        code.setText(typedCode);
        buttonList.add(new GuiButton(ADD, left + 240, top + 61, 60, 20, "Add"));
        pending = pending();
        pendingCount = count();
        int y = top + 96;
        for (int i = 0; i < pending.size(); i++) {
            String kind = pending.get(i)[1];
            String label = kind.equals("invite") ? "Join" : kind.equals("code") ? "Add back" : kind.equals("name") ? "Accept" : "Add";
            buttonList.add(new GuiButton(PENDING + i, left + 240, y, 60, 20, label));
            if (!kind.equals("invite")) {
                buttonList.add(new GuiButton(BLOCK + i, left + 174, y, 60, 20, "Block"));
            }
            y += 22;
        }
        listTop = y + (pending.isEmpty() ? 0 : 14);
        rows.clear();
        rows.addAll(Modules.friendInvites.friends().keySet());
        shownRows = Math.max(1, (height - 48 - listTop) / 22);
        scroll = Math.max(0, Math.min(scroll, rows.size() - shownRows));
        boolean inWorld = mc.theWorld != null;
        for (int i = scroll; i < rows.size() && i < scroll + shownRows; i++) {
            int ry = listTop + (i - scroll) * 22;
            GuiButton invite = new GuiButton(INVITE + i, left + 174, ry, 60, 20, "Invite");
            invite.enabled = inWorld;
            buttonList.add(invite);
            buttonList.add(new GuiButton(REMOVE + i, left + 240, ry, 60, 20, "Remove"));
        }
        buttonList.add(new GuiButton(DONE, width / 2 - 50, height - 26, 100, 20, "Done"));
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
    }

    @Override
    protected void actionPerformed(GuiButton b) {
        FriendInvites f = Modules.friendInvites;
        if (b.id == DONE) {
            mc.displayGuiScreen(parent);
            return;
        }
        if (b.id == DND) {
            f.dnd.set(f.dnd.on() ? 0 : 1);
            corvid.Config.save();
        } else if (b.id == COPY) {
            setClipboardString(f.ownCode());
            FriendInvites.status("Code copied: send it to your friend");
        } else if (b.id == ADD) {
            String n = name.getText().trim(), c = code.getText().trim().toLowerCase();
            if (c.isEmpty()) {
                f.request(n);
                name.setText("");
            } else if (f.add(n, c)) {
                name.setText("");
                code.setText("");
            }
        } else if (b.id >= REMOVE) {
            f.remove(rows.get(b.id - REMOVE));
        } else if (b.id >= INVITE) {
            f.invite(rows.get(b.id - INVITE));
            return;
        } else if (b.id >= BLOCK) {
            f.block(pending.get(b.id - BLOCK)[2]);
        } else if (b.id >= PENDING) {
            String[] p = pending.get(b.id - PENDING);
            if (p[1].equals("invite")) {
                FriendInvites.join(Integer.parseInt(p[3]));
                return;
            }
            if (p[1].equals("code")) {
                f.add(p[2], p[3]);
            } else if (p[1].equals("name")) {
                f.accept(p[2]);
            } else {
                f.trust(p[2]);
            }
        }
        initGui();
    }

    @Override
    protected void keyTyped(char c, int key) {
        if (key == Keyboard.KEY_TAB) {
            boolean toCode = name.isFocused();
            name.setFocused(!toCode);
            code.setFocused(toCode);
            return;
        }
        if (key == Keyboard.KEY_RETURN && (name.isFocused() || code.isFocused())) {
            for (GuiButton b : buttonList) {
                if (b.id == ADD) {
                    actionPerformed(b);
                }
            }
            return;
        }
        if (!name.textboxKeyTyped(c, key) && !code.textboxKeyTyped(c, key)) {
            super.keyTyped(c, key);
        }
    }

    @Override
    protected void mouseClicked(int x, int y, int button) {
        super.mouseClicked(x, y, button);
        name.mouseClicked(x, y, button);
        code.mouseClicked(x, y, button);
        for (int i = scroll; i < rows.size() && i < scroll + shownRows; i++) {
            int ry = listTop + (i - scroll) * 22;
            if (mc.theWorld != null && x >= left && x < left + 168 && y >= ry && y < ry + 20) {
                mc.displayGuiScreen(new GuiChat("/cmsg " + rows.get(i) + " "));
            }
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
        name.updateCursorCounter();
        code.updateCursorCounter();
        if (count() != pendingCount || rows.size() != Modules.friendInvites.friends().size()) {
            initGui();
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        Modules.theme.panel(left - 8, top - 6, left + 308, height - 32);
        int accent = Modules.theme.accent(), grey = 0xFF9A9AA4;
        fontRendererObj.drawStringWithShadow("Friends", left, top + 2, accent);
        fontRendererObj.drawStringWithShadow("Your friend code", left, top + 18, grey);
        fontRendererObj.drawStringWithShadow(Modules.friendInvites.ownCode(), left, top + 29, 0xFFFFFFFF);
        fontRendererObj.drawStringWithShadow("Add a friend: their name (and code, if you have it)", left, top + 50, grey);
        name.drawTextBox();
        code.drawTextBox();
        if (name.getText().isEmpty() && !name.isFocused()) {
            fontRendererObj.drawString("Name", left + 5, top + 67, 0xFF707078);
        }
        if (code.getText().isEmpty() && !code.isFocused()) {
            fontRendererObj.drawString("Code (optional)", left + 109, top + 67, 0xFF707078);
        }
        int y = top + 96;
        if (!pending.isEmpty()) {
            fontRendererObj.drawStringWithShadow("Requests and invites", left, y - 10, accent);
            for (String[] p : pending) {
                fontRendererObj.drawStringWithShadow(fontRendererObj.trimStringToWidth(p[0], 168), left, y + 6, 0xFFFFFFFF);
                y += 22;
            }
        }
        Map<String, String> friends = Modules.friendInvites.friends();
        fontRendererObj.drawStringWithShadow(friends.isEmpty() ? "No friends yet" : "Friends (" + friends.size() + ")", left, listTop - 10, accent);
        for (int i = scroll; i < rows.size() && i < scroll + shownRows; i++) {
            String f = rows.get(i), where = FriendInvites.online(f);
            int ry = listTop + (i - scroll) * 22;
            fontRendererObj.drawStringWithShadow(f, left, ry + (where == null ? 6 : 1), where == null ? 0xFFB0B0B8 : 0xFF55FF77);
            if (where != null) {
                String w = where.equals("menu") ? "online" : where.equals("singleplayer") ? "in singleplayer" : "on " + where;
                fontRendererObj.drawString(fontRendererObj.trimStringToWidth(w, 168), left, ry + 11, grey);
            }
        }
        String status = FriendInvites.status();
        if (!status.isEmpty()) {
            drawCenteredString(fontRendererObj, status, width / 2, height - 40, grey);
        } else if (mc.theWorld != null && !friends.isEmpty()) {
            drawCenteredString(fontRendererObj, "Click a friend's name to message them", width / 2, height - 40, grey);
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
    }
}
