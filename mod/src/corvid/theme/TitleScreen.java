package corvid.theme;

import java.util.List;

import org.lwjgl.opengl.GL11;

import corvid.Render;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ResourceLocation;

/**
 * The title screen's Corvid layout: the crow emblem, the CORVID wordmark and a line under it, Minecraft's own buttons
 * moved into one column (Singleplayer, Multiplayer, Corvid Options beside Mods, Options beside Quit), a menu button
 * top left and your account top right. Buttons other mods add keep their places. Minecraft's logo and splash are
 * blanked (see Menus), so the panorama and everything else stay Minecraft's.
 */
public final class TitleScreen {
    public static final int MENU = 0x6d1893, OPTIONS = 0x6d1894;
    private static final ResourceLocation EMBLEM = new ResourceLocation("corvid", "textures/gui/emblem.png");
    private static final ResourceLocation LOGO = new ResourceLocation("corvid", "textures/gui/logo.png");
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

    /** Where the first button goes: under the emblem, the wordmark and the line, or the middle when there is room. */
    private static int column(int height) {
        int e = emblem(height);
        return Math.max(10 + e + 4 + 22 + 16, height / 2 - 12);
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
        buttons.add(new GuiButton(MENU, 6, 6, 20, 20, ""));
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
        int cx = menu.width / 2, e = emblem(menu.height), y = 10;
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.color(1, 1, 1, 1);
        mc.getTextureManager().bindTexture(EMBLEM);
        smooth();
        Gui.drawModalRectWithCustomSizedTexture(cx - e / 2, y, 0, 0, e, e, e, e);
        y += e + 4;
        int h = 20, w = h * 274 / 44;
        mc.getTextureManager().bindTexture(LOGO);
        smooth();
        int half = w * 155 / 274;
        Gui.drawScaledCustomSizeModalRect(cx - w / 2, y, 0, 0, 155, 44, half, h, 256, 256);
        Gui.drawScaledCustomSizeModalRect(cx - w / 2 + half, y, 0, 45, 119, 44, w - half, h, 256, 256);
        y += h + 4;
        String line = Menus.splash == null ? "Fair-play PvP for Minecraft 1.8.9" : Menus.splash;
        mc.fontRendererObj.drawString(line, cx - mc.fontRendererObj.getStringWidth(line) / 2, y, 0xFF9A9AA4);
        for (int i = 0; i < 3; i++) {
            Gui.drawRect(11, 11 + i * 4, 21, 12 + i * 4, 0xFFFFFFFF);
        }
        account(mc, menu.width);
    }

    /** Your head and name in a card, top right. */
    private static void account(Minecraft mc, int width) {
        String name = mc.getSession().getUsername();
        int w = 30 + mc.fontRendererObj.getStringWidth(name), x = width - w - 6, y = 6;
        Render.box(x, y, x + w, y + 20, 0xA0101014, 0xA0101014, true);
        Render.outline(x, y, x + w, y + 20, 0x40FFFFFF, true);
        if (!name.equals(skinName)) {
            skinName = name;
            skin = AbstractClientPlayer.getLocationSkin(name);
            AbstractClientPlayer.getDownloadImageSkin(skin, name);
        }
        GlStateManager.color(1, 1, 1, 1);
        mc.getTextureManager().bindTexture(skin);
        Gui.drawScaledCustomSizeModalRect(x + 3, y + 3, 8, 8, 8, 8, 14, 14, 64, 64);
        Gui.drawScaledCustomSizeModalRect(x + 3, y + 3, 40, 8, 8, 8, 14, 14, 64, 64);
        mc.fontRendererObj.drawStringWithShadow(name, x + 22, y + 6, 0xFFFFFFFF);
    }

    private static void smooth() {
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
    }
}
