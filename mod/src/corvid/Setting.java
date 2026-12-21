package corvid;

public final class Setting {
    public enum Kind { BOOLEAN, NUMBER, CHOICE, TEXT, COLOR, KEY }

    public String id;
    public String name;
    public final Kind kind;
    public final double min, max, step;
    public final String[] choices;
    public final double defaultValue;
    /** A colour row that shows only its swatch, without the #RRGGBB code beside it. */
    public boolean hideCode;
    private double value;
    private final String defaultText;
    private String text;
    private java.util.function.BooleanSupplier shownWhen;
    /** A key setting's key: its value is the key's code, the same key Controls shows. */
    public net.minecraft.client.settings.KeyBinding binding;

    private Setting(String id, String name, Kind kind, double def, double min, double max, double step, String[] choices) {
        this.id = id;
        this.name = shortName(name);
        this.kind = kind;
        this.defaultValue = def;
        this.value = def;
        this.min = min;
        this.max = max;
        this.step = step;
        this.choices = choices;
        this.defaultText = this.text = "";
    }

    private Setting(String id, String name, String def) {
        this.id = id;
        this.name = shortName(name);
        this.kind = Kind.TEXT;
        this.defaultValue = this.value = 0;
        this.min = this.max = 0;
        this.step = 1;
        this.choices = null;
        this.defaultText = this.text = def;
    }

    public static Setting text(String id, String name, String def) {
        return new Setting(id, name, def);
    }

    public static Setting key(String id, String name, net.minecraft.client.settings.KeyBinding binding) {
        Setting s = new Setting(id, name, Kind.KEY, binding.getKeyCodeDefault(), -100, 255, 1, null);
        s.binding = binding;
        return s;
    }

    /** Moves this setting into another module's list: its id gets the part's id first, its name the part's label. */
    public void prefix(String idPrefix, String label) {
        id = idPrefix + "." + id;
        name = label + ": " + name;
    }

    /** What a setting does, for its tooltip, by name: only where the name does not already say it. */
    private static final java.util.Map<String, String> ABOUT = new java.util.HashMap<>();

    static {
        String[][] about = {
            {"Override vanilla density", "Fog starts and ends nearer as Density goes up, instead of following the render distance. Needs OptiFine's Fog on Fast or Fancy."},
            {"Disable Scroll Wheel", "The scroll wheel no longer changes the hotbar slot."},
            {"Raw Mouse Input", "Mouse movement straight from the mouse, without Windows' pointer acceleration."},
            {"Corvid Logo Location", "Where the Corvid logo shows in your inventory."},
            {"Model Bobbing Only", "With View Bobbing on, the hand bobs and the camera stays still."},
            {"Hide Block Particles", "No particles from breaking, hitting, sprinting or landing on blocks."},
            {"Fast Entity Shadows", "The same shadows, all drawn at once: more frames."},
            {"Cached Item Models", "Each item model is built once, then replayed (dropped items, hotbar, inventory): more frames."},
            {"Single Pass Armor Glint", "The enchantment shine is drawn once instead of twice; a little fainter, more frames."},
            {"Unstacked Items", "A dropped stack is drawn as one item instead of up to five: more frames near generators."},
            {"Entity Culling", "Mobs, items and chests behind walls are not drawn: more frames."},
            {"Batched Name Tags", "Every name tag and hologram is drawn at once: more frames in lobbies."},
            {"GUI Pre Render", "The whole HUD (hotbar, chat, scoreboard, modules) is redrawn only at the HUD Refresh Rate: more frames."},
            {"HUD Refresh Rate (per second)", "How often GUI Pre Render redraws the HUD."},
            {"Lazy Chunk Loading", "New chunks show over a few frames instead of all at once: no stutter when they load."},
            {"No close my chat", "A server can no longer close the chat while you are typing."},
            {"Force vanilla font", "Chat is drawn in Minecraft's own font, even with a custom font on."},
            {"Infinite history", "Chat keeps every line instead of the last 100."},
            {"Spread on hit", "The crosshair's gap opens for a moment when your hit lands."},
            {"Hit tint on armour", "Armour turns red with the player when hit, as in 1.7."},
            {"Smooth sneaking", "The camera eases down and up when you sneak and stand."},
            {"Show others you use Corvid", "Other Corvid players see your badge, in your theme colour."},
            {"Capes Corvid players shared", "Shows the capes other Corvid players uploaded in the launcher."},
            {"Friend requests by name", "Players can add you by your name; Mojang confirms it is really them."},
            {"Show friends where you play", "Your friends see the server or world you are in."},
            {"Use server ping instead of calculating", "Shows the ping the server reports for you (the one in the tab list) instead of measuring it."},
            {"Light follows the mouse", "Liquid Glass catches light where the mouse is."},
        };
        for (String[] a : about) {
            ABOUT.put(a[0], a[1]);
        }
    }

