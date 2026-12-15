package corvid.feature;

import java.lang.reflect.Method;

import corvid.Module;
import corvid.Setting;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.ItemRenderer;
import net.minecraftforge.client.event.RenderBlockOverlayEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent.ElementType;

/** Hides overlays that cover the screen; what they tell you is still on the HUD (fire: burning hearts). */
public final class CleanScreen extends Module {
    private final Setting fire = add(Setting.bool("fire", "Fire on screen", true));
    private final Setting fireHeight = add(Setting.number("fireheight", "Lower fire by (%) when shown", 0, 0, 60, 5));
    private final Setting pumpkin = add(Setting.bool("pumpkin", "Pumpkin overlay", true));
    private final Setting water = add(Setting.bool("water", "Underwater overlay", false));
    private final Setting portal = add(Setting.bool("portal", "Portal and nausea swirl", false));
    private final Setting achievements = add(Setting.bool("achievements", "Achievement pop-ups", false));
    private Method fireMethod;

    public CleanScreen() {
        super("cleanscreen", "Clean Screen", "Hides fire, pumpkin and other overlays that cover the view", false);
    }

    public boolean hides(ElementType type) {
        switch (type) {
            case HELMET:
                net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
                net.minecraft.item.ItemStack head = mc.thePlayer == null ? null : mc.thePlayer.inventory.armorItemInSlot(3);
                return pumpkin.on() && head != null && head.getItem() == net.minecraft.item.Item.getItemFromBlock(net.minecraft.init.Blocks.pumpkin);
            case PORTAL:
                return portal.on();
            default:
                return false;
        }
    }

    public boolean hides(RenderBlockOverlayEvent.OverlayType type) {
        return type == RenderBlockOverlayEvent.OverlayType.FIRE ? fire.on()
                : type == RenderBlockOverlayEvent.OverlayType.WATER && water.on();
    }

    @Override
    public void tick() {
        if (achievements.on()) {
            mc.guiAchievement.clearAchievements();
        }
    }

    /** Whether the fire on screen, when it is shown, is drawn lower. */
    public boolean lowersFire() {
        return enabled() && fireHeight.get() > 0;
    }

    /** Draws the fire lower; false if Minecraft should draw it as usual. */
    public boolean drawFire(float partialTicks) throws ReflectiveOperationException {
        if (fireMethod == null) {
            for (String name : new String[] {"func_78442_d", "renderFireInFirstPerson"}) {
                try {
                    fireMethod = ItemRenderer.class.getDeclaredMethod(name, float.class);
                    fireMethod.setAccessible(true);
                    break;
                } catch (NoSuchMethodException e) {
                    continue;
                }
            }
            if (fireMethod == null) {
                throw new NoSuchMethodException("ItemRenderer.renderFireInFirstPerson");
            }
        }
        GlStateManager.pushMatrix();
        GlStateManager.translate(0, -(float) fireHeight.get() / 100, 0);
        try {
            fireMethod.invoke(mc.getItemRenderer(), partialTicks);
        } finally {
            GlStateManager.popMatrix();
        }
        return true;
    }
}
