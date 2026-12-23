package corvid.theme;

import corvid.HudCache;
import corvid.Modules;
import corvid.Render;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;

/**
 * A menu or an inventory closed back to the game shrinks and fades instead of vanishing. The game has the mouse and the keys
 * at once as always: only a picture of the screen, taken as it closes, plays out over it.
 */
public final class Closing {
    private static final HudCache.Picture PICTURE = new HudCache.Picture();
    private static long closedAt;
    private static boolean dimmed, blurred, failed;
    /** While the picture is taken: the dimming and blur behind the screen stay out of it. */
    private static boolean taking;

    private Closing() {
    }

    /** GuiOpenEvent, with the screen shown until now and the one that comes (null: the game). */
    public static void screen(GuiScreen from, GuiScreen to) {
        if (to != null) {
            closedAt = 0;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (to != null || from == null || mc.theWorld == null || mc.thePlayer == null || failed || !Modules.animations.closing.on()
                || !Modules.theme.menuAnimations.on() || !OpenGlHelper.framebufferSupported || !plays(from)) {
            return;
        }
        ScaledResolution res = new ScaledResolution(mc);
        int mouseX = org.lwjgl.input.Mouse.getX() * res.getScaledWidth() / mc.displayWidth;
        int mouseY = res.getScaledHeight() - org.lwjgl.input.Mouse.getY() * res.getScaledHeight() / mc.displayHeight - 1;
        dimmed = false;
        blurred = Modules.menuBlur.enabled() || Menus.ownBackground(from);
        taking = true;
        try {
            PICTURE.resize(mc.displayWidth, mc.displayHeight);
            PICTURE.fill(() -> {
                mc.entityRenderer.setupOverlayRendering();
                GlStateManager.enableDepth();
                net.minecraftforge.client.ForgeHooksClient.drawScreen(from, mouseX, mouseY, 1);
            });
            closedAt = System.currentTimeMillis();
        } catch (RuntimeException | LinkageError e) {
            failed = true;
            System.out.println("[corvid] closing animation off: " + e);
        } finally {
            taking = false;
        }
    }

    /** Chat stays where it is, Corvid's own menus play their closing themselves, and these fill the whole screen. */
    private static boolean plays(GuiScreen screen) {
        return !(screen instanceof net.minecraft.client.gui.GuiChat || screen instanceof net.minecraft.client.gui.GuiGameOver
                || screen instanceof net.minecraft.client.gui.GuiDownloadTerrain || screen.getClass().getName().startsWith("corvid.gui."));
    }

    /** GuiScreen.drawWorldBackground: true while the picture is taken, `dims` if this screen darkens the game. */
    public static boolean background(boolean dims) {
        dimmed |= taking && dims;
        return taking;
    }

    /** After everything else of a frame. */
    public static void draw() {
        if (closedAt == 0) {
            return;
        }
        // Slow to start: with Corvid's usual curve, quick to start, all but a trace was gone in 60 ms and nothing was seen.
        float t = (System.currentTimeMillis() - closedAt) * (float) Modules.theme.menuSpeed.get() / 280, gone = t * t * (3 - 2 * t);
        if (t >= 1) {
            closedAt = 0;
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        mc.entityRenderer.setupOverlayRendering();
        ScaledResolution res = new ScaledResolution(mc);
        if (blurred) {
            Frost.menu(res.getScaledWidth(), res.getScaledHeight(), 1 - gone);
        }
        if (dimmed) {
            Render.gradient(0, 0, res.getScaledWidth(), res.getScaledHeight(), Render.alpha(0xC0101010, 1 - gone), Render.alpha(0xD0101010, 1 - gone));
        }
        PICTURE.draw(1 - 0.2f * gone, 1 - gone);
    }
}
