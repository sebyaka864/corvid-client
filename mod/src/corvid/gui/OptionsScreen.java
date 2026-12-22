package corvid.gui;

import java.util.ArrayList;
import java.util.List;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import corvid.Config;
import corvid.Keys;
import corvid.Module;
import corvid.Modules;
import corvid.Render;
import corvid.Setting;
import corvid.Toasts;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

/**
 * Corvid Options, from the title screen: the client's own settings in pages (General, Graphics, Menus) with a search,
 * and saved profiles with the HUD look every module gets. Each row is a module's switch, one of its settings or a key.
 */
public class OptionsScreen extends GuiScreen {
    private static final ResourceLocation EMBLEM = new ResourceLocation("corvid", "textures/gui/emblem.png");
    private static final String[] PAGES = {"General", "Graphics", "Menus", "Controls", "Theme"};
    private static final String[] PROFILE_PAGES = {"Profiles", "Marketplace", "New Profile", "Profile Settings", "Open Folder"};
    private static final int MARKET_ROW = 28;
    private static final int SIDE = 84, HEADER = 50;
    private static int page;
    private static int profilePage;

    private final GuiScreen parent;
    private final long opened = Header.opened();
    private long pageAt;
    private boolean profiles;
    private GuiTextField search, name;
    private final List<Row> rows = new ArrayList<Row>();
    private List<String> saved = new ArrayList<String>();
    private int scroll, view, contentHeight;
    private Row dragging, binding;
    private ColorPicker picker;

    /** A line of a page: a heading, a module's switch, a setting, or a key. */
    private static final class Row {
        final String label, note;
        final Module module;
        final Setting setting;
        final KeyBinding key;
        int y, h;

        Row(String label, String note, Module module, Setting setting, KeyBinding key) {
            this.label = label;
            this.note = note;
            this.module = module;
            this.setting = setting;
            this.key = key != null ? key : setting != null ? setting.binding : null;
        }

        boolean heading() {
            return module == null && setting == null && key == null;
        }

        boolean slider() {
            return setting != null && setting.kind == Setting.Kind.NUMBER;
        }

        boolean shown() {
            return setting == null || setting.shown();
        }
    }

    /** Settings, open at the Theme page. */
    static OptionsScreen theme(GuiScreen parent) {
        page = 4;
        return new OptionsScreen(parent, false);
    }

    /** Corvid Options at the profile marketplace, read anew. */
    public static OptionsScreen market(GuiScreen parent) {
        profilePage = 1;
        corvid.feature.ProfileMarket.refresh();
        return new OptionsScreen(parent, true);
    }

    public OptionsScreen(GuiScreen parent, boolean profiles) {
        this.parent = parent;
        this.profiles = profiles;
    }

    private static Row heading(String label) {
        return new Row(label, null, null, null, null);
    }

    private static Row module(String label, String id) {
        Module m = Modules.get(id);
        return m == null ? null : new Row(label, null, m, null, null);
    }

    private static Row setting(String label, String moduleId, String settingId) {
        return setting(label, null, moduleId, settingId);
    }

    private static Row setting(String label, String note, String moduleId, String settingId) {
        Module m = Modules.get(moduleId);
        if (m != null) {
            for (Setting s : m.settings) {
                if (s.id.equals(settingId)) {
                    return new Row(label, note, null, s, null);
                }
            }
        }
        return null;
    }

    /** Every setting of a module, under its own names, but those another page already lists. */
    private static Row[] all(String moduleId, String... elsewhere) {
        Module m = Modules.get(moduleId);
        if (m == null) {
            return new Row[0];
        }
        List<String> skip = java.util.Arrays.asList(elsewhere);
        List<Row> rows = new ArrayList<Row>();
        for (Setting s : m.settings) {
            if (!skip.contains(s.id)) {
                rows.add(new Row(s.name, null, null, s, null));
            }
        }
        return rows.toArray(new Row[0]);
    }

    private static Row key(String label, KeyBinding key) {
        return new Row(label, null, null, null, key);
    }

