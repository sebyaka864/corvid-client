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
    private static final ResourceLocation BACKGROUND = new ResourceLocation("corvid", "textures/gui/background.png");
    private static final ResourceLocation BLANK = new ResourceLocation("corvid", "textures/gui/blank.png");
    private static final ResourceLocation TILE = new ResourceLocation("corvid", "textures/gui/tile.png");
    /** Set once the mod has started; before that, nothing here touches the modules. */
    public static volatile boolean ready;
    private static boolean failed;

    static {
        for (int i = 0; i < 6; i++) {
            PANORAMA[i] = new ResourceLocation("corvid", "textures/gui/panorama_" + i + ".png");
        }
    }

    private static final String[] SPLASHES = {
        "Caw!", "Built on modern189!", "Java 25 inside!", "Fair play only!", "Now with crows!", "No reach, just skill!",
        "Right Shift!", "Fly with the flock!", "Shadows and feathers!", "Sharp beak, clean hits!", "Block hits like 1.7!",
        "Seventy-odd modules!", "Ad-free, always!", "The red moon rises!", "Keep your combo!", "Nevermore lag!",
        "Feathers, not cheats!", "Watch the sky!", "Clever as a crow!", "One click, one hit!",
    };
    private static final java.util.Random RANDOM = new java.util.Random();
    private static Object splashed;
    /** This title screen's line under the wordmark (see TitleScreen); Minecraft's own splash is left empty. */
    public static String splash;

    private Menus() {
    }

    /** A Corvid splash under the logo, chosen once per title screen. */
    public static void splash(GuiScreen menu) {
        if (!on() || menu == splashed) {
            return;
        }
        splashed = menu;
        splash = SPLASHES[RANDOM.nextInt(SPLASHES.length)];
        for (String name : new String[] {"field_73975_c", "splashText"}) {
            try {
                java.lang.reflect.Field f = net.minecraft.client.gui.GuiMainMenu.class.getDeclaredField(name);
                f.setAccessible(true);
                f.set(menu, "");
                return;
            } catch (NoSuchFieldException e) {
                continue;
            } catch (IllegalAccessException e) {
                return;
            }
        }
    }

    /** GuiSlot.overlayBackground (the dirt above and below a list): a dark glass bar in Liquid Glass. */
    public static boolean slotBand(int y1, int y2) {
        if (!corvid.Modules.theme.glass() || !corvid.Modules.theme.menuArt()) {
            return false;
        }
        int w = new net.minecraft.client.gui.ScaledResolution(net.minecraft.client.Minecraft.getMinecraft()).getScaledWidth();
        corvid.Render.rect(0, y1, w, y2, 0x90101014);
        // The rim where the bar meets the list: lit on top of the bottom bar, a faint line under the top one.
        corvid.Render.rect(0, y1 == 0 ? y2 - 1 : y1, w, y1 == 0 ? y2 : y1 + 1, y1 == 0 ? 0x30FFFFFF : 0x70FFFFFF);
        return true;
    }

    private static java.lang.reflect.Field slotTop, slotBottom;

    /** GuiSlot.drawContainerBackground (the dirt behind a list): a light dimming in Liquid Glass, so the menu shows through. */
    public static boolean slotBack(Object slot) {
        if (!corvid.Modules.theme.glass() || !corvid.Modules.theme.menuArt()) {
            return false;
        }
        try {
            if (slotTop == null) {
                slotTop = field(net.minecraft.client.gui.GuiSlot.class, "field_148153_b", "top");
                slotBottom = field(net.minecraft.client.gui.GuiSlot.class, "field_148154_c", "bottom");
            }
            int w = new net.minecraft.client.gui.ScaledResolution(net.minecraft.client.Minecraft.getMinecraft()).getScaledWidth();
            corvid.Render.gradient(0, slotTop.getInt(slot), w, slotBottom.getInt(slot), 0x80000000, 0x98000000);
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }

    private static java.lang.reflect.Field field(Class<?> type, String srg, String name) throws NoSuchFieldException {
        java.lang.reflect.Field f;
        try {
            f = type.getDeclaredField(srg);
        } catch (NoSuchFieldException e) {
            f = type.getDeclaredField(name);
        }
        f.setAccessible(true);
        return f;
    }

    /** The startup picture (Minecraft.drawSplashScreen), already dark. */
    public static java.awt.image.BufferedImage splashImage(java.io.InputStream in) throws java.io.IOException {
        return javax.imageio.ImageIO.read(in);
    }

    /** The window's title and the crow icon (Tint.tick recolours it to the accent later). */
    public static void window() {
        org.lwjgl.opengl.Display.setTitle("Corvid Client 1.8.9");
        java.nio.ByteBuffer[] icons = Tint.icons(-1);
        if (icons.length > 0) {
            org.lwjgl.opengl.Display.setIcon(icons);
        }
    }

    private static boolean on() {
        try {
            return ready && !failed && Modules.theme.menuArt();
        } catch (RuntimeException | LinkageError e) {
            failed = true;
            return false;
        }
    }

    private static final ResourceLocation[] TINTED_PANORAMA = new ResourceLocation[6];

    public static ResourceLocation[] panorama(ResourceLocation[] minecraft) {
        if (!on()) {
            return minecraft;
        }
        for (int i = 0; i < 6; i++) {
            TINTED_PANORAMA[i] = Tint.of(PANORAMA[i]);
        }
        return TINTED_PANORAMA;
    }

    /** Minecraft's logo is blanked: TitleScreen draws Corvid's emblem and wordmark in its place. */
    public static ResourceLocation logo(ResourceLocation minecraft) {
        return on() ? BLANK : minecraft;
    }

    public static boolean art() {
        return on();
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

    /** LoadingScreenRenderer.setLoadingProgress, after its dirt: the background picture over it while a world loads. */
    public static void loading() {
        if (!on()) {
            return;
        }
        try {
            net.minecraft.client.gui.ScaledResolution r = new net.minecraft.client.gui.ScaledResolution(Minecraft.getMinecraft());
            draw(r.getScaledWidth(), r.getScaledHeight());
            GlStateManager.enableTexture2D();
        } catch (RuntimeException e) {
            failed = true;
            System.out.println("[corvid] loading background off: " + e);
        }
    }

    /** Button labels without Minecraft's trailing "...", with Corvid's menus. */
    public static void labels(java.util.List<net.minecraft.client.gui.GuiButton> buttons) {
        if (!on()) {
            return;
        }
        for (net.minecraft.client.gui.GuiButton b : buttons) {
            if (b.displayString != null && b.displayString.endsWith("...") && b.displayString.length() > 3) {
                b.displayString = b.displayString.substring(0, b.displayString.length() - 3);
            }
        }
    }

    /** The background picture covering the screen, slowly drifting, darkened towards the bottom. */
    static void draw(int width, int height) {
        Minecraft mc = Minecraft.getMinecraft();
        GlStateManager.disableLighting();
        GlStateManager.disableFog();
        GlStateManager.enableTexture2D();
        GlStateManager.color(1, 1, 1, 1);
        mc.getTextureManager().bindTexture(Tint.of(BACKGROUND));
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
