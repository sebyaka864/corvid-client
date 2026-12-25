package corvid;

import org.lwjgl.input.Keyboard;

import corvid.gui.HudEditorScreen;
import corvid.gui.MenuScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.IChatComponent;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.client.event.DrawBlockHighlightEvent;
import net.minecraftforge.client.event.EntityViewRenderEvent;
import net.minecraftforge.client.event.FOVUpdateEvent;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.client.event.RenderBlockOverlayEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import corvid.feature.Shaders;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.InputEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/** Where the game's events reach the modules. Registered on both the Forge and the FML bus. */
public final class Events {
    private static final Minecraft mc = Minecraft.getMinecraft();
    /** Frames the HUD was drawn in; tests read it. */
    public static int hudFrames;

    /** Name Distance without OptiFine; with it, OptiFineCalls.answer asks first and takes this off the bus. */
    public static final NameTags NAME_TAGS = new NameTags();

    public static final class NameTags {
        @SubscribeEvent
        public void onNameTag(net.minecraftforge.client.event.RenderLivingEvent.Specials.Pre<net.minecraft.entity.EntityLivingBase> event) {
            if (corvid.feature.Visuals.nameHidden(event.entity)) {
                event.setCanceled(true);
            }
        }
    }

    private boolean crosshairMoved;
    /** Self-test: how far the last vanilla crosshair was moved, in GUI pixels. */
    public static float crosshairDx, crosshairDy;

