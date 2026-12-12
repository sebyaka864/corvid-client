package corvid.feature;

import corvid.Module;
import corvid.Modules;
import corvid.Setting;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.resources.model.IBakedModel;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.ItemStack;

/** Dropped items lie flat on the ground instead of floating and spinning, and tumble while they fall. */
public final class ItemPhysics extends Module {
    private final Setting speed = add(Setting.number("speed", "Rotate speed", 1, 0, 5, 0.1));

    public ItemPhysics() {
        super("itemphysics", "Item Physics", "Dropped items lie on the ground and tumble while they fall", false);
        category = "Visual";
    }

    /**
     * RenderEntityItem.func_177077_a, which places a dropped item and returns how many copies of it to draw: -1 lets
     * vanilla do it (the module is off).
     */
    public static int place(EntityItem item, double x, double y, double z, float partialTicks, IBakedModel model) {
        ItemPhysics m = Modules.itemPhysics;
        if (!m.enabled()) {
            return -1;
        }
        ItemStack stack = item.getEntityItem();
        if (stack == null || stack.getItem() == null) {
            return 0;
        }
        int size = stack.stackSize, copies = size > 48 ? 5 : size > 32 ? 4 : size > 16 ? 3 : size > 1 ? 2 : 1;
        boolean block = model.isGui3d();
        float height = model.getItemCameraTransforms().getTransform(ItemCameraTransforms.TransformType.GROUND).scale.y;
        GlStateManager.translate((float) x, (float) y + (block ? 0.5f * height : 0.03f), (float) z);
        GlStateManager.rotate(item.hoverStart * (180f / (float) Math.PI), 0, 1, 0);
        if (!item.onGround && !item.isInWater()) {
            GlStateManager.rotate((item.getAge() + partialTicks) * 10 * (float) m.speed.get(), 1, 0, 0);
        }
        if (!block) {
            GlStateManager.rotate(90, 1, 0, 0);
            GlStateManager.translate(0, 0, -0.046875f * (copies - 1) * 0.5f);
        }
        GlStateManager.color(1, 1, 1, 1);
        return copies;
    }
}
