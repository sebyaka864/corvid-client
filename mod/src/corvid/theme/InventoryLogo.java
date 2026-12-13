package corvid.theme;

import java.lang.reflect.Field;

import org.lwjgl.opengl.GL11;

import corvid.Modules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.gui.inventory.GuiContainerCreative;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ResourceLocation;

/** "CORVID CLIENT" with the emblem in your inventory: above it, under it or in the screen's corner (Settings, General). */
public final class InventoryLogo {
    private static final ResourceLocation EMBLEM = new ResourceLocation("corvid", "textures/gui/emblem.png");
    private static Field top, height;

    private InventoryLogo() {
    }

    public static void draw(GuiContainer screen) {
        int where = Modules.visuals.logo.index();
        if (where == 0 || !Menus.ready || !(screen instanceof GuiInventory || screen instanceof GuiContainerCreative)) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        String name = "CORVID CLIENT";
        int w = 18 + mc.fontRendererObj.getStringWidth(name), x, y;
        if (where == 3) {
            x = screen.width - w - 6;
            y = screen.height - 20;
        } else {
            try {
                if (top == null) {
                    top = field("field_147009_r", "guiTop");
                    height = field("field_147000_g", "ySize");
                }
                int guiTop = top.getInt(screen), ySize = height.getInt(screen);
                x = (screen.width - w) / 2;
                // The creative inventory's tabs stand out 28 pixels above and below it.
                int tabs = screen instanceof GuiContainerCreative ? 30 : 0;
                y = where == 1 ? guiTop - 22 - tabs : guiTop + ySize + 6 + tabs;
            } catch (ReflectiveOperationException e) {
                return;
            }
            if (y < 2 || y + 16 > screen.height) {
                return;
            }
        }
        GlStateManager.pushMatrix();
        GlStateManager.translate(0, 0, 300);
        GlStateManager.enableBlend();
        GlStateManager.color(1, 1, 1, 1);
        mc.getTextureManager().bindTexture(Tint.of(EMBLEM));
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        Gui.drawModalRectWithCustomSizedTexture(x, y, 0, 0, 16, 16, 16, 16);
        mc.fontRendererObj.drawStringWithShadow(name, x + 18, y + 4, 0xFFFFFFFF);
        GlStateManager.popMatrix();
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
}
