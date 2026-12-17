package corvid.feature;

import corvid.Keys;
import corvid.Module;
import corvid.Modules;
import corvid.Setting;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;

/** Hold (or toggle) the Perspective key to look around your player in third person while it keeps facing ahead. */
public final class Perspective extends Module {
    private final Setting key = add(Setting.key("key", "Perspective key", Keys.perspective));
    private final Setting toggle = add(Setting.bool("toggle", "Toggle perspective", false));
    private final Setting smooth = add(Setting.bool("smooth", "Smooth camera", false));
    private final Setting start = add(Setting.choice("start", "Perspective start", 0, "Back", "Front"));
    private final Setting f5 = add(Setting.bool("f5", "Integration in the F5 menu", false));
    private boolean active, fromF5;
    private int viewBefore, lastView;
    private float yaw, pitch, targetYaw, targetPitch;

    public Perspective() {
        super("perspective", "Perspective", "Look around your player in third person while it keeps facing ahead", false);
    }

    @Override
    public void tick() {
        int view = mc.gameSettings.thirdPersonView;
        if (fromF5) {
            if (view != (start.index() == 0 ? 1 : 2)) {
                stop(0);
            }
        } else if (f5.on() && !active && lastView == 2 && view == 0) {
            begin(0);
            fromF5 = true;
        } else if (Keys.perspective.getKeyCode() != 0) {
            boolean wanted = active;
            if (toggle.on()) {
                while (Keys.perspective.isPressed()) {
                    wanted = !wanted;
                }
            } else {
                wanted = Keys.perspective.isKeyDown() && mc.currentScreen == null;
            }
            if (wanted && !active) {
                begin(view);
            } else if (!wanted && active) {
                stop(viewBefore);
            }
        }
        lastView = mc.gameSettings.thirdPersonView;
    }

    private void begin(int before) {
        if (mc.thePlayer == null) {
            return;
        }
        viewBefore = before;
        yaw = targetYaw = mc.thePlayer.rotationYaw;
        pitch = targetPitch = mc.thePlayer.rotationPitch;
        mc.gameSettings.thirdPersonView = start.index() == 0 ? 1 : 2;
        active = true;
    }

    private void stop(int view) {
        active = fromF5 = false;
        mc.gameSettings.thirdPersonView = view;
        lastView = view;
    }

    @Override
    protected void onDisable() {
        if (active) {
            stop(viewBefore);
        }
    }

    private static boolean on(Entity entity) {
        Perspective m = Modules.perspective;
        return m.active && m.enabled() && entity == mc.getRenderViewEntity() && !hypixel();
    }

    /** Hypixel does not allow freelook. */
    private static boolean hypixel() {
        net.minecraft.client.multiplayer.ServerData server = mc.getCurrentServerData();
        return server != null && !mc.isSingleplayer() && server.serverIP != null
                && server.serverIP.toLowerCase().replaceAll(":\\d+$", "").endsWith("hypixel.net");
    }

    /** Entity.setAngles (the mouse turning the player): true when it turns the camera instead. */
    public static boolean turn(Entity entity, float dx, float dy) {
        if (!on(entity)) {
            return false;
        }
        Perspective m = Modules.perspective;
        m.targetYaw += dx * 0.15f;
        m.targetPitch = MathHelper.clamp_float(m.targetPitch - dy * 0.15f, -90, 90);
        return true;
    }

    /** Every frame: Smooth camera eases the camera towards where the mouse turned it. */
    public void frame() {
        yaw = smooth.on() ? yaw + (targetYaw - yaw) * 0.25f : targetYaw;
        pitch = smooth.on() ? pitch + (targetPitch - pitch) * 0.25f : targetPitch;
    }

    /** EntityRenderer.orientCamera's reads of the entity's yaw and pitch (and their previous values). */
    public static float yaw(Entity entity) {
        return on(entity) ? Modules.perspective.yaw : entity.rotationYaw;
    }

    public static float prevYaw(Entity entity) {
        return on(entity) ? Modules.perspective.yaw : entity.prevRotationYaw;
    }

    public static float pitch(Entity entity) {
        return on(entity) ? Modules.perspective.pitch : entity.rotationPitch;
    }

    public static float prevPitch(Entity entity) {
        return on(entity) ? Modules.perspective.pitch : entity.prevRotationPitch;
    }
}
