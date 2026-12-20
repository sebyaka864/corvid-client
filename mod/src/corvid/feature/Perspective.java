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
    private final Setting invert = add(Setting.bool("invert", "Invert pitch", false));
    private boolean active, fromF5, refused;
    private long lastFrame;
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
        } else if (f5.on() && !active && lastView == 2 && view == 0 && !blocked()) {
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
        active = true;
        if (blocked()) {
            refused = true;
            corvid.Toasts.show("Perspective", "Freelook is not allowed on this server");
            return;
        }
        yaw = targetYaw = mc.thePlayer.rotationYaw;
        pitch = targetPitch = mc.thePlayer.rotationPitch;
        mc.gameSettings.thirdPersonView = start.index() == 0 ? 1 : 2;
        lastFrame = System.nanoTime();
    }

    /** Self-test: as if the key were pressed or let go. */
    public void press(boolean down) {
        if (down) {
            begin(mc.gameSettings.thirdPersonView);
        } else {
            stop(viewBefore);
        }
    }

    private void stop(int view) {
        if (!refused) {
            mc.gameSettings.thirdPersonView = view;
            lastView = view;
        }
        active = fromF5 = refused = false;
    }

    @Override
    protected void onDisable() {
        if (active) {
            stop(viewBefore);
        }
    }

    private static boolean on(Entity entity) {
        Perspective m = Modules.perspective;
        return m.active && !m.refused && m.enabled() && entity == mc.getRenderViewEntity() && !blocked();
    }

    private static String checkedIp;
    private static boolean checkedBlocked;
    private static final String[] BLOCKED = {"hypixel.net", "gamster.org"};

    /** Servers whose rules forbid freelook. Read every frame, so the answer is kept for the address it was worked out for. */
    private static boolean blocked() {
        net.minecraft.client.multiplayer.ServerData server = mc.getCurrentServerData();
        if (server == null || mc.isSingleplayer() || server.serverIP == null) {
            return false;
        }
        String ip = server.serverIP;
        if (ip != checkedIp) {
            checkedIp = ip;
            String host = ip.toLowerCase().replaceAll(":\\d+$", "").replaceAll("\\.$", "");
            checkedBlocked = false;
            for (String b : BLOCKED) {
                checkedBlocked |= host.equals(b) || host.endsWith("." + b);
            }
        }
        return checkedBlocked;
    }

    /** Entity.setAngles (the mouse turning the player): true when it turns the camera instead. */
    public static boolean turn(Entity entity, float dx, float dy) {
        if (!on(entity)) {
            return false;
        }
        Perspective m = Modules.perspective;
        m.targetYaw += dx * 0.15f;
        m.targetPitch = MathHelper.clamp_float(m.targetPitch + (m.invert.on() ? dy : -dy) * 0.15f, -90, 90);
        return true;
    }

    /** Every frame: Smooth camera eases the camera towards where the mouse turned it, at the same speed at any FPS. */
    public void frame() {
        long now = System.nanoTime();
        float seconds = Math.min(0.1f, (now - lastFrame) / 1e9f);
        lastFrame = now;
        float follow = smooth.on() ? 1 - (float) Math.pow(0.75, seconds * 60) : 1;
        yaw += (targetYaw - yaw) * follow;
        pitch += (targetPitch - pitch) * follow;
        // Minecraft finds the sections in view again only when the player turns; the camera turning alone left holes.
        if (refreshTerrain && on(mc.getRenderViewEntity()) && (yaw != searchedYaw || pitch != searchedPitch) && mc.renderGlobal != null) {
            searchedYaw = yaw;
            searchedPitch = pitch;
            mc.renderGlobal.setDisplayListEntitiesDirty();
        }
    }

    /** Off only to measure: the sections in view left as found for the player's own facing. */
    public static boolean refreshTerrain = true;
    private float searchedYaw = Float.NaN, searchedPitch = Float.NaN;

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