    /** A long "(...)" after a setting's name, kept out of the row and shown in its tooltip instead. */
    private String hint;

    private String shortName(String name) {
        int open = name.lastIndexOf(" (");
        if (open < 0 || !name.endsWith(")") || name.substring(open).split(" ").length < 4) {
            return name;
        }
        String inside = name.substring(open + 2, name.length() - 1);
        hint = Character.toUpperCase(inside.charAt(0)) + inside.substring(1);
        return name.substring(0, open);
    }

    /** What this setting does, or null when its name says it. */
    public String description() {
        if (hint != null) {
            return hint;
        }
        String about = ABOUT.get(name);
        return about != null || !name.contains(": ") ? about : ABOUT.get(name.substring(name.indexOf(": ") + 2));
    }

    /** A colour picked without its alpha: the picker has no transparency bar. */
    public boolean opaque;
    /** A switch's colour, shown as a swatch on the switch's own row while it is on, instead of a row of its own. */
    public Setting swatch;

    public Setting swatch(Setting color) {
        swatch = color;
        return this;
    }

    public Setting about(String text) {
        hint = text;
        return this;
    }

    /** A heading drawn above this setting in its module's settings, starting a group. */
    public String section;

    public Setting section(String title) {
        section = title;
        return this;
    }

    public Setting opaque() {
        opaque = true;
        return this;
    }

    /** Shows this setting in the menu only while `when` holds, such as a slider that only matters with a switch off. */
    public Setting showIf(java.util.function.BooleanSupplier when) {
        shownWhen = when;
        return this;
    }

    private java.util.function.BooleanSupplier allowedWhen;

    /** A switch that can only be turned on while `when` holds; the menu shows it dimmed otherwise. */
    public Setting allowIf(java.util.function.BooleanSupplier when) {
        allowedWhen = when;
        return this;
    }

    public boolean allowed() {
        return allowedWhen == null || allowedWhen.getAsBoolean();
    }

    public boolean shown() {
        return shownWhen == null || shownWhen.getAsBoolean();
    }

    public String text() {
        return text;
    }

    public void setText(String text) {
        this.text = text == null ? "" : text;
    }

    public void reset() {
        value = defaultValue;
        text = defaultText;
        if (binding != null) {
            set(defaultValue);
        }
    }

    public static Setting bool(String id, String name, boolean def) {
        return new Setting(id, name, Kind.BOOLEAN, def ? 1 : 0, 0, 1, 1, null);
    }

    public static Setting number(String id, String name, double def, double min, double max, double step) {
        return new Setting(id, name, Kind.NUMBER, def, min, max, step, null);
    }

    public static Setting choice(String id, String name, int def, String... choices) {
        return new Setting(id, name, Kind.CHOICE, def, 0, choices.length - 1, 1, choices);
    }

    public static final int[] COLORS = {0xFFFFFFFF, 0xFFFF5555, 0xFFFFAA00, 0xFFFFFF55, 0xFF55FF55, 0xFF55FFFF, 0xFF5599FF,
        0xFFAA55FF, 0xFFFF55FF, 0xFFAAAAAA, 0xFF000000};
    public static final String[] COLOR_NAMES = {"White", "Red", "Orange", "Yellow", "Green", "Aqua", "Blue", "Purple",
        "Pink", "Gray", "Black"};

    /** One of Minecraft's chat colours, for text that goes into chat (in the order of COLOR_NAMES). */
    public static Setting chatColor(String id, String name, int def) {
        return choice(id, name, def, COLOR_NAMES);
    }

    public static final String[] EFFECTS = {"Static", "Breathing", "Rainbow", "Chroma"};
    private static final double EFFECT = 4294967296.0;

    /**
     * Any colour with its alpha, an effect (EFFECTS) and the effect's speed, picked in the colour picker. Kept as one
     * number: (speed step * 4 + effect) times 2^32 plus the colour as an unsigned ARGB, where speed step 0 means the
     * default speed (as saved before there was a speed) and steps 1 to 21 are speeds 0 to 1. `def` is the index of the
     * colour in COLORS it starts as.
     */
    public static Setting color(String id, String name, int def) {
        return new Setting(id, name, Kind.COLOR, COLORS[def] & 0xFFFFFFFFL, 0, EFFECT * 4 * 22 - 1, 1, null);
    }

