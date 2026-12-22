package corvid;

import java.util.HashSet;
import java.util.Set;

import org.lwjgl.input.Keyboard;

import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraftforge.fml.client.registry.ClientRegistry;

public final class Keys {
    private static final String CATEGORY = "Corvid";
    public static final KeyBinding menu = new KeyBinding("Open menu", Keyboard.KEY_RSHIFT, CATEGORY);
    public static final KeyBinding zoom = new KeyBinding("Zoom", optifine() ? Keyboard.KEY_NONE : Keyboard.KEY_C, CATEGORY);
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

    /** OptiFine zooms with C already. */
    private static boolean optifine() {
        try {
            return net.minecraft.client.settings.GameSettings.class.getField("ofKeyBindZoom") != null;
        } catch (NoSuchFieldException e) {
            return false;
        }
    }

    /** Keys whose saved choice was put back at start (they were still at their default), for the self-test. */
    public static int restored;

    public static final KeyBinding[] all = {menu, zoom, hudEditor, stopwatch, addWaypoint, removeWaypoint, toggleChat, shareCoordinates, fullbright,
        profile, debugMenu, perspective, toggleSprint, toggleSneak, flyBoost, chunkBorders, friends, autoText[0], autoText[1], autoText[2], autoText[3],
        autoText[4]};

    static void register() {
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
    private static KeyBinding[] beforeControls;

    /**
     * Controls without Corvid's keys (they are in Corvid Options, Controls): out of the game's key list while Controls
     * makes its rows, back right after, so options.txt still saves them.
     */
    public static void hideFromControls() {
        net.minecraft.client.settings.GameSettings settings = Minecraft.getMinecraft().gameSettings;
        if (beforeControls != null) {
            return;
        }
        java.util.List<KeyBinding> kept = new java.util.ArrayList<KeyBinding>();
        for (KeyBinding key : settings.keyBindings) {
            if (!CATEGORY.equals(key.getKeyCategory())) {
                kept.add(key);
            }
        }
        beforeControls = settings.keyBindings;
        settings.keyBindings = kept.toArray(new KeyBinding[0]);
        KeyBinding.getKeybinds().remove(CATEGORY);
    }

    public static void backAfterControls() {
        if (beforeControls != null) {
            Minecraft.getMinecraft().gameSettings.keyBindings = beforeControls;
            beforeControls = null;
            KeyBinding.getKeybinds().add(CATEGORY);
        }
    }

    public static void dropEmptyCategories() {
        Set<String> used = new HashSet<String>();
        for (KeyBinding key : Minecraft.getMinecraft().gameSettings.keyBindings) {
            used.add(key.getKeyCategory());
        }
        KeyBinding.getKeybinds().retainAll(used);
    }
}
