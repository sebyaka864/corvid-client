package corvid.gui;

import java.io.IOException;
import java.util.List;

import org.lwjgl.input.Mouse;

import corvid.Config;
import corvid.Module;
import corvid.Modules;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.MathHelper;

/** Right Shift: every module as a card; click to switch it, the dots for its options. */
public class MenuScreen extends GuiScreen {
    private static final int CARD_H = 30, GAP = 4;
    private final GuiScreen parent;
    private int left, top, panelW, panelH, cardW, scroll, columns;

    public MenuScreen(GuiScreen parent) {
        this.parent = parent;
    }

    @Override
    public void initGui() {
        panelW = Math.min(width - 20, 520);
        panelH = Math.min(height - 20, 300);
        left = (width - panelW) / 2;
        top = (height - panelH) / 2;
        columns = panelW >= 480 ? 3 : 2;
        cardW = (panelW - 16 - (columns - 1) * GAP) / columns;
        buttonList.clear();
        buttonList.add(new GuiButton(1, left + 8, top + panelH - 26, 120, 20, "Edit HUD Layout"));
        buttonList.add(new GuiButton(0, left + panelW - 88, top + panelH - 26, 80, 20, "Done"));
        scroll = MathHelper.clamp_int(scroll, 0, maxScroll());
    }

    private int listTop() {
        return top + 30;
    }

    private int listHeight() {
        return panelH - 30 - 48;
    }

    private int maxScroll() {
        int rows = (Modules.all.size() + columns - 1) / columns;
        return Math.max(0, rows * (CARD_H + GAP) - GAP - listHeight());
    }

    private int cardX(int i) {
        return left + 8 + i % columns * (cardW + GAP);
    }

    private int cardY(int i) {
        return listTop() + i / columns * (CARD_H + GAP) - scroll;
    }

    private int cardAt(int mouseX, int mouseY) {
        if (mouseY < listTop() || mouseY >= listTop() + listHeight()) {
            return -1;
        }
        List<Module> all = Modules.all;
        for (int i = 0; i < all.size(); i++) {
            int x = cardX(i), y = cardY(i);
            if (mouseX >= x && mouseX < x + cardW && mouseY >= y && mouseY < y + CARD_H) {
                return i;
            }
        }
        return -1;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        Draw.rect(left, top, left + panelW, top + panelH, Draw.PANEL);
        Draw.rect(left, top, left + panelW, top + 2, Draw.ACCENT);
        Draw.text("Corvid", left + 10, top + 10, Draw.TEXT);
        Draw.text(Modules.all.size() + " modules", left + panelW - 10 - Draw.width(Modules.all.size() + " modules"),
                top + 10, Draw.WEAK);
        int hovered = cardAt(mouseX, mouseY);
        net.minecraft.client.renderer.GlStateManager.pushMatrix();
        scissor(left, listTop(), panelW, listHeight());
        List<Module> all = Modules.all;
        for (int i = 0; i < all.size(); i++) {
            Module m = all.get(i);
            int x = cardX(i), y = cardY(i);
            if (y + CARD_H < listTop() || y > listTop() + listHeight()) {
                continue;
            }
            Draw.rect(x, y, x + cardW, y + CARD_H, i == hovered ? Draw.CARD_HOVER : 0x28FFFFFF);
            Draw.rect(x, y, x + 2, y + CARD_H, m.enabled() ? Draw.ON : Draw.OFF);
            Draw.text(Draw.fit(m.name, cardW - 40), x + 7, y + 5, Draw.TEXT);
            Draw.small(Draw.fit(m.description, (int) ((cardW - 30) / 0.75f)), x + 7, y + 18, Draw.WEAK);
            Draw.toggle(x + cardW - 26, y + 4, m.enabled());
            if (!m.settings.isEmpty() || m instanceof corvid.HudModule) {
                Draw.text("...", x + cardW - 18, y + 15, i == hovered ? Draw.TEXT : Draw.WEAK);
            }
        }
        org.lwjgl.opengl.GL11.glDisable(org.lwjgl.opengl.GL11.GL_SCISSOR_TEST);
        net.minecraft.client.renderer.GlStateManager.popMatrix();
        if (hovered >= 0) {
            Draw.centered(all.get(hovered).description, width / 2, top + panelH - 42, Draw.WEAK);
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    private void scissor(int x, int y, int w, int h) {
        int scale = new net.minecraft.client.gui.ScaledResolution(mc).getScaleFactor();
        org.lwjgl.opengl.GL11.glEnable(org.lwjgl.opengl.GL11.GL_SCISSOR_TEST);
        org.lwjgl.opengl.GL11.glScissor(x * scale, mc.displayHeight - (y + h) * scale, w * scale, h * scale);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        int i = cardAt(mouseX, mouseY);
        if (i >= 0) {
            Module m = Modules.all.get(i);
            boolean options = mouseX >= cardX(i) + cardW - 22 && mouseY >= cardY(i) + 14;
            if ((options || button == 1) && (!m.settings.isEmpty() || m instanceof corvid.HudModule)) {
                mc.displayGuiScreen(new SettingsScreen(this, m));
            } else if (button == 0) {
                m.setEnabled(!m.enabled());
            }
            mc.getSoundHandler().playSound(net.minecraft.client.audio.PositionedSoundRecord.create(
                    new net.minecraft.util.ResourceLocation("gui.button.press"), 1.0F));
            return;
        }
        super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            scroll = MathHelper.clamp_int(scroll - Integer.signum(wheel) * (CARD_H + GAP), 0, maxScroll());
        }
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == 0) {
            mc.displayGuiScreen(parent);
        } else if (button.id == 1) {
            mc.displayGuiScreen(new HudEditorScreen(this));
        }
    }

    @Override
    protected void keyTyped(char typed, int key) {
        if (key == org.lwjgl.input.Keyboard.KEY_ESCAPE) {
            mc.displayGuiScreen(parent);
            return;
        }
        super.keyTyped(typed, key);
    }

    @Override
    public void onGuiClosed() {
        Config.save();
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
