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

    private static boolean containerGlass() {
        return corvid.Modules.theme.glassInventories() && corvid.Modules.theme.menuArt();
    }

    /** The grey of a container's labels; light on glass, or when the resource pack's containers are dark. */
    public static int label(int color) {
        return containerGlass() || darkPack() ? 0xE6E6EE : color;
    }

    private static Boolean darkPack;

    /** Cleared when resource packs change. */
    public static void packChanged() {
        darkPack = null;
    }

    /** The resource pack's inventory picture, as seen over the game's dimmed world: dark enough that grey text is lost on it. */
    private static boolean darkPack() {
        if (darkPack == null) {
            darkPack = false;
            try (java.io.InputStream in = Minecraft.getMinecraft().getResourceManager()
                    .getResource(new ResourceLocation("textures/gui/container/inventory.png")).getInputStream()) {
                java.awt.image.BufferedImage im = javax.imageio.ImageIO.read(in);
                int w = im.getWidth() * 176 / 256, h = im.getHeight() * 166 / 256;
                double sum = 0;
                for (int y = 0; y < h; y++) {
                    for (int x = 0; x < w; x++) {
                        int c = im.getRGB(x, y);
                        double a = (c >>> 24) / 255.0;
                        sum += a * ((c >> 16 & 255) + (c >> 8 & 255) + (c & 255)) / 3 + (1 - a) * 20;
                    }
                }
                darkPack = sum / (w * h) < 90;
            } catch (java.io.IOException | RuntimeException e) {
                System.out.println("[corvid] inventory picture: " + e);
            }
        }
        return darkPack;
    }

    private static java.lang.reflect.Field guiLeft, guiTop, slots;

    /**
     * One part of a chest's or the inventory's picture (Gui.drawTexturedModalRect): in Liquid Glass, a glass pane with
     * a dark frame under each slot inside it; the inventory's player gets a dark well and its crafting an arrow.
     */
    public static void containerPart(net.minecraft.client.gui.Gui gui, int x, int y, int u, int v, int w, int h) {
        if (!containerGlass() || !(gui instanceof net.minecraft.client.gui.inventory.GuiContainer)) {
            gui.drawTexturedModalRect(x, y, u, v, w, h);
            return;
        }
        try {
            Class<?> c = net.minecraft.client.gui.inventory.GuiContainer.class;
            if (slots == null) {
                guiLeft = field(c, "field_147003_i", "guiLeft");
                guiTop = field(c, "field_147009_r", "guiTop");
                slots = field(c, "field_147002_h", "inventorySlots");
            }
            int left = guiLeft.getInt(gui), top = guiTop.getInt(gui);
            corvid.Modules.theme.glass(x, y, x + w, y + h, 0);
            net.minecraft.inventory.Container container = (net.minecraft.inventory.Container) slots.get(gui);
            for (Object o : container.inventorySlots) {
                net.minecraft.inventory.Slot slot = (net.minecraft.inventory.Slot) o;
                int sx = left + slot.xDisplayPosition, sy = top + slot.yDisplayPosition;
                if (sx >= x && sy >= y && sx + 16 <= x + w && sy + 16 <= y + h) {
                    corvid.Render.box(sx, sy, sx + 16, sy + 16, 0x70000000, 0x50000000, true);
                    corvid.Render.rect(sx + 2, sy + 16, sx + 14, sy + 17, 0x40FFFFFF);
                }
            }
            if (gui instanceof net.minecraft.client.gui.inventory.GuiInventory) {
                corvid.Render.box(left + 26, top + 8, left + 75, top + 78, 0x80000000, 0x60000000, true);
                int ax = left + 135, ay = top + 36;
                corvid.Render.rect(ax, ay - 1, ax + 12, ay + 1, 0xC0FFFFFF);
                for (int i = 0; i < 4; i++) {
                    corvid.Render.rect(ax + 10 + i, ay - 4 + i, ax + 11 + i, ay + 4 - i, 0xC0FFFFFF);
                }
            }
            net.minecraft.client.renderer.GlStateManager.color(1, 1, 1, 1);
            net.minecraft.client.renderer.GlStateManager.enableTexture2D();
        } catch (ReflectiveOperationException | RuntimeException e) {
            gui.drawTexturedModalRect(x, y, u, v, w, h);
        }
    }

    /** GuiSlot.overlayBackground (the dirt above and below a list): a dark glass bar in Liquid Glass. */
    public static boolean slotBand(int y1, int y2) {
        clipped(false);
        boolean sky = panoramaShown();
        if (!sky && (!corvid.Modules.theme.glassInventories() || !corvid.Modules.theme.menuArt())) {
            return false;
        }
        int w = new net.minecraft.client.gui.ScaledResolution(net.minecraft.client.Minecraft.getMinecraft()).getScaledWidth();
        corvid.Render.rect(0, y1, w, y2, sky ? 0x50101014 : 0x90101014);
        // The rim where the bar meets the list: lit on top of the bottom bar, a faint line under the top one.
        corvid.Render.rect(0, y1 == 0 ? y2 - 1 : y1, w, y1 == 0 ? y2 : y1 + 1, y1 == 0 ? 0x30FFFFFF : 0x70FFFFFF);
        return true;
    }

    private static java.lang.reflect.Field slotTop, slotBottom;

    /** GuiSlot.drawContainerBackground (the dirt behind a list): a light dimming in Liquid Glass, so the menu shows through. */
    public static boolean slotBack(Object slot) {
        boolean sky = panoramaShown();
        if (!sky && (!corvid.Modules.theme.glassInventories() || !corvid.Modules.theme.menuArt())) {
            return false;
        }
        try {
            if (slotTop == null) {
                slotTop = field(net.minecraft.client.gui.GuiSlot.class, "field_148153_b", "top");
                slotBottom = field(net.minecraft.client.gui.GuiSlot.class, "field_148154_c", "bottom");
            }
            if (sky) {
                // The bars above and below are see-through here, so rows past the list's edges are cut off instead of covered.
                Minecraft mc = Minecraft.getMinecraft();
                int scale = new net.minecraft.client.gui.ScaledResolution(mc).getScaleFactor(), top = slotTop.getInt(slot), bottom = slotBottom.getInt(slot);
                org.lwjgl.opengl.GL11.glScissor(0, mc.displayHeight - bottom * scale, mc.displayWidth, (bottom - top) * scale);
                clipped(true);
                return true;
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
        Tint.windowIcon();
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

    public static ResourceLocation tile(ResourceLocation minecraft) {
        return on() ? TILE : minecraft;
    }

    /** Self-test: what the last menu background was ("clear", "panorama"). */
    public static String lastBackground = "";

    /**
     * Out of a world every menu has the title screen's panorama. In a world: pause menu, Options and its plain pages
     * leave the game showing as it is (no dark layer); Language, Controls and Resource Packs (lists) have the panorama.
     * True when handled here.
     */
    public static boolean screenBackground(GuiScreen screen) {
        if (!ready || screen == null) {
            return false;
        }
        String name = screen.getClass().getName();
        if (Minecraft.getMinecraft().theWorld == null || screen instanceof net.minecraft.client.gui.GuiLanguage
                || screen instanceof net.minecraft.client.gui.GuiControls || screen instanceof net.minecraft.client.gui.GuiScreenResourcePacks) {
            return !skyFailed && panorama(screen);
        }
        boolean clear = screen instanceof net.minecraft.client.gui.GuiIngameMenu || screen instanceof net.minecraft.client.gui.GuiOptions
                || screen instanceof net.minecraft.client.gui.GuiCustomizeSkin || screen instanceof net.minecraft.client.gui.GuiScreenOptionsSounds
                || screen instanceof net.minecraft.client.gui.GuiVideoSettings || screen instanceof net.minecraft.client.gui.ScreenChatOptions
                || name.startsWith("net.optifine.gui.Gui") && name.endsWith("SettingsOF");
        if (clear && Minecraft.getMinecraft().theWorld != null) {
            Frost.menu(screen.width, screen.height);
            lastBackground = "clear";
            return true;
        }
        return false;
    }

    /** Lists over the panorama (Language, Controls, Resource Packs) leave it showing: no dimming behind them, light bars. */
    private static boolean panoramaShown() {
        Minecraft mc = Minecraft.getMinecraft();
        GuiScreen s = mc.currentScreen;
        return ready && !skyFailed && s != null && (mc.theWorld == null || s instanceof net.minecraft.client.gui.GuiLanguage
                || s instanceof net.minecraft.client.gui.GuiControls || s instanceof net.minecraft.client.gui.GuiScreenResourcePacks);
    }

    private static boolean clipping;

    private static void clipped(boolean on) {
        if (on) {
            org.lwjgl.opengl.GL11.glEnable(org.lwjgl.opengl.GL11.GL_SCISSOR_TEST);
        } else if (clipping) {
            org.lwjgl.opengl.GL11.glDisable(org.lwjgl.opengl.GL11.GL_SCISSOR_TEST);
        }
        clipping = on;
    }

    private static net.minecraft.client.gui.GuiMainMenu sky;
    private static boolean skyFailed;
    private static final long skyStart = System.currentTimeMillis();
    /** Self-test: the panorama's last time, in ticks. */
    public static float skyTime;
    private static java.lang.invoke.MethodHandle skybox;
    private static java.lang.reflect.Field skyTimer;

    /**
     * The title screen's panorama on the clock the other menus use: its own timer started at 0 with every new title
     * screen, so the panorama jumped each time a menu opened or closed. timer + partial tick is what it turns by.
     */
    public static void sameSky(net.minecraft.client.gui.GuiMainMenu menu, float partialTicks) {
        if (titleTimerFailed) {
            return;
        }
        try {
            if (titleTimer == null) {
                titleTimer = field(net.minecraft.client.gui.GuiMainMenu.class, "field_73979_m", "panoramaTimer");
            }
            float now = (System.currentTimeMillis() - skyStart) / 50f;
            titleTimer.setInt(menu, Math.round(now - partialTicks));
            skyTime = now;
        } catch (ReflectiveOperationException | RuntimeException e) {
            titleTimerFailed = true;
            System.out.println("[corvid] title panorama clock: " + e);
        }
    }

    private static java.lang.reflect.Field titleTimer;
    private static java.lang.reflect.Method cube, blur;
    private static ResourceLocation skyPicture;
    private static net.minecraft.client.shader.Framebuffer skyBuffer;
    private static Boolean titleBare;

    /**
     * GuiMainMenu.renderSkybox, drawn and blurred in a buffer of its own cleared to black each time: Minecraft's draws in
     * the corner of the window's buffer over what earlier frames left there, so the title screen's came out lighter than
     * the menus' and the picture changed when a menu opened.
     */
    private static void ownSkybox(Minecraft mc, int width, int height, float partialTicks) throws ReflectiveOperationException {
        if (skyBuffer == null) {
            skyBuffer = new net.minecraft.client.shader.Framebuffer(256, 256, false);
            skyBuffer.setFramebufferColor(0, 0, 0, 1);
        }
        skyBuffer.framebufferClear();
        skyBuffer.bindFramebuffer(true);
        cube.invoke(sky, 0, 0, partialTicks);
        for (int i = 0; i < 7; i++) {
            blur.invoke(sky, partialTicks);
        }
        mc.getFramebuffer().bindFramebuffer(true);
        float f = width > height ? 120f / width : 120f / height, v = height * f / 256f, u = width * f / 256f;
        mc.getTextureManager().bindTexture(skyPicture);
        GlStateManager.disableBlend();
        GlStateManager.enableTexture2D();
        GlStateManager.color(1, 1, 1, 1);
        Tessellator t = Tessellator.getInstance();
        WorldRenderer w = t.getWorldRenderer();
        w.begin(7, DefaultVertexFormats.POSITION_TEX);
        w.pos(0, height, 0).tex(0.5f - v, 0.5f + u).endVertex();
        w.pos(width, height, 0).tex(0.5f - v, 0.5f - u).endVertex();
        w.pos(width, 0, 0).tex(0.5f + v, 0.5f - u).endVertex();
        w.pos(0, 0, 0).tex(0.5f + v, 0.5f + u).endVertex();
        t.draw();
        GlStateManager.enableBlend();
    }

    /** NineFix's No Panorama Overlay: the title screen's dark shade is taken away (its white one is Corvid's wash either way). */
    private static boolean titleBare() {
        if (titleBare == null) {
            try {
                java.lang.reflect.Field f = Class.forName("ninefix.Config").getDeclaredField("NO_PANORAMA_OVERLAY");
                f.setAccessible(true);
                titleBare = f.getBoolean(null);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                titleBare = false;
            }
        }
        return titleBare;
    }

    /** GuiMainMenu.drawScreen's renderSkybox: the menus' panorama, so the title screen's looks and turns the same. */
    public static void titleSky(net.minecraft.client.gui.GuiMainMenu menu, int mouseX, int mouseY, float partialTicks) {
        if (skyFailed || !panorama(menu, false)) {
            try {
                method(net.minecraft.client.gui.GuiMainMenu.class, float.class, "func_73971_c", "renderSkybox", int.class, int.class)
                        .invoke(menu, mouseX, mouseY, partialTicks);
            } catch (ReflectiveOperationException | RuntimeException e) {
                System.out.println("[corvid] title panorama: " + e);
            }
        }
    }

    /** A declared method by its SRG or MCP name; extra are the parameters before the last. */
    private static java.lang.reflect.Method method(Class<?> c, Class<?> last, String srg, String mcp, Class<?>... extra) throws NoSuchMethodException {
        Class<?>[] params = java.util.Arrays.copyOf(extra, extra.length + 1);
        params[extra.length] = last;
        for (String n : new String[] {srg, mcp}) {
            try {
                java.lang.reflect.Method m = c.getDeclaredMethod(n, params);
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException e) {
                continue;
            }
        }
        throw new NoSuchMethodException(mcp);
    }
    private static boolean titleTimerFailed;

    /** The title screen's own panorama code, on a title screen that is never opened (its menu, Realms check and buttons never made). */
    private static boolean panorama(GuiScreen screen) {
        return panorama(screen, true);
    }

    /** shades: the white and dark shades over it; the title screen draws its own after its panorama. */
    private static boolean panorama(GuiScreen screen, boolean shades) {
        clipped(false);
        try {
            Minecraft mc = Minecraft.getMinecraft();
            if (sky == null) {
                Class<?> c = net.minecraft.client.gui.GuiMainMenu.class;
                java.lang.reflect.Method m = null;
                for (String n : new String[] {"func_73971_c", "renderSkybox"}) {
                    try {
                        m = c.getDeclaredMethod(n, int.class, int.class, float.class);
                    } catch (NoSuchMethodException e) {
                        continue;
                    }
                }
                if (m == null) {
                    throw new NoSuchMethodException("renderSkybox");
                }
                m.setAccessible(true);
                net.minecraft.client.gui.GuiMainMenu menu = new net.minecraft.client.gui.GuiMainMenu();
                net.minecraft.client.renderer.texture.DynamicTexture viewport = new net.minecraft.client.renderer.texture.DynamicTexture(256, 256);
                field(c, "field_73977_n", "viewportTexture").set(menu, viewport);
                field(c, "field_110351_G", "backgroundTexture").set(menu, mc.getTextureManager().getDynamicTextureLocation("background", viewport));
                skyTimer = field(c, "field_73979_m", "panoramaTimer");
                skybox = java.lang.invoke.MethodHandles.lookup().unreflect(m);
                cube = method(c, float.class, "func_73970_b", "drawPanorama", int.class, int.class);
                blur = method(c, float.class, "func_73968_a", "rotateAndBlur");
                skyPicture = (ResourceLocation) field(c, "field_110351_G", "backgroundTexture").get(menu);
                field(GuiScreen.class, "field_146297_k", "mc").set(menu, mc);
                sky = menu;
            }
            sky.width = screen.width;
            sky.height = screen.height;
            // Ticks since the first panorama, not since 1970: the panorama turns by timer + partial tick as a float, which
            // only moves every few seconds at hundreds of millions.
            long ms = System.currentTimeMillis() - skyStart;
            skyTimer.setInt(sky, (int) (ms / 50));
            skyTime = ms / 50f;
            GlStateManager.disableAlpha();
            if (net.minecraft.client.renderer.OpenGlHelper.isFramebufferEnabled()) {
                ownSkybox(mc, screen.width, screen.height, (ms % 50) / 50f);
            } else {
                skybox.invoke(sky, 0, 0, (ms % 50) / 50f);
            }
            GlStateManager.enableAlpha();
            if (shades) {
                // As GuiMainMenu.drawScreen draws them over its panorama, where NineFix may take the dark one away.
                Render.gradient(0, 0, screen.width, screen.height, wash(0x80FFFFFF), 0x00FFFFFF);
                if (!titleBare()) {
                    Render.gradient(0, 0, screen.width, screen.height, 0, 0x80000000);
                }
            }
            lastBackground = "panorama";
            return true;
        } catch (Throwable e) {
            skyFailed = true;
            System.out.println("[corvid] menu panorama off: " + e);
            return false;
        }
    }

    /** GuiScreen.drawBackground: true when drawn here, instead of dirt. */
    public static boolean background(GuiScreen screen, int tint) {
        if (!on()) {
            return false;
        }
        if (screenBackground(screen)) {
            return true;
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
    /**
     * GuiConnecting's first step: a server joined from the in-game Server List leaves the world the way Save and Quit and
     * Disconnect do (GuiConnecting itself only unloads it), so the old server or the integrated one is told and closed.
     */
    public static int worldsLeft;

    /** At start, once the theme is read: the panorama and background picture recoloured ahead. */
    public static void warmArt() {
        ResourceLocation[] all = java.util.Arrays.copyOf(PANORAMA, PANORAMA.length + 1);
        all[PANORAMA.length] = BACKGROUND;
        Tint.warm(all);
    }

    public static void leaveWorld() {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
        if (mc.theWorld != null) {
            worldsLeft++;
            mc.theWorld.sendQuittingDisconnectingPacket();
        }
    }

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
    /** Self-test: the lines Video Settings no longer draws. */
    public static final java.util.Set<String> versionLines = new java.util.LinkedHashSet<String>();

    /** GuiVideoSettings.drawScreen's drawString: not drawn. */
    public static void versionLine(net.minecraft.client.gui.Gui gui, net.minecraft.client.gui.FontRenderer font, String text, int x, int y, int color) {
        if (versionLines.size() < 8) {
            versionLines.add(text);
        }
    }
}
