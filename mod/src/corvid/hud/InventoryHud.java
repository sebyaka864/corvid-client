package corvid.hud;

import corvid.HudModule;
import corvid.Modules;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.item.ItemStack;

public final class InventoryHud extends HudModule {
    public InventoryHud() {
        super("inventory", "Inventory", "The 27 slots of your inventory above the hotbar", false, 1.0f, 0.80f);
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
        if (Modules.style.background.on()) {
            Gui.drawRect(0, 0, width(), height(), Modules.style.backgroundColor());
        }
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
