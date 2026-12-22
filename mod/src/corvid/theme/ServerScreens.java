package corvid.theme;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;

import org.lwjgl.input.Keyboard;

import corvid.Modules;
import corvid.Render;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.GuiMultiplayer;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiScreenAddServer;
import net.minecraft.client.gui.GuiScreenServerList;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.ServerListEntryNormal;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ResourceLocation;

/**
 * Corvid's Add Server, Edit Server Info and Direct Connect, in place of Minecraft's own when the menus are Corvid's:
 * a title and a close button, labels over wide fields, Cancel and an accent Done. They change the same ServerData
 * and answer the multiplayer screen the same way (confirmClicked), so saving and joining stay Minecraft's.
 * Direct Connect also shows the server as it answers while you type its address.
 */
public final class ServerScreens {
    private ServerScreens() {
    }

    /** GuiOpenEvent: Corvid's screen for Minecraft's exact one (a mod's own subclass is left alone), or null. */
    public static GuiScreen replace(GuiScreen screen) {
        if (!Menus.art()) {
            return null;
        }
        try {
            if (screen.getClass() == GuiScreenAddServer.class) {
                return new Edit((GuiScreen) get(screen, GuiScreenAddServer.class, "field_146310_a", "parentScreen"),
                        (ServerData) get(screen, GuiScreenAddServer.class, "field_146311_h", "serverData"));
            }
            if (screen.getClass() == GuiScreenServerList.class) {
                return new Direct((GuiScreen) get(screen, GuiScreenServerList.class, "field_146303_a", "lastScreen"),
                        (ServerData) get(screen, GuiScreenServerList.class, "field_146301_f", "serverData"));
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            System.out.println("[corvid] Minecraft's server screen kept: " + e);
        }
        return null;
    }

    private static Object get(Object o, Class<?> owner, String srg, String name) throws ReflectiveOperationException {
        Field f;
        try {
            f = owner.getDeclaredField(srg);
        } catch (NoSuchFieldException e) {
            f = owner.getDeclaredField(name);
        }
        f.setAccessible(true);
        return f.get(o);
    }

    /** The parts both screens share: the column, the header, fields and buttons. */
    private abstract static class Base extends GuiScreen {
        final GuiScreen parent;
        final ServerData data;
        int x, w;

        Base(GuiScreen parent, ServerData data) {
            this.parent = parent;
            this.data = data;
        }

        @Override
        public void initGui() {
            Keyboard.enableRepeatEvents(true);
            w = Math.min(340, width - 24);
            x = (width - w) / 2;
        }

        GuiTextField field(int id, int y, String text) {
            GuiTextField f = new GuiTextField(id, fontRendererObj, x + 6, y + 5, w - 12, 12);
            f.setEnableBackgroundDrawing(false);
            f.setMaxStringLength(128);
            f.setText(text);
            return f;
        }

        void header(String title, String subtitle, int mouseX, int mouseY) {
            GlStateManager.pushMatrix();
            GlStateManager.translate(x, 10, 0);
            GlStateManager.scale(1.5f, 1.5f, 1);
            fontRendererObj.drawStringWithShadow(title, 0, 0, 0xFFFFFFFF);
            GlStateManager.popMatrix();
            boolean hover = close(mouseX, mouseY);
            if (Modules.theme.glass()) {
                Modules.theme.glass(x + w - 16, 8, x + w, 24, hover ? 1 : 0);
            } else if (!Modules.theme.clean(x + w - 16, 8, x + w, 24, hover ? 1 : 0)) {
                Render.box(x + w - 16, 8, x + w, 24, hover ? 0x50FFFFFF : 0x30000000, hover ? 0x50FFFFFF : 0x30000000, true);
                Render.outline(x + w - 16, 8, x + w, 24, 0x70FFFFFF, true);
            }
            drawCenteredString(fontRendererObj, "x", x + w - 8, 12, 0xFFFFFFFF);
            fontRendererObj.drawString(subtitle, x, 34, 0xFFB0B0B8);
        }

        boolean close(int mouseX, int mouseY) {
            return mouseX >= x + w - 16 && mouseX < x + w && mouseY >= 8 && mouseY < 24;
        }

        void box(String label, int y, GuiTextField f) {
            fontRendererObj.drawString(label, x, y - 11, 0xFFD0D0D8);
            if (Modules.theme.glass()) {
                Modules.theme.glassTinted(x, y, x + w, y + 18, f.isFocused() ? 0xC0101014 : 0x90101014);
            } else if (!Modules.theme.clean(x, y, x + w, y + 18, 0, f.isFocused() ? Modules.theme.accent() : 0)) {
                Render.box(x, y, x + w, y + 18, 0x70000000, 0x70000000, true);
                Render.outline(x, y, x + w, y + 18, f.isFocused() ? Modules.theme.accent() : 0x50FFFFFF, true);
            }
            f.drawTextBox();
        }

        boolean button(int bx, int by, int bw, String label, boolean accent, boolean enabled, int mouseX, int mouseY) {
            boolean hover = enabled && mouseX >= bx && mouseX < bx + bw && mouseY >= by && mouseY < by + 18;
            int a = Modules.theme.accent();
            if (Modules.theme.glass()) {
                // The main action is tinted glass in the accent; the others clear glass.
                if (accent && enabled) {
                    Modules.theme.glassTinted(bx, by, bx + bw, by + 18, Render.withAlpha(a, hover ? 0xD0 : 0xA8));
                } else {
                    Modules.theme.glass(bx, by, bx + bw, by + 18, hover ? 1 : 0);
                }
            } else if (accent && enabled ? Modules.theme.cleanAccent(bx, by, bx + bw, by + 18, hover ? 1 : 0)
                    : Modules.theme.clean(bx, by, bx + bw, by + 18, hover ? 1 : 0)) {
                // Drawn in the clean look.
            } else if (accent && enabled) {
                int c = hover ? Render.mix(a, 0xFFFFFFFF, 0.15f) : a;
                Render.box(bx, by, bx + bw, by + 18, c, c, true);
            } else {
                Render.box(bx, by, bx + bw, by + 18, hover ? 0x40FFFFFF : 0x60000000, hover ? 0x40FFFFFF : 0x60000000, true);
                Render.outline(bx, by, bx + bw, by + 18, 0x50FFFFFF, true);
            }
            drawCenteredString(fontRendererObj, label, bx + bw / 2, by + 5, enabled ? 0xFFFFFFFF : 0xFF707078);
            return hover;
        }

        boolean inside(int bx, int by, int bw, int mouseX, int mouseY) {
            return mouseX >= bx && mouseX < bx + bw && mouseY >= by && mouseY < by + 18;
        }

        void click() {
            mc.getSoundHandler().playSound(PositionedSoundRecord.create(new ResourceLocation("gui.button.press"), 1.0F));
        }

        void answer(boolean done) {
            click();
            parent.confirmClicked(done, 0);
        }

        @Override
        public void onGuiClosed() {
            Keyboard.enableRepeatEvents(false);
        }
    }

    /** Add Server and Edit Server Info (Minecraft uses one screen for both; a server with an address is an edit). */
    public static final class Edit extends Base {
        private final boolean adding;
        private GuiTextField name, address;

        Edit(GuiScreen parent, ServerData data) {
            super(parent, data);
            adding = data.serverIP == null || data.serverIP.isEmpty();
        }

        @Override
        public void initGui() {
            super.initGui();
            String n = name == null ? data.serverName : name.getText(), a = address == null ? data.serverIP : address.getText();
            name = field(0, 66, n);
            address = field(1, 106, a);
            name.setMaxStringLength(32);
            (adding ? name : address).setFocused(true);
        }

        private boolean valid() {
            return !name.getText().trim().isEmpty() && !address.getText().trim().isEmpty()
                    && address.getText().split(":")[0].trim().length() > 0;
        }

        private String packs() {
            return "Server Resource Packs: " + data.getResourceMode().getMotd().getFormattedText();
        }

        private int buttonsY() {
            return Math.max(172, Math.min(height - 30, 190));
        }

        @Override
        public void drawScreen(int mouseX, int mouseY, float partialTicks) {
            drawDefaultBackground();
            header(adding ? "Add Server" : "Edit Server Info", "Configure your multiplayer server", mouseX, mouseY);
            box("Server Name", 66, name);
            box("Server Address", 106, address);
            button(x, 134, w, packs(), false, true, mouseX, mouseY);
            int bw = Math.min(150, w / 2 - 10), y = buttonsY();
            button(x + w / 4 - bw / 2, y, bw, "Cancel", false, true, mouseX, mouseY);
            button(x + w * 3 / 4 - bw / 2, y, bw, "Done", true, valid(), mouseX, mouseY);
        }

        private void done() {
            if (valid()) {
                data.serverName = name.getText();
                data.serverIP = address.getText().trim();
                answer(true);
            }
        }

        @Override
        protected void mouseClicked(int mouseX, int mouseY, int button) {
            name.mouseClicked(mouseX, mouseY, button);
            address.mouseClicked(mouseX, mouseY, button);
            int bw = Math.min(150, w / 2 - 10), y = buttonsY();
            if (close(mouseX, mouseY) || inside(x + w / 4 - bw / 2, y, bw, mouseX, mouseY)) {
                answer(false);
            } else if (inside(x + w * 3 / 4 - bw / 2, y, bw, mouseX, mouseY)) {
                done();
            } else if (inside(x, 134, w, mouseX, mouseY)) {
                ServerData.ServerResourceMode[] modes = ServerData.ServerResourceMode.values();
                data.setResourceMode(modes[(data.getResourceMode().ordinal() + 1) % modes.length]);
                click();
            }
        }

        @Override
        protected void keyTyped(char typed, int key) {
            if (key == Keyboard.KEY_ESCAPE) {
                answer(false);
            } else if (key == Keyboard.KEY_TAB) {
                boolean first = name.isFocused();
                name.setFocused(!first);
                address.setFocused(first);
            } else if (key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) {
                done();
            } else {
                name.textboxKeyTyped(typed, key);
                address.textboxKeyTyped(typed, key);
            }
        }

        @Override
        public void updateScreen() {
            name.updateCursorCounter();
            address.updateCursorCounter();
        }
    }

    /** Direct Connect, with a preview of the server once you stop typing its address. */
    public static final class Direct extends Base {
        private GuiTextField address;
        private ServerListEntryNormal preview;
        private String previewed = "";
        private long typedAt;

        Direct(GuiScreen parent, ServerData data) {
            super(parent, data);
        }

        @Override
        public void initGui() {
            super.initGui();
            address = field(0, 128, address == null ? mc.gameSettings.lastServer : address.getText());
            address.setFocused(true);
        }

        private boolean valid() {
            return address.getText().split(":")[0].trim().length() > 0;
        }

        private void updatePreview() {
            String text = address.getText().trim();
            if (text.equals(previewed) || System.currentTimeMillis() - typedAt < 600 || !(parent instanceof GuiMultiplayer)) {
                return;
            }
            previewed = text;
            preview = null;
            if (text.isEmpty()) {
                return;
            }
            try {
                Constructor<ServerListEntryNormal> c = ServerListEntryNormal.class.getDeclaredConstructor(GuiMultiplayer.class,
                        ServerData.class);
                c.setAccessible(true);
                preview = c.newInstance(parent, new ServerData("", text, false));
            } catch (ReflectiveOperationException | RuntimeException e) {
                System.out.println("[corvid] server preview off: " + e);
            }
        }

        @Override
        public void drawScreen(int mouseX, int mouseY, float partialTicks) {
            drawDefaultBackground();
            updatePreview();
            header("Direct Connect", "Connect directly to a server", mouseX, mouseY);
            fontRendererObj.drawString("Server Preview", x, 55, 0xFFD0D0D8);
            if (Modules.theme.glass()) {
                Modules.theme.glassTinted(x, 66, x + w, 106, 0x90101014);
            } else if (!Modules.theme.clean(x, 66, x + w, 106, 0)) {
                Render.box(x, 66, x + w, 106, 0x70000000, 0x70000000, true);
                Render.outline(x, 66, x + w, 106, 0x50FFFFFF, true);
            }
            if (preview != null) {
                GlStateManager.color(1, 1, 1, 1);
                preview.drawEntry(0, x + 3, 68, w - 4, 36, -1, -1, false);
            } else {
                drawCenteredString(fontRendererObj, address.getText().trim().isEmpty() ? "Type an address" : "...",
                        x + w / 2, 82, 0xFF808088);
            }
            box("Server Address", 128, address);
            int bw = Math.min(150, w / 2 - 10), y = 160;
            button(x + w / 4 - bw / 2, y, bw, "Cancel", false, true, mouseX, mouseY);
            button(x + w * 3 / 4 - bw / 2, y, bw, "Join Server", true, valid(), mouseX, mouseY);
        }

        private void join() {
            if (valid()) {
                data.serverIP = address.getText().trim();
                answer(true);
            }
        }

        @Override
        protected void mouseClicked(int mouseX, int mouseY, int button) {
            address.mouseClicked(mouseX, mouseY, button);
            int bw = Math.min(150, w / 2 - 10);
            if (close(mouseX, mouseY) || inside(x + w / 4 - bw / 2, 160, bw, mouseX, mouseY)) {
                answer(false);
            } else if (inside(x + w * 3 / 4 - bw / 2, 160, bw, mouseX, mouseY)) {
                join();
            }
        }

        @Override
        protected void keyTyped(char typed, int key) {
            if (key == Keyboard.KEY_ESCAPE) {
                answer(false);
            } else if (key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) {
                join();
            } else if (address.textboxKeyTyped(typed, key)) {
                typedAt = System.currentTimeMillis();
            }
        }

        @Override
        public void updateScreen() {
            address.updateCursorCounter();
        }

        @Override
        public void onGuiClosed() {
            super.onGuiClosed();
            mc.gameSettings.lastServer = address.getText();
            mc.gameSettings.saveOptions();
        }
    }
}
