package corvid.feature;

import org.lwjgl.opengl.GL11;

import corvid.Module;
import corvid.Modules;
import corvid.Setting;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityFireworkRocket;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityItemFrame;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.monster.IMob;
import net.minecraft.entity.passive.IAnimals;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.entity.projectile.EntityFireball;
import net.minecraft.entity.projectile.EntitySnowball;
import net.minecraft.entity.projectile.EntityWitherSkull;
import net.minecraft.util.AxisAlignedBB;

/** F3 + B hitboxes in colours and line sizes of your own, each kind of entity on its own. */
public final class Hitboxes extends Module {
    private static final String[][] KINDS = {{"itemframes", "Item frames"}, {"xporbs", "XP orbs"}, {"fireworks", "Fireworks"},
        {"items", "Item drops"}, {"witherskulls", "Wither skulls"}, {"snowballs", "Snowballs"}, {"fireballs", "Fireballs"},
        {"passive", "Passive"}, {"players", "Players"}, {"arrows", "Arrows"}, {"projectiles", "Projectiles"}};
    private final Setting hideArrows = add(Setting.bool("hidestuckarrows", "Hide stuck arrows", false));
    private final Setting mainColor = add(Setting.color("maincolor", "Main hitbox colour", 0));
    private final Setting mainSize = add(Setting.number("mainsize", "Main hitbox size", 2, 1, 10, 1));
    private final Setting[] on = new Setting[KINDS.length], color = new Setting[KINDS.length], size = new Setting[KINDS.length];

    public Hitboxes() {
        super("hitboxes", "Hitbox", "F3 + B hitboxes: colour and size for each kind of entity", false);
        for (int i = 0; i < KINDS.length; i++) {
            final int k = i;
            on[i] = add(Setting.bool(KINDS[i][0], KINDS[i][1] + " hitbox", true));
            color[i] = add(Setting.color(KINDS[i][0] + "color", KINDS[i][1] + " hitbox colour", 0).showIf(() -> on[k].on()));
            size[i] = add(Setting.number(KINDS[i][0] + "size", KINDS[i][1] + " hitbox size", 2, 1, 10, 1).showIf(() -> on[k].on()));
        }
    }

    /** RenderManager.doRenderEntity's F3 + B check: off while this module draws the hitboxes itself. */
    public static boolean vanillaBoxes(RenderManager manager) {
        return manager.isDebugBoundingBox() && !Modules.hitboxes.enabled();
    }

    /** LayerArrow: true hides arrows stuck in players and mobs. */
    public static boolean hidesStuckArrows() {
        return Modules.hitboxes.enabled() && Modules.hitboxes.hideArrows.on();
    }

    /** The kind (index in KINDS) of an entity, or -1 for the main hitbox. */
    private static int kind(Entity e) {
        if (e instanceof EntityItemFrame) {
            return 0;
        }
        if (e instanceof EntityXPOrb) {
            return 1;
        }
        if (e instanceof EntityFireworkRocket) {
            return 2;
        }
        if (e instanceof EntityItem) {
            return 3;
        }
        if (e instanceof EntityWitherSkull) {
            return 4;
        }
        if (e instanceof EntitySnowball) {
            return 5;
        }
        if (e instanceof EntityFireball) {
            return 6;
        }
        if (e instanceof EntityPlayer) {
            return 8;
        }
        if (e instanceof EntityArrow) {
            return 9;
        }
        if (e instanceof net.minecraft.entity.IProjectile) {
            return 10;
        }
        if (e instanceof IAnimals && !(e instanceof IMob)) {
            return 7;
        }
        return -1;
    }

    /** After the world (RenderWorldLastEvent), with F3 + B on. */
    public void draw(float partialTicks) {
        RenderManager rm = mc.getRenderManager();
        if (!enabled() || !rm.isDebugBoundingBox() || mc.theWorld == null) {
            return;
        }
        GlStateManager.depthMask(false);
        GlStateManager.disableTexture2D();
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        try {
            for (Entity e : mc.theWorld.loadedEntityList) {
                if (e.isInvisible() || e == mc.getRenderViewEntity() && mc.gameSettings.thirdPersonView == 0) {
                    continue;
                }
                int k = kind(e);
                if (k >= 0 && !on[k].on()) {
                    continue;
                }
                double x = e.lastTickPosX + (e.posX - e.lastTickPosX) * partialTicks - rm.viewerPosX;
                double y = e.lastTickPosY + (e.posY - e.lastTickPosY) * partialTicks - rm.viewerPosY;
                double z = e.lastTickPosZ + (e.posZ - e.lastTickPosZ) * partialTicks - rm.viewerPosZ;
                if (x * x + y * y + z * z > 64 * 64 * 4) {
                    continue;
                }
                AxisAlignedBB box = e.getEntityBoundingBox().offset(x - e.posX, y - e.posY, z - e.posZ);
                int c = (k < 0 ? mainColor : color[k]).color();
                GL11.glLineWidth((float) (k < 0 ? mainSize : size[k]).get());
                RenderGlobal.drawOutlinedBoundingBox(box, c >> 16 & 0xFF, c >> 8 & 0xFF, c & 0xFF, c >>> 24);
            }
        } finally {
            GL11.glLineWidth(1);
            GlStateManager.enableTexture2D();
            GlStateManager.enableLighting();
            GlStateManager.enableCull();
            GlStateManager.disableBlend();
            GlStateManager.depthMask(true);
        }
    }
}
