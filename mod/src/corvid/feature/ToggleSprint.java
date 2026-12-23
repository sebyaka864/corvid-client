package corvid.feature;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import corvid.Keys;
import corvid.Setting;
import corvid.TextHud;
import net.minecraft.client.settings.KeyBinding;

/**
 * The Toggle sprint key switches sprinting on and off instead of being held, and optionally the Toggle sneak key
 * sneaking; unbound, they are the game's sprint and sneak keys. It holds the key down for the game, exactly as a player
 * keeping it pressed would. Fly boost speeds up creative flight while held.
 */
public final class ToggleSprint extends TextHud {
    private final Setting sneak = add(Setting.bool("sneak", "Enable toggle sneak", false));
    private final Setting sprintText = add(Setting.text("sprinttext", "Sprinting text", "Sprinting"));
    private final Setting flyText = add(Setting.text("flytext", "Flying text", "Flying"));
    private final Setting sneakText = add(Setting.text("sneaktext", "Sneaking text", "Sneaking"));
    private final Setting flySpeed = add(Setting.number("flyspeed", "Fly boost speed (creative)", 4, 1, 10, 0.5));
    private final Setting sprintKey = add(Setting.key("sprintkey", "Toggle sprint key (none: the sprint key)", Keys.toggleSprint));
    private final Setting flyKey = add(Setting.key("flykey", "Fly boost key", Keys.flyBoost));
    private final Setting sneakKey = add(Setting.key("sneakkey", "Toggle sneak key (none: the sneak key)", Keys.toggleSneak).showIf(() -> sneak.on()));
    public static boolean sprinting, sneaking;
    private boolean boosted;

    public ToggleSprint() {
        super("togglesprint", "Toggle Sprint", "Press sprint once to keep sprinting; optionally sneak too", true, 0.0f, 0.97f);
    }

    @Override
    protected String[] layout() {
        return new String[] {"sneak", "sprinttext", "flytext", "sneaktext", "flyspeed", "rounded", "radius", "background", "bgcolor", "textcolor", "textshadow",
            "sprintkey", "flykey", "sneakkey"};
    }

    @Override
    protected void onDisable() {
        sprinting = sneaking = false;
        release(mc.gameSettings.keyBindSprint);
        release(mc.gameSettings.keyBindSneak);
        unboost();
    }

    private static int code(KeyBinding own, KeyBinding vanilla) {
        return own.getKeyCode() != 0 ? own.getKeyCode() : vanilla.getKeyCode();
    }

    /** A key or mouse button went down: the toggles' keys flip their switch. */
    public void pressed(int code) {
        if (!enabled() || mc.currentScreen != null || code == 0) {
            return;
        }
        if (code == code(Keys.toggleSprint, mc.gameSettings.keyBindSprint)) {
            sprinting = !sprinting;
            if (!sprinting) {
                release(mc.gameSettings.keyBindSprint);
            }
        } else if (sneak.on() && code == code(Keys.toggleSneak, mc.gameSettings.keyBindSneak)) {
            sneaking = !sneaking;
            if (!sneaking) {
                release(mc.gameSettings.keyBindSneak);
            }
        }
    }

    /** After every key event and at each tick start: the toggled keys stay held, and fly boost follows its key. */
    public void apply() {
        if (!enabled() || mc.thePlayer == null || mc.currentScreen != null) {
            return;
        }
        if (sprinting) {
            KeyBinding.setKeyBindState(mc.gameSettings.keyBindSprint.getKeyCode(), true);
        }
        if (sneaking && sneak.on()) {
            KeyBinding.setKeyBindState(mc.gameSettings.keyBindSneak.getKeyCode(), true);
        }
        boolean boost = Keys.flyBoost.getKeyCode() != 0 && Keys.flyBoost.isKeyDown() && mc.thePlayer.capabilities.isCreativeMode
                && mc.thePlayer.capabilities.isFlying;
        if (boost) {
            mc.thePlayer.capabilities.setFlySpeed(0.05f * (float) flySpeed.get());
            boosted = true;
        } else {
            unboost();
        }
    }

    private void unboost() {
        if (boosted && mc.thePlayer != null) {
            mc.thePlayer.capabilities.setFlySpeed(0.05f);
        }
        boosted = false;
    }

    private static void release(KeyBinding key) {
        int code = key.getKeyCode();
        boolean physical = code < 0 ? Mouse.isButtonDown(code + 100) : code > 0 && Keyboard.isKeyDown(code);
        KeyBinding.setKeyBindState(code, physical);
    }

    @Override
    protected String text(boolean editing) {
        if (mc.thePlayer != null && mc.thePlayer.capabilities.isFlying) {
            return flyText.text();
        }
        if (sneaking && sneak.on()) {
            return sneakText.text();
        }
        if (sprinting || mc.thePlayer != null && mc.thePlayer.isSprinting()) {
            return sprintText.text();
        }
        return editing ? sprintText.text() : null;
    }
}
