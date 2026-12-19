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
    /** How much bigger than Minecraft's size the title screen is drawn, as on Badlion: 1.25 from 300 GUI pixels high. */
    private static float scale = 1;
    private static final java.util.Map<GuiButton, Float> BIG = new java.util.WeakHashMap<GuiButton, Float>();

    private TitleScreen() {
    }

    public static boolean on() {
        return Menus.art();
    }

    public static int u(int v) {
        return Math.round(v * scale);
    }

    /** How much bigger the title and multiplayer screens are: only with themed buttons, as Minecraft's picture is 20 high. */
    static float scale(int height) {
        return corvid.Modules.theme.styleButtons() ? Math.max(1, Math.min(1.25f, height / 240f)) : 1;
    }

    /** The scale an enlarged button is drawn at: its real size, so the mouse hits what is drawn. */
    public static float big(GuiButton b) {
        Float s = BIG.get(b);
        return s == null ? 1 : s;
    }

    public static void enlarge(GuiButton b) {
        BIG.put(b, scale);
    }

    private static int emblem(int height) {
        return Math.max(24, Math.min(u(64), height / 5));
    }

    /** The emblem, the wordmark and the line together. */
    private static int title(int height) {
        return emblem(height) + 4 + u(20) + 4 + u(9);
    }

    /** Where the first button goes: the middle, or lower when the title needs the room above. */
    private static int column(int height) {
        return Math.max(8 + title(height) + 12, height / 2 - 4);
    }

    public static void layout(GuiMainMenu menu, List<GuiButton> buttons) {
        // Bigger buttons only in the theme: Minecraft's button picture is 20 high.
        scale = scale(menu.height);
        int cx = menu.width / 2, y = column(menu.height), w = u(200), h = u(20), step = u(24), half = (w - u(4)) / 2;
        int left = cx - w / 2, right = left + w - half;
        for (GuiButton b : buttons) {
            switch (b.id) {
                case 1:
                    place(b, left, y, w, h);
                    break;
                case 2:
                    place(b, left, y + step, w, h);
                    break;
                case 6:
                    place(b, right, y + 2 * step, half, h);
                    break;
                case 5:
                case 14:
                    b.visible = false;
                    break;
                case 0:
                    place(b, left, y + 3 * step, half, h);
                    break;
                case 4:
                    place(b, right, y + 3 * step, half, h);
                    break;
                default:
                    break;
            }
        }
        GuiButton options = new GuiButton(OPTIONS, left, y + 2 * step, half, h, "Corvid Options");
        enlarge(options);
        buttons.add(options);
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

    /** GuiIngameMenu.drawScreen's "Game menu": the emblem and a big CORVID above Back to Game instead. */
    public static void pauseTitle(net.minecraft.client.gui.GuiIngameMenu menu, net.minecraft.client.gui.FontRenderer font,
            String text, int x, int y, int color) {
        if (!on()) {
            menu.drawCenteredString(font, text, x, y, color);
            return;
        }
        pauseTitles++;
        Minecraft mc = Minecraft.getMinecraft();
        // As on the title screen: the emblem centred over the wordmark.
        int e = 40, h = 24, w = h * 274 / 44, cx = menu.width / 2;
        int top = Math.max(2, menu.height / 4 + 8 + pauseShift(menu.height) - 14 - h - e);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.color(1, 1, 1, 1);
        mc.getTextureManager().bindTexture(Tint.of(EMBLEM));
        smooth();
        Gui.drawModalRectWithCustomSizedTexture(cx - e / 2, top, 0, 0, e, e, e, e);
        int wx = cx - w / 2, wy = top + e + 2;
        mc.getTextureManager().bindTexture(Tint.of(LOGO));
        smooth();
        int half = w * 155 / 274;
        Gui.drawScaledCustomSizeModalRect(wx, wy, 0, 0, 155, 44, half, h, 256, 256);
        Gui.drawScaledCustomSizeModalRect(wx + half, wy, 0, 45, 119, 44, w - half, h, 256, 256);
    }

    private static void place(GuiButton b, int x, int y, int w) {
        b.xPosition = x;
        b.yPosition = y;
        try {
            if (width == null) {
                width = field("field_146120_f", "width");
            }
            width.setInt(b, w);
        } catch (ReflectiveOperationException e) {
            System.out.println("[corvid] title screen button left its width: " + e);
        }
    }

    static void place(GuiButton b, int x, int y, int w, int h, float s) {
        place(b, x, y, w);
        BIG.put(b, s);
        setHeight(b, h);
    }

    private static void place(GuiButton b, int x, int y, int w, int h) {
        place(b, x, y, w, h, scale);
    }

    private static void setHeight(GuiButton b, int h) {
        try {
            if (height == null) {
                height = field("field_146121_g", "height");
            }
            height.setInt(b, h);
        } catch (ReflectiveOperationException e) {
            System.out.println("[corvid] title screen button left its height: " + e);
        }
    }

    private static java.lang.reflect.Field field(String srg, String name) throws NoSuchFieldException {
        java.lang.reflect.Field f;
        try {
            f = GuiButton.class.getDeclaredField(srg);
        } catch (NoSuchFieldException e) {
            f = GuiButton.class.getDeclaredField(name);
        }
        f.setAccessible(true);
        return f;
    }

    /** GuiButton.width and height are protected. */
    private static java.lang.reflect.Field width, height;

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
        int h = u(20), w = h * 274 / 44;
        mc.getTextureManager().bindTexture(Tint.of(LOGO));
        smooth();
        int half = w * 155 / 274;
        Gui.drawScaledCustomSizeModalRect(cx - w / 2, y, 0, 0, 155, 44, half, h, 256, 256);
        Gui.drawScaledCustomSizeModalRect(cx - w / 2 + half, y, 0, 45, 119, 44, w - half, h, 256, 256);
        y += h + 4;
        GlStateManager.color(1, 1, 1, 1);
        String line = Menus.splash == null ? "Fair-play PvP for Minecraft 1.8.9" : Menus.splash;
        int alpha = Math.max(5, Math.round(in * 255));
        GlStateManager.pushMatrix();
        GlStateManager.translate(cx, y, 0);
        GlStateManager.scale(scale, scale, 1);
        mc.fontRendererObj.drawString(line, -mc.fontRendererObj.getStringWidth(line) / 2, 0, alpha << 24 | 0x9A9AA4);
        GlStateManager.popMatrix();
        float corner = scale * 1.2f;
        GlStateManager.pushMatrix();
        GlStateManager.translate(3, menu.height - 3 - 8 * corner, 0);
        GlStateManager.scale(corner, corner, 1);
        mc.fontRendererObj.drawStringWithShadow("Corvid Client 1.8.9", 0, 0, 0xFFFFFFFF);
        GlStateManager.popMatrix();
        GlStateManager.pushMatrix();
        GlStateManager.translate(menu.width - 6, 6, 0);
        GlStateManager.scale(scale, scale, 1);
        GlStateManager.translate(-(menu.width - 6), -6, 0);
        account(mc, menu.width);
        GlStateManager.popMatrix();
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
