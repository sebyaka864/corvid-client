package corvid.feature;

import corvid.Module;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumChatFormatting;

/** When you die, chat tells you where: only you see it. */
public final class DeathPosition extends Module {
    private boolean dead;

    public DeathPosition() {
        super("deathpos", "Death Position", "Shows where you died in chat, to find your things", true);
    }

    @Override
    public void tick() {
        if (mc.thePlayer == null) {
            return;
        }
        boolean now = mc.thePlayer.getHealth() <= 0;
        if (now && !dead) {
            ChatComponentText text = new ChatComponentText(String.format("You died at X %d, Y %d, Z %d",
                    (int) Math.floor(mc.thePlayer.posX), (int) Math.floor(mc.thePlayer.posY), (int) Math.floor(mc.thePlayer.posZ)));
            text.getChatStyle().setColor(EnumChatFormatting.GRAY);
            mc.thePlayer.addChatMessage(text);
        }
        dead = now;
    }
}
