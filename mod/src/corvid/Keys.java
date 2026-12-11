package corvid;

import org.lwjgl.input.Keyboard;

import net.minecraft.client.settings.KeyBinding;
import net.minecraftforge.fml.client.registry.ClientRegistry;

/** The client's keys, under "Corvid" in Controls. */
public final class Keys {
    private static final String CATEGORY = "Corvid";
    public static final KeyBinding menu = new KeyBinding("Open menu", Keyboard.KEY_RSHIFT, CATEGORY);
    public static final KeyBinding zoom = new KeyBinding("Zoom", Keyboard.KEY_C, CATEGORY);
    public static final KeyBinding hudEditor = new KeyBinding("Edit HUD layout", Keyboard.KEY_NONE, CATEGORY);
    public static final KeyBinding stopwatch = new KeyBinding("Stopwatch", Keyboard.KEY_NONE, CATEGORY);

    private Keys() {
    }

    static void register() {
        ClientRegistry.registerKeyBinding(menu);
        ClientRegistry.registerKeyBinding(zoom);
        ClientRegistry.registerKeyBinding(hudEditor);
        ClientRegistry.registerKeyBinding(stopwatch);
    }
}
