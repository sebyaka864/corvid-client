package corvid;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiIngame;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraftforge.client.GuiIngameForge;

/**
 * GUI Pre Render for the whole in-game overlay (hotbar, health, chat, scoreboard, tab list, F3 and Corvid's modules):
 * EntityRenderer's call to renderGameOverlay comes here and the overlay goes through HudCache's picture. Two parts
 * stay out of the picture and are drawn every frame: the vignette darkens what is under it and the crosshair inverts
 * it, which a picture cannot do.
 */
public final class HudOverlay {
    private static MethodHandle vignette, crosshair;
    private static Field crosshairSwitch;
    private static boolean failed;

    private HudOverlay() {
    }

    public static void render(GuiIngame gui, float partialTicks, double refreshRate) {
        final Minecraft mc = Minecraft.getMinecraft();
        if (failed || !(gui instanceof GuiIngameForge) || !ready()) {
            gui.renderGameOverlay(partialTicks);
            return;
        }
        mc.entityRenderer.setupOverlayRendering();
        final boolean fancy = mc.gameSettings.fancyGraphics;
        final boolean crosshairs;
        try {
            crosshairs = crosshairSwitch.getBoolean(null);
        } catch (IllegalAccessException e) {
            failed = true;
            gui.renderGameOverlay(partialTicks);
            return;
        }
        Runnable overlay = () -> {
            mc.gameSettings.fancyGraphics = false;
            try {
                crosshairSwitch.setBoolean(null, false);
                gui.renderGameOverlay(partialTicks);
                if (mc.currentScreen == null) {
                    corvid.Toasts.draw();
                }
            } catch (IllegalAccessException e) {
                failed = true;
            } finally {
                mc.gameSettings.fancyGraphics = fancy;
                try {
                    crosshairSwitch.setBoolean(null, crosshairs);
                } catch (IllegalAccessException e) {
                    failed = true;
                }
            }
        };
        Runnable under = () -> {
            if (fancy && mc.thePlayer != null) {
                // The vignette darkens through blending; vanilla turns it on just before.
                net.minecraft.client.renderer.GlStateManager.enableBlend();
                try {
                    vignette.invokeExact(gui, mc.thePlayer.getBrightness(partialTicks), new ScaledResolution(mc));
                } catch (Throwable e) {
                    failed = true;
                }
            }
        };
        if (!HudCache.draw(overlay, refreshRate, under)) {
            gui.renderGameOverlay(partialTicks);
            return;
        }
        cachedFrame = corvid.Events.renderFrames;
        if (crosshairs) {
            ScaledResolution res = new ScaledResolution(mc);
            try {
                crosshair.invokeExact((GuiIngameForge) gui, res.getScaledWidth(), res.getScaledHeight());
            } catch (Throwable e) {
                failed = true;
            }
        }
    }

    /**
     * The frame the HUD came from its picture: toasts went into that picture too (redrawn with it, not every frame:
     * with HD Font their letters were a tenth of the frame while one showed). Over a screen they are still drawn after it.
     */
    public static long cachedFrame = -1;

    private static boolean ready() {
        if (vignette != null) {
            return true;
        }
        try {
            Method v;
            try {
                v = GuiIngame.class.getDeclaredMethod("func_180480_a", float.class, ScaledResolution.class);
            } catch (NoSuchMethodException e) {
                v = GuiIngame.class.getDeclaredMethod("renderVignette", float.class, ScaledResolution.class);
            }
            v.setAccessible(true);
            Method c = GuiIngameForge.class.getDeclaredMethod("renderCrosshairs", int.class, int.class);
            c.setAccessible(true);
            crosshairSwitch = GuiIngameForge.class.getDeclaredField("renderCrosshairs");
            crosshair = MethodHandles.lookup().unreflect(c).asType(MethodType.methodType(void.class, GuiIngameForge.class, int.class, int.class));
            vignette = MethodHandles.lookup().unreflect(v).asType(MethodType.methodType(void.class, GuiIngame.class, float.class, ScaledResolution.class));
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            System.out.println("[corvid] whole-HUD GUI Pre Render off: " + e);
            failed = true;
            return false;
        }
    }
}
