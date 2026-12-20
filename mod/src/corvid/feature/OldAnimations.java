package corvid.feature;

import java.lang.reflect.Field;

import org.lwjgl.opengl.GL11;

import corvid.Failures;
import corvid.Module;
import corvid.Modules;
import corvid.Setting;
import corvid.theme.Menus;
import net.minecraft.block.Block;
import net.minecraft.block.BlockCarpet;
import net.minecraft.block.BlockChest;
import net.minecraft.block.BlockDispenser;
import net.minecraft.block.BlockEnderChest;
import net.minecraft.block.BlockFence;
import net.minecraft.block.BlockFenceGate;
import net.minecraft.block.BlockFurnace;
import net.minecraft.block.BlockPumpkin;
import net.minecraft.block.BlockSnow;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.ItemRenderer;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.resources.model.IBakedModel;
import net.minecraft.entity.Entity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemPotion;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraftforge.client.ForgeHooksClient;

/**
 * 1.7's look: items held and swung as in 1.7, hitboxes, hearts, the inventory, sneaking, thrown items and more. Only
 * what you see changes; nothing extra is sent to the server. Minecraft calls in here from the places
 * corvid.core.ScreenTransformer hooks.
 */
public final class OldAnimations extends Module {
    private final Setting hitbox = add(Setting.bool("hitbox", "Hitbox", true).about("Hitboxes from 1.7"));
    private final Setting noShake = add(Setting.bool("noshake", "No Shaking", false).about("No screen shake when you take damage"));
    private final Setting shake = add(Setting.number("shake", "Shaking Intensity", 100, 0, 200, 5).showIf(() -> !noShake.on()));
    private final Setting inventory = add(Setting.bool("inventory", "Inventory", true).about("Centered inventory, as in 1.7"));
    private final Setting hearts = add(Setting.bool("hearts", "Health Animation", true).about("Hearts blink as in 1.7"));
    private final Setting redArmor = add(Setting.bool("redarmor", "Damage Animation", true).about("Red hit tint on armor, as in 1.7"));
    private final Setting sneak = add(Setting.bool("sneak", "Sneaking", true).about("Smooth sneaking from 1.7"));
    private final Setting glint = add(Setting.bool("glint", "Old Enchant Glint", true));
    private final Setting skins18 = add(Setting.bool("skins18", "1.8 Skins", true).about("Slim arm skins, added in 1.8"));
    private final Setting itemPosition = add(Setting.bool("itemposition", "Item Hold", true));
    private final Setting itemSwitch = add(Setting.bool("itemswitch", "Item Switch", true));
    private final Setting blockHit = add(Setting.bool("blockhit", "Block Hit", true).about("Swords and bows, as in 1.7"));
    private final Setting eat = add(Setting.bool("eat", "Eat", true).about("Eating and drinking from 1.7"));
    private final Setting projectiles = add(Setting.bool("projectiles", "Throwing", false));
    private final Setting rod = add(Setting.bool("rod", "Fishing Rod", true).about("Holding position from 1.7").showIf(() -> itemPosition.on()));
    private final Setting bow = add(Setting.bool("bow", "Bow Animation", true));
    private final Setting alwaysSwing = add(Setting.bool("alwaysswing", "Always Swing", true).about("No delay on the hit animation"));
    private final Setting leftHand = add(Setting.bool("lefthand", "Left Handed", false).section(""));

    public OldAnimations() {
        super("oldanimations", "Animations", "1.7's item positions, swings, hitboxes, hearts, inventory, sneaking and more", false);
        category = "PvP";
    }

    private static boolean on(Setting s) {
        return Menus.ready && Modules.oldAnimations.enabled() && s.on();
    }

    private static OldAnimations m() {
        return Modules.oldAnimations;
    }

    public static final int BLOCK = 0, EAT = 1, BOW = 2;

    /** The swing an item in use is drawn with (kind: BLOCK, EAT or BOW); Minecraft 1.8 always uses 0. */
    public static float swing(float swing, int kind) {
        return on(kind == EAT ? m().eat : m().blockHit) ? swing : 0;
    }

    private static boolean stretching;

