package corvid.feature;

import org.lwjgl.opengl.GL11;

import corvid.Module;
import corvid.Modules;
import corvid.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.item.ItemPotion;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

/**
 * Shiny Pots: potions in the inventory and hotbar glow over their whole slot, as in 1.7, instead of only on the bottle.
 * Drawn after Minecraft's own item (RenderItem.renderItemAndEffectIntoGUI, hooked in ScreenTransformer).
 */
public final class ShinyPots extends Module {
    private static final ResourceLocation GLINT = new ResourceLocation("textures/misc/enchanted_item_glint.png");
    private final Setting color = add(Setting.colorArgb("color", "Glow colour", 0xFF8040CC));
    private final Setting all = add(Setting.bool("all", "Every enchanted item too", false));
    /** Slots drawn with the glow, for the self-test. */
    public static int drawn;

    public ShinyPots() {
        super("shinypots", "Shiny Pots", "Potions glow over their whole slot, as in 1.7", false);
        category = "Visual";
    }

    /** After an item is drawn in a slot at x, y. */
    public static void after(ItemStack stack, int x, int y) {
        if (stack != null) {
            InventorySearch.slot(stack, x, y);
        }
        ShinyPots m = Modules.shinyPots;
        if (stack == null || !m.enabled() || !stack.hasEffect() || !(stack.getItem() instanceof ItemPotion) && !m.all.on()) {
            return;
        }
        try {
            m.glow(x, y);
        } catch (RuntimeException e) {
            corvid.Failures.report(m, e);
        }
    }

    private void glow(int x, int y) {
        int c = color.color();
        Minecraft.getMinecraft().getTextureManager().bindTexture(GLINT);
        GlStateManager.disableLighting();
        GlStateManager.disableDepth();
        GlStateManager.depthMask(false);
        GlStateManager.enableBlend();
        GlStateManager.enableTexture2D();
        GlStateManager.blendFunc(GL11.GL_SRC_COLOR, GL11.GL_ONE);
        GlStateManager.color((c >> 16 & 0xFF) / 255f, (c >> 8 & 0xFF) / 255f, (c & 0xFF) / 255f, 1);
        WorldRenderer w = Tessellator.getInstance().getWorldRenderer();
        // Minecraft 1.7's two scrolling passes, slanted opposite ways (RenderItem.renderGlint).
        for (int pass = 0; pass < 2; pass++) {
            float period = 3000 + pass * 1873, u = Minecraft.getSystemTime() % (long) period / period * 256, slant = pass == 0 ? 4 : -1;
            float s = 1 / 256f;
            w.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
            w.pos(x, y + 16, 0).tex((u + 16 * slant) * s, 16 * s).endVertex();
            w.pos(x + 16, y + 16, 0).tex((u + 16 + 16 * slant) * s, 16 * s).endVertex();
            w.pos(x + 16, y, 0).tex((u + 16) * s, 0).endVertex();
            w.pos(x, y, 0).tex(u * s, 0).endVertex();
            Tessellator.getInstance().draw();
        }
        GlStateManager.color(1, 1, 1, 1);
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.depthMask(true);
        GlStateManager.enableDepth();
        drawn++;
    }
}
