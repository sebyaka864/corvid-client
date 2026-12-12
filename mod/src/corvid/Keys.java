package corvid;

import java.util.HashSet;
import java.util.Set;

import org.lwjgl.input.Keyboard;

import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraftforge.fml.client.registry.ClientRegistry;

/** The client's keys, under "Corvid" in Controls. */
public final class Keys {
    private static final String CATEGORY = "Corvid";
    public static final KeyBinding menu = new KeyBinding("Open menu", Keyboard.KEY_RSHIFT, CATEGORY);
    public static final KeyBinding zoom = new KeyBinding("Zoom", Keyboard.KEY_C, CATEGORY);
    public static final KeyBinding hudEditor = new KeyBinding("Edit HUD layout", Keyboard.KEY_NONE, CATEGORY);
    public static final KeyBinding stopwatch = new KeyBinding("Stopwatch", Keyboard.KEY_NONE, CATEGORY);
    public static final KeyBinding addWaypoint = new KeyBinding("Add waypoint", Keyboard.KEY_B, CATEGORY);
    public static final KeyBinding removeWaypoint = new KeyBinding("Remove nearest waypoint", Keyboard.KEY_NONE, CATEGORY);
    public static final KeyBinding toggleChat = new KeyBinding("Toggle chat", Keyboard.KEY_NONE, CATEGORY);
    public static final KeyBinding shareCoordinates = new KeyBinding("Share coordinates", Keyboard.KEY_NONE, CATEGORY);
    public static final KeyBinding fullbright = new KeyBinding("Toggle Fullbright", Keyboard.KEY_NONE, CATEGORY);
    public static final KeyBinding toggleSprint = new KeyBinding("Toggle sprint (none: the sprint key)", Keyboard.KEY_NONE, CATEGORY);
    public static final KeyBinding toggleSneak = new KeyBinding("Toggle sneak (none: the sneak key)", Keyboard.KEY_NONE, CATEGORY);
    public static final KeyBinding flyBoost = new KeyBinding("Fly boost", Keyboard.KEY_NONE, CATEGORY);
    public static final KeyBinding perspective = new KeyBinding("Perspective", Keyboard.KEY_LMENU, CATEGORY);
    public static final KeyBinding debugMenu = new KeyBinding("Show debug menu", Keyboard.KEY_F3, CATEGORY);
    public static final KeyBinding profile = new KeyBinding("Record FPS Profile (20 s)", Keyboard.KEY_NONE, CATEGORY);

    private Keys() {
    }

    static void register() {
        ClientRegistry.registerKeyBinding(menu);
        ClientRegistry.registerKeyBinding(zoom);
        ClientRegistry.registerKeyBinding(hudEditor);
        for (KeyBinding key : new KeyBinding[] {stopwatch, addWaypoint, removeWaypoint, toggleChat, shareCoordinates, fullbright, profile, debugMenu, perspective, toggleSprint, toggleSneak, flyBoost}) {
            ClientRegistry.registerKeyBinding(key);
        }
    }

    /**
     * Controls makes one row per key and per category: a category with no keys left (a mod removed them) is an
     * empty row that crashes the screen. Runs when Controls opens.
     */
    public static void dropEmptyCategories() {
        Set<String> used = new HashSet<String>();
        for (KeyBinding key : Minecraft.getMinecraft().gameSettings.keyBindings) {
            used.add(key.getKeyCategory());
        }
        KeyBinding.getKeybinds().retainAll(used);
    }
}