    /**
     * Around ItemRenderer.doBowTransformations' pull stretch: 1.7 stretched the bow along its own length (turned back by
     * its sprite angles, then forward again); 1.8 dropped the turns, so the drawn bow stretched towards the camera.
     */
    public static void bowStretchBegin() {
        stretching = on(m().bow);
        if (stretching) {
            GlStateManager.rotate(-335, 0, 0, 1);
            GlStateManager.rotate(-50, 0, 1, 0);
            GlStateManager.translate(0, 0.5f, 0);
        }
    }

    public static void bowStretchEnd() {
        if (stretching) {
            stretching = false;
            GlStateManager.translate(0, -0.5f, 0);
            GlStateManager.rotate(50, 0, 1, 0);
            GlStateManager.rotate(335, 0, 0, 1);
        }
    }

    /** AbstractClientPlayer.getSkinType: 1.7 had no slim arms. */
    public static String skinType(String type) {
        return Menus.ready && m().enabled() && !m().skins18.on() ? "default" : type;
    }

    /** LayerArmorBase.shouldCombineTextures: true lets the hurt tint reach the armour, as in 1.7. */
    public static boolean redArmor() {
        return on(m().redArmor);
    }

    private static float eye = -1, prevEye;

    @Override
    public void tick() {
        EntityPlayerSP player = mc.thePlayer;
        if (player == null) {
            return;
        }
        float target = player.getEyeHeight();
        prevEye = eye < 0 ? target : eye;
        // As 1.7 (and Sk1er's and Polyfrost's Old Animations): down at once, up closing 60% of the gap each tick.
        eye = eye < 0 || !sneak.on() || target <= eye || target - eye > 0.5f ? target : target - (target - eye) * 0.4f;
        boolean attack = mc.gameSettings.keyBindAttack.isKeyDown() && mc.currentScreen == null;
        boolean onBlock = mc.objectMouseOver != null && mc.objectMouseOver.typeOfHit == net.minecraft.util.MovingObjectPosition.MovingObjectType.BLOCK;
        if (alwaysSwing.on() && player.isUsingItem() && attack && onBlock) {
            int end = player.isPotionActive(net.minecraft.potion.Potion.digSpeed) ? 5 - player.getActivePotionEffect(net.minecraft.potion.Potion.digSpeed).getAmplifier()
                    : player.isPotionActive(net.minecraft.potion.Potion.digSlowdown) ? 8 + player.getActivePotionEffect(net.minecraft.potion.Potion.digSlowdown).getAmplifier() * 2 : 6;
            if (!player.isSwingInProgress || player.swingProgressInt >= end / 2 || player.swingProgressInt < 0) {
                player.swingProgressInt = -1;
                player.isSwingInProgress = true;
            }
        }
    }

    /**
     * A mouse event: an attack click while you block, eat or draw swings the arm at once, as 1.7 did (1.8 skips the
     * swing then). From the event, not the tick, so no click is late or lost between ticks.
     */
    public static void mouseClick() {
        EntityPlayerSP player = mc.thePlayer;
        if (player != null && mc.currentScreen == null && player.isUsingItem() && on(m().alwaysSwing)
                && org.lwjgl.input.Mouse.getEventButtonState() && org.lwjgl.input.Mouse.getEventButton() - 100 == mc.gameSettings.keyBindAttack.getKeyCode()) {
            player.swingProgressInt = -1;
            player.isSwingInProgress = true;
        }
    }

    /**
     * EntityLivingBase.swingItem, first: your own swing starts over at once, where Minecraft lets one past its half
     * finish first. Only the drawn arm: the game swings (and tells the server) exactly as it did.
     */
    public static void swingStart(net.minecraft.entity.EntityLivingBase entity) {
        if (entity == mc.thePlayer && on(m().alwaysSwing)) {
            entity.swingProgressInt = -1;
        }
    }

    /** EntityRenderer.orientCamera's eye height: eased when you sneak or stand up. */
    public static float eyeHeight(Entity entity, float partialTicks) {
        if (!on(m().sneak) || entity != mc.thePlayer || eye < 0) {
            return entity.getEyeHeight();
        }
        return prevEye + (eye - prevEye) * partialTicks;
    }

