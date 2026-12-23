package corvid;

import java.util.ArrayDeque;
import java.util.Deque;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;

public final class Combat {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final Deque<Long> left = new ArrayDeque<Long>(), right = new ArrayDeque<Long>();

    /** The last click of each button that is more than a second ago. */
    private static final long[] gone = new long[2];

    public static double reach = -1;
    public static long reachTime;
    public static int combo;
    public static long lastHit;
    private static EntityLivingBase target;
    private static long attackTime;
    private static int targetHurt, ownHurt;

    private Combat() {
    }

    public static void click(int button) {
        long now = System.currentTimeMillis();
        (button == 0 ? left : right).addLast(now);
        // Pruned here too: with the CPS displays off nothing else reads them, and they would pile up all session.
        cps(button);
    }

    public static int cps(int button) {
        Deque<Long> clicks = button == 0 ? left : right;
        long limit = System.currentTimeMillis() - 1000;
        while (!clicks.isEmpty() && clicks.peekFirst() < limit) {
            gone[button] = clicks.removeFirst();
        }
        return clicks.size();
    }

    /** As cps, with the part of the time between two clicks that is left: it falls smoothly instead of a whole click at a time. */
    public static double rate(int button) {
        int n = cps(button);
        long first = n == 0 ? 0 : (button == 0 ? left : right).peekFirst(), before = gone[button];
        long limit = System.currentTimeMillis() - 1000;
        return n == 0 || first - before > 1000 || first <= before ? n : n - Math.max(0, limit - before) / (double) (first - before);
    }

    /** The player swung at an entity; whether it was a hit shows the next ticks, when its hurt animation starts. */
    public static void attack(Entity entity) {
        MovingObjectPosition over = mc.objectMouseOver;
        if (over != null && over.typeOfHit == MovingObjectPosition.MovingObjectType.ENTITY && over.entityHit == entity
                && over.hitVec != null) {
            Vec3 eyes = mc.thePlayer.getPositionEyes(1.0F);
            reach = eyes.distanceTo(over.hitVec);
            reachTime = System.currentTimeMillis();
        }
        if (entity instanceof EntityLivingBase) {
            target = (EntityLivingBase) entity;
            targetHurt = target.hurtTime;
            attackTime = System.currentTimeMillis();
        }
    }

    public static void tick() {
        long now = System.currentTimeMillis();
        if (mc.thePlayer == null) {
            combo = 0;
            return;
        }
        int hurt = mc.thePlayer.hurtTime;
        if (hurt > ownHurt) {
            combo = 0;
        }
        ownHurt = hurt;
        if (target != null) {
            if (target.hurtTime > targetHurt && now - attackTime < 600) {
                combo++;
                lastHit = now;
                target = null;
            } else if (now - attackTime >= 600 || target.isDead) {
                target = null;
            } else {
                targetHurt = target.hurtTime;
            }
        }
        if (combo > 0 && now - lastHit > 2500) {
            combo = 0;
        }
    }
}
