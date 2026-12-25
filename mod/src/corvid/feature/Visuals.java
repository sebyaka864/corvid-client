package corvid.feature;

import java.lang.reflect.Field;

import corvid.Failures;
import corvid.Module;
import corvid.Modules;
import corvid.Setting;
import corvid.theme.Menus;
import net.minecraft.block.Block;
import net.minecraft.block.BlockDoublePlant;
import net.minecraft.block.BlockFence;
import net.minecraft.block.BlockFenceGate;
import net.minecraft.block.BlockFlower;
import net.minecraft.block.BlockTallGrass;
import net.minecraft.block.BlockWall;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.client.particle.EntityLavaFX;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityArmorStand;
import net.minecraft.entity.item.EntityItemFrame;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.item.ItemMap;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityMobSpawner;
import net.minecraft.tileentity.TileEntitySkull;

/**
 * The Graphics page of Corvid Options: things you can choose not to see, each only on your own screen. Blocks,
 * entities, layers and particles are skipped where Minecraft draws them (see corvid.core.ScreenTransformer); nothing
 * about the world changes, so you still walk into a hidden fence. Not in the mod menu: always on, its settings decide.
 */
public final class Visuals extends Module {
    private final Setting tallGrass = add(Setting.bool("tallgrass", "Hide Tall Grass", false));
    private final Setting doubleGrass = add(Setting.bool("doublegrass", "Hide Double Tall Grass", false));
    private final Setting flowers = add(Setting.bool("flowers", "Hide Flowers", false));
    private final Setting doubleFlowers = add(Setting.bool("doubleflowers", "Hide Double Tall Flowers", false));
    private final Setting fences = add(Setting.bool("fences", "Hide Fences and Walls", false));
    private final Setting gates = add(Setting.bool("gates", "Hide Fence Gates", false));
    private final Setting glass = add(Setting.bool("glass", "Clear Glass", false));
    private final Setting skulls = add(Setting.bool("skulls", "Hide Skulls", false));
    private final Setting armorStands = add(Setting.bool("armorstands", "Hide Armor Stands", false));
    private final Setting itemFrames = add(Setting.bool("itemframes", "Hide Item Frames", false));
    private final Setting maps = add(Setting.bool("maps", "Hide Maps in Item Frames", false));
    private final Setting stuckArrows = add(Setting.bool("stuckarrows", "Hide Stuck Arrows", false));
    private final Setting groundArrows = add(Setting.bool("groundarrows", "Hide Ground Arrows", false));
    private final Setting lava = add(Setting.bool("lava", "Hide Lava Particles", false));
    private final Setting breaking = add(Setting.bool("breaking", "Hide Block Particles", false));
    private final Setting spawnerMob = add(Setting.bool("spawnermob", "Hide Mob in Spawner", false));
    public final Setting noScroll = add(Setting.bool("noscroll", "Disable Scroll Wheel", false));
    private final Setting lazyChunks = add(Setting.choice("lazychunks", "Lazy Chunk Loading", 0, "Off", "Quality", "Balance", "Performance"));
    private final Setting rawInput = add(Setting.bool("rawinput", "Raw Mouse Input", true));
    public final Setting logo = add(Setting.choice("logo", "Corvid Logo Location", 1, "Off", "Above Inventory", "Under Inventory",
            "Bottom Right"));
    private final Setting modelBobbing = add(Setting.bool("modelbobbing", "Model Bobbing Only", false));
    public final Setting hudCache = add(Setting.bool("hudcache", "GUI Pre Render", true));
    public final Setting hudRate = add(Setting.number("hudrate", "HUD Refresh Rate (per second)", 60, 10, 240, 10));
    private final Setting entityDistance = add(Setting.number("entitydistance", "Entity Render Distance (blocks, 128 = all)", 128, 16, 128, 8));
    private final Setting tileDistance = add(Setting.number("tiledistance", "Tile Entity Render Distance (blocks, 64 = all)", 64, 8, 64, 4));
    private final Setting nameDistance = add(Setting.number("namedistance", "Name Tag Distance (blocks, 64 = all)", 64, 8, 64, 4));
    private final Setting particleDistance = add(Setting.number("particledistance", "Particle Distance (blocks, 16 = all)", 16, 4, 16, 1));
    private final Setting particleLimit = add(Setting.number("particles", "Particle Limit (4000 = no limit)", 4000, 100, 4000, 100));
    private java.lang.reflect.Field layers;
    public final Setting fastShadows = add(Setting.bool("fastshadows", "Fast Entity Shadows", true));
    public final Setting itemCache = add(Setting.bool("itemcache", "Cached Item Models", true));
    public final Setting fastGlint = add(Setting.bool("fastglint", "Single Pass Armor Glint", false));
    public final Setting singleItem = add(Setting.bool("singleitem", "Unstacked Items", false));
    public final Setting culling = add(Setting.bool("culling", "Entity Culling", true));
    public final Setting fastTags = add(Setting.bool("fasttags", "Batched Name Tags", true));
    public final Setting biomeBlend = add(Setting.number("biomeblend", "Biome Blend (radius in blocks; 1 is Minecraft's own)", 2, 0, 7, 1));
    /**
     * Option (GameSettings.Options name), the field holding it and the value kept: vanilla's VBO, then OptiFine's, skipped
     * without it. Smooth FPS waits for the graphics card to finish every frame; the debug profiler times every section of
     * every frame; GL errors fill the chat. Corvid has its own FPS display; the lagometer only shows with F3; Smooth World
     * and Lazy Chunk Loading only change singleplayer. Fast Render is kept off: all it does is draw without
     * Minecraft's framebuffer (no menu blur, no Motion Blur, no mods that use it) and skip one clear; measured against it
     * turn by turn, neither it nor its parts gave FPS beyond the noise.
     */
    private static final String[][] PRESET = {{"USE_VBO", "field_178881_t", "useVbo", "true"}, {"RENDER_REGIONS", "ofRenderRegions", "ofRenderRegions", "true"},
        {"FAST_MATH", "ofFastMath", "ofFastMath", "true"}, {"SMART_ANIMATIONS", "ofSmartAnimations", "ofSmartAnimations", "true"},
        {"SMOOTH_FPS", "ofSmoothFps", "ofSmoothFps", "false"}, {"PROFILER", "ofProfiler", "ofProfiler", "false"},
        {"SHOW_GL_ERRORS", "ofShowGlErrors", "ofShowGlErrors", "false"}, {"SHOW_FPS", "ofShowFps", "ofShowFps", "false"},
        {"LAGOMETER", "ofLagometer", "ofLagometer", "false"}, {"CHUNK_UPDATES_DYNAMIC", "ofChunkUpdatesDynamic", "ofChunkUpdatesDynamic", "true"},
        {"SMOOTH_WORLD", "ofSmoothWorld", "ofSmoothWorld", "false"}, {"LAZY_CHUNK_LOADING", "ofLazyChunkLoading", "ofLazyChunkLoading", "true"},
        {"DYNAMIC_FOV", "ofDynamicFov", "ofDynamicFov", "true"}, {"FAST_RENDER", "ofFastRender", "ofFastRender", "false"}};
    /**
     * Taken out of the video settings too: Dynamic Lights is a module, Brightness is Fullbright's Level, Weather
     * (singleplayer only) moves to Details, Screenshot Size stays at 1x (larger ones render the world again at that size
     * and often run out of memory). Time and autosave only work in singleplayer (Corvid's Time module sets the time
     * everywhere); advanced tooltips are F3+H; Chunk Updates keeps its value, with
     * Dynamic Updates on.
     */
    private static final String[] MOVED = {"DYNAMIC_LIGHTS", "WEATHER", "SCREENSHOT_SIZE", "GAMMA", "TIME", "AUTOSAVE_TICKS", "ADVANCED_TOOLTIPS",
        "CHUNK_UPDATES"};
    /**
     * The main video settings page, in this order. Vanilla's Alternate Blocks and OptiFine's share a name: whichever the
     * page has stays. Fullscreen Resolution comes over from Other, and Performance and Other go.
     */
    private static final String[] MAIN = {"GRAPHICS", "RENDER_DISTANCE", "AMBIENT_OCCLUSION", "AO_LEVEL", "FRAMERATE_LIMIT", "GUI_SCALE",
        "VIEW_BOBBING", "BLOCK_ALTERNATIVES", "ALTERNATE_BLOCKS", "FULLSCREEN_MODE"};
    private static final String[] ADDED = {"FULLSCREEN_MODE"};
    private static final String[] GONE_PAGES = {"of.options.performance", "of.options.other"};
    private int presetTicks;
    /** Options the game would not switch to the kept value: left alone from then on, not switched every second. */
    private final java.util.Set<String> presetRefused = new java.util.HashSet<String>();

