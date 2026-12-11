package corvid.feature;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import corvid.Setting;
import corvid.TextHud;
import net.minecraft.client.settings.KeyBinding;

/**
 * The sprint key switches sprinting on and off instead of being held, and optionally the sneak key sneaking. It holds
 * the key down for the game, exactly as a player keeping it pressed would.
 */
public final class ToggleSprint extends TextHud {
    private final Setting sneak = add(Setting.bool("sneak", "Toggle sneak too", false));
    private final Setting showText = add(Setting.bool("text", "Show status", true));
    public static boolean sprinting, sneaking;

    public ToggleSprint() {
        super("togglesprint", "Toggle Sprint", "Press sprint once to keep sprinting; optionally sneak too", true, 0.0f, 0.97f);
    }

    @Override
    protected void onDisable() {
        sprinting = sneaking = false;
        release(mc.gameSettings.keyBindSprint);
        release(mc.gameSettings.keyBindSneak);
    }

    /** A key or mouse button went down: the toggles' keys flip their switch. */
    public void pressed(int code) {
        if (!enabled() || mc.currentScreen != null) {
            return;
        }
        if (code == mc.gameSettings.keyBindSprint.getKeyCode()) {
            sprinting = !sprinting;
            if (!sprinting) {
                release(mc.gameSettings.keyBindSprint);
            }
        } else if (sneak.on() && code == mc.gameSettings.keyBindSneak.getKeyCode()) {
            sneaking = !sneaking;
            if (!sneaking) {
                release(mc.gameSettings.keyBindSneak);
            }
        }
    }

    /** After every key event and at each tick start: the toggled keys stay held. */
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
    }

    private static void release(KeyBinding key) {
        int code = key.getKeyCode();
        boolean physical = code < 0 ? Mouse.isButtonDown(code + 100) : code > 0 && Keyboard.isKeyDown(code);
        KeyBinding.setKeyBindState(code, physical);
    }

    @Override
    protected String text(boolean editing) {
        if (!showText.on()) {
            return null;
        }
        if (sneaking && sneak.on()) {
            return "Sneaking (Toggled)";
        }
        if (sprinting) {
            return "Sprinting (Toggled)";
        }
        if (mc.thePlayer != null && mc.thePlayer.isSprinting()) {
            return "Sprinting (Vanilla)";
        }
        return editing ? "Sprinting (Toggled)" : null;
    }
}
