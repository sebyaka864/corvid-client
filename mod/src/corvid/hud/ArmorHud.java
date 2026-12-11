package corvid.hud;

import java.util.ArrayList;
import java.util.List;

import corvid.HudModule;
import corvid.Modules;
import corvid.Setting;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

public final class ArmorHud extends HudModule {
    private final Setting held = add(Setting.bool("held", "Held item", true));
    private final Setting percent = add(Setting.bool("percent", "Durability in %", false));

    public ArmorHud() {
        super("armor", "Armor Status", "Your armour and held item with their durability", true, 1.0f, 0.75f);
    }

    private List<ItemStack> items(boolean editing) {
        List<ItemStack> items = new ArrayList<ItemStack>();
        if (mc.thePlayer == null) {
            if (editing) {
                items.add(new ItemStack(Items.diamond_helmet));
                items.add(new ItemStack(Items.diamond_chestplate));
                items.add(new ItemStack(Items.iron_leggings));
                items.add(new ItemStack(Items.iron_boots));
                items.add(new ItemStack(Items.diamond_sword));
            }
            return items;
        }
        for (int i = 3; i >= 0; i--) {
            ItemStack stack = mc.thePlayer.inventory.armorInventory[i];
            if (stack != null) {
                items.add(stack);
            }
        }
        if (held.on() && mc.thePlayer.getHeldItem() != null) {
            items.add(mc.thePlayer.getHeldItem());
        }
        return items;
    }

    @Override
    public boolean visible() {
        return !items(false).isEmpty();
    }

    private String label(ItemStack stack) {
        if (stack.isItemStackDamageable()) {
            int max = stack.getMaxDamage(), left = max - stack.getItemDamage();
            return percent.on() ? left * 100 / max + "%" : String.valueOf(left);
        }
        return stack.stackSize > 1 ? String.valueOf(stack.stackSize) : "";
    }

    @Override
    public int width() {
        int w = 0;
        for (ItemStack stack : items(true)) {
            w = Math.max(w, mc.fontRendererObj.getStringWidth(label(stack)));
        }
        return 20 + w + (Modules.style.background.on() ? 4 : 0);
    }

    @Override
    public int height() {
        return Math.max(1, items(true).size()) * 18;
    }

    @Override
    public void draw(boolean editing) {
        List<ItemStack> items = items(editing);
        if (items.isEmpty()) {
            return;
        }
        if (Modules.style.background.on()) {
            Gui.drawRect(0, 0, width(), height(), Modules.style.backgroundColor());
        }
        int y = 1;
        for (ItemStack stack : items) {
            GlStateManager.pushMatrix();
            RenderHelper.enableGUIStandardItemLighting();
            mc.getRenderItem().renderItemAndEffectIntoGUI(stack, 2, y);
            RenderHelper.disableStandardItemLighting();
            GlStateManager.popMatrix();
            GlStateManager.disableLighting();
            GlStateManager.enableBlend();
            Modules.style.text(label(stack), 20, y + 4, durabilityColor(stack));
            y += 18;
        }
    }

    private static int durabilityColor(ItemStack stack) {
        if (!stack.isItemStackDamageable()) {
            return Modules.style.color.color();
        }
        float left = 1 - stack.getItemDamage() / (float) stack.getMaxDamage();
        return left > 0.6f ? 0xFF55FF55 : left > 0.3f ? 0xFFFFFF55 : left > 0.1f ? 0xFFFFAA00 : 0xFFFF5555;
    }
}
