package corvid.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import corvid.Modules;
import corvid.feature.FriendInvites;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;

/** Friends: your code, adding a friend, the invites you got (Join) and your friends (Invite, Remove). */
public final class FriendsScreen extends GuiScreen {
    private static final int COPY = 1, ADD = 2, DONE = 3, PENDING = 100, INVITE = 200, REMOVE = 300;
    private final GuiScreen parent;
    private GuiTextField name, code;
    private final List<String> rows = new ArrayList<String>();
    /** Newest first, at most three: [name, code, null] for a friend request, [name, null, invite index] for an invite. */
    private List<String[]> pending = new ArrayList<String[]>();
    private int scroll, left, top, listTop, shownRows, invitesShown;

    public FriendsScreen(GuiScreen parent) {
        this.parent = parent;
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        left = width / 2 - 150;
        top = Math.max(8, height / 2 - 120);
        buttonList.clear();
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
        invitesShown = FriendInvites.invites().size() + FriendInvites.requests().size();
        int y = top + 96;
        for (int i = 0; i < pending.size(); i++) {
            buttonList.add(new GuiButton(PENDING + i, left + 240, y, 60, 20, pending.get(i)[2] == null ? "Add back" : "Join"));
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
            GuiButton invite = new GuiButton(INVITE + i, left + 170, ry, 64, 20, "Invite");
            invite.enabled = inWorld;
            buttonList.add(invite);
            buttonList.add(new GuiButton(REMOVE + i, left + 240, ry, 60, 20, "Remove"));
        }
        buttonList.add(new GuiButton(DONE, width / 2 - 50, height - 26, 100, 20, "Done"));
    }

    private static List<String[]> pending() {
        List<String[]> all = new ArrayList<String[]>();
        List<String[]> invites = FriendInvites.invites(), requests = FriendInvites.requests();
        for (int i = invites.size() - 1; i >= 0 && all.size() < 2; i--) {
            all.add(new String[] {invites.get(i)[0], null, String.valueOf(i)});
        }
        for (int i = requests.size() - 1; i >= 0 && all.size() < 3; i--) {
            all.add(new String[] {requests.get(i)[0], requests.get(i)[1], null});
        }
        return all;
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
        } else if (b.id == COPY) {
            setClipboardString(f.ownCode());
            FriendInvites.status("Code copied: send it to your friend");
        } else if (b.id == ADD) {
            if (f.add(name.getText().trim(), code.getText().trim().toLowerCase())) {
                name.setText("");
                code.setText("");
            }
            initGui();
        } else if (b.id >= REMOVE) {
            f.remove(rows.get(b.id - REMOVE));
            initGui();
        } else if (b.id >= INVITE) {
            f.invite(rows.get(b.id - INVITE));
        } else if (b.id >= PENDING) {
            String[] p = pending.get(b.id - PENDING);
            if (p[2] == null) {
                f.add(p[0], p[1]);
                initGui();
            } else {
                FriendInvites.join(Integer.parseInt(p[2]));
            }
        }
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
            actionPerformed(buttonList.get(1));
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
        if (FriendInvites.invites().size() + FriendInvites.requests().size() != invitesShown) {
            initGui();
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        Modules.theme.panel(left - 8, top - 6, left + 308, height - 32);
        int accent = Modules.theme.accent(), grey = 0xFF9A9AA4;
        drawCenteredString(fontRendererObj, "Friends", width / 2, top, accent);
        fontRendererObj.drawStringWithShadow("Your friend code", left, top + 18, grey);
        fontRendererObj.drawStringWithShadow(Modules.friendInvites.ownCode(), left, top + 29, 0xFFFFFFFF);
        fontRendererObj.drawStringWithShadow("Add a friend: their name and code", left, top + 50, grey);
        name.drawTextBox();
        code.drawTextBox();
        if (name.getText().isEmpty() && !name.isFocused()) {
            fontRendererObj.drawString("Name", left + 5, top + 67, 0xFF707078);
        }
        if (code.getText().isEmpty() && !code.isFocused()) {
            fontRendererObj.drawString("Code", left + 109, top + 67, 0xFF707078);
        }
        int y = top + 96;
        if (!pending.isEmpty()) {
            fontRendererObj.drawStringWithShadow("Requests and invites", left, y - 10, accent);
            for (String[] p : pending) {
                fontRendererObj.drawStringWithShadow(p[0] + (p[2] == null ? " added you" : " invites you"), left, y + 6, 0xFFFFFFFF);
                y += 22;
            }
        }
        Map<String, String> friends = Modules.friendInvites.friends();
        fontRendererObj.drawStringWithShadow(friends.isEmpty() ? "No friends yet" : "Friends (" + friends.size() + ")", left, listTop - 10, accent);
        for (int i = scroll; i < rows.size() && i < scroll + shownRows; i++) {
            fontRendererObj.drawStringWithShadow(rows.get(i), left, listTop + (i - scroll) * 22 + 6, 0xFFFFFFFF);
        }
        String status = FriendInvites.status();
        if (!status.isEmpty()) {
            drawCenteredString(fontRendererObj, status, width / 2, height - 40, grey);
        } else if (mc.theWorld == null && !friends.isEmpty()) {
            drawCenteredString(fontRendererObj, "Join a world or a server to invite", width / 2, height - 40, grey);
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
    }
}
