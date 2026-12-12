package corvid.feature;

import corvid.Module;
import corvid.Setting;
import net.minecraftforge.client.event.RenderBlockOverlayEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent.ElementType;

/** Hides overlays that cover the screen; what they tell you is still on the HUD (fire: burning hearts). */
public final class CleanScreen extends Module {
    private final Setting fire = add(Setting.bool("fire", "Fire on screen", true));
    private final Setting pumpkin = add(Setting.bool("pumpkin", "Pumpkin overlay", true));
    private final Setting water = add(Setting.bool("water", "Underwater overlay", false));
    private final Setting portal = add(Setting.bool("portal", "Portal and nausea swirl", false));
    private final Setting boss = add(Setting.bool("boss", "Boss health bar", false));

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
            case BOSSHEALTH:
                return boss.on();
            default:
                return false;
        }
    }

    public boolean hides(RenderBlockOverlayEvent.OverlayType type) {
        return type == RenderBlockOverlayEvent.OverlayType.FIRE ? fire.on()
                : type == RenderBlockOverlayEvent.OverlayType.WATER && water.on();
    }
}
