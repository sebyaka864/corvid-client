package corvid.feature;

import corvid.Module;
import corvid.Setting;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.EnumParticleTypes;

/** More hit particles: sharpness (blue) on every hit, critical ones too, a few times over. */
public final class HitParticles extends Module {
    private final Setting sharpness = add(Setting.bool("sharpness", "Always sharpness particles", true));
    private final Setting critical = add(Setting.bool("critical", "Always critical particles", false));
    private final Setting times = add(Setting.number("times", "Multiplier", 1, 1, 5, 1));

    public HitParticles() {
        super("particles", "Hit Particles", "Sharpness and critical particles on every hit", false);
    }

    public void hit(Entity target) {
        if (!(target instanceof EntityLivingBase)) {
            return;
        }
        for (int i = 0; i < (int) times.get(); i++) {
            if (sharpness.on()) {
                mc.effectRenderer.emitParticleAtEntity(target, EnumParticleTypes.CRIT_MAGIC);
            }
            if (critical.on()) {
                mc.effectRenderer.emitParticleAtEntity(target, EnumParticleTypes.CRIT);
            }
        }
    }
}
