package corvid.theme;

import java.util.List;

import org.lwjgl.opengl.GL11;

import corvid.Render;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ResourceLocation;

/**
 * The title screen's Corvid layout: the crow emblem, the CORVID wordmark and a line under it, Minecraft's own buttons
 * moved into one column (Singleplayer, Multiplayer, Corvid Options beside Mods, Options beside Quit), your account top
 * right and "Corvid Client 1.8.9" bottom left instead of the version lines and copyright. Buttons and text other mods
 * add keep their places. Minecraft's logo and splash are blanked (see Menus), so the panorama stays Minecraft's.
 */
public final class TitleScreen {
    public static final int OPTIONS = 0x6d1894, MODS = 0x6d1898, SERVERS = 0x6d1899;
    private static final ResourceLocation EMBLEM = new ResourceLocation("corvid", "textures/gui/emblem.png");
    private static final ResourceLocation LOGO = new ResourceLocation("corvid", "textures/gui/logo.png");
    public static int pauseTitles;
    private static ResourceLocation skin;
    private static String skinName;

    private TitleScreen() {
    }

    public static boolean on() {
        return Menus.art();
    }

    private static int emblem(int height) {
        return Math.max(24, Math.min(64, height / 5));
    }

    /** The emblem, the wordmark and the line together. */
    private static int title(int height) {
        return emblem(height) + 4 + 20 + 4 + 9;
    }

    /** Where the first button goes: the middle, or lower when the title needs the room above. */
    private static int column(int height) {
        return Math.max(8 + title(height) + 12, height / 2 - 4);
    }

    public static void layout(GuiMainMenu menu, List<GuiButton> buttons) {
        int cx = menu.width / 2, y = column(menu.height);
        for (GuiButton b : buttons) {
            switch (b.id) {
                case 1:
                    place(b, cx - 100, y, 200);
                    break;
                case 2:
                    place(b, cx - 100, y + 24, 200);
                    break;
                case 6:
                    place(b, cx + 2, y + 48, 98);
                    break;
                case 14:
                    b.visible = false;
                    break;
                case 0:
                    place(b, cx - 100, y + 72, 98);
                    break;
                case 4:
                    place(b, cx + 2, y + 72, 98);
                    break;
                case 5:
                    b.xPosition = cx - 124;
                    b.yPosition = y + 72;
                    break;
                default:
                    break;
            }
        }
        buttons.add(new GuiButton(OPTIONS, cx - 100, y + 48, 98, 20, "Corvid Options"));
    }

    /**
     * The pause menu's rows: Back to Game; Mods (the Right Shift menu); Server List and Open to LAN; MC Options and Corvid
     * Options; Save and Quit. Achievements, Statistics and Forge's Mod Options are hidden, not removed, for mods that look
     * for them; buttons other mods add keep their places.
     */
    public static void pauseLayout(GuiScreen menu, List<GuiButton> buttons) {
        int cx = menu.width / 2, y = menu.height / 4 + 8;
        for (GuiButton b : buttons) {
            switch (b.id) {
                case 4:
                    place(b, cx - 100, y, 200);
                    break;
                case 7:
                    place(b, cx + 2, y + 48, 98);
                    break;
                case 0:
                    place(b, cx - 100, y + 72, 98);
                    if ("Options...".equals(b.displayString)) {
                        b.displayString = "MC Options";
                    }
                    break;
                case 1:
                    place(b, cx - 100, y + 96, 200);
                    if ("Save and Quit to Title".equals(b.displayString)) {
                        b.displayString = "Save and Quit";
                    }
                    break;
                case 5:
                case 6:
                case 12:
                    b.visible = false;
                    break;
                default:
                    break;
            }
        }
        buttons.add(new GuiButton(MODS, cx - 100, y + 24, 200, 20, "Mods"));
        buttons.add(new GuiButton(SERVERS, cx - 100, y + 48, 98, 20, "Server List"));
        buttons.add(new GuiButton(OPTIONS, cx + 2, y + 72, 98, 20, "Corvid Options"));
    }

    /** How far the pause menu's buttons move down: Back to Game at 40 above the middle instead of a quarter down. */
    private static int pauseShift(int height) {
        return Math.max(0, height / 2 - 40 - (height / 4 + 8));
    }

    /** Moves every pause menu button down by pauseShift, other mods' too, except the ones in the corner (`corner` ids). */
    public static void pauseMove(int height, List<GuiButton> buttons, int... corner) {
        int dy = pauseShift(height);
        for (GuiButton b : buttons) {
            boolean keep = false;
            for (int id : corner) {
                keep |= b.id == id;
            }
            if (!keep) {
                b.yPosition += dy;
            }
        }
    }

    /** GuiIngameMenu.drawScreen's "Game menu": the emblem and CORVID CLIENT above Back to Game instead. */
    public static void pauseTitle(net.minecraft.client.gui.GuiIngameMenu menu, net.minecraft.client.gui.FontRenderer font,
            String text, int x, int y, int color) {
        if (!on()) {
            menu.drawCenteredString(font, text, x, y, color);
            return;
        }
        pauseTitles++;
        Minecraft mc = Minecraft.getMinecraft();
        // The wordmark's picture has clear space around the letters: about 0.4 of its height left, 0.9 right.
        int e = 38, h = 24, w = h * 274 / 44, padLeft = h * 2 / 5, padRight = h * 9 / 10;
        float scale = 2.5f;
        int client = Math.round(font.getStringWidth("CLIENT") * scale);
        int total = e + 2 - padLeft + w - padRight + 7 + client, left = menu.width / 2 - total / 2;
        int top = Math.max(2, menu.height / 4 + 8 + pauseShift(menu.height) - 4 - e);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.color(1, 1, 1, 1);
        mc.getTextureManager().bindTexture(Tint.of(EMBLEM));
        smooth();
        Gui.drawModalRectWithCustomSizedTexture(left, top, 0, 0, e, e, e, e);
        int wx = left + e + 2 - padLeft, wy = top + (e - h) / 2;
        mc.getTextureManager().bindTexture(Tint.of(LOGO));
        smooth();
        int half = w * 155 / 274;
        Gui.drawScaledCustomSizeModalRect(wx, wy, 0, 0, 155, 44, half, h, 256, 256);
        Gui.drawScaledCustomSizeModalRect(wx + half, wy, 0, 45, 119, 44, w - half, h, 256, 256);
        GlStateManager.pushMatrix();
        GlStateManager.translate(wx + w - padRight + 7, top + (e - 7 * scale) / 2f, 0);
        GlStateManager.scale(scale, scale, 1);
        font.drawStringWithShadow("CLIENT", 0, 0, 0xFFFFFFFF);
        GlStateManager.popMatrix();
    }