    private static List<Row> page(int i) {
        List<Row> list = new ArrayList<Row>();
        switch (i) {
            case 0:
                add(list, heading("General"), setting("Hide Mods in F3", "hud", "hideInF3"),
                        setting("Disable Scroll Wheel", "hotbar keeps its slot", "graphics", "noscroll"),
                        setting("Raw Mouse Input", "graphics", "rawinput"),
                        setting("Corvid Logo Location", "in your inventory", "graphics", "logo"));
                add(list, heading("Mods"), setting("Mod Text Shadow", "hud", "textshadow"), module("Custom Font", "hdfont"),
                        setting("Font", "hdfont", "font"), setting("Custom Font File", "hdfont", "custom"), setting("Bold Font", "hdfont", "bold"),
                        setting("Font Size", "hdfont", "size"));
                break;
            case 1:
                add(list, heading("Render Options"), setting("Model Bobbing Only", "the hand bobs, the camera stays still", "graphics", "modelbobbing"),
                        setting("Centered Potion Inventory", "with Animations on", "oldanimations", "inventory"),
                        setting("Hide Block Particles", "breaking, hitting, sprinting, landing", "graphics", "breaking"), setting("Hide Lava Particles", "graphics", "lava"),
                        setting("Unfocused FPS Limit", "with Background FPS on", "backgroundfps", "limit"));
                add(list, heading("FPS Boost"), setting("Fast Entity Shadows", "the same shadows, all drawn at once", "graphics", "fastshadows"),
                        setting("Cached Item Models", "each item model is built once, then replayed (dropped items, hotbar, inventory)",
                                "graphics", "itemcache"),
                        setting("Single Pass Armor Glint", "the enchantment shine drawn once instead of twice; a little fainter",
                                "graphics", "fastglint"),
                        setting("Unstacked Items", "a dropped stack is drawn as one item instead of up to five (generators)",
                                "graphics", "singleitem"),
                        setting("Entity Culling", "mobs, items and chests behind walls are not drawn", "graphics", "culling"),
                        setting("Batched Name Tags", "every name tag and hologram drawn at once", "graphics", "fasttags"),
                        setting("Biome Blend", "how far grass, leaves and water blend between biomes (1 = Minecraft's own)", "graphics", "biomeblend"),
                        setting("GUI Pre Render", "the whole HUD (hotbar, chat, scoreboard, modules) is redrawn only at its refresh rate",
                                "graphics", "hudcache"),
                        setting("HUD Refresh Rate", "graphics", "hudrate"),
                        setting("Entity Render Distance", "128 = all", "graphics", "entitydistance"),
                        setting("Tile Entity Render Distance", "64 = all", "graphics", "tiledistance"),
                        setting("Particle Limit", "4000 = no limit", "graphics", "particles"),
                        setting("Lazy Chunk Loading", "new chunks shown over a few frames instead of all at once: no stutter", "graphics", "lazychunks"));
                add(list, heading("Visuals"), setting("Hide Tall Grass", "graphics", "tallgrass"),
                        setting("Hide Double Tall Grass", "graphics", "doublegrass"), setting("Hide Flowers", "graphics", "flowers"),
                        setting("Hide Double Tall Flowers", "graphics", "doubleflowers"),
                        setting("Hide Fences and Walls", "graphics", "fences"), setting("Hide Fence Gates", "graphics", "gates"),
                        setting("Hide Skulls", "graphics", "skulls"), setting("Hide Armor Stands", "graphics", "armorstands"),
                        setting("Hide Item Frames", "graphics", "itemframes"), setting("Hide Maps in Item Frames", "graphics", "maps"),
                        setting("Hide Stuck Arrows", "graphics", "stuckarrows"), setting("Hide Ground Arrows", "graphics", "groundarrows"),
                        setting("Hide Mob in Spawner", "graphics", "spawnermob"));
                break;
            case 2:
                add(list, heading("Menus"), setting("Corvid Title Screen and Backgrounds", "theme", "menus"),
                        key("Mod Menu Keybind", Keys.menu),
                        key("HUD Editor Keybind", Keys.hudEditor),
                        setting("Enhanced Mod Sorting", "enabled modules first", "theme", "sorting"));
                add(list, heading("Animations"), setting("Menu Animations", "theme", "menuanimations"),
                        setting("Menu Animation Speed", "theme", "menuspeed"),
                        setting("Smooth Hotbar", "animations", "hotbarslide"), setting("Hotbar Item Bounce", "animations", "hotbarbounce"),
                        setting("Inventory Open Animation", "animations", "inventoryopen"), setting("Tab List Drop-down", "animations", "tabopen"),
                        setting("Menu Background Fade", "animations", "backgroundfade"),
                        setting("Scoreboard and Titles Slide In", "animations", "appear"));
                if (Modules.nineFix.available()) {
                    add(list, heading("NineFix (after a restart)"));
                    add(list, all("ninefix"));
                }
                break;
            case 3:
                add(list, heading("Controls"));
                for (KeyBinding key : Keys.all) {
                    String d = key.getKeyDescription();
                    int bracket = d.indexOf(" (");
                    list.add(new Row(bracket < 0 ? d : d.substring(0, bracket), bracket < 0 ? null : d.substring(bracket + 2, d.length() - 1), null, null, key));
                }
                break;
            default:
                add(list, heading("Theme"), module("Corvid Theme", "theme"));
                add(list, all("theme", "menus", "sorting", "menuanimations", "menuspeed"));
                break;
        }
        return list;
    }

