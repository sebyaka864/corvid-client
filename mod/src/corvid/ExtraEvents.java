package corvid;

import net.minecraft.client.Minecraft;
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
                float[] c = Modules.fog.colour();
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
    public void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            if (Modules.frameGraph.enabled()) {
                Modules.frameGraph.frame();
            }
            if (Modules.hurtCam.enabled()) {
                try {
                    Modules.hurtCam.before();
                } catch (RuntimeException e) {
                    Failures.report(Modules.hurtCam, e);
                }
            }
        } else {
            Modules.hurtCam.after();
        }
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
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

    @SubscribeEvent
    public void onGuiInit(GuiScreenEvent.InitGuiEvent.Post event) {
        if (Modules.reconnect.enabled()) {
            try {
                Modules.reconnect.init(event.gui, event.buttonList);
            } catch (RuntimeException e) {
                Failures.report(Modules.reconnect, e);
            }
        }
    }

    @SubscribeEvent
    public void onGuiAction(GuiScreenEvent.ActionPerformedEvent.Pre event) {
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
