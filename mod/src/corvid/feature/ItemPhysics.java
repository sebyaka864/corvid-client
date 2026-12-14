package corvid.feature;

import corvid.Module;
import corvid.Modules;
import corvid.Setting;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.model.IBakedModel;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.ItemStack;

/** Dropped items lie flat on the ground, turning, instead of floating, and tumble while they fall. */
public final class ItemPhysics extends Module {
    private final Setting speed = add(Setting.number("speed", "Rotate speed", 1, 0, 5, 0.1));

    public ItemPhysics() {
        super("itemphysics", "Item Physics", "Dropped items lie on the ground, turning, and tumble while they fall", false);
        category = "Visual";
    }

    /**
     * RenderEntityItem.func_177077_a, which places a dropped item and returns how many copies of it to draw: -1 lets
     * vanilla do it (the module is off).
     */
    public static int place(EntityItem item, double x, double y, double z, float partialTicks, IBakedModel model) {
        ItemPhysics m = Modules.itemPhysics;
        if (!m.enabled()) {
            return Modules.flatItems.enabled() ? flat(item, x, y, z, model) : -1;
        }
        ItemStack stack = item.getEntityItem();
        if (stack == null || stack.getItem() == null) {
            return 0;
        }
        int size = stack.stackSize, copies = Visuals.itemCopies(size > 48 ? 5 : size > 32 ? 4 : size > 16 ? 3 : size > 1 ? 2 : 1);
        boolean block = model.isGui3d();
        // A block's ground model is a quarter block high: half of that lifts its bottom onto the ground.
        GlStateManager.translate((float) x, (float) y + (block ? 0.125f : 0.03f), (float) z);
        float age = item.getAge() + partialTicks, speed = (float) m.speed.get();
        boolean falling = !item.onGround && !item.isInWater();
        // Lying or floating, it turns about the vertical as fast as a vanilla item spins (times the speed).
        GlStateManager.rotate((item.hoverStart + (falling ? 0 : age / 20f * speed)) * (180f / (float) Math.PI), 0, 1, 0);
        if (falling) {
            GlStateManager.rotate(age * 10 * speed, 1, 0, 0);
        }
        if (!block) {
            GlStateManager.rotate(90, 1, 0, 0);
            GlStateManager.translate(0, 0, -0.046875f * (copies - 1) * 0.5f);
        }
        GlStateManager.color(1, 1, 1, 1);
        return copies;
    }

    /** 2D Items: one copy, not bobbing or spinning, turned to face the camera. */
    private static int flat(EntityItem item, double x, double y, double z, IBakedModel model) {
        ItemStack stack = item.getEntityItem();
        if (stack == null || stack.getItem() == null) {
            return 0;
        }
        GlStateManager.translate((float) x, (float) y + (model.isGui3d() ? 0.125f : 0.1875f), (float) z);
        GlStateManager.rotate(180 - net.minecraft.client.Minecraft.getMinecraft().getRenderManager().playerViewY, 0, 1, 0);
        GlStateManager.color(1, 1, 1, 1);
        FlatItems.drawn++;
        return 1;
    }
}