    private static List<Row> profileLook() {
        List<Row> list = new ArrayList<Row>();
        add(list, heading("Text (every HUD module)"), setting("Text Shadow", "hud", "textshadow"),
                setting("Text Color", "hud", "textcolor"));
        add(list, heading("Background (every HUD module)"), setting("Background", "hud", "background"),
                setting("Background Color", "hud", "bgcolor"), setting("Rounded Corners", "hud", "rounded"),
                setting("Border", "hud", "border"),
                setting("Border Color", "hud", "bordercolor"), setting("Border Width", "hud", "borderwidth"));
        return list;
    }

    private static void add(List<Row> list, Row... rows) {
        for (Row r : rows) {
            if (r != null) {
                list.add(r);
            }
        }
    }

    private boolean profileLookShown() {
        return profiles && profilePage == 3;
    }

    private void build() {
        rows.clear();
        String query = search == null ? "" : search.getText().trim().toLowerCase();
        if (profiles) {
            if (profileLookShown()) {
                rows.addAll(profileLook());
            }
        } else if (!query.isEmpty()) {
            for (int i = 0; i < PAGES.length; i++) {
                for (Row r : page(i)) {
                    if (!r.heading() && r.label.toLowerCase().contains(query)) {
                        rows.add(r);
                    }
                }
            }
        } else {
            rows.addAll(page(page));
        }
        int y = 0;
        for (Row r : rows) {
            if (!r.shown()) {
                r.h = 0;
                continue;
            }
            r.y = y;
            r.h = r.heading() ? (y == 0 ? 14 : 20) : r.slider() ? 26 : 18;
            y += r.h;
        }
        contentHeight = y;
        scroll = MathHelper.clamp_int(scroll, 0, maxScroll());
        view = Math.round(Draw.glide(this, scroll, 0.5f));
    }

    @Override
    public void initGui() {
        window.fit(this);
        Keyboard.enableRepeatEvents(true);
        String old = search == null ? "" : search.getText();
        search = Header.search(width, old);
        String oldName = name == null ? "" : name.getText();
        name = new GuiTextField(1, fontRendererObj, contentX() + 6, HEADER + 22, 160, 12);
        name.setEnableBackgroundDrawing(false);
        name.setMaxStringLength(32);
        name.setText(oldName);
        saved = Config.profiles();
        build();
    }

    private int contentX() {
        return 12 + SIDE + 10;
    }

    private int contentW() {
        return width - contentX() - 14;
    }

    private int contentH() {
        return height - HEADER - 8;
    }

    private int maxScroll() {
        return Math.max(0, contentHeight - contentH());
    }

    private int animTop() {
        return Math.round((1 - Draw.ease(opened, 340)) * 10);
    }

