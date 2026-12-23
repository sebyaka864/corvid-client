package corvid;

import corvid.gui.MenuScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.gui.GuiControls;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraft.client.gui.GuiIngameMenu;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraftforge.client.event.EntityViewRenderEvent;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/** Events for the fog, sound, camera and screen modules; each one switches itself off if it fails. */
public final class ExtraEvents {
    private final Minecraft mc = Minecraft.getMinecraft();

    @SubscribeEvent
    public void onFogColour(EntityViewRenderEvent.FogColors event) {
        float[] c = Modules.time.fog();
        if (c != null) {
            event.red = c[0];
            event.green = c[1];
            event.blue = c[2];
        }
    }

    @SubscribeEvent
    public void onFog(EntityViewRenderEvent.RenderFogEvent event) {
        if (Modules.fog.enabled()) {
            try {
                Modules.fog.render(event.fogMode, event.farPlaneDistance);
            } catch (RuntimeException e) {
                Failures.report(Modules.fog, e);
            }
        }
    }

    @SubscribeEvent
    public void onFogColor(EntityViewRenderEvent.FogColors event) {
        if (Modules.fog.enabled()) {
            try {
                float[] c = Modules.fog.colour(event.red, event.green, event.blue, (float) event.renderPartialTicks);
                if (c != null) {
                    event.red = c[0];
                    event.green = c[1];
                    event.blue = c[2];
                }
            } catch (RuntimeException e) {
                Failures.report(Modules.fog, e);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public void onSound(PlaySoundEvent event) {
        if (Modules.soundFilter.enabled() && event.name != null) {
            try {
                if (Modules.soundFilter.mutes(event.name)) {
                    event.result = null;
                }
            } catch (RuntimeException e) {
                Failures.report(Modules.soundFilter, e);
            }
        }
    }

    @SubscribeEvent
    public void onAttack(AttackEntityEvent event) {
        if (Modules.hitSounds.enabled() && event.entityPlayer == mc.thePlayer) {
            try {
                Modules.hitSounds.hit();
            } catch (RuntimeException e) {
                Failures.report(Modules.hitSounds, e);
            }
        }
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            corvid.feature.ChunkSearch.entities(false);
            corvid.feature.Lagback.tick();
            corvid.feature.Culling.ticks++;
        }
        if (event.phase == TickEvent.Phase.END && Modules.reconnect.enabled()) {
            Modules.reconnect.remember();
        }
    }

    @SubscribeEvent
    public void onWorldLast(RenderWorldLastEvent event) {
        if (Modules.ownNametag.enabled() && mc.thePlayer != null) {
            try {
                Modules.ownNametag.render(event.partialTicks);
            } catch (RuntimeException e) {
                Failures.report(Modules.ownNametag, e);
            }
        }
    }

    private static final int CORVID_BUTTON = 0x6d1893, FRIENDS_BUTTON = 0x6d1897;

    @SubscribeEvent
    public void onRenderTickEnd(TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            corvid.theme.Closing.draw();
            try {
                if (HudOverlay.cachedFrame != Events.renderFrames || net.minecraft.client.Minecraft.getMinecraft().currentScreen != null) {
                    Toasts.draw();
                }
            } catch (RuntimeException e) {
                System.out.println("[corvid] toasts: " + e);
            }
        }
    }

    @SubscribeEvent
    public void onGuiOpen(GuiOpenEvent event) {
        if (event.gui != null) {
            net.minecraft.client.gui.GuiScreen replaced = corvid.theme.ServerScreens.replace(event.gui);
            if (replaced != null) {
                event.gui = replaced;
            }
        }
        if (event.gui instanceof GuiControls) {
            try {
                Keys.dropEmptyCategories();
            } catch (RuntimeException e) {
                System.out.println("[corvid] key categories: " + e);
            }
        }
    }

    /** Last: another mod may cancel it or put another screen in its place. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onScreenChange(GuiOpenEvent event) {
        corvid.theme.Closing.screen(mc.currentScreen, event.gui);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onControlsInit(GuiScreenEvent.InitGuiEvent.Pre event) {
        if (event.gui instanceof GuiControls) {
            Keys.hideFromControls();
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onControlsMade(GuiScreenEvent.InitGuiEvent.Post event) {
        Keys.backAfterControls();
    }

    /** Controls' Reset Keys (201) went through every key, Corvid's own too, which are set in Corvid's settings instead. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onControlsReset(GuiScreenEvent.ActionPerformedEvent.Pre event) {
        if (event.gui instanceof GuiControls && event.button.id == 201) {
            Keys.hideFromControls();
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onControlsResetDone(GuiScreenEvent.ActionPerformedEvent.Post event) {
        if (event.gui instanceof GuiControls) {
            Keys.backAfterControls();
        }
    }

    /**
     * Create New World: the lines under Game Mode, Generate Structures and Allow Cheats sat a pixel or two from the
     * buttons around them in Corvid's taller font. The buttons move away from the lines, which Minecraft draws at fixed heights.
     */
    @SubscribeEvent
    public void onCreateWorld(GuiScreenEvent.InitGuiEvent.Post event) {
        if (!(event.gui instanceof net.minecraft.client.gui.GuiCreateWorld)) {
            return;
        }
        for (GuiButton b : event.buttonList) {
            switch (b.id) {
                case 2:
                    b.yPosition -= 4;
                    break;
                case 3:
                    b.yPosition += 6;
                    break;
                case 4:
                case 5:
                    b.yPosition -= 3;
                    break;
                case 6:
                case 7:
                    b.yPosition -= 5;
                    break;
                default:
                    break;
            }
        }
    }

    /**
     * Select a Preset (superflat): the text box sat under its label with no gap and the list began right under the
     * second label. Both move down; the labels are drawn at fixed heights.
     */
    @SubscribeEvent
    public void onPresets(GuiScreenEvent.InitGuiEvent.Post event) {
        if (!(event.gui instanceof net.minecraft.client.gui.GuiFlatPresets)) {
            return;
        }
        try {
            for (java.lang.reflect.Field f : net.minecraft.client.gui.GuiFlatPresets.class.getDeclaredFields()) {
                f.setAccessible(true);
                Object v = f.get(event.gui);
                if (v instanceof net.minecraft.client.gui.GuiTextField) {
                    ((net.minecraft.client.gui.GuiTextField) v).yPosition = 43;
                } else if (v instanceof net.minecraft.client.gui.GuiSlot) {
                    java.lang.reflect.Field top = null;
                    for (String n : new String[] {"field_148153_b", "top"}) {
                        try {
                            top = net.minecraft.client.gui.GuiSlot.class.getDeclaredField(n);
                        } catch (NoSuchFieldException e) {
                            continue;
                        }
                    }
                    if (top != null) {
                        top.setAccessible(true);
                        top.setInt(v, 90);
                    }
                }
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            System.out.println("[corvid] presets layout: " + e);
        }
    }

    private static String friendsLabel() {
        int n = corvid.feature.FriendInvites.news();
        return n == 0 ? "Friends" : "Friends \u00a7c(" + n + ")";
    }

    @SubscribeEvent
    public void onPlayerJoined(net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerLoggedInEvent event) {
        corvid.feature.WorldHost.joined(event.player);
    }

    @SubscribeEvent
    public void onGuiKey(GuiScreenEvent.KeyboardInputEvent.Pre event) {
        if (event.gui instanceof net.minecraft.client.gui.GuiMultiplayer
                && corvid.theme.ServerSearch.key((net.minecraft.client.gui.GuiMultiplayer) event.gui)) {
            event.setCanceled(true);
        } else if (org.lwjgl.input.Keyboard.getEventKeyState() && org.lwjgl.input.Keyboard.getEventKey() == org.lwjgl.input.Keyboard.KEY_ESCAPE
                && escapeToPause(event.gui)) {
            event.setCanceled(true);
        }
    }

    public static boolean escapeToPause(net.minecraft.client.gui.GuiScreen gui) {
        if (gui == null || gui != serversFromPause) {
            return false;
        }
        serversFromPause = null;
        Minecraft.getMinecraft().displayGuiScreen(new GuiIngameMenu());
        return true;
    }

    /** The Server List opened from the pause menu: Esc goes back there rather than to the game. */
    public static net.minecraft.client.gui.GuiScreen serversFromPause;

    @SubscribeEvent
    public void onGuiMouse(GuiScreenEvent.MouseInputEvent.Pre event) {
        if (corvid.theme.QualitySliders.mouse(event.gui)) {
            event.setCanceled(true);
            return;
        }
        if (event.gui instanceof net.minecraft.client.gui.GuiMultiplayer && org.lwjgl.input.Mouse.getEventButtonState()
                && org.lwjgl.input.Mouse.getEventButton() >= 0) {
            int x = org.lwjgl.input.Mouse.getEventX() * event.gui.width / Minecraft.getMinecraft().displayWidth;
            int y = event.gui.height - org.lwjgl.input.Mouse.getEventY() * event.gui.height / Minecraft.getMinecraft().displayHeight - 1;
            if (corvid.theme.ServerSearch.click((net.minecraft.client.gui.GuiMultiplayer) event.gui, x, y)) {
                event.setCanceled(true);
            }
        }
        if (event.gui instanceof GuiChat && Modules.chatCopy.enabled()) {
            try {
                if (Modules.chatCopy.click()) {
                    event.setCanceled(true);
                }
            } catch (ReflectiveOperationException | RuntimeException e) {
                Failures.report(Modules.chatCopy, e);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onGuiPlaced(GuiScreenEvent.InitGuiEvent.Post event) {
        if (event.gui instanceof GuiIngameMenu && corvid.theme.TitleScreen.on()) {
            corvid.theme.TitleScreen.pauseMove(event.gui.height, event.buttonList, CORVID_BUTTON, FRIENDS_BUTTON);
        }
        if (event.gui.getClass().getName().equals("net.minecraftforge.fml.client.GuiModList")) {
            // Forge's Disable button only offers to switch mods (Corvid too) off until the next start. Out of the list, not
            // just hidden: the list shows it again when a mod is clicked, before the next frame could hide it.
            event.buttonList.removeIf(b -> b.id == 21 && "Disable".equals(b.displayString));
        }
    }

    @SubscribeEvent
    public void onGuiInit(GuiScreenEvent.InitGuiEvent.Post event) {
        if (event.gui instanceof GuiMainMenu) {
            corvid.theme.Menus.splash(event.gui);
        }
        if (event.gui instanceof GuiIngameMenu && corvid.theme.TitleScreen.on()) {
            corvid.theme.TitleScreen.pauseLayout(event.gui, event.buttonList);
        }
        if (event.gui instanceof GuiMainMenu && corvid.theme.TitleScreen.on()) {
            corvid.theme.TitleScreen.layout((GuiMainMenu) event.gui, event.buttonList);
            if (Modules.friendInvites.enabled()) {
                event.buttonList.add(new GuiButton(FRIENDS_BUTTON, 6, 6, 70, 20, friendsLabel()));
            }
        } else if (event.gui instanceof GuiMainMenu || event.gui instanceof GuiIngameMenu) {
            // Corvid's pause menu has Mods and Corvid Options, so the corner button is only for Minecraft's own layout.
            boolean corner = !(event.gui instanceof GuiIngameMenu && corvid.theme.TitleScreen.on());
            if (corner) {
                event.buttonList.add(new GuiButton(CORVID_BUTTON, 6, 6, 70, 20, "Corvid"));
            }
            if (Modules.friendInvites.enabled()) {
                event.buttonList.add(new GuiButton(FRIENDS_BUTTON, 6, corner ? 30 : 6, 70, 20, friendsLabel()));
            }
        }
        corvid.theme.Menus.labels(event.buttonList);
        corvid.feature.Visuals.arrange(event.gui, event.buttonList);
        corvid.theme.QualitySliders.init(event.gui, event.buttonList);
        if (event.gui instanceof net.minecraft.client.gui.GuiMultiplayer) {
            corvid.theme.ServerSearch.init((net.minecraft.client.gui.GuiMultiplayer) event.gui);
        }
        if (Modules.reconnect.enabled()) {
            try {
                Modules.reconnect.init(event.gui, event.buttonList);
            } catch (RuntimeException e) {
                Failures.report(Modules.reconnect, e);
            }
        }
    }

    @SubscribeEvent
    public void onGuiInitStart(GuiScreenEvent.InitGuiEvent.Pre event) {
        if (event.gui instanceof net.minecraft.client.gui.GuiSelectWorld) {
            // The list reads the worlds' files, and one of them can be deleted there.
            corvid.feature.ServerStop.finish();
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onGuiDrawStart(GuiScreenEvent.DrawScreenEvent.Pre event) {
        corvid.theme.QualitySliders.drag(event.mouseX);
        if (event.gui instanceof GuiChat && Modules.chatAnimations.enabled()) {
            Modules.chatAnimations.before((GuiChat) event.gui);
        }
        if (event.gui instanceof net.minecraft.client.gui.GuiMultiplayer) {
            corvid.theme.ServerSearch.before((net.minecraft.client.gui.GuiMultiplayer) event.gui);
        }
    }

    @SubscribeEvent
    public void onGuiDraw(GuiScreenEvent.DrawScreenEvent.Post event) {
        if (event.gui instanceof net.minecraft.client.gui.GuiMultiplayer) {
            corvid.theme.ServerSearch.after((net.minecraft.client.gui.GuiMultiplayer) event.gui);
        }
        if (event.gui instanceof GuiChat) {
            Modules.chatAnimations.after((GuiChat) event.gui);
        }
        if (event.gui instanceof GuiMainMenu && corvid.theme.TitleScreen.on()) {
            corvid.theme.TitleScreen.draw((GuiMainMenu) event.gui);
        }
        if (event.gui instanceof net.minecraft.client.gui.inventory.GuiContainer) {
            corvid.theme.InventoryLogo.draw((net.minecraft.client.gui.inventory.GuiContainer) event.gui);
        }
    }

    /** Where Corvid's menus go back to: the title screen, or the game itself rather than the pause menu. */
    private static net.minecraft.client.gui.GuiScreen backTo(net.minecraft.client.gui.GuiScreen from) {
        return from instanceof GuiIngameMenu ? null : from;
    }

    @SubscribeEvent
    public void onGuiAction(GuiScreenEvent.ActionPerformedEvent.Pre event) {
        if (event.button.id == corvid.theme.TitleScreen.OPTIONS && (event.gui instanceof GuiMainMenu || event.gui instanceof GuiIngameMenu)) {
            mc.displayGuiScreen(new corvid.gui.OptionsScreen(backTo(event.gui), false));
            event.setCanceled(true);
            return;
        }
        if (event.button.id == corvid.theme.TitleScreen.MODS && event.gui instanceof GuiIngameMenu) {
            mc.displayGuiScreen(new MenuScreen(null));
            event.setCanceled(true);
            return;
        }
        if (event.button.id == corvid.theme.TitleScreen.SERVERS && event.gui instanceof GuiIngameMenu) {
            serversFromPause = new net.minecraft.client.gui.GuiMultiplayer(event.gui);
            mc.displayGuiScreen(serversFromPause);
            event.setCanceled(true);
            return;
        }
        if (event.button.id == FRIENDS_BUTTON && (event.gui instanceof GuiMainMenu || event.gui instanceof GuiIngameMenu)) {
            mc.displayGuiScreen(new corvid.gui.FriendsScreen(event.gui));
            event.setCanceled(true);
            return;
        }
        if (event.button.id == CORVID_BUTTON && (event.gui instanceof GuiMainMenu || event.gui instanceof GuiIngameMenu)) {
            mc.displayGuiScreen(new MenuScreen(backTo(event.gui)));
            event.setCanceled(true);
            return;
        }
        if (Modules.reconnect.enabled()) {
            try {
                if (Modules.reconnect.clicked(event.gui, event.button)) {
                    event.setCanceled(true);
                }
            } catch (RuntimeException e) {
                Failures.report(Modules.reconnect, e);
            }
        }
    }
}
