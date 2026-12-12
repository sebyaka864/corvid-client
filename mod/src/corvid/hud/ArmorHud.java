package corvid.hud;

import java.util.ArrayList;
import java.util.List;

import corvid.HudModule;
import corvid.Module;
import corvid.Setting;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

/**
 * Your armour and held item. Locked, they move as one group in the HUD editor; unlocked, each is its own piece
 * (ArmorHud.Piece) placed on its own, all drawn with this module's settings.
 */
public final class ArmorHud extends HudModule {
    static final String[] SLOTS = {"Helmet", "Chestplate", "Leggings", "Boots", "Main Hand"};
    private final Setting display = add(Setting.choice("display", "Display mode", 0, "Durability", "Bar", "Both"));
    private final Setting orientation = add(Setting.choice("orientation", "Orientation", 0, "Vertical", "Horizontal"));
    private final Setting position = add(Setting.choice("position", "Durability position", 1, "Left", "Right", "Top", "Bottom"));
    final Setting locked = add(Setting.bool("locked", "Locked mode (move as one in the editor)", true));
    private final Setting maxDurability = add(Setting.bool("max", "Max durability", false));
    private final Setting percent = add(Setting.bool("percent", "Percentage", false));
    private final Setting names = add(Setting.bool("names", "Item names", false));
    private final Setting nameColor = add(Setting.color("namecolor", "Item name colour", 0).showIf(() -> names.on()));
    private final Setting fullColor = add(Setting.color("fullcolor", "Durability colour", 4));
    private final Setting color40 = add(Setting.color("color40", "40% durability (damage) colour", 3));
    private final Setting color10 = add(Setting.color("color10", "10% durability (damage) colour", 2));
    private final Setting color0 = add(Setting.color("color0", "0% durability (damage) colour", 1));
    private final Setting[] show = {add(Setting.bool("helmet", "Helmet", true)), add(Setting.bool("chestplate", "Chestplate", true)),
        add(Setting.bool("leggings", "Leggings", true)), add(Setting.bool("boots", "Boots", true)), add(Setting.bool("held", "Main hand", true))};
    {
        // Kept (saved) but out of the menu: the HUD editor's switch-off button of an unlocked piece sets them.
        for (Setting s : show) {
            s.showIf(() -> false);
        }
    }
    private final Setting total = add(Setting.bool("total", "Show total inventory item count", false));
    private final Setting hideUnbreakable = add(Setting.bool("unbreakable", "Hide durability for unbreakable items", true));
    public final Piece[] pieces = new Piece[SLOTS.length];

    public ArmorHud() {
        super("armor", "Armor Status", "Your armour and held item with their durability", true, 1.0f, 0.75f);
        for (int i = 0; i < pieces.length; i++) {
            pieces[i] = new Piece(this, i);
        }
    }

    private static final ItemStack[] SAMPLES = {new ItemStack(Items.diamond_helmet), new ItemStack(Items.diamond_chestplate),
        new ItemStack(Items.iron_leggings), new ItemStack(Items.iron_boots), new ItemStack(Items.diamond_sword)};

    /** What is in a slot (0 helmet to 3 boots, 4 the held item); a sample in the editor when it is empty. */
    ItemStack stack(int slot, boolean editing) {
        ItemStack stack = null;
        if (mc.thePlayer != null) {
            stack = slot == 4 ? mc.thePlayer.getHeldItem() : mc.thePlayer.inventory.armorInventory[3 - slot];
        }
        return stack == null && editing ? SAMPLES[slot] : stack;
    }

    private List<ItemStack> items(boolean editing) {
        List<ItemStack> items = new ArrayList<ItemStack>();
        for (int i = 0; i < SLOTS.length; i++) {
            ItemStack stack = show[i].on() ? stack(i, editing) : null;
            if (stack != null) {
                items.add(stack);
            }
        }
        return items;
    }

    private boolean durability(ItemStack stack) {
        boolean unbreakable = stack.hasTagCompound() && stack.getTagCompound().getBoolean("Unbreakable");
        return stack.isItemStackDamageable() && !(unbreakable && hideUnbreakable.on());
    }

    private String label(ItemStack stack) {
        if (durability(stack)) {
            if (display.index() == 1) {
                return "";
            }
            int max = stack.getMaxDamage(), left = max - stack.getItemDamage();
            return percent.on() ? left * 100 / max + "%" : maxDurability.on() ? left + "/" + max : String.valueOf(left);
        }
        int count = stack.stackSize;
        if (total.on() && mc.thePlayer != null) {
            count = 0;
            for (ItemStack s : mc.thePlayer.inventory.mainInventory) {
                if (s != null && s.getItem() == stack.getItem() && s.getMetadata() == stack.getMetadata()) {
                    count += s.stackSize;
                }
            }
        }
        return count > 1 ? String.valueOf(count) : "";
    }

    private String name(ItemStack stack) {
        return names.on() ? stack.getDisplayName() : "";
    }

    private int textWidth(ItemStack stack) {
        String name = name(stack), label = label(stack);
        int w = mc.fontRendererObj.getStringWidth(name) + mc.fontRendererObj.getStringWidth(label);
        return !name.isEmpty() && !label.isEmpty() ? w + 4 : w;
    }

    private boolean sideways() {
        return position.index() < 2;
    }

    private int cellWidth(ItemStack stack) {
        int t = textWidth(stack);
        return sideways() ? 16 + (t > 0 ? 3 + t : 0) : Math.max(16, t);
    }

    private int cellHeight(ItemStack stack) {
        return sideways() || textWidth(stack) == 0 ? 16 : 26;
    }

    private int pad() {
        return hasBackground() ? 3 : 0;
    }