    /** EntityRenderer.hurtCameraEffect: how far the screen tilts when you are hit (Minecraft's is 14). */
    public static float shake(float tilt) {
        if (!Menus.ready || !m().enabled()) {
            return tilt;
        }
        return m().noShake.on() ? 0 : (float) (tilt * m().shake.get() / 100);
    }

    /** RenderManager.renderDebugBoundingBox: true when the 1.7 box (no eye line, no look line) was drawn. */
    public static boolean hitbox(Entity entity, double x, double y, double z) {
        if (!on(m().hitbox)) {
            return false;
        }
        GlStateManager.depthMask(false);
        GlStateManager.disableTexture2D();
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        GlStateManager.disableBlend();
        AxisAlignedBB b = entity.getEntityBoundingBox();
        RenderGlobal.drawOutlinedBoundingBox(new AxisAlignedBB(b.minX - entity.posX + x, b.minY - entity.posY + y,
                b.minZ - entity.posZ + z, b.maxX - entity.posX + x, b.maxY - entity.posY + y, b.maxZ - entity.posZ + z),
                255, 255, 255, 255);
        GlStateManager.enableTexture2D();
        GlStateManager.enableLighting();
        GlStateManager.enableCull();
        GlStateManager.disableBlend();
        GlStateManager.depthMask(true);
        return true;
    }

    /** InventoryEffectRenderer.updateActivePotionEffects: true keeps the inventory centred with effects on. */
    public static boolean centeredInventory() {
        return on(m().inventory);
    }

    public static boolean hasEffects() {
        return mc.thePlayer != null && !mc.thePlayer.getActivePotionEffects().isEmpty();
    }

    /** GuiIngameForge.renderHealth's "highlight": in 1.7 hearts blink only while you are hurt, not when you heal. */
    public static boolean hearts(boolean highlight) {
        if (!on(m().hearts) || mc.thePlayer == null) {
            return highlight;
        }
        int t = mc.thePlayer.hurtResistantTime;
        return t >= 10 && t / 3 % 2 == 1;
    }

    /** A server's title stays on screen after you leave it (into singleplayer, say): it goes with the world. */
    public static void clearTitles() {
        if (mc.ingameGUI != null) {
            mc.ingameGUI.displayTitle(null, null, -1, -1, -1);
        }
    }

    /** LayerArmorBase.renderGlint's colour: Glint Colour's for the purple glint, anything else as it was. */
    public static void armorGlint(float r, float g, float b, float a) {
        if (Modules.glintColour.enabled() && r != 1) {
            int c = Modules.glintColour.colour();
            GlStateManager.color((c >> 16 & 0xFF) / 255f * 0.76f, (c >> 8 & 0xFF) / 255f * 0.76f, (c & 0xFF) / 255f * 0.76f, a);
            return;
        }
        GlStateManager.color(r, g, b, a);
    }

    public static int glintColor(int color) {
        if (Modules.glintColour.enabled()) {
            return Modules.glintColour.colour();
        }
        return on(m().glint) ? 0xFF61309B : color;
    }

    /** ModelBiped.setRotationAngles, at the end: 1.7 did not turn a blocking arm inwards. */
    public static void pose(ModelBiped model) {
        if (model.heldItemRight == 3 && on(m().blockHit)) {
            model.bipedRightArm.rotateAngleY += (float) (Math.PI / 6);
        }
    }

    /** ItemRenderer.renderItemInFirstPerson, first and before it returns: a mirror for the left hand. */
    public static void handBegin() {
        if (on(m().leftHand)) {
            mirrored = true;
            GlStateManager.scale(-1, 1, 1);
            GL11.glFrontFace(GL11.GL_CW);
        }
        sized = Modules.itemSize.enabled();
        if (sized) {
            GlStateManager.pushMatrix();
            Modules.itemSize.apply();
        }
    }

    private static boolean sized;

    private static boolean mirrored;

    public static void handEnd() {
        if (sized) {
            sized = false;
            GlStateManager.popMatrix();
        }
        if (mirrored) {
            mirrored = false;
            GlStateManager.scale(-1, 1, 1);
            GL11.glFrontFace(GL11.GL_CCW);
        }
    }

    private static ItemStack rendering;
    private static net.minecraft.entity.EntityLivingBase holder;