    public static Setting colorArgb(String id, String name, int argb) {
        return new Setting(id, name, Kind.COLOR, argb & 0xFFFFFFFFL, 0, EFFECT * 4 * 22 - 1, 1, null);
    }

    public int argb() {
        return (int) ((long) value & 0xFFFFFFFFL);
    }

    public int effect() {
        return (int) ((long) value >>> 32 & 3);
    }

    /** How fast the effect moves, 0 (still) to 1; 0.5 is the speed the effects were made for. */
    public double speed() {
        int step = (int) ((long) value >>> 34);
        return step == 0 ? 0.5 : (step - 1) / 20.0;
    }

    public void setColor(int argb, int effect, double speed) {
        long step = Math.round(Math.max(0, Math.min(1, speed)) * 20) + 1;
        value = (step * 4 + effect) * EFFECT + (argb & 0xFFFFFFFFL);
    }

    public boolean on() {
        return value != 0;
    }

    public double get() {
        return binding != null ? binding.getKeyCode() : value;
    }

    public int index() {
        return (int) value;
    }

    /** The colour to draw with now: a colour setting with its effect applied, or a chat colour. */
    public int color() {
        if (kind != Kind.COLOR) {
            return COLORS[Math.max(0, Math.min(COLORS.length - 1, index()))];
        }
        int c = argb(), alpha = c >>> 24;
        double t = System.currentTimeMillis() / 1000.0 * speed() * 2;
        switch (effect()) {
            case 1: {
                // Most places draw a colour without its alpha (text, HUD backgrounds take their own opacity), so
                // breathing fades the colour itself: towards black, or towards white for a dark colour.
                double f = 0.65 * (0.5 - 0.5 * Math.sin(t * Math.PI));
                int r = c >> 16 & 0xFF, g = c >> 8 & 0xFF, b = c & 0xFF;
                int to = r * 3 + g * 6 + b < 400 ? 255 : 0;
                r += (int) ((to - r) * f);
                g += (int) ((to - g) * f);
                b += (int) ((to - b) * f);
                return alpha << 24 | r << 16 | g << 8 | b;
            }
            case 2: {
                float[] hsb = java.awt.Color.RGBtoHSB(c >> 16 & 0xFF, c >> 8 & 0xFF, c & 0xFF, null);
                return alpha << 24 | java.awt.Color.HSBtoRGB((float) (hsb[0] + t / 4 % 1), Math.max(hsb[1], 0.5f),
                        Math.max(hsb[2], 0.5f)) & 0xFFFFFF;
            }
            case 3:
                return alpha << 24 | java.awt.Color.HSBtoRGB((float) (t / 2 % 1), 0.8f, 1f) & 0xFFFFFF;
            default:
                return c;
        }
    }

    public void set(double v) {
        if (binding != null) {
            binding.setKeyCode((int) Math.max(min, Math.min(max, v)));
            net.minecraft.client.settings.KeyBinding.resetKeyBindingArrayAndHash();
            return;
        }
        if (kind == Kind.COLOR && v >= 0 && v < COLORS.length && v == Math.floor(v)) {
            v = COLORS[(int) v] & 0xFFFFFFFFL;
        }
        if (kind == Kind.NUMBER) {
            v = Math.round((v - min) / step) * step + min;
        }
        value = Math.max(min, Math.min(max, v));
    }

    /** Next value for a click: on/off flips, a choice moves to the next one. */
    public void cycle(boolean back) {
        if (kind == Kind.TEXT || kind == Kind.COLOR || kind == Kind.KEY || kind == Kind.BOOLEAN && !on() && !allowed()) {
            return;
        }
        if (kind == Kind.BOOLEAN) {
            value = on() ? 0 : 1;
        } else {
            int n = (int) (max - min + 1);
            set(((index() + (back ? -1 : 1)) % n + n) % n);
        }
    }

    public String display() {
        switch (kind) {
            case BOOLEAN:
                return on() ? "On" : "Off";
            case CHOICE:
                return choices[index()];
            case TEXT:
                return text;
            case COLOR:
                return String.format("#%06X", argb() & 0xFFFFFF);
            case KEY:
                return binding.getKeyCode() == 0 ? "None" : net.minecraft.client.settings.GameSettings.getKeyDisplayString(binding.getKeyCode());
            default:
                // As many decimals as the step has: 1, 2, 3 for a step of 1; 0.9, 0.8 for 0.1; 0.25 for 0.05.
                return step >= 1 ? String.valueOf((long) value)
                        : String.format("%." + Math.max(1, java.math.BigDecimal.valueOf(step).stripTrailingZeros().scale()) + "f", value);
        }
    }
}
