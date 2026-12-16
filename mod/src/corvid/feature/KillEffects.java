package corvid.feature;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import corvid.Module;
import corvid.Setting;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.effect.EntityLightningBolt;
import net.minecraft.entity.player.EntityPlayer;

/** A sound, and lightning if you like, when a player you hit in the last few seconds dies. Only you see and hear it. */
public final class KillEffects extends Module {
    private static final String[] SOUNDS = {"", "random.levelup", "random.orb", "random.anvil_land", "mob.wither.death", "ambient.weather.thunder"};
    private final Setting sound = add(Setting.choice("sound", "Sound", 1, "None", "Level up", "Experience orb", "Anvil", "Wither", "Thunder"));
    private final Setting lightning = add(Setting.bool("lightning", "Lightning", true));
    private final Setting mobs = add(Setting.bool("mobs", "Mobs too", false));
    private final Map<Entity, Long> hit = new HashMap<>();
    /** Self-test: kills seen. */
    public static int kills;

    public KillEffects() {
        super("killeffects", "Kill Effects", "A sound and lightning when someone you hit dies", false);
        category = "PvP";
    }

    /** You attacked it (AttackEntityEvent). */
    public void attacked(Entity target) {
        if (target instanceof EntityPlayer || mobs.on() && target instanceof EntityLivingBase) {
            hit.put(target, System.currentTimeMillis());
        }
    }

    @Override
    public void tick() {
        long now = System.currentTimeMillis();
        for (Iterator<Map.Entry<Entity, Long>> it = hit.entrySet().iterator(); it.hasNext();) {
            Map.Entry<Entity, Long> e = it.next();
            EntityLivingBase target = (EntityLivingBase) e.getKey();
            if (now - e.getValue() > 4000 || target.worldObj != mc.theWorld) {
                it.remove();
            } else if (target.getHealth() <= 0 || target.isDead) {
                it.remove();
                effect(target);
            }
        }
    }

    private void effect(EntityLivingBase target) {
        kills++;
        if (sound.index() > 0 && mc.thePlayer != null) {
            mc.thePlayer.playSound(SOUNDS[sound.index()], 1, 1);
        }
        if (lightning.on() && mc.theWorld != null) {
            mc.theWorld.addWeatherEffect(new EntityLightningBolt(mc.theWorld, target.posX, target.posY, target.posZ));
        }
    }
}