    /** RenderItem.renderItemModelForEntity, first: who holds the item about to be drawn. */
    public static void holder(net.minecraft.entity.EntityLivingBase entity) {
        holder = entity;
    }

    /** RenderItem.renderItemModelTransform, first: the stack about to be drawn. */
    public static void stack(ItemStack stack) {
        rendering = stack;
    }

    /**
     * Replaces ForgeHooksClient.handleCameraTransforms in RenderItem.renderItemModelTransform. For a flat item in
     * first person, Minecraft's own placement is skipped and 1.7's used instead: after the 0.4 scale both versions
     * share, 1.7 drew a 1x1 sprite with translate(0, -0.3, 0), scale 1.5, rotate 50 about Y and 335 about Z, then
     * translate(-0.9375, -0.0625, 0), the sprite's right edge at x 0 (and a fishing rod turned 180 about Y first).
     * Minecraft 1.8 draws the item's model at half size around its centre after doubling it, so those undo first.
     */
    public static IBakedModel cameraTransforms(IBakedModel model, ItemCameraTransforms.TransformType type) {
        ItemStack stack = rendering;
        rendering = null;
        net.minecraft.entity.EntityLivingBase by = holder;
        holder = null;
        if (type == ItemCameraTransforms.TransformType.THIRD_PERSON && stack != null && on(m().blockHit)
                && by instanceof net.minecraft.entity.player.EntityPlayer && ((net.minecraft.entity.player.EntityPlayer) by).getItemInUseCount() > 0
                && stack.getItemUseAction() == net.minecraft.item.EnumAction.BLOCK) {
            // 1.7's sword held flat while blocking, as Sk1er's Old Animations puts it.
            IBakedModel shown = ForgeHooksClient.handleCameraTransforms(model, type);
            GlStateManager.translate(-0.15f, -0.2f, 0);
            GlStateManager.rotate(70, 1, 0, 0);
            GlStateManager.translate(0.119f, 0.2f, -0.024f);
            return shown;
        }
        if (type != ItemCameraTransforms.TransformType.FIRST_PERSON || stack == null || stack.getItem() == null
                || !on(m().itemPosition) || model.isBuiltInRenderer()) {
            return ForgeHooksClient.handleCameraTransforms(model, type);
        }
        Item item = stack.getItem();
        if (model.isGui3d()) {
            Block block = item instanceof ItemBlock ? ((ItemBlock) item).getBlock() : null;
            if (block != null && !(block instanceof BlockFurnace || block instanceof BlockDispenser || block instanceof BlockPumpkin
                    || block instanceof BlockChest || block instanceof BlockEnderChest || block instanceof BlockFence
                    || block instanceof BlockFenceGate || block instanceof BlockCarpet || block instanceof BlockSnow)) {
                GlStateManager.rotate(90, 0, 1, 0);
            }
            return ForgeHooksClient.handleCameraTransforms(model, type);
        }
        boolean isRod = item.shouldRotateAroundWhenRendering();
        if (isRod && !m().rod.on()) {
            return ForgeHooksClient.handleCameraTransforms(model, type);
        }
        GlStateManager.pushMatrix();
        IBakedModel shown = ForgeHooksClient.handleCameraTransforms(model, type);
        GlStateManager.popMatrix();
        GlStateManager.scale(0.5f, 0.5f, 0.5f);
        if (isRod) {
            GlStateManager.rotate(180, 0, 1, 0);
        }
        GlStateManager.translate(0, -0.3f, 0);
        GlStateManager.scale(1.5f, 1.5f, 1.5f);
        GlStateManager.rotate(50, 0, 1, 0);
        GlStateManager.rotate(335, 0, 0, 1);
        GlStateManager.translate(-0.9375f, -0.0625f, 0);
        GlStateManager.translate(1, 0, 0.5f - 1 / 32f);
        GlStateManager.rotate(180, 0, 1, 0);
        GlStateManager.translate(0.5f, 0.5f, 0.5f);
        GlStateManager.scale(2, 2, 2);
        return shown;
    }