    private final Window window = new Window();

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        if (window.closed()) {
            mc.displayGuiScreen(parent);
            return;
        }
        if (mc.theWorld == null) {
            window.full(this);
            drawDefaultBackground();
            window.inner(this);
        }
        window.begin(this, mc.theWorld != null, Draw.ease(opened, 420));
        try {
            drawWindow(mouseX - window.x, mouseY - window.y, partialTicks);
        } finally {
            window.end();
        }
    }

    private void drawWindow(int mouseX, int mouseY, float partialTicks) {
        build();
        int accent = Draw.accent(), a = animTop();
        GlStateManager.pushMatrix();
        GlStateManager.translate(0, a, 0);
        mouseY -= a;

        Header.draw(width, mouseX, mouseY, profiles ? Header.PROFILES : Header.SETTINGS, profiles ? null : search, "Search...");
        String[] side = profiles ? PROFILE_PAGES : PAGES;
        int selected = profiles ? profilePage : search.getText().isEmpty() ? page : -1;
        if (!profiles) {
            Draw.centered("Overview", 12 + SIDE / 2, HEADER + 2, Draw.WEAK);
        }
        if (selected >= 0) {
            float[] drop = Draw.droplet(profiles ? "options-profiles-side" : "options-side", sideY(selected), 16);
            Draw.highlight(12 + drop[2], drop[0], 12 + SIDE - drop[2], drop[1]);
        }
        for (int i = 0; i < side.length; i++) {
            int y = sideY(i);
            boolean hover = mouseX >= 12 && mouseX < 12 + SIDE && mouseY >= y && mouseY < y + 16;
            float lit = Draw.motion(side[i] + "-side", hover && i != selected);
            if (lit > 0) {
                Render.box(12, y, 12 + SIDE, y + 16, Render.alpha(0x30FFFFFF, lit), Render.alpha(0x30FFFFFF, lit), true);
            }
            Draw.fitted(side[i], 18 + Math.round(2 * Draw.motion(side[i] + "-in", hover || i == selected)), y + 4, SIDE - 12, Draw.TEXT);
        }

        if (profiles && profilePage == 0) {
            drawProfiles(mouseX, mouseY, accent);
        } else if (profiles && profilePage == 1) {
            drawMarket(mouseX, mouseY, accent);
        } else if (profiles && profilePage == 2) {
            drawNewProfile(accent);
        } else {
            drawRows(mouseX, mouseY, accent);
        }
        if (picker != null) {
            picker.draw(mouseX, mouseY);
        }
        GlStateManager.popMatrix();
    }

    private int sideY(int i) {
        return HEADER + (profiles ? 0 : 14) + i * 19;
    }

    private void drawRows(int mouseX, int mouseY, int accent) {
        int x = contentX(), w = contentW(), top = HEADER;
        scissor(x - 2, top + animTop(), w + 14, contentH());
        float shown = Draw.ease(pageAt, 180);
        int lift = Math.round((1 - shown) * 8);
        Row tipped = null;
        for (Row r : rows) {
            if (r.h == 0) {
                continue;
            }
            int y = top + r.y - view + lift;
            if (y + r.h < top || y > top + contentH()) {
                continue;
            }
            if (!r.heading() && (r.setting != null || r.module != null) && mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + r.h
                    && mouseY >= top && mouseY < top + contentH()) {
                tipped = r;
            }
            if (r.heading()) {
                Draw.text(r.label, x, y + r.h - 12, Draw.WEAK);
            } else if (r.slider()) {
                Draw.text(r.label, x + 4, y + 2, Draw.TEXT);
                String v = r.setting.display();
                Draw.text(v, x + w - 6 - Draw.width(v), y + 2, Draw.WEAK);
                float f = Draw.glide(System.identityHashCode(r.setting) + "-fill", (float) ((r.setting.get() - r.setting.min) / (r.setting.max - r.setting.min)), 0.002f);
                int bx = x + 4, bw = w - 12, by = y + 16;
                if (!Modules.theme.cleanSlider(bx, by - 3, bw, 9, 0, true, f)) {
                    Render.box(bx, by, bx + bw, by + 3, 0xFF3A3A40, 0xFF3A3A40, true);
                    Render.box(bx, by, bx + Math.round(bw * f), by + 3, accent, accent, true);
                    int kx = bx + Math.round(bw * f);
                    Render.roundRect(kx - 4, by - 3, kx + 4, by + 6, 4, 0xFFFFFFFF);
                }
            } else if (r.key != null) {
                Draw.text(r.label, x + 4, y + 5, Draw.TEXT);
                String k = r == binding ? "> press a key <" : r.key.getKeyCode() == 0 ? "None"
                        : net.minecraft.client.settings.GameSettings.getKeyDisplayString(r.key.getKeyCode());
                int kw = Math.max(70, Draw.width(k) + 12), kx = x + w - 6 - kw;
                if (!Modules.theme.clean(kx, y + 1, kx + kw, y + 16, 0, r == binding ? accent : 0)) {
                    Render.box(kx, y + 1, kx + kw, y + 16, 0x50000000, 0x50000000, true);
                    Render.outline(kx, y + 1, kx + kw, y + 16, r == binding ? accent : 0x50FFFFFF, true);
                }
                Draw.centered(k, kx + kw / 2, y + 5, Draw.TEXT);
            } else if (r.setting != null && r.setting.kind == Setting.Kind.CHOICE) {
                Draw.text(r.label, x + 4, y + 5, Draw.TEXT);
                int cw = 110, cx = x + w - 6 - cw;
                Draw.text("‹", cx, y + 3, Draw.TEXT);
                Draw.text("›", cx + cw - 4, y + 3, Draw.TEXT);
                Draw.centered(Draw.fit(r.setting.display(), cw - 20), cx + cw / 2, y + 2, Draw.TEXT);
                int n = r.setting.choices.length, seg = (cw - 20) / Math.max(1, n);
                for (int i = 0; i < n; i++) {
                    int sx = cx + 10 + i * seg;
                    Draw.rect(sx + 1, y + 13, sx + seg - 1, y + 14, 0xFF4A4A52);
                }
                int at = cx + 10 + Math.round(Draw.glide(System.identityHashCode(r.setting) + "-choice", r.setting.index() * seg, 0.5f));
                Draw.rect(at + 1, y + 13, at + seg - 1, y + 14, accent);
            } else if (r.setting != null && r.setting.kind == Setting.Kind.COLOR) {
                Draw.text(r.label, x + 4, y + 5, Draw.TEXT);
                String v = r.setting.effect() == 0 ? r.setting.display() : Setting.EFFECTS[r.setting.effect()];
                Draw.text(v, x + w - 30 - Draw.width(v), y + 5, Draw.WEAK);
                Draw.rect(x + w - 24, y + 2, x + w - 6, y + 15, r.setting.color());
                Draw.outline(x + w - 25, y + 1, x + w - 5, y + 16, picker != null && picker.setting == r.setting ? accent : 0x60FFFFFF);
            } else {
                boolean on = r.module != null ? r.module.enabled() : r.setting.on();
                Draw.toggle(r.module != null ? r.module : r.setting, x + 4, y + 4, on);
                Draw.text(r.label, x + 30, y + 5, Draw.TEXT);
                if (r.note != null) {
                    Draw.small(r.note, x + 38 + Draw.width(r.label), y + 6, Draw.WEAK);
                }
            }
        }
        if (rows.isEmpty()) {
            Draw.text(profiles ? "" : "Nothing matches \"" + search.getText() + "\"", x, top + 4, Draw.WEAK);
        }
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        if (picker == null) {
            String about = tipped == null ? null : tipped.note != null ? tipped.note
                    : tipped.setting != null ? tipped.setting.description() : tipped.module.description;
            Draw.tip(tipped, tipped == null ? null : tipped.label, about, mouseX, mouseY, x + w + 10);
        }
        if (maxScroll() > 0) {
            int track = contentH(), bar = Math.max(16, track * track / (track + maxScroll()));
            int by = top + (track - bar) * view / maxScroll();
            if (Modules.theme.glass()) {
                Render.roundRect(width - 8.5f, by, width - 4.5f, by + bar, 2, 0xC8FFFFFF);
            } else {
                Render.box(width - 8, by, width - 5, by + bar, accent, accent, true);
            }
        }
    }

    private static final int CARD_W = 100, CARD_H = 72;

    private int cardX(int i) {
        int columns = Math.max(1, (contentW() + 8) / (CARD_W + 8));
        return contentX() + i % columns * (CARD_W + 8);
    }

    private int cardY(int i) {
        int columns = Math.max(1, (contentW() + 8) / (CARD_W + 8));
        return HEADER + i / columns * (CARD_H + 8) - view;
    }

    private void drawProfiles(int mouseX, int mouseY, int accent) {
        if (saved.isEmpty()) {
            Draw.text("No profiles yet: New Profile saves your current setup.", contentX(), HEADER + 4, Draw.WEAK);
            return;
        }
        for (int i = 0; i < saved.size(); i++) {
            int x = cardX(i), y = cardY(i);
            boolean hover = mouseX >= x && mouseX < x + CARD_W && mouseY >= y && mouseY < y + CARD_H;
            boolean inUse = saved.get(i).equals(Config.active);
            if (Modules.theme.glass()) {
                Modules.theme.glass(x, y, x + CARD_W, y + CARD_H, Draw.motion(saved.get(i) + "-card", hover));
            } else if (!Modules.theme.clean(x, y, x + CARD_W, y + CARD_H, Draw.motion(saved.get(i) + "-card", hover), inUse ? accent : 0)) {
                Render.box(x, y, x + CARD_W, y + CARD_H, 0x60000000, 0x60000000, true);
                Render.outline(x, y, x + CARD_W, y + CARD_H, hover || inUse ? accent : Render.alpha(accent, 0.5f), true);
            }
            Draw.centered(Draw.fit(saved.get(i), CARD_W - 8), x + CARD_W / 2, y + 5, Draw.TEXT);
            if (inUse) {
                Draw.small("In use", x + CARD_W - 4 - (int) (Draw.width("In use") * 0.75f), y + 17, accent);
            }
            GlStateManager.enableBlend();
            GlStateManager.color(1, 1, 1, 1);
            mc.getTextureManager().bindTexture(corvid.theme.Tint.of(EMBLEM));
            Gui.drawModalRectWithCustomSizedTexture(x + CARD_W / 2 - 14, y + 17, 0, 0, 28, 28, 28, 28);
            String[] actions = {"Load", "Copy", "Share"};
            for (int k = 0; k < 3; k++) {
                int ax = x + 4 + k * 31, ay = y + CARD_H - 16;
                boolean on = mouseX >= ax && mouseX < ax + 30 && mouseY >= ay && mouseY < ay + 12;
                Draw.small(actions[k], ax + (30 - (int) (Draw.width(actions[k]) * 0.75f)) / 2, ay + 3,
                        on ? accent : Draw.WEAK);
            }
            // Delete stays apart from the rest, in the corner, red when the mouse is on it.
            boolean del = mouseX >= x + CARD_W - 13 && mouseX < x + CARD_W - 2 && mouseY >= y + 2 && mouseY < y + 13;
            if (hover || del) {
                Render.box(x + CARD_W - 13, y + 2, x + CARD_W - 2, y + 13, del ? 0xC0E5263C : 0x40FFFFFF, del ? 0xC0B81C30 : 0x40FFFFFF, true);
                Draw.centered("×", x + CARD_W - 7, y + 3, del ? 0xFFFFFFFF : Draw.WEAK);
            }
        }
    }

    private int marketY(int i) {
        return HEADER + 16 + i * MARKET_ROW - view;
    }

    /** Shared profiles, newest first: name, who shared it and when, and Get. */
    private void drawMarket(int mouseX, int mouseY, int accent) {
        int x = contentX(), w = contentW();
        Draw.text(corvid.feature.ProfileMarket.status, x, HEADER + 2, Draw.WEAK);
        java.util.List<corvid.feature.ProfileMarket.Entry> list = corvid.feature.ProfileMarket.entries;
        scissor(x - 2, HEADER + 14 + animTop(), w + 14, contentH() - 14);
        long now = System.currentTimeMillis() / 1000;
        for (int i = 0; i < list.size(); i++) {
            int y = marketY(i) + Math.round((1 - Draw.ease(pageAt + Math.min(i, 20) * 20L, 200)) * 8);
            if (y + MARKET_ROW < HEADER || y > HEADER + contentH()) {
                continue;
            }
            corvid.feature.ProfileMarket.Entry e = list.get(i);
            boolean hover = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + MARKET_ROW - 4 && mouseY >= HEADER + 14;
            float lit = Draw.motion(e, hover);
            if (Modules.theme.glass()) {
                Modules.theme.glass(x, y, x + w, y + MARKET_ROW - 4, lit);
            } else if (!Modules.theme.clean(x, y, x + w, y + MARKET_ROW - 4, lit)) {
                int fill = Render.mix(0x50000000, 0x30FFFFFF, lit);
                Render.box(x, y, x + w, y + MARKET_ROW - 4, fill, fill, true);
            }
            Draw.text(Draw.fit(e.name, w - 120), x + 6, y + 3, Draw.TEXT);
            Draw.small("by " + e.author + " (not verified)  ·  " + age(now - e.time), x + 6, y + 14, Draw.WEAK);
            boolean get = hover && mouseX >= x + w - 46;
            if (!Modules.theme.cleanAccent(x + w - 46, y + 4, x + w - 6, y + 20, get ? 1 : 0)) {
                Render.box(x + w - 46, y + 4, x + w - 6, y + 20, get ? accent : Render.alpha(accent, 0.6f),
                        Render.mix(accent, 0xFF000000, 0.25f), true);
            }
            Draw.centered("Get", x + w - 26, y + 8, Draw.TEXT);
            if (corvid.feature.ProfileMarket.yours(e)) {
                boolean del = hover && mouseX >= x + w - 96 && mouseX < x + w - 52;
                if (!Modules.theme.clean(x + w - 96, y + 4, x + w - 52, y + 20, del ? 1 : 0, del ? 0xFFE04050 : 0x90B02030)) {
                    Render.box(x + w - 96, y + 4, x + w - 52, y + 20, del ? 0xFFB02030 : 0x60B02030, 0x80601018, true);
                }
                Draw.centered("Delete", x + w - 74, y + 8, Draw.TEXT);
            }
        }
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
    }

    private static String age(long seconds) {
        if (seconds < 3600) {
            return Math.max(1, seconds / 60) + " min ago";
        }
        if (seconds < 86400) {
            return seconds / 3600 + " h ago";
        }
        return seconds / 86400 + " days ago";
    }

    private void marketClicked(int mouseX, int mouseY) {
        int x = contentX(), w = contentW();
        java.util.List<corvid.feature.ProfileMarket.Entry> list = corvid.feature.ProfileMarket.entries;
        for (int i = 0; i < list.size(); i++) {
            int y = marketY(i);
            if (mouseY >= HEADER + 14 && mouseY >= y + 4 && mouseY < y + 20 && mouseX >= x + w - 96 && mouseX < x + w - 52
                    && corvid.feature.ProfileMarket.yours(list.get(i))) {
                corvid.feature.ProfileMarket.delete(list.get(i), msg -> Toasts.show("Marketplace", msg));
                click();
                return;
            }
            if (mouseY >= HEADER + 14 && mouseY >= y + 4 && mouseY < y + 20 && mouseX >= x + w - 46 && mouseX < x + w - 6) {
                corvid.feature.ProfileMarket.get(list.get(i), msg -> {
                    Toasts.show("Marketplace", msg);
                    saved = Config.profiles();
                });
                click();
                return;
            }
        }
    }

    private void drawNewProfile(int accent) {
        int x = contentX();
        Draw.text("Save everything you have set up now (modules, HUD places, options) under a name.", x, HEADER + 4, Draw.WEAK);
        if (!Modules.theme.clean(x, HEADER + 18, x + 172, HEADER + 34, 0, name.isFocused() ? accent : 0)) {
            Render.box(x, HEADER + 18, x + 172, HEADER + 34, 0x50000000, 0x50000000, true);
            Render.outline(x, HEADER + 18, x + 172, HEADER + 34, name.isFocused() ? accent : 0x40FFFFFF, true);
        }
        if (name.getText().isEmpty() && !name.isFocused()) {
            Draw.text("Name (PvP, Bedwars ...)", x + 6, HEADER + 22, 0xFF6A6A72);
        }
        name.xPosition = x + 6;
        name.drawTextBox();
        if (!Modules.theme.cleanAccent(x + 178, HEADER + 18, x + 238, HEADER + 34, 0)) {
            Render.box(x + 178, HEADER + 18, x + 238, HEADER + 34, accent, Render.mix(accent, 0xFF000000, 0.25f), true);
        }
        Draw.centered("Save", x + 208, HEADER + 22, Draw.TEXT);
    }

    private void scissor(int x, int y, int w, int h) {
        int scale = new ScaledResolution(mc).getScaleFactor();
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor((x + window.x) * scale, mc.displayHeight - (y + window.y + h) * scale, w * scale, Math.max(0, h) * scale);
    }

    private void click() {
        mc.getSoundHandler().playSound(PositionedSoundRecord.create(new ResourceLocation("gui.button.press"), 1.0F));
    }

    private void changed(Setting s) {
        if (profileLookShown() || Modules.style.settings.contains(s)) {
            Modules.style.applyToAll(s);
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        window.inner(this);
        mouseX -= window.x;
        mouseY -= window.y;
        mouseY -= animTop();
        if (picker != null) {
            if (picker.click(mouseX, mouseY)) {
                return;
            }
            picker = null;
        }
        search.mouseClicked(mouseX, mouseY, button);
        name.mouseClicked(mouseX, mouseY, button);
        int h = Header.at(width, mouseX, mouseY);
        if (h == Header.CLOSE) {
            window.close();
            return;
        }
        if (h == Header.MODS) {
            Header.switchTo(() -> new MenuScreen(parent));
            return;
        }
        if (h == Header.SETTINGS || h == Header.PROFILES) {
            profiles = h == Header.PROFILES;
            scroll = 0;
            click();
            return;
        }
        String[] side = profiles ? PROFILE_PAGES : PAGES;
        for (int i = 0; i < side.length; i++) {
            int y = sideY(i);
            if (mouseX >= 12 && mouseX < 12 + SIDE && mouseY >= y && mouseY < y + 16) {
                if (profiles && i == 4) {
                    openFolder();
                } else if (profiles) {
                    if (i == 1) {
                        corvid.feature.ProfileMarket.refresh();
                    }
                    profilePage = i;
                    pageAt = System.currentTimeMillis();
                    saved = Config.profiles();
                } else {
                    page = i;
                    pageAt = System.currentTimeMillis();
                    search.setText("");
                }
                scroll = 0;
                click();
                return;
            }
        }
        if (profiles && profilePage == 0) {
            profileClicked(mouseX, mouseY);
            return;
        }
        if (profiles && profilePage == 1) {
            marketClicked(mouseX, mouseY);
            return;
        }
        if (profiles && profilePage == 2) {
            int x = contentX();
            if (mouseX >= x + 178 && mouseX < x + 238 && mouseY >= HEADER + 18 && mouseY < HEADER + 34) {
                saveProfile();
            }
            return;
        }
        rowClicked(mouseX, mouseY, button);
    }

    private void rowClicked(int mouseX, int mouseY, int button) {
        int x = contentX(), w = contentW();
        if (mouseY < HEADER || mouseX < x || mouseX > x + w) {
            return;
        }
        for (Row r : rows) {
            int y = HEADER + r.y - view;
            if (r.h == 0 || r.heading() || mouseY < y || mouseY >= y + r.h) {
                continue;
            }
            if (r.slider()) {
                dragging = r;
                drag(mouseX);
            } else if (r.key != null) {
                binding = binding == r ? null : r;
            } else if (r.setting != null && r.setting.kind == Setting.Kind.CHOICE) {
                r.setting.cycle(button == 1 || mouseX < x + w - 6 - 55);
                changed(r.setting);
            } else if (r.setting != null && r.setting.kind == Setting.Kind.COLOR) {
                Setting s = r.setting;
                int[] at = ColorPicker.place(x + w - ColorPicker.W, y, r.h, width, height);
                picker = new ColorPicker(s, at[0], at[1], () -> changed(s));
            } else if (r.module != null) {
                r.module.setEnabled(!r.module.enabled());
            } else if (r.setting != null) {
                r.setting.cycle(false);
                changed(r.setting);
            }
            click();
            return;
        }
    }

    private void drag(int mouseX) {
        Setting s = dragging.setting;
        int bx = contentX() + 4, bw = contentW() - 12;
        float f = Math.max(0, Math.min(1, (mouseX - bx) / (float) bw));
        s.set(s.min + f * (s.max - s.min));
        changed(s);
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int button, long time) {
        window.inner(this);
        mouseX -= window.x;
        mouseY -= window.y;
        if (picker != null) {
            picker.drag(mouseX, mouseY - animTop());
        }
        if (dragging != null) {
            drag(mouseX);
        }
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        window.inner(this);
        mouseX -= window.x;
        mouseY -= window.y;
        if (picker != null) {
            picker.release();
        }
        dragging = null;
    }

    private void profileClicked(int mouseX, int mouseY) {
        for (int i = 0; i < saved.size(); i++) {
            int x = cardX(i), y = cardY(i), ay = y + CARD_H - 16;
            boolean del = mouseX >= x + CARD_W - 13 && mouseX < x + CARD_W - 2 && mouseY >= y + 2 && mouseY < y + 13;
            if (!del && (mouseY < ay || mouseY >= ay + 12 || mouseX < x + 4 || mouseX >= x + 97)) {
                continue;
            }
            String p = saved.get(i);
            int k = del ? 3 : (mouseX - x - 4) / 31;
            if (k == 2) {
                corvid.feature.ProfileMarket.share(p, msg -> Toasts.show("Marketplace", msg));
                click();
                return;
            }
            if (k == 0) {
                Toasts.show("Profiles", Config.loadProfile(p) ? "Loaded " + p : "Could not load " + p);
            } else if (k == 1) {
                String copy = Config.profileName(p + " copy");
                Toasts.show("Profiles", copy != null && Config.copyProfile(p, copy) ? "Copied to " + copy : "Could not copy " + p);
            } else {
                if (p.equals(Config.active)) {
                    Config.active = null;
                }
                Toasts.show("Profiles", Config.deleteProfile(p) ? "Deleted " + p : "Could not delete " + p);
            }
            saved = Config.profiles();
            click();
            return;
        }
    }

    private void saveProfile() {
        String n = Config.profileName(name.getText());
        if (n == null) {
            Toasts.show("Profiles", "Pick a name: letters, digits, spaces, - _ .");
        } else if (Config.saveProfile(n)) {
            Toasts.show("Profiles", "Saved " + n);
            name.setText("");
            profilePage = 0;
            saved = Config.profiles();
        }
        click();
    }

    private void openFolder() {
        java.io.File dir = Config.profilesFolder();
        dir.mkdirs();
        try {
            java.awt.Desktop.getDesktop().open(dir);
        } catch (Exception | LinkageError e) {
            org.lwjgl.Sys.openURL("file://" + dir.getAbsolutePath());
        }
    }

    @Override
    public void handleMouseInput() {
        window.full(this);
        try {
            super.handleMouseInput();
        } finally {
            window.inner(this);
        }
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            int max = profiles && profilePage == 0 ? Math.max(0, cardY(saved.size() - 1) + view + CARD_H - HEADER - contentH())
                    : profiles && profilePage == 1 ? Math.max(0, 16 + corvid.feature.ProfileMarket.entries.size() * MARKET_ROW - contentH())
                    : maxScroll();
            scroll = MathHelper.clamp_int(scroll - Integer.signum(wheel) * 20, 0, max);
        }
    }

    @Override
    public void updateScreen() {
        if (picker != null) {
            picker.tick();
        }
        search.updateCursorCounter();
        name.updateCursorCounter();
    }

    @Override
    protected void keyTyped(char typed, int key) {
        if (window.closing()) {
            return;
        }
        if (picker != null) {
            if (!picker.key(typed, key) && key == Keyboard.KEY_ESCAPE) {
                picker = null;
            }
            return;
        }
        if (binding != null) {
            mc.gameSettings.setOptionKeyBinding(binding.key, key == Keyboard.KEY_ESCAPE ? Keyboard.KEY_NONE : key);
            KeyBinding.resetKeyBindingArrayAndHash();
            binding = null;
            return;
        }
        if (key == Keyboard.KEY_ESCAPE) {
            window.close();
            return;
        }
        if (profiles && profilePage == 2) {
            if (key == Keyboard.KEY_RETURN) {
                saveProfile();
            } else {
                name.setFocused(true);
                name.textboxKeyTyped(typed, key);
            }
            return;
        }
        if (!profiles) {
            if (!search.isFocused() && typed >= ' ' && typed != 127) {
                search.setFocused(true);
            }
            if (search.textboxKeyTyped(typed, key)) {
                scroll = 0;
            }
        }
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        Config.save();
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