    /**
     * Minecraft places its 9-pixel cross as if it were 16 wide (half a GUI pixel right of and below the middle) and
     * rounds odd scaled sizes: moved to the screen's exact middle. Undone first thing after, so other mods' drawing
     * after the crosshair is not moved.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onCrosshair(RenderGameOverlayEvent.Pre event) {
        if (crosshairMoved) {
            crosshairMoved = false;
            GlStateManager.popMatrix();
        }
        if (event.type != RenderGameOverlayEvent.ElementType.CROSSHAIRS) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        int scale = event.resolution.getScaleFactor();
        crosshairDx = centreShift(mc.displayWidth, event.resolution.getScaledWidth(), scale);
        crosshairDy = centreShift(mc.displayHeight, event.resolution.getScaledHeight(), scale);
        GlStateManager.pushMatrix();
        GlStateManager.translate(crosshairDx, crosshairDy, 0);
        crosshairMoved = true;
    }

    /** GUI pixels that move the vanilla crosshair to the window's middle, in whole screen pixels: half a pixel off, it picked up the green pixel under it in icons.png. */
    public static float centreShift(int display, int scaled, int scale) {
        return Math.round((display / (2f * scale) - (scaled / 2 + 0.5f)) * scale) / (float) scale;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onCrosshairDrawn(RenderGameOverlayEvent.Post event) {
        if (crosshairMoved && event.type == RenderGameOverlayEvent.ElementType.CROSSHAIRS) {
            crosshairMoved = false;
            GlStateManager.popMatrix();
        }
    }

    @SubscribeEvent
    public void onOverlayPre(RenderGameOverlayEvent.Pre event) {
        if (SelfTest.gpuQueries != null && event.type == RenderGameOverlayEvent.ElementType.ALL) {
            SelfTest.gpuMark(2);
        }
        // Hearts, hunger, the hotbar and the rest set white with GlStateManager, which skips it when it thinks the colour
        // is white already; on some drivers (NVIDIA) OpenGL is still on a text or glint colour then, and they came out
        // purple. Forgetting the colour first makes every element start from real white.
        GlStateManager.resetColor();
        GlStateManager.color(1, 1, 1, 1);
        if (event.type == RenderGameOverlayEvent.ElementType.ALL && Modules.damageTint.enabled()) {
            try {
                Modules.damageTint.draw(event.resolution.getScaledWidth(), event.resolution.getScaledHeight());
            } catch (RuntimeException e) {
                Failures.report(Modules.damageTint, e);
            }
        }
        if (event.type == RenderGameOverlayEvent.ElementType.ALL) {
            corvid.theme.Frost.capture();
            corvid.feature.Chat.frame();
        }
        if (event.type == RenderGameOverlayEvent.ElementType.CHAT && Modules.chatToggle.enabled()
                && Modules.chatToggle.hides()) {
            event.setCanceled(true);
            return;
        }
        if (event instanceof RenderGameOverlayEvent.Chat) {
            RenderGameOverlayEvent.Chat chat = (RenderGameOverlayEvent.Chat) event;
            corvid.feature.Chat.lifted = Modules.chat.lift(chat.posY, event.resolution.getScaledHeight());
            chat.posY -= corvid.feature.Chat.lifted;
        }
        if (event.type == RenderGameOverlayEvent.ElementType.CROSSHAIRS && net.minecraft.client.Minecraft.getMinecraft().currentScreen != null
                && !(net.minecraft.client.Minecraft.getMinecraft().currentScreen instanceof net.minecraft.client.gui.GuiChat)) {
            // No crosshair behind the inventory or a menu; chat keeps it.
            event.setCanceled(true);
            return;
        }
        if (event.type != RenderGameOverlayEvent.ElementType.CROSSHAIRS || !Modules.crosshair.replaces()) {
            return;
        }
        try {
            event.setCanceled(true);
            Modules.crosshair.draw(event.resolution.getScaledWidth(), event.resolution.getScaledHeight());
        } catch (RuntimeException e) {
            Failures.report(Modules.crosshair, e);
        }
    }

    /** After the F3 text and before the scoreboard, chat and tab list, so those stay on top of the HUD. */
    // Not LOWEST: modern189's FastDebugText is there, and what it draws it takes from everyone after it.
    @SubscribeEvent(priority = EventPriority.LOW)
    public void onDebugText(RenderGameOverlayEvent.Text event) {
        if (Modules.debugMenu.take(event.left, event.right)) {
            event.setCanceled(true);
            try {
                Modules.debugMenu.draw(false);
            } catch (RuntimeException e) {
                Failures.report(Modules.debugMenu, e);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onDebugOverMods(RenderGameOverlayEvent.Post event) {
        if (event.type == RenderGameOverlayEvent.ElementType.TEXT) {
            try {
                Modules.debugMenu.draw(true);
            } catch (RuntimeException e) {
                Failures.report(Modules.debugMenu, e);
            }
        }
    }

    @SubscribeEvent
    public void onOverlayPost(RenderGameOverlayEvent.Post event) {
        if (event.type != RenderGameOverlayEvent.ElementType.TEXT || !Modules.style.enabled()
                || mc.currentScreen instanceof HudEditorScreen
                || Modules.style.hideInF3.on() && mc.gameSettings.showDebugInfo) {
            return;
        }
        int w = event.resolution.getScaledWidth(), h = event.resolution.getScaledHeight();
        Runnable hud = () -> {
            for (HudModule module : Modules.HUD) {
                if (!module.enabled()) {
                    continue;
                }
                try {
                    if (module.visible()) {
                        module.render(w, h, false);
                    }
                } catch (RuntimeException e) {
                    Failures.report(module, e);
                }
            }
            GlStateManager.color(1, 1, 1, 1);
        };
        if (!Modules.visuals.hudCache.on() || !HudCache.draw(hud, Modules.visuals.hudRate.get())) {
            hud.run();
        }
        hudFrames++;
    }

    @SubscribeEvent
    public void onWorldLast(RenderWorldLastEvent event) {
        if (SelfTest.gpuQueries != null) {
            SelfTest.gpuMark(1);
        }
        if (mc.theWorld == null || mc.thePlayer == null) {
            return;
        }
        try {
            corvid.feature.CameraProbe.frame(event.partialTicks);
        } catch (RuntimeException e) {
            System.out.println("[corvid] camera probe: " + e);
        }
        try {
            Modules.hitboxes.draw(event.partialTicks);
        } catch (RuntimeException e) {
            Failures.report(Modules.hitboxes, e);
        }
        if (Modules.tntTimer.enabled()) {
            try {
                Modules.tntTimer.render(event.partialTicks);
            } catch (RuntimeException e) {
                Failures.report(Modules.tntTimer, e);
            }
        }
        if (Modules.chunkBorders.enabled()) {
            try {
                Modules.chunkBorders.render();
            } catch (RuntimeException e) {
                Failures.report(Modules.chunkBorders, e);
            }
        }
        if (Modules.waypoints.enabled()) {
            try {
                Modules.waypoints.render();
            } catch (RuntimeException e) {
                Failures.report(Modules.waypoints, e);
            }
        }
    }

    @SubscribeEvent
    public void onBlockOverlay(RenderBlockOverlayEvent event) {
        if (!Modules.cleanScreen.enabled()) {
            return;
        }
        try {
            if (Modules.cleanScreen.hides(event.overlayType)) {
                event.setCanceled(true);
            }
        } catch (RuntimeException e) {
            Failures.report(Modules.cleanScreen, e);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onFireOverlay(RenderBlockOverlayEvent event) {
        if (event.isCanceled() || event.overlayType != RenderBlockOverlayEvent.OverlayType.FIRE || !Modules.cleanScreen.lowersFire()) {
            return;
        }
        try {
            if (Modules.cleanScreen.drawFire(event.renderPartialTicks)) {
                event.setCanceled(true);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            Failures.report(Modules.cleanScreen, e);
        }
    }

    /** Last, so other mods drawing on the same element (Xaero's Minimap on HELMET) still draw. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onCleanScreen(RenderGameOverlayEvent.Pre event) {
        if (!Modules.cleanScreen.enabled()) {
            return;
        }
        try {
            if (Modules.cleanScreen.hides(event.type)) {
                event.setCanceled(true);
            }
        } catch (RuntimeException e) {
            Failures.report(Modules.cleanScreen, e);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onHotbar(RenderGameOverlayEvent.Pre event) {
        boolean themed = Modules.theme.enabled() && Modules.theme.hotbar.on();
        if (event.type != RenderGameOverlayEvent.ElementType.HOTBAR || !themed && !corvid.feature.Animations.hotbar()) {
            return;
        }
        try {
            if (corvid.theme.Hotbar.draw(event.resolution, event.partialTicks, themed)) {
                event.setCanceled(true);
            }
        } catch (RuntimeException e) {
            Failures.report(Modules.theme, e);
        }
    }

    @SubscribeEvent
    public void onScreenBackground(net.minecraftforge.client.event.GuiScreenEvent.BackgroundDrawnEvent event) {
        Modules.animations.inventoryBackground(event.gui);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onScreenDrawn(net.minecraftforge.client.event.GuiScreenEvent.DrawScreenEvent.Post event) {
        Modules.animations.inventoryDone(event.gui);
    }

    @SubscribeEvent
    public void onBossBar(RenderGameOverlayEvent.Pre event) {
        if (event.type != RenderGameOverlayEvent.ElementType.BOSSHEALTH || !Modules.bossBar.enabled()) {
            return;
        }
        try {
            if (Modules.bossBar.begin(event.resolution)) {
                event.setCanceled(true);
            }
        } catch (RuntimeException e) {
            Failures.report(Modules.bossBar, e);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onTabList(RenderGameOverlayEvent.Pre event) {
        if (event.type != RenderGameOverlayEvent.ElementType.PLAYER_LIST || !Modules.tabList.enabled()) {
            return;
        }
        try {
            Modules.tabList.begin(event.resolution);
        } catch (RuntimeException e) {
            Failures.report(Modules.tabList, e);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onOverlayDone(RenderGameOverlayEvent.Post event) {
        if (event.type == RenderGameOverlayEvent.ElementType.BOSSHEALTH) {
            Modules.bossBar.end();
        } else if (event.type == RenderGameOverlayEvent.ElementType.PLAYER_LIST) {
            Modules.tabList.end();
        }
    }

    @SubscribeEvent
    public void onFovUpdate(FOVUpdateEvent event) {
        if (!Modules.staticFov.enabled() || event.entity != mc.thePlayer) {
            return;
        }
        try {
            event.newfov = Modules.staticFov.fov(event.newfov);
        } catch (RuntimeException e) {
            Failures.report(Modules.staticFov, e);
        }
    }

    @SubscribeEvent
    public void onHighlight(DrawBlockHighlightEvent event) {
        if (!Modules.outline.enabled()) {
            return;
        }
        try {
            if (Modules.outline.draw(event.player, event.target, event.partialTicks)) {
                event.setCanceled(true);
            }
        } catch (RuntimeException e) {
            Failures.report(Modules.outline, e);
        }
    }

    @SubscribeEvent
    public void onFov(EntityViewRenderEvent.FOVModifier event) {
        if (!Modules.zoom.enabled()) {
            return;
        }
        try {
            event.setFOV(Modules.zoom.fov(event.getFOV()));
        } catch (RuntimeException e) {
            Failures.report(Modules.zoom, e);
        }
    }

    /** Last of all, to know whether another mod took the click for itself. */
    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public void onClick(MouseEvent event) {
        if (event.buttonstate && (event.button == 0 || event.button == 1) && Modules.cps.counts(event.isCanceled())) {
            Combat.click(event.button);
        }
    }

    @SubscribeEvent
    public void onMouse(MouseEvent event) {
        if (event.buttonstate && event.button >= 0) {
            Modules.toggleSprint.pressed(event.button - 100);
        }
        if (event.dwheel != 0 && Modules.zoom.scroll(event.dwheel)) {
            event.setCanceled(true);
        } else if (event.dwheel != 0 && event.button < 0 && Modules.visuals.noScroll.on() && mc.currentScreen == null) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onKey(InputEvent.KeyInputEvent event) {
        if (Keyboard.getEventKeyState()) {
            Modules.toggleSprint.pressed(Keyboard.getEventKey());
        }
        keys();
        Modules.toggleSprint.apply();
    }

    /** Corvid's own keys, after a key or a mouse button (Controls takes both). */
    private void keys() {
        Modules.zoom.pressed();
        if (Keys.menu.isPressed() && mc.currentScreen == null) {
            mc.displayGuiScreen(new MenuScreen(null));
        }
        if (Keys.fullbright.isPressed() && mc.currentScreen == null) {
            Modules.fullbright.setEnabled(!Modules.fullbright.enabled());
        }
        if (Keys.profile.isPressed()) {
            Profiler.record();
        }
        if (Keys.hudEditor.isPressed() && mc.currentScreen == null) {
            mc.displayGuiScreen(new HudEditorScreen(null));
        }
        if (Keys.stopwatch.isPressed() && mc.currentScreen == null) {
            Modules.stopwatch.press();
        }
        try {
            if (Keys.addWaypoint.isPressed() && mc.currentScreen == null && Modules.waypoints.enabled()) {
                Modules.waypoints.addHere(null);
            }
            if (Keys.removeWaypoint.isPressed() && mc.currentScreen == null && Modules.waypoints.enabled()) {
                Modules.waypoints.removeNearest();
            }
        } catch (RuntimeException e) {
            Failures.report(Modules.waypoints, e);
        }
        if (Keys.toggleChat.isPressed() && Modules.chatToggle.enabled()) {
            Modules.chatToggle.press();
        }
        if (Keys.shareCoordinates.isPressed() && Modules.shareCoordinates.enabled()) {
            Modules.shareCoordinates.press();
        }
        if (Keys.friends.isPressed() && mc.currentScreen == null && Modules.friendInvites.enabled()) {
            mc.displayGuiScreen(new corvid.gui.FriendsScreen(null));
        }
        if (Keys.chunkBorders.isPressed() && mc.currentScreen == null) {
            Modules.chunkBorders.setEnabled(!Modules.chunkBorders.enabled());
        }
        if (mc.currentScreen == null && Modules.autoText.enabled()) {
            try {
                Modules.autoText.keys();
            } catch (RuntimeException e) {
                Failures.report(Modules.autoText, e);
            }
        }
    }

    @SubscribeEvent
    public void onMouseInput(InputEvent.MouseInputEvent event) {
        if (org.lwjgl.input.Mouse.getEventButtonState()) {
            keys();
        }
        Modules.toggleSprint.apply();
        corvid.feature.OldAnimations.mouseClick();
    }

    private net.minecraft.world.World lastWorld;
    private int syncTicks;

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            Watchdog.beat();
            corvid.theme.Tint.tick();
            Modules.toggleSprint.apply();
            if (mc.currentScreen instanceof net.minecraft.client.gui.GuiMultiplayer) {
                corvid.theme.ServerSearch.tick();
            }
            return;
        }
        Combat.tick();
        Modules.cape.launcherChoice();
        Modules.theme.launcherChoice();
        corvid.feature.OptiFineCalls.tickBoxes();
        Profiler.tick();
        Modules.visuals.applyRawInput();
        Modules.visuals.tickPreset();
        if (++syncTicks % 40 == 0) {
            Modules.nineFix.sync();
        }
        if (mc.theWorld != lastWorld) {
            lastWorld = mc.theWorld;
            corvid.feature.OldAnimations.clearTitles();
        }
        if (mc.theWorld == null) {
            return;
        }
        for (Module module : Modules.all) {
            if (!module.enabled()) {
                continue;
            }
            try {
                module.tick();
            } catch (RuntimeException e) {
                Failures.report(module, e);
            }
        }
    }

    /** Every frame, counted for the self-test's frame rates (hudFrames stops when the HUD is off). */
    public static long renderFrames;
    /** Degrees the camera turns every frame (self-test: the view changes on every frame, as in a fight). */
    public static float spin;
    /** Off only to measure: the third person camera's sections searched from the eyes with walls stopping the search. */
    public static boolean thirdPersonThroughWalls = true;

    @SubscribeEvent
    public void onJoin(net.minecraftforge.event.entity.EntityJoinWorldEvent event) {
        net.minecraft.entity.Entity e = event.entity;
        // A spawned object keeps its last-tick position at 0,0,0 until its first tick and is drawn between the two for
        // the frames before: a fishing line stretched towards the world's corner.
        if (event.world.isRemote && !SelfTest.spawnFixOff && e.lastTickPosX == 0 && e.lastTickPosY == 0 && e.lastTickPosZ == 0) {
            e.lastTickPosX = e.prevPosX = e.posX;
            e.lastTickPosY = e.prevPosY = e.posY;
            e.lastTickPosZ = e.prevPosZ = e.posZ;
        }
    }

    @SubscribeEvent
    public void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.START && SelfTest.hookPhase >= 0) {
            SelfTest.hookProbe(event.renderTickTime);
        }
        if (event.phase == TickEvent.Phase.END) {
            try {
                Modules.crosshair.drawHidden();
            } catch (RuntimeException e) {
                Failures.report(Modules.crosshair, e);
            }
            Modules.backgroundFps.frame();
            if (SelfTest.probePhase >= 0) {
                SelfTest.probe();
            }
            if (SelfTest.arrowEntry != null) {
                SelfTest.arrowProbe();
            }
            if (SelfTest.gpuQueries != null) {
                SelfTest.gpuMark(3);
            }
            return;
        }
        renderFrames++;
        if (SelfTest.gpuQueries != null) {
            SelfTest.gpuMark(0);
        }
        if (SelfTest.frameNanos != null) {
            SelfTest.frame();
        }
        corvid.feature.ModelBatch.depth = 0;
        corvid.GlCache.clientTexture = -1;
        if (Modules.perspective.enabled()) {
            Modules.perspective.frame();
        }
        // The search for sections in view starts at the eyes and stops at walls; a camera behind (F5, Perspective)
        // sees past them, where nothing was drawn. There it goes on through walls, as when occlusion is off.
        boolean many = mc.gameSettings.thirdPersonView == 0 || !thirdPersonThroughWalls;
        if (mc.renderChunksMany != many) {
            mc.renderChunksMany = many;
            if (mc.renderGlobal != null) {
                mc.renderGlobal.setDisplayListEntitiesDirty();
            }
        }
        if (spin != 0 && mc.thePlayer != null) {
            mc.thePlayer.rotationYaw += spin;
            mc.thePlayer.prevRotationYaw = mc.thePlayer.rotationYaw;
        }
        try {
            Shaders.update();
        } catch (RuntimeException e) {
            Failures.report(Modules.menuBlur, e);
        }
        if (Modules.time.enabled()) {
            try {
                Modules.time.apply();
            } catch (RuntimeException e) {
                Failures.report(Modules.time, e);
            }
        }
    }

    @SubscribeEvent
    public void onGuiOpen(GuiOpenEvent event) {
        if (Modules.fullbright.enabled()) {
            Modules.fullbright.screen(event.gui);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onChat(ClientChatReceivedEvent event) {
        if (event.message == null || event.type == 2) {
            return;
        }
        if (Modules.autoGG.enabled()) {
            try {
                Modules.autoGG.chat(event.message.getFormattedText());
            } catch (RuntimeException e) {
                Failures.report(Modules.autoGG, e);
            }
        }
        try {
            if (Modules.chatFilter.enabled() && Modules.chatFilter.hides(event.message)) {
                event.setCanceled(true);
                return;
            }
        } catch (RuntimeException e) {
            Failures.report(Modules.chatFilter, e);
        }
        IChatComponent message = event.message;
        try {
            if (Modules.mentions.enabled()) {
                message = Modules.mentions.mark(message);
            }
        } catch (RuntimeException e) {
            Failures.report(Modules.mentions, e);
        }
        try {
            if (Modules.friends.enabled()) {
                message = Modules.friends.mark(message);
            }
        } catch (RuntimeException e) {
            Failures.report(Modules.friends, e);
        }
        try {
            if (Modules.nickHider.enabled()) {
                message = Modules.nickHider.hide(message);
            }
        } catch (RuntimeException e) {
            Failures.report(Modules.nickHider, e);
        }
        try {
            if (Modules.timestamps.enabled()) {
                message = Modules.timestamps.stamp(message);
            }
        } catch (RuntimeException e) {
            Failures.report(Modules.timestamps, e);
        }
        event.message = message;
        if (Modules.compactChat.enabled()) {
            try {
                if (Modules.compactChat.print(message)) {
                    event.setCanceled(true);
                }
            } catch (RuntimeException e) {
                Failures.report(Modules.compactChat, e);
            }
        }
    }

    @SubscribeEvent
    public void onTooltip(ItemTooltipEvent event) {
        if (Modules.durability.enabled()) {
            try {
                Modules.durability.add(event.itemStack, event.toolTip, event.showAdvancedItemTooltips);
            } catch (RuntimeException e) {
                Failures.report(Modules.durability, e);
            }
        }
        if (Modules.foodTooltip.enabled()) {
            try {
                Modules.foodTooltip.add(event.itemStack, event.toolTip);
            } catch (RuntimeException e) {
                Failures.report(Modules.foodTooltip, e);
            }
        }
    }

    @SubscribeEvent
    public void onInteract(net.minecraftforge.event.entity.player.PlayerInteractEvent event) {
        if (event.entityPlayer == mc.thePlayer && event.action != net.minecraftforge.event.entity.player.PlayerInteractEvent.Action.LEFT_CLICK_BLOCK
                && Modules.cooldowns.enabled() && event.entityPlayer.getHeldItem() != null
                && event.entityPlayer.getHeldItem().getItem() == net.minecraft.init.Items.ender_pearl) {
            Modules.cooldowns.threwPearl();
        }
    }

    @SubscribeEvent
    public void onEaten(net.minecraftforge.event.entity.player.PlayerUseItemEvent.Finish event) {
        if (event.entityPlayer == mc.thePlayer && Modules.cooldowns.enabled() && event.item != null
                && event.item.getItem() == net.minecraft.init.Items.golden_apple) {
            Modules.cooldowns.ateApple();
        }
    }

    @SubscribeEvent
    public void onAttack(AttackEntityEvent event) {
        if (event.entityPlayer != mc.thePlayer || event.target == null) {
            return;
        }
        Combat.attack(event.target);
        if (Modules.killEffects.enabled()) {
            Modules.killEffects.attacked(event.target);
        }
        if (Modules.particles.enabled()) {
            try {
                Modules.particles.hit(event.target);
            } catch (RuntimeException e) {
                Failures.report(Modules.particles, e);
            }
        }
    }
}