    /** Once a second: whatever was switched away from the kept video settings (an old options file, another mod) is switched back. */
    public void tickPreset() {
        if (presetTicks++ % 20 == 0) {
            applyPreset();
        }
    }

    /**
     * Switches each option through GameSettings.setOptionValue, as the video settings screen does, so the game reloads
     * what each needs. Returns what changed.
     */
    public java.util.List<String> applyPreset() {
        java.util.List<String> changed = new java.util.ArrayList<String>();
        net.minecraft.client.settings.GameSettings gs = mc.gameSettings;
        for (String[] option : PRESET) {
            try {
                java.lang.reflect.Field field;
                try {
                    field = gs.getClass().getDeclaredField(option[1]);
                } catch (NoSuchFieldException e) {
                    field = gs.getClass().getDeclaredField(option[2]);
                }
                field.setAccessible(true);
                boolean want = Boolean.parseBoolean(option[3]);
                if (field.getBoolean(gs) == want || presetRefused.contains(option[0])) {
                    continue;
                }
                for (net.minecraft.client.settings.GameSettings.Options o : net.minecraft.client.settings.GameSettings.Options.values()) {
                    if (o.name().equals(option[0])) {
                        gs.setOptionValue(o, 1);
                        if (field.getBoolean(gs) != want) {
                            presetRefused.add(option[0]);
                        }
                        changed.add(option[0] + (field.getBoolean(gs) ? " on" : " off"));
                    }
                }
            } catch (ReflectiveOperationException | RuntimeException e) {
                continue;
            }
        }
        cycleTo(gs, "DYNAMIC_LIGHTS", "ofDynamicLights", Modules.dynamicLights.optiFineValue(), changed);
        cycleTo(gs, "SCREENSHOT_SIZE", "ofScreenshotSize", 1, changed);
        if (!changed.isEmpty()) {
            gs.saveOptions();
        }
        return changed;
    }

    /** An option with several values: switched on until it shows the one wanted (OptiFine has no setter for it). */
    private void cycleTo(net.minecraft.client.settings.GameSettings gs, String option, String fieldName, int want, java.util.List<String> changed) {
        if (presetRefused.contains(option)) {
            return;
        }
        try {
            java.lang.reflect.Field field = gs.getClass().getDeclaredField(fieldName);
            field.setAccessible(true);
            if (field.getInt(gs) == want) {
                return;
            }
            net.minecraft.client.settings.GameSettings.Options o = option(option);
            if (o == null) {
                return;
            }
            for (int i = 0; i < 4 && field.getInt(gs) != want; i++) {
                gs.setOptionValue(o, 1);
            }
            if (field.getInt(gs) != want) {
                presetRefused.add(option);
            }
            changed.add(option + " " + field.getInt(gs));
        } catch (ReflectiveOperationException | RuntimeException e) {
            presetRefused.add(option);
        }
    }