    /** RenderSnowball.doRender's item: 1.7 drew a flat picture twice the size, a little higher. */
    public static void projectile(RenderItem renderer, ItemStack stack, ItemCameraTransforms.TransformType type) {
        if (!on(m().projectiles) || stack == null || stack.getItem() == null) {
            renderer.renderItem(stack, type);
            return;
        }
        Item item = stack.getItem();
        // 1.7 turned the sprite by 180 - yaw where 1.8 turns by -yaw: without the half turn the camera sees its back,
        // which face culling drops, and thrown eggs, snowballs and pearls vanished.
        GlStateManager.rotate(180, 0, 1, 0);
        if (item instanceof ItemPotion) {
            int color = item.getColorFromItemStack(stack, 0);
            sprite(mc.getTextureMapBlocks().getAtlasSprite("minecraft:items/potion_overlay"), color);
            sprite(mc.getTextureMapBlocks().getAtlasSprite("minecraft:items/potion_bottle_splash"), 0xFFFFFF);
        } else {
            sprite(renderer.getItemModelMesher().getParticleIcon(item, stack.getMetadata()), 0xFFFFFF);
        }
    }

    private static void sprite(TextureAtlasSprite icon, int color) {
        GlStateManager.color((color >> 16 & 0xFF) / 255f, (color >> 8 & 0xFF) / 255f, (color & 0xFF) / 255f, 1);
        Tessellator tessellator = Tessellator.getInstance();
        WorldRenderer w = tessellator.getWorldRenderer();
        w.begin(7, DefaultVertexFormats.POSITION_TEX_NORMAL);
        w.pos(-0.5, -0.25, 0).tex(icon.getMinU(), icon.getMaxV()).normal(0, 1, 0).endVertex();
        w.pos(0.5, -0.25, 0).tex(icon.getMaxU(), icon.getMaxV()).normal(0, 1, 0).endVertex();
        w.pos(0.5, 0.75, 0).tex(icon.getMaxU(), icon.getMinV()).normal(0, 1, 0).endVertex();
        w.pos(-0.5, 0.75, 0).tex(icon.getMinU(), icon.getMinV()).normal(0, 1, 0).endVertex();
        tessellator.draw();
        GlStateManager.color(1, 1, 1, 1);
    }

    private static Field toRender, progress, prevProgress, slot;

    private static Field field(String srg, String name) throws NoSuchFieldException {
        Field f;
        try {
            f = ItemRenderer.class.getDeclaredField(srg);
        } catch (NoSuchFieldException e) {
            f = ItemRenderer.class.getDeclaredField(name);
        }
        f.setAccessible(true);
        return f;
    }

    /**
     * ItemRenderer.updateEquippedItem: true when done here the 1.7 way. 1.8 lowers and raises the item again whenever
     * its stack changes at all (a server rewriting its lore, one thrown from it); 1.7 only on a different item, damage
     * or slot.
     */
    public static boolean equip(ItemRenderer renderer) {
        if (!on(m().itemSwitch) || mc.thePlayer == null) {
            return false;
        }
        try {
            if (slot == null) {
                toRender = field("field_78453_b", "itemToRender");
                progress = field("field_78454_c", "equippedProgress");
                prevProgress = field("field_78451_d", "prevEquippedProgress");
                slot = field("field_78450_g", "equippedItemSlot");
            }
            float equipped = progress.getFloat(renderer);
            prevProgress.setFloat(renderer, equipped);
            ItemStack shown = (ItemStack) toRender.get(renderer);
            ItemStack held = mc.thePlayer.inventory.getCurrentItem();
            int current = mc.thePlayer.inventory.currentItem;
            boolean same = slot.getInt(renderer) == current && held == shown;
            if (shown == null && held == null) {
                same = true;
            }
            if (held != null && shown != null && held != shown && held.getItem() == shown.getItem()
                    && held.getItemDamage() == shown.getItemDamage()) {
                toRender.set(renderer, held);
                same = true;
            }
            equipped += Math.max(-0.4f, Math.min(0.4f, (same ? 1 : 0) - equipped));
            progress.setFloat(renderer, equipped);
            if (equipped < 0.1f) {
                toRender.set(renderer, held);
                slot.setInt(renderer, current);
            }
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            Failures.report(m(), e);
            m().itemSwitch.set(0);
            return false;
        }
    }
}
