package corvid.theme;

import corvid.Modules;
import corvid.Render;
import corvid.feature.Animations;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

/**
 * The hotbar, on a theme panel with the selected slot framed in the accent colour, or Minecraft's own look; with
 * Animations, the selection glides and the selected item bounces. The items are drawn as Minecraft does.
 */
public final class Hotbar {
    private static final ResourceLocation WIDGETS = new ResourceLocation("textures/gui/widgets.png");

    private Hotbar() {
    }

    /**
     * White for real. Text and vertex-coloured draws leave OpenGL on their last colour on some drivers (NVIDIA: the
     * accent of the slot numbers, a glint's purple) while GlStateManager still remembers white, so color(1, 1, 1, 1)
     * alone is skipped and the whole hotbar came out tinted. resetColor makes it forget first.
     */
    private static void white() {
        GlStateManager.resetColor();
        GlStateManager.color(1, 1, 1, 1);
    }

    /** 1 to 9 in each slot's top left corner, small, the selected one in the accent colour. */
    private static void numbers(Minecraft mc, int middle, int bottom, int current) {
        GlStateManager.disableDepth();
        for (int i = 0; i < 9; i++) {
            GlStateManager.pushMatrix();
            GlStateManager.translate(middle - 88 + i * 20, bottom - 20, 0);
            GlStateManager.scale(0.6f, 0.6f, 1);
            mc.fontRendererObj.drawStringWithShadow(String.valueOf(i + 1), 0, 0, i == current ? Modules.theme.accent() : 0xFFD8D8DE);
            GlStateManager.popMatrix();
        }
        white();
        GlStateManager.enableDepth();
    }

    /** True when drawn (Minecraft's hotbar is then skipped); spectators keep Minecraft's. */
    public static boolean draw(ScaledResolution res, float partialTicks, boolean themed) {
        Minecraft mc = Minecraft.getMinecraft();
        if (!(mc.getRenderViewEntity() instanceof EntityPlayer) || mc.playerController.isSpectator()) {
            return false;
        }
        EntityPlayer player = (EntityPlayer) mc.getRenderViewEntity();
        int middle = res.getScaledWidth() / 2, bottom = res.getScaledHeight();
        int current = player.inventory.currentItem;
        float slide = Animations.selector(current) * 20;
        white();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        if (themed) {
            Theme theme = Modules.theme;
            theme.bar(middle - 91, bottom - 22, middle + 91, bottom);
            int accent = theme.accent();
            if (theme.glassHotbar()) {
                // In Liquid Glass the selected slot is a drop of tinted glass that stretches as it moves.
                float[] drop = corvid.gui.Draw.droplet("hotbar-slot", middle - 89 + current * 20, 18);
                theme.glassTinted(drop[0], bottom - 20 + drop[2], drop[1], bottom - 2 - drop[2], Render.withAlpha(accent, 0x70));
            } else {
            GlStateManager.pushMatrix();
            GlStateManager.translate(slide, 0, 0);
            int x = middle - 91;
            Render.box(x + 2, bottom - 20, x + 20, bottom - 2, Render.withAlpha(accent, 30), Render.withAlpha(accent, 80), theme.round());
            Render.outline(x + 2, bottom - 20, x + 20, bottom - 2, Render.withAlpha(accent, 200), theme.round());
            GlStateManager.popMatrix();
            }
        } else {
            GlStateManager.color(1, 1, 1, 1);
            mc.getTextureManager().bindTexture(WIDGETS);
            Gui.drawModalRectWithCustomSizedTexture(middle - 91, bottom - 22, 0, 0, 182, 22, 256, 256);
            GlStateManager.pushMatrix();
            GlStateManager.translate(slide, 0, 0);
            Gui.drawModalRectWithCustomSizedTexture(middle - 92, bottom - 23, 0, 22, 24, 22, 256, 256);
            GlStateManager.popMatrix();
        }
        GlStateManager.enableRescaleNormal();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        RenderHelper.enableGUIStandardItemLighting();
        RenderItem items = mc.getRenderItem();
        float bounce = Animations.bounce();
        for (int i = 0; i < 9; i++) {
            ItemStack stack = player.inventory.mainInventory[i];
            if (stack == null) {
                continue;
            }
            int ix = middle - 90 + i * 20 + 2, iy = bottom - 19;
            float pop = stack.animationsToGo - partialTicks;
            boolean grow = i == current && bounce != 1;
            if (pop > 0 || grow) {
                GlStateManager.pushMatrix();
                GlStateManager.translate(ix + 8, iy + 12, 0);
                if (pop > 0) {
                    float f = 1 + pop / 5;
                    GlStateManager.scale(1 / f, (f + 1) / 2, 1);
                }
                if (grow) {
                    GlStateManager.translate(0, -4, 0);
                    GlStateManager.scale(bounce, bounce, 1);
                    GlStateManager.translate(0, 4, 0);
                }
                GlStateManager.translate(-(ix + 8), -(iy + 12), 0);
            }
            items.renderItemAndEffectIntoGUI(stack, ix, iy);
            if (pop > 0 || grow) {
                GlStateManager.popMatrix();
            }
            items.renderItemOverlays(mc.fontRendererObj, stack, ix, iy);
        }
        RenderHelper.disableStandardItemLighting();
        GlStateManager.disableRescaleNormal();
        if (Modules.theme.hotbarNumbers.on()) {
            numbers(mc, middle, bottom, current);
        }
        GlStateManager.disableBlend();
        drawn++;
        return true;
    }

    public static int drawn;
}
