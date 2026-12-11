package corvid.gui;

import java.util.List;

import org.lwjgl.input.Keyboard;

import corvid.Config;
import corvid.Render;
import corvid.Toasts;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;

/** Whole setups (modules, HUD places, options) saved under a name and loaded back: one for PvP, one for building. */
public class ProfilesScreen extends GuiScreen {
    private static final int ROW = 20;
    private final GuiScreen parent;
    private GuiTextField name;
    private List<String> profiles;
    private int left, top, panelW, panelH;

    public ProfilesScreen(GuiScreen parent) {
        this.parent = parent;
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        profiles = Config.profiles();
        panelW = Math.min(width - 20, 300);
        panelH = Math.min(height - 16, 96 + Math.max(1, profiles.size()) * ROW);
        left = (width - panelW) / 2;
        top = (height - panelH) / 2;
        String old = name == null ? "" : name.getText();
        name = new GuiTextField(0, fontRendererObj, left + 13, top + 37, panelW - 100, 12);
        name.setMaxStringLength(32);
        name.setEnableBackgroundDrawing(false);
        name.setText(old);
        buttonList.clear();
        buttonList.add(new GuiButton(1, left + panelW - 78, top + 32, 68, 20, "Save"));
        buttonList.add(new GuiButton(0, left + panelW - 88, top + panelH - 28, 80, 20, "Done"));
    }

    private int rowY(int i) {
        return top + 62 + i * ROW;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        Render.gradient(0, 0, width, height, 0x90000000, 0xB0000000);
        Draw.panel(left, top, left + panelW, top + panelH);
        int accent = Draw.accent();
        Draw.text("Profiles", left + 10, top + 11, Draw.TEXT);
        Draw.small("Save everything under a name; load it back any time", left + 62, top + 13, Draw.WEAK);
        Render.box(left + 8, top + 32, left + panelW - 84, top + 52, 0x60000000, 0x60000000, true);
        Render.outline(left + 8, top + 32, left + panelW - 84, top + 52, name.isFocused() ? accent : 0x40FFFFFF, true);
        if (name.getText().isEmpty() && !name.isFocused()) {
            Draw.text("Name (PvP, Bedwars ...)", left + 13, top + 38, 0xFF6A6A72);
        }
        name.drawTextBox();
        if (profiles.isEmpty()) {
            Draw.text("No profiles yet.", left + 12, rowY(0) + 6, Draw.WEAK);
        }
        for (int i = 0; i < profiles.size() && rowY(i) + ROW < top + panelH - 30; i++) {
            int y = rowY(i);
            boolean hover = mouseX >= left + 6 && mouseX < left + panelW - 6 && mouseY >= y && mouseY < y + ROW - 2;
            Render.box(left + 6, y, left + panelW - 6, y + ROW - 2, hover ? 0x30FFFFFF : 0x18FFFFFF, 0x10FFFFFF, true);
            Draw.text(Draw.fit(profiles.get(i), panelW - 110), left + 12, y + 5, Draw.TEXT);
            Draw.text("Load", left + panelW - 80, y + 5, hover && mouseX < left + panelW - 44 ? accent : Draw.WEAK);
            Draw.text("x", left + panelW - 20, y + 5, hover && mouseX >= left + panelW - 30 ? 0xFFFF5050 : Draw.WEAK);
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        name.mouseClicked(mouseX, mouseY, button);
        for (int i = 0; i < profiles.size() && rowY(i) + ROW < top + panelH - 30; i++) {
            int y = rowY(i);
            if (mouseY < y || mouseY >= y + ROW - 2 || mouseX < left + 6 || mouseX >= left + panelW - 6) {
                continue;
            }
            String profile = profiles.get(i);
            if (mouseX >= left + panelW - 30) {
                Config.deleteProfile(profile);
                Toasts.show("Profile deleted", profile);
            } else if (Config.loadProfile(profile)) {
                Toasts.show("Profile loaded", profile);
            }
            initGui();
            return;
        }
        super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == 0) {
            mc.displayGuiScreen(parent);
        } else if (button.id == 1) {
            String clean = Config.profileName(name.getText());
            if (clean != null && Config.saveProfile(clean)) {
                Toasts.show("Profile saved", clean);
                name.setText("");
                initGui();
            }
        }
    }

    @Override
    protected void keyTyped(char typed, int key) {
        if (key == Keyboard.KEY_ESCAPE) {
            mc.displayGuiScreen(parent);
        } else if (key == Keyboard.KEY_RETURN && name.isFocused()) {
            actionPerformed((GuiButton) buttonList.get(0));
        } else {
            name.textboxKeyTyped(typed, key);
        }
    }

    @Override
    public void updateScreen() {
        name.updateCursorCounter();
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