    private static net.minecraft.client.settings.GameSettings.Options option(String name) {
        for (net.minecraft.client.settings.GameSettings.Options o : net.minecraft.client.settings.GameSettings.Options.values()) {
            if (o.name().equals(name)) {
                return o;
            }
        }
        return null;
    }

    /** Whether this option (GameSettings.Options name) is one Corvid keeps or shows elsewhere. */
    public static boolean kept(String name) {
        for (String[] option : PRESET) {
            if (option[0].equals(name)) {
                return true;
            }
        }
        return java.util.Arrays.asList(MOVED).contains(name);
    }

    /** Skin Customization: OptiFine's cape button leaves; the launcher's cape page does the same. */
    private static void skinScreen(java.util.List<net.minecraft.client.gui.GuiButton> buttons) {
        String label = net.minecraft.client.resources.I18n.format("of.options.skinCustomisation.ofCape").replace("...", "").trim();
        java.util.Iterator<net.minecraft.client.gui.GuiButton> it = buttons.iterator();
        while (it.hasNext()) {
            String text = net.minecraft.util.EnumChatFormatting.getTextWithoutFormattingCodes(it.next().displayString);
            if (text != null && (text.startsWith(label) || text.contains("OptiFine Cape"))) {
                it.remove();
            }
        }
    }

    /** InitGuiEvent: the kept options leave the video settings pages; Weather joins Details, beside Rain & Snow. */
    public static void arrange(net.minecraft.client.gui.GuiScreen gui, java.util.List<net.minecraft.client.gui.GuiButton> buttons) {
        hidePreset(buttons);
        if (gui instanceof net.minecraft.client.gui.GuiCustomizeSkin) {
            skinScreen(buttons);
        }
        if (gui instanceof net.minecraft.client.gui.GuiVideoSettings && hasOptiFine(buttons)) {
            layoutMain(buttons);
        }
        if (gui.getClass().getName().equals("net.optifine.gui.GuiDetailSettingsOF")) {
            addOption(buttons, "WEATHER");
        }
    }

    /**
     * The shader screen's "OpenGL: <version> <driver details>, <vendor>, <renderer>" as "OpenGL <version>, <renderer>": short
     * enough for OptiFine to centre it under the packs instead of running it across the options column.
     */
    public static String glLine(String line) {
        String[] parts = line.split(", ", 3);
        if (parts.length < 3 || !parts[0].startsWith("OpenGL: ")) {
            return line;
        }
        String version = parts[0].substring("OpenGL: ".length()).trim().split(" ")[0];
        return "OpenGL " + version + ", " + parts[2];
    }

    private static java.lang.reflect.Field sliderOption;