    private static void place(GuiButton b, int x, int y, int w) {
        b.xPosition = x;
        b.yPosition = y;
        try {
            if (width == null) {
                try {
                    width = GuiButton.class.getDeclaredField("field_146120_f");
                } catch (NoSuchFieldException e) {
                    width = GuiButton.class.getDeclaredField("width");
                }
                width.setAccessible(true);
            }
            width.setInt(b, w);
        } catch (ReflectiveOperationException e) {
            System.out.println("[corvid] title screen button left its width: " + e);
        }
    }

    /** GuiButton.width is protected. */
    private static java.lang.reflect.Field width;

    public static void draw(GuiMainMenu menu) {
        Minecraft mc = Minecraft.getMinecraft();
        int cx = menu.width / 2, e = emblem(menu.height), y = column(menu.height) - 12 - title(menu.height);
        // The emblem and wordmark rise and fade in, then the emblem floats gently.
        float in = corvid.feature.Animations.appearing("title", 600);
        y += Math.round((1 - in) * 14);
        float bob = in < 1 ? 0 : (float) Math.sin(System.currentTimeMillis() / 900.0) * 1.5f;
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.color(1, 1, 1, in);
        mc.getTextureManager().bindTexture(Tint.of(EMBLEM));
        smooth();
        GlStateManager.pushMatrix();
        GlStateManager.translate(0, bob, 0);
        Gui.drawModalRectWithCustomSizedTexture(cx - e / 2, y, 0, 0, e, e, e, e);
        GlStateManager.popMatrix();
        y += e + 4;
        int h = 20, w = h * 274 / 44;
        mc.getTextureManager().bindTexture(Tint.of(LOGO));
        smooth();
        int half = w * 155 / 274;
        Gui.drawScaledCustomSizeModalRect(cx - w / 2, y, 0, 0, 155, 44, half, h, 256, 256);
        Gui.drawScaledCustomSizeModalRect(cx - w / 2 + half, y, 0, 45, 119, 44, w - half, h, 256, 256);
        y += h + 4;
        GlStateManager.color(1, 1, 1, 1);
        String line = Menus.splash == null ? "Fair-play PvP for Minecraft 1.8.9" : Menus.splash;
        int alpha = Math.max(5, Math.round(in * 255));
        mc.fontRendererObj.drawString(line, cx - mc.fontRendererObj.getStringWidth(line) / 2, y, alpha << 24 | 0x9A9AA4);
        mc.fontRendererObj.drawStringWithShadow("Corvid Client 1.8.9", 2, menu.height - 10, 0xFFFFFFFF);
        account(mc, menu.width);
    }

    /**
     * GuiMainMenu.drawScreen's drawString calls: the version lines (Minecraft, MCP, Forge, the mod count) and the
     * copyright are left out with Corvid's title screen; any other text, such as a mod's notice, is drawn.
     */
    public static void text(GuiMainMenu menu, net.minecraft.client.gui.FontRenderer font, String text, int x, int y, int color) {
        if (on() && text != null && (text.startsWith("Copyright Mojang")
                || net.minecraftforge.fml.common.FMLCommonHandler.instance().getBrandings(true).contains(text))) {
            return;
        }
        menu.drawString(font, text, x, y, color);
    }

    /** Your head and name in a card, top right. */
    private static void account(Minecraft mc, int width) {
        String name = mc.getSession().getUsername();
        int w = 30 + mc.fontRendererObj.getStringWidth(name), x = width - w - 6, y = 6;
        if (corvid.Modules.theme.glass()) {
            corvid.Modules.theme.glassTinted(x, y, x + w, y + 20, 0xA0101014);
        } else {
            Render.box(x, y, x + w, y + 20, 0xA0101014, 0xA0101014, true);
            Render.outline(x, y, x + w, y + 20, 0x40FFFFFF, true);
        }
        if (!name.equals(skinName)) {
            skinName = name;
            skin = null;
        }
        if (skin == null) {
            skin = corvid.feature.SkullProfiles.skin(name);
        }
        GlStateManager.color(1, 1, 1, 1);
        mc.getTextureManager().bindTexture(skin != null ? skin
                : net.minecraft.client.resources.DefaultPlayerSkin.getDefaultSkin(net.minecraft.entity.player.EntityPlayer.getOfflineUUID(name)));
        Gui.drawScaledCustomSizeModalRect(x + 3, y + 3, 8, 8, 8, 8, 14, 14, 64, 64);
        Gui.drawScaledCustomSizeModalRect(x + 3, y + 3, 40, 8, 8, 8, 14, 14, 64, 64);
        mc.fontRendererObj.drawStringWithShadow(name, x + 22, y + 6, 0xFFFFFFFF);
    }

    private static void smooth() {
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
    }
}
