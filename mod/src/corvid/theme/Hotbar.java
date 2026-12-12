package corvid.theme;

import corvid.Modules;
import corvid.Render;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

/** The hotbar on a theme panel, the selected slot framed in the accent colour; the items are drawn as Minecraft does. */
public final class Hotbar {
    private Hotbar() {
    }

    /** True when drawn (Minecraft's hotbar is then skipped); spectators keep Minecraft's. */
    public static boolean draw(ScaledResolution res, float partialTicks) {
        Minecraft mc = Minecraft.getMinecraft();
        if (!(mc.getRenderViewEntity() instanceof EntityPlayer) || mc.playerController.isSpectator()) {
            return false;
        }
        EntityPlayer player = (EntityPlayer) mc.getRenderViewEntity();
        int middle = res.getScaledWidth() / 2, bottom = res.getScaledHeight();
        Theme theme = Modules.theme;
        theme.bar(middle - 91, bottom - 22, middle + 91, bottom);
        int x = middle - 91 + player.inventory.currentItem * 20;
        int accent = theme.accent();
        Render.box(x + 2, bottom - 20, x + 20, bottom - 2, Render.withAlpha(accent, 30), Render.withAlpha(accent, 80), theme.round());
        Render.outline(x + 2, bottom - 20, x + 20, bottom - 2, Render.withAlpha(accent, 200), theme.round());
        GlStateManager.enableRescaleNormal();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        RenderHelper.enableGUIStandardItemLighting();
        RenderItem items = mc.getRenderItem();
        for (int i = 0; i < 9; i++) {
            ItemStack stack = player.inventory.mainInventory[i];
            if (stack == null) {
                continue;
            }
            int ix = middle - 90 + i * 20 + 2, iy = bottom - 19;
            float pop = stack.animationsToGo - partialTicks;
            if (pop > 0) {
                GlStateManager.pushMatrix();
                float f = 1 + pop / 5;
                GlStateManager.translate(ix + 8, iy + 12, 0);
                GlStateManager.scale(1 / f, (f + 1) / 2, 1);
                GlStateManager.translate(-(ix + 8), -(iy + 12), 0);
            }
            items.renderItemAndEffectIntoGUI(stack, ix, iy);
            if (pop > 0) {
                GlStateManager.popMatrix();
            }
            items.renderItemOverlays(mc.fontRendererObj, stack, ix, iy);
        }
        RenderHelper.disableStandardItemLighting();
        GlStateManager.disableRescaleNormal();
        GlStateManager.disableBlend();
        drawn++;
        return true;
    }

    public static int drawn;
}
