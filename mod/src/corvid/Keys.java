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
    public static final KeyBinding chunkBorders = new KeyBinding("Toggle chunk borders", Keyboard.KEY_NONE, CATEGORY);
    public static final KeyBinding friends = new KeyBinding("Open friends", Keyboard.KEY_NONE, CATEGORY);
    public static final KeyBinding[] autoText = {new KeyBinding("Auto text 1", Keyboard.KEY_NONE, CATEGORY),
        new KeyBinding("Auto text 2", Keyboard.KEY_NONE, CATEGORY), new KeyBinding("Auto text 3", Keyboard.KEY_NONE, CATEGORY),
        new KeyBinding("Auto text 4", Keyboard.KEY_NONE, CATEGORY), new KeyBinding("Auto text 5", Keyboard.KEY_NONE, CATEGORY)};

    private Keys() {
    }

    /** Keys whose saved choice was put back at start (they were still at their default), for the self-test. */
    public static int restored;

    static void register() {
        KeyBinding[] all = {menu, zoom, hudEditor, stopwatch, addWaypoint, removeWaypoint, toggleChat, shareCoordinates, fullbright, profile,
            debugMenu, perspective, toggleSprint, toggleSneak, flyBoost, chunkBorders, friends, autoText[0], autoText[1], autoText[2], autoText[3],
            autoText[4]};
        for (KeyBinding key : all) {
            ClientRegistry.registerKeyBinding(key);
        }
        loadSaved(all);
    }

    /**
     * options.txt was read before these keys existed, so they start at their defaults and the game would save those over
     * your choice when it closes: their lines are read here.
     */
    private static void loadSaved(KeyBinding[] keys) {
        java.io.File file = new java.io.File(Minecraft.getMinecraft().mcDataDir, "options.txt");
        if (!file.isFile()) {
            return;
        }
        try {
            for (String line : java.nio.file.Files.readAllLines(file.toPath(), java.nio.charset.StandardCharsets.ISO_8859_1)) {
                for (KeyBinding key : keys) {
                    String prefix = "key_" + key.getKeyDescription() + ":";
                    if (line.startsWith(prefix)) {
                        int code = Integer.parseInt(line.substring(prefix.length()).trim());
                        if (code != key.getKeyCode()) {
                            key.setKeyCode(code);
                            restored++;
                        }
                    }
                }
            }
            KeyBinding.resetKeyBindingArrayAndHash();
        } catch (java.io.IOException | NumberFormatException e) {
            System.out.println("[corvid] saved keys not read: " + e);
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