    /** The option a video settings button or slider stands for, or null (page buttons, Done). */
    public static net.minecraft.client.settings.GameSettings.Options optionOf(net.minecraft.client.gui.GuiButton b) {
        if (b instanceof net.minecraft.client.gui.GuiOptionButton) {
            return ((net.minecraft.client.gui.GuiOptionButton) b).returnEnumOptions();
        }
        if (!(b instanceof net.minecraft.client.gui.GuiOptionSlider)) {
            return null;
        }
        try {
            if (sliderOption == null) {
                java.lang.reflect.Field f;
                try {
                    f = net.minecraft.client.gui.GuiOptionSlider.class.getDeclaredField("field_146133_q");
                } catch (NoSuchFieldException e) {
                    f = net.minecraft.client.gui.GuiOptionSlider.class.getDeclaredField("options");
                }
                f.setAccessible(true);
                sliderOption = f;
            }
            return (net.minecraft.client.settings.GameSettings.Options) sliderOption.get(b);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private static boolean hasOptiFine(java.util.List<net.minecraft.client.gui.GuiButton> buttons) {
        for (net.minecraft.client.gui.GuiButton b : buttons) {
            if (b.getClass().getName().startsWith("net.optifine.")) {
                return true;
            }
        }
        return false;
    }

    /** An option's button (or slider, for an option with a range) like the page's own: OptiFine finds the option by id. */
    private static net.minecraft.client.gui.GuiButton make(net.minecraft.client.settings.GameSettings.Options o, int x, int y) {
        String text = net.minecraft.client.Minecraft.getMinecraft().gameSettings.getKeyBinding(o);
        try {
            if (o.getEnumFloat()) {
                return (net.minecraft.client.gui.GuiButton) Class.forName("net.optifine.gui.GuiOptionSliderOF")
                        .getConstructor(int.class, int.class, int.class, net.minecraft.client.settings.GameSettings.Options.class)
                        .newInstance(o.returnEnumOrdinal(), x, y, o);
            }
            return (net.minecraft.client.gui.GuiButton) Class.forName("net.optifine.gui.GuiOptionButtonOF")
                    .getConstructor(int.class, int.class, int.class, net.minecraft.client.settings.GameSettings.Options.class, String.class)
                    .newInstance(o.returnEnumOrdinal(), x, y, o, text);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return o.getEnumFloat() ? new net.minecraft.client.gui.GuiOptionSlider(o.returnEnumOrdinal(), x, y, o)
                    : new net.minecraft.client.gui.GuiOptionButton(o.returnEnumOrdinal(), x, y, o, text);
        }
    }

    /**
     * The main page laid out again: its options in MAIN's order (others after them), with Fullscreen Resolution brought over; then the page buttons without Performance and Other, two to a row; then Done.
     */
    private static void layoutMain(java.util.List<net.minecraft.client.gui.GuiButton> buttons) {
        java.util.List<net.minecraft.client.gui.GuiButton> options = new java.util.ArrayList<net.minecraft.client.gui.GuiButton>();
        java.util.List<net.minecraft.client.gui.GuiButton> pages = new java.util.ArrayList<net.minecraft.client.gui.GuiButton>();
        net.minecraft.client.gui.GuiButton done = null;
        int left = Integer.MAX_VALUE, right = Integer.MIN_VALUE, top = Integer.MAX_VALUE, step = 21;
        java.util.TreeSet<Integer> rows = new java.util.TreeSet<Integer>();
        for (net.minecraft.client.gui.GuiButton b : buttons) {
            if (optionOf(b) != null) {
                options.add(b);
                left = Math.min(left, b.xPosition);
                right = Math.max(right, b.xPosition);
                top = Math.min(top, b.yPosition);
                rows.add(b.yPosition);
            } else if (b.id == 200) {
                done = b;
            } else {
                pages.add(b);
            }
        }
        if (options.size() < 2 || left == right) {
            return;
        }
        if (rows.size() > 1) {
            step = rows.higher(rows.first()) - rows.first();
        }
        java.util.List<String> order = java.util.Arrays.asList(MAIN);
        for (String name : ADDED) {
            net.minecraft.client.settings.GameSettings.Options o = option(name);
            boolean there = false;
            for (net.minecraft.client.gui.GuiButton b : options) {
                there |= optionOf(b) == o;
            }
            if (o != null && !there) {
                net.minecraft.client.gui.GuiButton made = make(o, left, top);
                options.add(made);
                buttons.add(made);
            }
        }
        java.util.Collections.sort(options, (a, b) -> {
            int ia = order.indexOf(optionOf(a).name()), ib = order.indexOf(optionOf(b).name());
            return Integer.compare(ia < 0 ? order.size() : ia, ib < 0 ? order.size() : ib);
        });
        int slot = 0;
        for (net.minecraft.client.gui.GuiButton b : options) {
            b.xPosition = slot % 2 == 0 ? left : right;
            b.yPosition = top + slot / 2 * step;
            slot++;
        }
        slot += slot % 2;
        java.util.Iterator<net.minecraft.client.gui.GuiButton> it = pages.iterator();
        while (it.hasNext()) {
            net.minecraft.client.gui.GuiButton b = it.next();
            String label = b.displayString.replace("...", "").trim();
            for (String key : GONE_PAGES) {
                if (label.equals(net.minecraft.client.resources.I18n.format(key).replace("...", "").trim())) {
                    buttons.remove(b);
                    it.remove();
                    break;
                }
            }
        }
        java.util.Collections.sort(pages, (a, b) -> a.yPosition != b.yPosition ? Integer.compare(a.yPosition, b.yPosition) : Integer.compare(a.xPosition, b.xPosition));
        for (net.minecraft.client.gui.GuiButton b : pages) {
            b.xPosition = slot % 2 == 0 ? left : right;
            b.yPosition = top + slot / 2 * step;
            slot++;
        }
        slot += slot % 2;
        if (done != null) {
            done.yPosition = top + slot / 2 * step + 4;
        }
    }

    /**
     * Puts the option's button after the page's last option, made like the page's own option buttons (OptiFine finds the
     * option from the button's id); buttons below that place (Done) move down a row.
     */
    private static void addOption(java.util.List<net.minecraft.client.gui.GuiButton> buttons, String name) {
        net.minecraft.client.settings.GameSettings.Options o = option(name);
        java.util.List<net.minecraft.client.gui.GuiButton> options = new java.util.ArrayList<net.minecraft.client.gui.GuiButton>();
        net.minecraft.client.gui.GuiOptionButton model = null;
        for (net.minecraft.client.gui.GuiButton b : buttons) {
            if (b instanceof net.minecraft.client.gui.GuiOptionSlider
                    || b instanceof net.minecraft.client.gui.GuiOptionButton && ((net.minecraft.client.gui.GuiOptionButton) b).returnEnumOptions() != null) {
                options.add(b);
                if (model == null && b instanceof net.minecraft.client.gui.GuiOptionButton) {
                    model = (net.minecraft.client.gui.GuiOptionButton) b;
                }
            }
        }
        if (o == null || model == null || options.size() < 2) {
            return;
        }
        int left = options.get(0).xPosition, right = left, step = 21;
        for (net.minecraft.client.gui.GuiButton b : options) {
            if (b.xPosition != left) {
                right = b.xPosition;
                break;
            }
        }
        for (net.minecraft.client.gui.GuiButton b : options) {
            if (b.yPosition != options.get(0).yPosition) {
                step = b.yPosition - options.get(0).yPosition;
                break;
            }
        }
        net.minecraft.client.gui.GuiButton last = options.get(options.size() - 1);
        boolean nextRow = last.xPosition != left;
        int x = nextRow ? left : right, y = nextRow ? last.yPosition + step : last.yPosition;
        net.minecraft.client.gui.GuiButton added = make(o, x, y);
        for (net.minecraft.client.gui.GuiButton b : buttons) {
            if (nextRow && !options.contains(b) && b.yPosition + 20 > y) {
                b.yPosition += step;
            }
        }
        buttons.add(added);
    }

    /**
     * The video settings screens (vanilla's and OptiFine's pages): the kept options' buttons are taken out and the options
     * after them move up into the free places, so the page has no holes. Returns how many were taken out.
     */
    public static int hidePreset(java.util.List<net.minecraft.client.gui.GuiButton> buttons) {
        java.util.List<net.minecraft.client.gui.GuiButton> options = new java.util.ArrayList<net.minecraft.client.gui.GuiButton>();
        java.util.List<net.minecraft.client.gui.GuiButton> kept = new java.util.ArrayList<net.minecraft.client.gui.GuiButton>();
        for (net.minecraft.client.gui.GuiButton b : buttons) {
            net.minecraft.client.settings.GameSettings.Options o = optionOf(b);
            if (o != null) {
                options.add(b);
                if (kept(o.name())) {
                    kept.add(b);
                }
            }
        }
        if (kept.isEmpty()) {
            return 0;
        }
        int[][] places = new int[options.size()][];
        for (int i = 0; i < places.length; i++) {
            places[i] = new int[] {options.get(i).xPosition, options.get(i).yPosition};
        }
        options.removeAll(kept);
        buttons.removeAll(kept);
        for (int i = 0; i < options.size(); i++) {
            options.get(i).xPosition = places[i][0];
            options.get(i).yPosition = places[i][1];
        }
        // The buttons under the options (pages, Done) move up to the row after the last option: no empty rows between.
        int last = Integer.MIN_VALUE, first = Integer.MAX_VALUE, step = 21;
        for (net.minecraft.client.gui.GuiButton b : options) {
            last = Math.max(last, b.yPosition);
        }
        for (int i = 1; i < places.length; i++) {
            if (places[i][1] != places[0][1]) {
                step = places[i][1] - places[0][1];
                break;
            }
        }
        for (net.minecraft.client.gui.GuiButton b : buttons) {
            if (!options.contains(b) && b.yPosition > last) {
                first = Math.min(first, b.yPosition);
            }
        }
        if (last != Integer.MIN_VALUE && first != Integer.MAX_VALUE && first > last + step) {
            int up = first - (last + step);
            for (net.minecraft.client.gui.GuiButton b : buttons) {
                if (!options.contains(b) && b.yPosition > last) {
                    b.yPosition -= up;
                }
            }
        }
        return kept.size();
    }
    private Boolean rawApplied;
    private java.lang.invoke.MethodHandle bobbing;
    private String blocks;
    private Field inGround;

    public Visuals() {
        super("graphics", "Graphics", "Things you can choose not to see", true);
        listed = false;
    }

    private static Visuals m() {
        return Modules.visuals;
    }

    /** RendererLivingEntity.doRender, first: true draws only the name tag (behind blocks with Entity Culling). */
    public static boolean nameOnly(Entity e) {
        return ready() && (m().culling.on() && Culling.nameOnly(e) || HologramTicks.onlyName(e));
    }

    /** Render.doRenderShadowAndFire: neither for what is drawn as its name tag, nor for a player around the camera, whose fire covers the view. */
    public static boolean noShadow(Entity e) {
        return Culling.around(e) || nameOnly(e);
    }

    /**
     * RendererLivingEntity.doRender's disableCull: a player around the camera is drawn without the sides turned away, as
     * from the inside they covered the view in plain colours.
     */
    public static void cullModel(Entity e) {
        if (Culling.around(e)) {
            net.minecraft.client.renderer.GlStateManager.enableCull();
        } else {
            net.minecraft.client.renderer.GlStateManager.disableCull();
        }
    }

    private static boolean ready() {
        return Menus.ready && m().enabled();
    }

    /** Hidden blocks are left out when chunks are built, so changing them rebuilds what you see. */
    @Override
    public void tick() {
        BiomeBlend.radius = (int) biomeBlend.get();
        String now = "" + tallGrass.on() + doubleGrass.on() + flowers.on() + doubleFlowers.on() + fences.on() + gates.on() + glass.on() + "/" + BiomeBlend.radius;
        if (blocks != null && !blocks.equals(now) && mc.renderGlobal != null) {
            mc.renderGlobal.loadRenderers();
        }
        blocks = now;
    }

    /**
     * Raw mouse input: the mouse's own movement, without Windows' pointer speed and acceleration, while the cursor is
     * captured in game. Asked of GLFW, which modern189's LWJGL runs on; nothing happens where it is missing.
     */
    public void applyRawInput() {
        boolean want = rawInput.on();
        if (rawApplied != null && rawApplied == want) {
            return;
        }
        rawApplied = want;
        try {
            Class<?> glfw = Class.forName("org.lwjgl.glfw.GLFW");
            if (want && !(Boolean) glfw.getMethod("glfwRawMouseMotionSupported").invoke(null)) {
                System.out.println("[corvid] raw mouse input is not supported here");
                return;
            }
            long window = (Long) glfw.getMethod("glfwGetCurrentContext").invoke(null);
            if (window != 0) {
                glfw.getMethod("glfwSetInputMode", long.class, int.class, int.class).invoke(null, window, 0x00033005, want ? 1 : 0);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            System.out.println("[corvid] raw mouse input unavailable: " + e);
        }
    }

    /** EntityRenderer.setupCameraTransform's view bobbing: skipped with Model Bobbing Only, so only the hand bobs. */
    public static void cameraBobbing(net.minecraft.client.renderer.EntityRenderer renderer, float partialTicks) {
        Visuals v = m();
        if (ready() && v.modelBobbing.on()) {
            return;
        }
        try {
            if (v.bobbing == null) {
                for (String name : new String[] {"func_78475_f", "setupViewBobbing"}) {
                    try {
                        java.lang.reflect.Method m = net.minecraft.client.renderer.EntityRenderer.class.getDeclaredMethod(name, float.class);
                        m.setAccessible(true);
                        v.bobbing = java.lang.invoke.MethodHandles.lookup().unreflect(m)
                                .asType(java.lang.invoke.MethodType.methodType(void.class, Object.class, float.class));
                        break;
                    } catch (NoSuchMethodException e) {
                        continue;
                    }
                }
            }
            v.bobbing.invokeExact((Object) renderer, partialTicks);
        } catch (Throwable e) {
            Failures.report(v, e instanceof RuntimeException ? (RuntimeException) e : new RuntimeException(e));
        }
    }

    /** BlockRendererDispatcher.renderBlock: true leaves the block out. */
    public static boolean block(IBlockState state) {
        if (!ready()) {
            return false;
        }
        Visuals v = m();
        Block b = state.getBlock();
        if (b instanceof BlockTallGrass) {
            return v.tallGrass.on();
        }
        if (b instanceof BlockDoublePlant) {
            BlockDoublePlant.EnumPlantType type = state.getValue(BlockDoublePlant.VARIANT);
            boolean grass = type == BlockDoublePlant.EnumPlantType.GRASS || type == BlockDoublePlant.EnumPlantType.FERN;
            return grass ? v.doubleGrass.on() : v.doubleFlowers.on();
        }
        if (b instanceof BlockFlower) {
            return v.flowers.on();
        }
        if (b instanceof BlockFence || b instanceof BlockWall) {
            return v.fences.on();
        }
        if (b == net.minecraft.init.Blocks.glass || b == net.minecraft.init.Blocks.glass_pane) {
            return v.glass.on();
        }
        return b instanceof BlockFenceGate && v.gates.on();
    }

    /** RenderManager.doRenderEntity: true skips the entity. */
    public static boolean entity(Entity e) {
        if (!ready()) {
            return false;
        }
        Visuals v = m();
        Entity viewer = mc.getRenderViewEntity();
        double d = v.entityDistance.get();
        if (d < 128 && viewer != null && e != viewer && e.getDistanceSqToEntity(viewer) > d * d
                || v.culling.on() && Culling.hidden(e)) {
            return true;
        }
        if (e instanceof EntityArmorStand) {
            return v.armorStands.on();
        }
        if (e instanceof EntityItemFrame) {
            return v.itemFrames.on();
        }
        return e instanceof EntityArrow && v.groundArrows.on() && v.inGround((EntityArrow) e);
    }

    private boolean inGround(EntityArrow arrow) {
        try {
            if (inGround == null) {
                try {
                    inGround = EntityArrow.class.getDeclaredField("field_70254_i");
                } catch (NoSuchFieldException e) {
                    inGround = EntityArrow.class.getDeclaredField("inGround");
                }
                inGround.setAccessible(true);
            }
            return inGround.getBoolean(arrow);
        } catch (ReflectiveOperationException | RuntimeException e) {
            Failures.report(this, e);
            groundArrows.set(0);
            return false;
        }
    }

    /** Render.renderLivingLabel: true when NameTags collected the tag, or it is not to be drawn. */
    public static boolean nameTag(net.minecraft.entity.Entity e, String text, double x, double y, double z, int maxDistance) {
        if (NameTags.near(e, x, y, z)) {
            return true;
        }
        CorvidUsers.tag(e, text, x, y, z, maxDistance);
        if (corvid.Modules.nametags.enabled()) {
            return corvid.Modules.nametags.draw(e, text, x, y, z, maxDistance, ready() && m().fastTags.on());
        }
        return ready() && m().fastTags.on() && NameTags.label(e, text, x, y, z, maxDistance);
    }

    /** EntityRenderer.updateCameraAndRender's renderGameOverlay call: the whole overlay through GUI Pre Render. */
    public static void overlay(net.minecraft.client.gui.GuiIngame gui, float partialTicks) {
        // Menu Blur's shader leaves it off, and only the vignette (drawn apart, or not at all) turned it on again: an
        // enchanted item's glint then filled its whole slot.
        net.minecraft.client.renderer.GlStateManager.enableDepth();
        if (ready() && m().hudCache.on()) {
            corvid.HudOverlay.render(gui, partialTicks, m().hudRate.get());
        } else {
            gui.renderGameOverlay(partialTicks);
        }
    }

    /** BlockModelRenderer.renderModelBrightnessColor (item frames' wooden frame): true when it came from a display list. */
    public static boolean blockModel(net.minecraft.client.renderer.BlockModelRenderer renderer, net.minecraft.client.resources.model.IBakedModel model,
            float brightness, float red, float green, float blue) {
        return ready() && m().itemCache.on() && BlockModelCache.draw(renderer, model, brightness, red, green, blue);
    }

    /** RenderItem.renderModel: true when the model came from Cached Item Models. */
    public static boolean itemModel(net.minecraft.client.renderer.entity.RenderItem renderer, net.minecraft.client.resources.model.IBakedModel model,
            int color, net.minecraft.item.ItemStack stack) {
        return ready() && m().itemCache.on() && ItemModelCache.draw(renderer, model, color, stack);
    }

    /** LayerArmorBase.renderGlint: how many times the enchantment glint is drawn over each armour piece (vanilla 2). */
    /** RenderEntityItem: how many copies of a dropped stack's model to draw (Minecraft: up to 5 for a big stack). */
    public static int itemCopies(int copies) {
        return ready() && m().singleItem.on() ? Math.min(copies, 1) : copies;
    }

    public static int glintPasses() {
        return ready() && m().fastGlint.on() ? 1 : 2;
    }

    /** Render.renderShadow: true when Fast Entity Shadows drew it. */
    public static boolean shadow(net.minecraft.client.renderer.entity.Render<?> render, Entity e, double x, double y, double z, float alpha,
            float partialTicks) {
        return ready() && m().fastShadows.on() && FastShadows.draw(render, e, x, y, z, alpha, partialTicks);
    }

    private static net.minecraft.entity.item.EntityItem frameEntity;
    private static final int[] MAP_COLORS = new int[256];

    /** RenderItemFrame.renderItem's new EntityItem: with Cached Item Models one, given the stack, serves every frame. */
    public static net.minecraft.entity.item.EntityItem frameEntity(net.minecraft.world.World world, double x, double y, double z,
            net.minecraft.item.ItemStack stack) {
        if (!ready() || !m().itemCache.on()) {
            return new net.minecraft.entity.item.EntityItem(world, x, y, z, stack);
        }
        if (frameEntity == null || frameEntity.worldObj != world) {
            frameEntity = new net.minecraft.entity.item.EntityItem(world, x, y, z, stack);
        } else {
            frameEntity.setEntityItemStack(stack);
        }
        return frameEntity;
    }

    private static net.minecraft.world.storage.MapData[] frameMaps = new net.minecraft.world.storage.MapData[64];
    private static net.minecraft.world.World frameMapsWorld;

    /**
     * RenderItemFrame.renderItem's ItemMap.getMapData: it built "map_" + the number and looked it up by that new string,
     * every frame for every map. A loaded map stays the same object for the world, so it is kept by number.
     */
    public static net.minecraft.world.storage.MapData frameMap(net.minecraft.item.ItemMap item, net.minecraft.item.ItemStack stack,
            net.minecraft.world.World world) {
        int id = stack.getMetadata();
        if (!ready() || !m().itemCache.on() || id < 0 || id >= 32768) {
            return item.getMapData(stack, world);
        }
        if (world != frameMapsWorld) {
            frameMapsWorld = world;
            java.util.Arrays.fill(frameMaps, null);
            mapsCleared();
        }
        if (id >= frameMaps.length) {
            frameMaps = java.util.Arrays.copyOf(frameMaps, Math.max(id + 1, frameMaps.length * 2));
            frameInstances = java.util.Arrays.copyOf(frameInstances, frameMaps.length);
        }
        net.minecraft.world.storage.MapData data = frameMaps[id];
        if (data == null) {
            data = item.getMapData(stack, world);
            frameMaps[id] = data;
        }
        lastFrameMapId = id;
        lastFrameMap = data;
        return data;
    }

    private static Object[] frameInstances = new Object[64];
    private static int lastFrameMapId = -1;
    private static net.minecraft.world.storage.MapData lastFrameMap;
    private static final java.lang.invoke.MethodHandle MAP_INSTANCE = mapInstanceHandle();
    /** Self-test: map drawers taken from the kept ones. */
    public static int mapInstancesKept;

    private static java.lang.invoke.MethodHandle mapInstanceHandle() {
        for (java.lang.reflect.Method method : net.minecraft.client.gui.MapItemRenderer.class.getDeclaredMethods()) {
            if ((method.getName().equals("func_148248_b") || method.getName().equals("getMapRendererInstance")) && method.getParameterTypes().length == 1) {
                try {
                    method.setAccessible(true);
                    return java.lang.invoke.MethodHandles.lookup().unreflect(method)
                            .asType(java.lang.invoke.MethodType.methodType(Object.class, Object.class, net.minecraft.world.storage.MapData.class));
                } catch (ReflectiveOperationException | RuntimeException e) {
                    return null;
                }
            }
        }
        return null;
    }

    /**
     * MapItemRenderer.renderMap's getMapRendererInstance: a lookup by the map's name among every map drawn, for each framed map
     * each frame. The drawer of a framed map (found by number just before, in frameMap) is kept until the maps are cleared.
     */
    public static Object mapInstance(Object renderer, net.minecraft.world.storage.MapData data) throws Throwable {
        int id = lastFrameMapId;
        boolean framed = data == lastFrameMap && id >= 0 && id < frameInstances.length;
        lastFrameMap = null;
        if (framed && frameInstances[id] != null) {
            mapInstancesKept++;
            return frameInstances[id];
        }
        Object instance = MAP_INSTANCE.invokeExact(renderer, data);
        if (framed) {
            frameInstances[id] = instance;
        }
        return instance;
    }

    /** MapItemRenderer.clearLoadedMaps: the kept drawers' textures are deleted with them. */
    public static void mapsCleared() {
        java.util.Arrays.fill(frameInstances, null);
        lastFrameMap = null;
    }

    /** MapItemRenderer$Instance.render's bindTexture(location): the map's own texture by its id (by name with shaders). */
    public static void mapBind(net.minecraft.client.renderer.texture.TextureManager manager, net.minecraft.util.ResourceLocation location,
            net.minecraft.client.renderer.texture.DynamicTexture texture) {
        if (!ready() || !m().itemCache.on() || NameTags.shaders()) {
            manager.bindTexture(location);
        } else {
            net.minecraft.client.renderer.GlStateManager.bindTexture(texture.getGlTextureId());
        }
    }

    private static int mapQuadList;
    /** Self-test: map squares drawn from the display list. */
    public static int mapQuads;

    /** Self-test: false builds the square's vertices and throws them away, as before. */
    public static boolean skipMapVertices = true;

    /** True when the square was drawn from its list, so render skips building its vertices. */
    public static boolean mapQuadDrawn() {
        if (!skipMapVertices || mapQuadList == 0 || !ready() || !m().itemCache.on() || NameTags.shaders()) {
            return false;
        }
        net.minecraft.client.renderer.GlStateManager.callList(mapQuadList);
        mapQuads++;
        return true;
    }

    /**
     * MapItemRenderer$Instance.render's first Tessellator.draw: the map's square, built vertex by vertex and drawn on its own
     * for every map every frame. With Cached Item Models it is built once into a display list; the vertices the game added
     * are dropped. Off with OptiFine shaders.
     */
    public static void mapQuad(net.minecraft.client.renderer.Tessellator tessellator) {
        if (!ready() || !m().itemCache.on() || NameTags.shaders()) {
            tessellator.draw();
            return;
        }
        if (mapQuadList == 0) {
            int id = net.minecraft.client.renderer.GLAllocation.generateDisplayLists(1);
            org.lwjgl.opengl.GL11.glNewList(id, org.lwjgl.opengl.GL11.GL_COMPILE);
            tessellator.draw();
            org.lwjgl.opengl.GL11.glEndList();
            mapQuadList = id;
        } else {
            net.minecraft.client.renderer.WorldRenderer buffer = tessellator.getWorldRenderer();
            buffer.finishDrawing();
            buffer.reset();
        }
        net.minecraft.client.renderer.GlStateManager.callList(mapQuadList);
        mapQuads++;
    }

    private static final java.util.Map<Object, byte[]> MAP_PIXELS = new java.util.WeakHashMap<Object, byte[]>();
    /** Self-test: map texture updates skipped. */
    public static int mapsSkipped;

    /**
     * MapItemRenderer$Instance.updateMapTexture: true when the map's pixels are those already in its texture. Servers send
     * marker-only map packets every few ticks, and each one recoloured and uploaded the whole texture.
     */
    public static boolean mapUnchanged(Object instance, net.minecraft.world.storage.MapData data) {
        byte[] last = MAP_PIXELS.get(instance);
        if (last != null && java.util.Arrays.equals(last, data.colors)) {
            mapsSkipped++;
            return true;
        }
        if (last == null || last.length != data.colors.length) {
            MAP_PIXELS.put(instance, data.colors.clone());
        } else {
            System.arraycopy(data.colors, 0, last, 0, last.length);
        }
        return false;
    }

    /** MapItemRenderer's texture update: each map colour and shade worked out once (three divisions a pixel otherwise). */
    public static int mapColor(net.minecraft.block.material.MapColor color, int shade) {
        int at = color.colorIndex << 2 | shade;
        int argb = MAP_COLORS[at];
        if (argb == 0) {
            argb = color.getMapColor(shade);
            MAP_COLORS[at] = argb;
        }
        return argb;
    }

    /** RenderItemFrame.renderItem: true draws the frame without its map. */
    public static boolean frameItem(EntityItemFrame frame) {
        return ready() && m().maps.on() && FrameItems.item(frame) != null && FrameItems.item(frame).getItem() instanceof ItemMap;
    }

    /** LayerArrow.doRenderLayer: true hides arrows stuck in players and mobs. */
    /** 0 off, 1 quality, 2 balance, 3 performance. */
    public static int lazyChunks() {
        return ready() ? m().lazyChunks.index() : 0;
    }

    public static boolean stuckArrows() {
        return ready() && m().stuckArrows.on();
    }

    /** TileEntityRendererDispatcher.renderTileEntityAt: skulls, and the mob turning inside a spawner. */
    public static boolean tileEntity(TileEntity t) {
        if (!ready()) {
            return false;
        }
        Visuals v = m();
        Entity viewer = mc.getRenderViewEntity();
        double d = v.tileDistance.get();
        if (d < 64 && viewer != null && t.getDistanceSq(viewer.posX, viewer.posY, viewer.posZ) > d * d
                || v.culling.on() && Culling.hidden(t)) {
            return true;
        }
        return t instanceof TileEntitySkull && v.skulls.on() || t instanceof TileEntityMobSpawner && v.spawnerMob.on();
    }

    /** Name tags and holograms farther than the chosen distance are not drawn (each is text with its own background). */
    public static boolean nameHidden(Entity e) {
        if (!ready()) {
            return false;
        }
        double d = m().nameDistance.get();
        Entity viewer = mc.getRenderViewEntity();
        return d < 64 && viewer != null && e.getDistanceSqToEntity(viewer) > d * d;
    }

    /** EffectRenderer.addEffect: true drops the particle. */
    public static boolean particle(EntityFX fx) {
        if (!ready()) {
            return false;
        }
        Visuals v = m();
        Entity viewer = mc.getRenderViewEntity();
        double pd = v.particleDistance.get();
        if (pd < 16 && viewer != null && fx.getDistanceSqToEntity(viewer) > pd * pd) {
            return true;
        }
        // Every block particle (breaking, hitting, sprinting, landing) is an EntityDiggingFX.
        return fx instanceof EntityLavaFX && v.lava.on() || fx instanceof net.minecraft.client.particle.EntityDiggingFX && v.breaking.on()
                || v.particleLimit.get() < 4000 && v.particles() >= v.particleLimit.get();
    }

    /** How many particles there are now, from EffectRenderer's layers. */
    private int particles() {
        try {
            if (layers == null) {
                try {
                    layers = net.minecraft.client.particle.EffectRenderer.class.getDeclaredField("field_78876_b");
                } catch (NoSuchFieldException e) {
                    layers = net.minecraft.client.particle.EffectRenderer.class.getDeclaredField("fxLayers");
                }
                layers.setAccessible(true);
            }
            int n = 0;
            for (Object[] layer : (Object[][]) layers.get(mc.effectRenderer)) {
                for (Object list : layer) {
                    n += ((java.util.List<?>) list).size();
                }
            }
            return n;
        } catch (ReflectiveOperationException | RuntimeException e) {
            Failures.report(this, e);
            particleLimit.set(4000);
            return 0;
        }
    }

    /** EffectRenderer.addBlockDestroyEffects / addBlockHitEffects. */
    public static boolean breaking() {
        return ready() && m().breaking.on();
    }
}
