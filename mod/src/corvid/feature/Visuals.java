package corvid.feature;

import java.lang.reflect.Field;

import corvid.Failures;
import corvid.Module;
import corvid.Modules;
import corvid.Setting;
import corvid.theme.Menus;
import net.minecraft.block.Block;
import net.minecraft.block.BlockDoublePlant;
import net.minecraft.block.BlockFence;
import net.minecraft.block.BlockFenceGate;
import net.minecraft.block.BlockFlower;
import net.minecraft.block.BlockTallGrass;
import net.minecraft.block.BlockWall;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.client.particle.EntityLavaFX;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityArmorStand;
import net.minecraft.entity.item.EntityItemFrame;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.item.ItemMap;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityMobSpawner;
import net.minecraft.tileentity.TileEntitySkull;

/**
 * The Graphics page of Corvid Options: things you can choose not to see, each only on your own screen. Blocks,
 * entities, layers and particles are skipped where Minecraft draws them (see corvid.core.ScreenTransformer); nothing
 * about the world changes, so you still walk into a hidden fence. Not in the mod menu: always on, its settings decide.
 */
public final class Visuals extends Module {
    private final Setting tallGrass = add(Setting.bool("tallgrass", "Hide Tall Grass", false));
    private final Setting doubleGrass = add(Setting.bool("doublegrass", "Hide Double Tall Grass", false));
    private final Setting flowers = add(Setting.bool("flowers", "Hide Flowers", false));
    private final Setting doubleFlowers = add(Setting.bool("doubleflowers", "Hide Double Tall Flowers", false));
    private final Setting fences = add(Setting.bool("fences", "Hide Fences and Walls", false));
    private final Setting gates = add(Setting.bool("gates", "Hide Fence Gates", false));
    private final Setting skulls = add(Setting.bool("skulls", "Hide Skulls", false));
    private final Setting armorStands = add(Setting.bool("armorstands", "Hide Armor Stands", false));
    private final Setting itemFrames = add(Setting.bool("itemframes", "Hide Item Frames", false));
    private final Setting maps = add(Setting.bool("maps", "Hide Maps in Item Frames", false));
    private final Setting stuckArrows = add(Setting.bool("stuckarrows", "Hide Stuck Arrows", false));
    private final Setting groundArrows = add(Setting.bool("groundarrows", "Hide Ground Arrows", false));
    private final Setting lava = add(Setting.bool("lava", "Hide Lava Particles", false));
    private final Setting breaking = add(Setting.bool("breaking", "Hide Block Break Particles", false));
    private final Setting spawnerMob = add(Setting.bool("spawnermob", "Hide Mob in Spawner", false));
    public final Setting noScroll = add(Setting.bool("noscroll", "Disable Scroll Wheel", false));
    private String blocks;
    private Field inGround;

    public Visuals() {
        super("graphics", "Graphics", "Things you can choose not to see", true);
        listed = false;
    }

    private static Visuals m() {
        return Modules.visuals;
    }

    private static boolean ready() {
        return Menus.ready && m().enabled();
    }

    /** Hidden blocks are left out when chunks are built, so changing them rebuilds what you see. */
    @Override
    public void tick() {
        String now = "" + tallGrass.on() + doubleGrass.on() + flowers.on() + doubleFlowers.on() + fences.on() + gates.on();
        if (blocks != null && !blocks.equals(now) && mc.renderGlobal != null) {
            mc.renderGlobal.loadRenderers();
        }
        blocks = now;
    }

    /** BlockRendererDispatcher.renderBlock: true leaves the block out. */
    public static boolean block(IBlockState state) {
        if (!ready()) {
            return false;
        }
        Visuals v = m();
        Block b = state.getBlock();
        if (b instanceof BlockTallGrass) {
            return v.tallGrass.on();
        }
        if (b instanceof BlockDoublePlant) {
            BlockDoublePlant.EnumPlantType type = state.getValue(BlockDoublePlant.VARIANT);
            boolean grass = type == BlockDoublePlant.EnumPlantType.GRASS || type == BlockDoublePlant.EnumPlantType.FERN;
            return grass ? v.doubleGrass.on() : v.doubleFlowers.on();
        }
        if (b instanceof BlockFlower) {
            return v.flowers.on();
        }
        if (b instanceof BlockFence || b instanceof BlockWall) {
            return v.fences.on();
        }
        return b instanceof BlockFenceGate && v.gates.on();
    }

    /** RenderManager.doRenderEntity: true skips the entity. */
    public static boolean entity(Entity e) {
        if (!ready()) {
            return false;
        }
        Visuals v = m();
        if (e instanceof EntityArmorStand) {
            return v.armorStands.on();
        }
        if (e instanceof EntityItemFrame) {
            return v.itemFrames.on();
        }
        return e instanceof EntityArrow && v.groundArrows.on() && v.inGround((EntityArrow) e);
    }

    private boolean inGround(EntityArrow arrow) {
        try {
            if (inGround == null) {
                try {
                    inGround = EntityArrow.class.getDeclaredField("field_70254_i");
                } catch (NoSuchFieldException e) {
                    inGround = EntityArrow.class.getDeclaredField("inGround");
                }
                inGround.setAccessible(true);
            }
            return inGround.getBoolean(arrow);
        } catch (ReflectiveOperationException | RuntimeException e) {
            Failures.report(this, e);
            groundArrows.set(0);
            return false;
        }
    }

    /** RenderItemFrame.renderItem: true draws the frame without its map. */
    public static boolean frameItem(EntityItemFrame frame) {
        return ready() && m().maps.on() && frame.getDisplayedItem() != null && frame.getDisplayedItem().getItem() instanceof ItemMap;
    }

    /** LayerArrow.doRenderLayer: true hides arrows stuck in players and mobs. */
    public static boolean stuckArrows() {
        return ready() && m().stuckArrows.on();
    }

    /** TileEntityRendererDispatcher.renderTileEntityAt: skulls, and the mob turning inside a spawner. */
    public static boolean tileEntity(TileEntity t) {
        return ready() && (t instanceof TileEntitySkull && m().skulls.on() || t instanceof TileEntityMobSpawner && m().spawnerMob.on());
    }

    /** EffectRenderer.addEffect: true drops the particle. */
    public static boolean particle(EntityFX fx) {
        return ready() && fx instanceof EntityLavaFX && m().lava.on();
    }

    /** EffectRenderer.addBlockDestroyEffects / addBlockHitEffects. */
    public static boolean breaking() {
        return ready() && m().breaking.on();
    }
}