    int width(List<ItemStack> items) {
        int w = 0;
        for (ItemStack s : items) {
            w = orientation.index() == 0 ? Math.max(w, cellWidth(s)) : w + cellWidth(s) + 2;
        }
        return Math.max(16, orientation.index() == 0 ? w : w - 2) + 2 * pad();
    }

    int height(List<ItemStack> items) {
        int h = 0;
        for (ItemStack s : items) {
            h = orientation.index() == 0 ? h + cellHeight(s) + 2 : Math.max(h, cellHeight(s));
        }
        return Math.max(16, orientation.index() == 0 ? h - 2 : h) + 2 * pad();
    }

    private int durabilityColor(ItemStack stack) {
        if (!durability(stack)) {
            return textColor();
        }
        float left = 1 - stack.getItemDamage() / (float) stack.getMaxDamage();
        return left > 0.4f ? fullColor.color() : left > 0.1f ? color40.color() : left > 0 ? color10.color() : color0.color();
    }

    /** Draws items as a group at 0, 0, with the background behind all of them. */
    void drawGroup(List<ItemStack> items) {
        if (items.isEmpty()) {
            return;
        }
        background(width(items), height(items));
        boolean vertical = orientation.index() == 0;
        int w = width(items) - 2 * pad(), x = pad(), y = pad();
        for (ItemStack stack : items) {
            int cx = vertical && position.index() == 0 ? x + w - cellWidth(stack) : x;
            drawCell(stack, cx, y);
            if (vertical) {
                y += cellHeight(stack) + 2;
            } else {
                x += cellWidth(stack) + 2;
            }
        }
    }

    private void drawCell(ItemStack stack, int x, int y) {
        int t = textWidth(stack), cw = cellWidth(stack);
        int ix = x, tx = x + 19, ty = y + 4, iy = y;
        switch (position.index()) {
            case 0:
                tx = x;
                ix = x + cw - 16;
                break;
            case 2:
                ix = x + (cw - 16) / 2;
                iy = t > 0 ? y + 10 : y;
                tx = x + (cw - t) / 2;
                ty = y;
                break;
            case 3:
                ix = x + (cw - 16) / 2;
                tx = x + (cw - t) / 2;
                ty = y + 18;
                break;
            default:
                break;
        }
        GlStateManager.pushMatrix();
        RenderHelper.enableGUIStandardItemLighting();
        mc.getRenderItem().renderItemAndEffectIntoGUI(stack, ix, iy);
        RenderHelper.disableStandardItemLighting();
        GlStateManager.popMatrix();
        GlStateManager.disableLighting();
        GlStateManager.disableDepth();
        GlStateManager.enableBlend();
        if (durability(stack) && display.index() > 0) {
            float left = 1 - stack.getItemDamage() / (float) stack.getMaxDamage();
            net.minecraft.client.gui.Gui.drawRect(ix + 2, iy + 13, ix + 15, iy + 15, 0xFF000000);
            net.minecraft.client.gui.Gui.drawRect(ix + 2, iy + 13, ix + 2 + Math.round(13 * left), iy + 14, durabilityColor(stack) | 0xFF000000);
        }
        String name = name(stack), label = label(stack);
        if (!name.isEmpty()) {
            text(name, tx, ty, nameColor.color());
            tx += mc.fontRendererObj.getStringWidth(name) + 4;
        }
        if (!label.isEmpty()) {
            text(label, tx, ty, durabilityColor(stack));
        }
        GlStateManager.enableDepth();
    }

    @Override
    protected String[] layout() {
        return new String[] {"display", "orientation", "position", "locked", "max", "percent", "names", "rounded", "background",
            "bgcolor", "namecolor", "fullcolor", "color40", "color10", "color0", "helmet", "chestplate", "leggings", "boots", "held"};
    }

    @Override
    public boolean visible() {
        return locked.on() && !items(false).isEmpty();
    }

    @Override
    public boolean inEditor() {
        return locked.on();
    }

    @Override
    public int width() {
        return width(items(true));
    }

    @Override
    public int height() {
        return height(items(true));
    }

    @Override
    public void draw(boolean editing) {
        drawGroup(items(editing));
    }

    /** One slot of an unlocked Armor Status, placed on its own. */
    public static final class Piece extends HudModule {
        private final ArmorHud armor;
        private final int slot;

        Piece(ArmorHud armor, int slot) {
            super("armor" + SLOTS[slot].toLowerCase().replace(" ", ""), "Armor Status: " + SLOTS[slot],
                    "One item of Armor Status, in unlocked mode", true, 1.0f, 0.55f + slot * 0.06f);
            this.armor = armor;
            this.slot = slot;
            listed = false;
        }

        private List<ItemStack> items(boolean editing) {
            List<ItemStack> items = new ArrayList<ItemStack>();
            ItemStack stack = armor.show[slot].on() ? armor.stack(slot, editing) : null;
            if (stack != null) {
                items.add(stack);
            }
            return items;
        }

        @Override
        public boolean enabled() {
            return armor.enabled() && !armor.locked.on() && armor.show[slot].on();
        }

        /** On with Armor Status: saved states and the mod menu leave it alone. */
        @Override
        public void setEnabled(boolean on) {
        }

        /** The editor's switch-off button hides this slot. */
        @Override
        public void switchOff() {
            armor.show[slot].set(0);
        }

        @Override
        public Module settingsModule() {
            return armor;
        }

        @Override
        public boolean visible() {
            return !items(false).isEmpty();
        }

        @Override
        public int width() {
            return armor.width(items(true));
        }

        @Override
        public int height() {
            return armor.height(items(true));
        }

        @Override
        public void draw(boolean editing) {
            armor.drawGroup(items(editing));
        }
    }
}
