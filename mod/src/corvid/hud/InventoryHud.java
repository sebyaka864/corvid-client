package corvid.hud;

import corvid.HudModule;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.item.ItemStack;

public final class InventoryHud extends HudModule {
    public InventoryHud() {
        super("inventory", "Inventory", "The 27 slots of your inventory above the hotbar", false, 1.0f, 0.80f);
    }

    /** The item counts are Minecraft's: only their font can change. */
    @Override
    protected void styled() {
        textColor.showIf(() -> false);
        textShadow.showIf(() -> false);
    }

    @Override
    public int width() {
        return 9 * 18 + 2;
    }

    @Override
    public int height() {
        return 3 * 18 + 2;
    }

    @Override
    public void draw(boolean editing) {
        background(width(), height());
        if (mc.thePlayer == null) {
            return;
        }
        RenderHelper.enableGUIStandardItemLighting();
        for (int i = 0; i < 27; i++) {
            ItemStack stack = mc.thePlayer.inventory.mainInventory[9 + i];
            if (stack != null) {
                int x = 2 + i % 9 * 18, y = 2 + i / 9 * 18;
                mc.getRenderItem().renderItemAndEffectIntoGUI(stack, x, y);
                mc.getRenderItem().renderItemOverlayIntoGUI(mc.fontRendererObj, stack, x, y, null);
            }
        }
        RenderHelper.disableStandardItemLighting();
        GlStateManager.disableLighting();
        GlStateManager.enableBlend();
    }
}
