package corvid.hud;

import java.util.ArrayList;
import java.util.List;

import corvid.HudModule;
import corvid.Module;
import corvid.Setting;
import org.lwjgl.opengl.GL11;

import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

/**
 * Your armour and held item. Locked, they move as one group in the HUD editor; unlocked, each is its own piece
 * (ArmorHud.Piece) placed on its own, all drawn with this module's settings. Unlocking leaves every piece where it
 * was in the group, and each piece draws its own slice of the group, so side by side they look like the group.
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
    private final Setting nameColor = add(Setting.color("namecolor", "Item name color", 0).showIf(() -> names.on()));
    private final Setting fullColor = add(Setting.color("fullcolor", "Durability color", 4));
    private final Setting color40 = add(Setting.color("color40", "40% durability (damage) color", 3));
    private final Setting color10 = add(Setting.color("color10", "10% durability (damage) color", 2));
    private final Setting color0 = add(Setting.color("color0", "0% durability (damage) color", 1));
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
    private Boolean wasLocked;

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

    /** The shown slots that hold something (in the editor, all shown slots). */
    private List<Integer> slots(boolean editing) {
        List<Integer> slots = new ArrayList<Integer>();
        for (int i = 0; i < SLOTS.length; i++) {
            if (show[i].on() && stack(i, editing) != null) {
                slots.add(i);
            }
        }
        return slots;
    }

    private List<ItemStack> items(boolean editing) {
        List<ItemStack> items = new ArrayList<ItemStack>();
        for (int slot : slots(editing)) {
            items.add(stack(slot, editing));
        }
        return items;
    }

    /** Where each item's slice of the group starts along the list, and the group's end: the slices tile the group. */
    private int[] cuts(List<ItemStack> items) {
        boolean vertical = orientation.index() == 0;
        int[] cuts = new int[items.size() + 1];
        int at = pad();
        for (int i = 1; i < items.size(); i++) {
            at += (vertical ? cellHeight(items.get(i - 1)) : cellWidth(items.get(i - 1))) + 2;
            cuts[i] = at - 1;
        }
        cuts[items.size()] = vertical ? height(items) : width(items);
        return cuts;
    }

    /**
     * Locked mode just switched off, or it is off with every piece still where it starts (never placed): each piece
     * goes where its item is in the group, at the group's scale.
     */
    @Override
    public void tick() {
        boolean unplaced = true;
        for (Piece piece : pieces) {
            unplaced &= piece.x == piece.defaultX() && piece.y == piece.defaultY();
        }
        if (!locked.on() && (wasLocked == null ? unplaced : wasLocked)) {
            net.minecraft.client.gui.ScaledResolution res = new net.minecraft.client.gui.ScaledResolution(mc);
            int sw = res.getScaledWidth(), sh = res.getScaledHeight(), left = left(sw), top = top(sh);
            List<Integer> slots = slots(true);
            int[] cuts = cuts(items(true));
            for (int k = 0; k < slots.size(); k++) {
                Piece piece = pieces[slots.get(k)];
                piece.scale = scale;
                int along = Math.round(cuts[k] * size());
                piece.moveTo(orientation.index() == 0 ? left : left + along, orientation.index() == 0 ? top + along : top, sw, sh);
            }
            corvid.Config.save();
        }
        wasLocked = locked.on();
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
        drawCells(items, -1);
    }

    /** Every item's cell at its place in the group, or only item `only` (-1 for all). */
    private void drawCells(List<ItemStack> items, int only) {
        boolean vertical = orientation.index() == 0;
        int w = width(items) - 2 * pad(), x = pad(), y = pad();
        for (int i = 0; i < items.size(); i++) {
            ItemStack stack = items.get(i);
            int cx = !vertical ? x : position.index() == 0 ? x + w - cellWidth(stack) : position.index() >= 2 ? x + (w - cellWidth(stack)) / 2 : x;
            if (only < 0 || only == i) {
                drawCell(stack, cx, y);
            }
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
        return new String[] {"display", "orientation", "position", "locked", "max", "percent", "names", "rounded", "radius", "background",
            "bgcolor", "border", "bordercolor", "borderwidth", "namecolor", "fullcolor", "color40", "color10", "color0", "helmet", "chestplate", "leggings", "boots", "held"};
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
        private static final java.nio.FloatBuffer MATRIX = org.lwjgl.BufferUtils.createFloatBuffer(16);
        private final ArmorHud armor;
        private final int slot;

        Piece(ArmorHud armor, int slot) {
            super("armor" + SLOTS[slot].toLowerCase().replace(" ", ""), "Armor Status: " + SLOTS[slot],
                    "One item of Armor Status, in unlocked mode", true, 1.0f, 0.55f + slot * 0.06f);
            this.armor = armor;
            this.slot = slot;
            listed = false;
        }

        /** Scissors to x, y, w, h here: the group's background (corners, border) shows only over this piece's slice. */
        private static void clip(int x, int y, int w, int h) {
            MATRIX.clear();
            GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, MATRIX);
            float sx = MATRIX.get(0), sy = MATRIX.get(5), tx = MATRIX.get(12), ty = MATRIX.get(13);
            int f = new net.minecraft.client.gui.ScaledResolution(mc).getScaleFactor();
            int left = Math.round((tx + x * sx) * f), top = Math.round((ty + y * sy) * f);
            int right = Math.round((tx + (x + w) * sx) * f), bottom = Math.round((ty + (y + h) * sy) * f);
            GL11.glEnable(GL11.GL_SCISSOR_TEST);
            GL11.glScissor(left, mc.displayHeight - bottom, Math.max(0, right - left), Math.max(0, bottom - top));
        }

        /** This piece's place in the group laid out with every shown slot, so its slice does not depend on what is worn. */
        private int index() {
            return armor.slots(true).indexOf(slot);
        }

        /** The slice's length along the list, and across it the whole group's. */
        private int along() {
            int k = index();
            int[] cuts = armor.cuts(armor.items(true));
            return k < 0 ? 16 : cuts[k + 1] - cuts[k];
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
            return armor.show[slot].on() && armor.stack(slot, false) != null;
        }

        @Override
        public int width() {
            return armor.orientation.index() == 0 ? armor.width(armor.items(true)) : along();
        }

        @Override
        public int height() {
            return armor.orientation.index() == 0 ? along() : armor.height(armor.items(true));
        }

        @Override
        public void draw(boolean editing) {
            int k = index();
            if (k < 0 || !editing && armor.stack(slot, false) == null) {
                return;
            }
            List<ItemStack> items = armor.items(true);
            int[] cuts = armor.cuts(items);
            boolean vertical = armor.orientation.index() == 0;
            int cut = cuts[k], edge = Math.max(armor.edge(), armor.border.on() ? (int) armor.borderWidth.get() + 1 : 0);
            int before = k == 0 ? edge : 0, after = k == items.size() - 1 ? edge : 0;
            clip(vertical ? -edge : -before, vertical ? -before : -edge, width() + (vertical ? 2 * edge : before + after),
                    height() + (vertical ? before + after : 2 * edge));
            GlStateManager.pushMatrix();
            GlStateManager.translate(vertical ? 0 : -cut, vertical ? -cut : 0, 0);
            armor.background(armor.width(items), armor.height(items));
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            armor.drawCells(items, k);
            GlStateManager.popMatrix();
        }
    }
}
