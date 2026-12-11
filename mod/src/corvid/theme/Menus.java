package corvid.theme;

import corvid.Modules;
import corvid.Render;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.ResourceLocation;

/**
 * Corvid's menus, called from Minecraft's code (see corvid.core.ScreenTransformer): the main menu's panorama and logo,
 * the background of menus outside a world, and the lists' background, instead of dirt. Off with the theme (or its
 * menus option), and before the mod has started, Minecraft's own art is used.
 */
public final class Menus {
    private static final ResourceLocation[] PANORAMA = new ResourceLocation[6];
    private static final ResourceLocation LOGO = new ResourceLocation("corvid", "textures/gui/logo.png");
    private static final ResourceLocation BACKGROUND = new ResourceLocation("corvid", "textures/gui/background.png");
    private static final ResourceLocation TILE = new ResourceLocation("corvid", "textures/gui/tile.png");
    /** Set once the mod has started; before that, nothing here touches the modules. */
    public static volatile boolean ready;
    private static boolean failed;

    static {
        for (int i = 0; i < 6; i++) {
            PANORAMA[i] = new ResourceLocation("corvid", "textures/gui/panorama_" + i + ".png");
        }
    }

    private Menus() {
    }

    private static boolean on() {
        try {
            return ready && !failed && Modules.theme.menuArt();
        } catch (RuntimeException | LinkageError e) {
            failed = true;
            return false;
        }
    }

    public static ResourceLocation[] panorama(ResourceLocation[] minecraft) {
        return on() ? PANORAMA : minecraft;
    }

    public static ResourceLocation logo(ResourceLocation minecraft) {
        return on() ? LOGO : minecraft;
    }

    /** The title screen's white wash over the panorama; Corvid's darker sky keeps its colour under a light shade. */
    public static int wash(int minecraft) {
        return on() ? 0x20000000 : minecraft;
    }

    /** Lists and other tiled backgrounds. */
    public static ResourceLocation tile(ResourceLocation minecraft) {
        return on() ? TILE : minecraft;
    }

    /** GuiScreen.drawBackground: true when drawn here, instead of dirt. */
    public static boolean background(GuiScreen screen, int tint) {
        if (!on()) {
            return false;
        }
        try {
            draw(screen.width, screen.height);
            return true;
        } catch (RuntimeException e) {
            failed = true;
            System.out.println("[corvid] menu background off: " + e);
            return false;
        }
    }

    /** The background picture covering the screen, slowly drifting, darkened towards the bottom. */
    static void draw(int width, int height) {
        Minecraft mc = Minecraft.getMinecraft();
        GlStateManager.disableLighting();
        GlStateManager.disableFog();
        GlStateManager.enableTexture2D();
        GlStateManager.color(1, 1, 1, 1);
        mc.getTextureManager().bindTexture(BACKGROUND);
        double aspect = 960.0 / 540.0;
        double w = Math.max(width, height * aspect) * 1.08, h = w / aspect;
        double t = System.currentTimeMillis() % 120000 / 120000.0 * Math.PI * 2;
        double x = (width - w) / 2 + Math.sin(t) * width * 0.03, y = (height - h) / 2 + Math.cos(t * 0.7) * height * 0.015;
        Tessellator tessellator = Tessellator.getInstance();
        WorldRenderer r = tessellator.getWorldRenderer();
        r.begin(7, DefaultVertexFormats.POSITION_TEX);
        r.pos(x, y + h, 0).tex(0, 1).endVertex();
        r.pos(x + w, y + h, 0).tex(1, 1).endVertex();
        r.pos(x + w, y, 0).tex(1, 0).endVertex();
        r.pos(x, y, 0).tex(0, 0).endVertex();
        tessellator.draw();
        Render.gradient(0, 0, width, height, 0x30000000, 0xA0000000);
    }
}
