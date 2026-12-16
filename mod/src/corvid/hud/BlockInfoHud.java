package corvid.hud;

import corvid.Setting;
import corvid.HudModule;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MovingObjectPosition;

public final class BlockInfoHud extends HudModule {
    private ItemStack stack;
    private String name;
    private final Setting coords = add(Setting.bool("coords", "Block coordinates", false));

    public BlockInfoHud() {
        super("blockinfo", "Block Info", "The block you look at, with its icon", false, 0.5f, 0.06f);
    }

    private void look(boolean editing) {
        stack = null;
        name = editing ? "Oak Wood Planks" : null;
        MovingObjectPosition hit = mc.objectMouseOver;
        if (mc.theWorld == null || hit == null || hit.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK) {
            return;
        }
        BlockPos pos = hit.getBlockPos();
        IBlockState state = mc.theWorld.getBlockState(pos);
        Block block = state.getBlock();
        Item item = Item.getItemFromBlock(block);
        stack = item == null ? null : new ItemStack(item, 1, block.getDamageValue(mc.theWorld, pos));
        name = stack != null && stack.getItem() != null ? stack.getDisplayName() : block.getLocalizedName();
        if (coords.on()) {
            name += " §7" + pos.getX() + " " + pos.getY() + " " + pos.getZ();
        }
    }

    @Override
    public boolean visible() {
        look(false);
        return name != null;
    }

    @Override
    public int width() {
        look(true);
        return 24 + mc.fontRendererObj.getStringWidth(name) + 4;
    }

    @Override
    public int height() {
        return 20;
    }

    @Override
    public void draw(boolean editing) {
        look(editing);
        if (name == null) {
            return;
        }
        background(width(), height());
        if (stack != null && stack.getItem() != null) {
            RenderHelper.enableGUIStandardItemLighting();
            mc.getRenderItem().renderItemAndEffectIntoGUI(stack, 2, 2);
            RenderHelper.disableStandardItemLighting();
            GlStateManager.disableLighting();
            GlStateManager.enableBlend();
        }
        text(name, 22, 6, textColor());
    }
}
