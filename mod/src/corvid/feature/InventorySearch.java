package corvid.feature;

import java.lang.reflect.Field;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import corvid.Module;
import corvid.Modules;
import corvid.Render;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.gui.inventory.GuiContainerCreative;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.EnumChatFormatting;

/**
 * A search box under inventories and chests: items whose name or lore lacks the text go dark. The box takes keys only
 * after it is clicked, so E and the number keys keep working.
 */
public final class InventorySearch extends Module {
    private static GuiContainer screen;
    private static GuiTextField field;
    private static Field left, top, xSize, ySize;
    /** True while a searched container draws its slots. */
    private static boolean drawing;
    /** Items left dark, for the self-test. */
    public static int dimmed;

    public InventorySearch() {
        super("invsearch", "Inventory Search", "A search box under inventories and chests", true);
        category = "Utility";
    }

    private static Field field(String srg, String name) throws NoSuchFieldException {
        Field f;
        try {
            f = GuiContainer.class.getDeclaredField(srg);
        } catch (NoSuchFieldException e) {
            f = GuiContainer.class.getDeclaredField(name);
        }
        f.setAccessible(true);
        return f;
    }

    /** The box's place: x, y, width, or null when there is no room. */
    private static int[] box(GuiContainer gui) throws ReflectiveOperationException {
        if (left == null) {
            left = field("field_147003_i", "guiLeft");
            top = field("field_147009_r", "guiTop");
            xSize = field("field_146999_f", "xSize");
            ySize = field("field_147000_g", "ySize");
        }
        int y = top.getInt(gui) + ySize.getInt(gui) + 4 + (Modules.visuals.logo.index() == 2 ? 22 : 0);
        return y + 12 > gui.height ? null : new int[] {left.getInt(gui), y, xSize.getInt(gui)};
    }

    private static boolean on(Object gui) {
        return gui instanceof GuiContainer && !(gui instanceof GuiContainerCreative) && Modules.inventorySearch.enabled();
    }

    public static void before(Object gui) {
        if (!on(gui)) {
            return;
        }
        if (gui != screen) {
            try {
                int[] b = box((GuiContainer) gui);
                field = new GuiTextField(0x1e5ea8, Minecraft.getMinecraft().fontRendererObj, 0, 0, b == null ? 100 : b[2] - 8, 12);
            } catch (ReflectiveOperationException e) {
                corvid.Failures.report(Modules.inventorySearch, e);
                return;
            }
            screen = (GuiContainer) gui;
            field.setEnableBackgroundDrawing(false);
            field.setMaxStringLength(40);
        }
        drawing = !query().isEmpty();
    }

    public static void after(Object gui) {
        drawing = false;
        if (!on(gui) || gui != screen) {
            return;
        }
        try {
            int[] b = box(screen);
            if (b == null) {
                return;
            }
            field.xPosition = b[0] + 4;
            field.yPosition = b[1] + 2;
            GlStateManager.pushMatrix();
            GlStateManager.translate(0, 0, 300);
            Render.box(b[0], b[1], b[0] + b[2], b[1] + 12, 0x90000000, 0x90000000, true);
            Render.outline(b[0], b[1], b[0] + b[2], b[1] + 12, field.isFocused() ? Modules.theme.accent() : 0x50FFFFFF, true);
            if (field.getText().isEmpty() && !field.isFocused()) {
                Minecraft.getMinecraft().fontRendererObj.drawString("Search...", b[0] + 4, b[1] + 2, 0xFF8A8A92);
            }
            field.drawTextBox();
            GlStateManager.popMatrix();
        } catch (ReflectiveOperationException | RuntimeException e) {
            corvid.Failures.report(Modules.inventorySearch, e);
        }
    }

    private static String query() {
        return field == null ? "" : field.getText().trim().toLowerCase();
    }

    /** After an item is drawn in a slot: dark when a search is on and the item does not match. */
    public static void slot(ItemStack stack, int x, int y) {
        if (!drawing || matches(stack, query())) {
            return;
        }
        GlStateManager.disableLighting();
        GlStateManager.disableDepth();
        Gui.drawRect(x, y, x + 16, y + 16, 0xC0101010);
        GlStateManager.enableDepth();
        dimmed++;
    }

    static boolean matches(ItemStack stack, String query) {
        if (EnumChatFormatting.getTextWithoutFormattingCodes(stack.getDisplayName()).toLowerCase().contains(query)) {
            return true;
        }
        if (stack.hasTagCompound() && stack.getTagCompound().hasKey("display", 10)) {
            NBTTagList lore = stack.getTagCompound().getCompoundTag("display").getTagList("Lore", 8);
            for (int i = 0; i < lore.tagCount(); i++) {
                if (EnumChatFormatting.getTextWithoutFormattingCodes(lore.getStringTagAt(i)).toLowerCase().contains(query)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** A click on the screen: focuses the box when it is on it (and then takes the click). */
    public static boolean click(Object gui, int mouseX, int mouseY) {
        if (!on(gui) || gui != screen) {
            return false;
        }
        field.mouseClicked(mouseX, mouseY, Mouse.getEventButton());
        return field.isFocused() && mouseX >= field.xPosition - 4 && mouseX < field.xPosition + field.getWidth() + 4
                && mouseY >= field.yPosition - 2 && mouseY < field.yPosition + 10;
    }

    /** A key: taken while the box is focused; Escape first leaves the box. */
    public static boolean key(Object gui) {
        if (!on(gui) || gui != screen || !field.isFocused() || !Keyboard.getEventKeyState()) {
            return false;
        }
        if (Keyboard.getEventKey() == Keyboard.KEY_ESCAPE || Keyboard.getEventKey() == Keyboard.KEY_RETURN) {
            field.setFocused(false);
            return true;
        }
        field.textboxKeyTyped(Keyboard.getEventCharacter(), Keyboard.getEventKey());
        return true;
    }

    /** The self test's search. */
    public static boolean type(String text) {
        if (field == null || screen != Minecraft.getMinecraft().currentScreen) {
            return false;
        }
        field.setText(text);
        return true;
    }
}
