package corvid;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;

/** A feature that can be switched on and off in the menu, with its options. */
public abstract class Module {
    protected static final Minecraft mc = Minecraft.getMinecraft();

    public final String id;
    public final String name;
    public final String description;
    public final List<Setting> settings = new ArrayList<Setting>();
    /** The menu's tab: HUD, PvP, Visual, Chat or Utility. */
    public String category = "Utility";
    /** False for a module that only holds settings shown elsewhere (Corvid Options): kept out of the mod menu. */
    public boolean listed = true;
    /** Starred in the mod menu: listed before the others. */
    public boolean favourite;
    private boolean enabled;
    final boolean enabledByDefault;
    /** Set when this module is a part of another (the Chat module): it is on when that one is on and its switch is. */
    private Module parent;
    private Setting partSwitch;

    protected Module(String id, String name, String description, boolean enabledByDefault) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.enabled = enabledByDefault;
        this.enabledByDefault = enabledByDefault;
    }

    /** Turns settings saved by an older version into this one's, before they are read. */
    protected void migrate(com.google.gson.JsonObject settings) {
    }

    public void migrateSettings(com.google.gson.JsonObject settings) {
        migrate(settings);
    }

    /** Folds a separate opacity (0-100) into a colour setting's alpha. */
    protected static void foldAlpha(com.google.gson.JsonObject settings, String opacityId, String colorId) {
        if (settings.has(opacityId) && settings.has(colorId)) {
            long value = (long) settings.get(colorId).getAsDouble(), argb = value & 0xFFFFFFFFL;
            long alpha = Math.round(Math.max(0, Math.min(100, settings.get(opacityId).getAsDouble())) * 2.55);
            settings.addProperty(colorId, (double) (value - argb + (alpha << 24 | argb & 0xFFFFFF)));
        }
        settings.remove(opacityId);
    }

    private Setting glass;

    /** A Liquid Glass choice of this module's own: as the theme, always or never. */
    protected Setting addGlass() {
        glass = add(Setting.choice("glass", "Liquid Glass", 0, "As the theme", "On", "Off"));
        return glass;
    }

    /** Whether this module draws its panels in Liquid Glass: its own choice, or the theme's. */
    public boolean glassy() {
        return glass == null || glass.index() == 0 ? Modules.theme.glassAny() : glass.index() == 1;
    }

    protected Setting add(Setting setting) {
        settings.add(setting);
        return setting;
    }

    public boolean enabled() {
        return parent != null ? parent.enabled() && partSwitch.on() : enabled;
    }

    public boolean enabledByDefault() {
        return enabledByDefault;
    }

    public void partOf(Module parent, Setting partSwitch) {
        this.parent = parent;
        this.partSwitch = partSwitch;
    }

    /** A part was switched on or off. */
    public void partChanged(boolean on) {
        try {
            if (on) {
                onEnable();
            } else {
                onDisable();
            }
        } catch (RuntimeException e) {
            Failures.report(this, e);
        }
    }

    public void setEnabled(boolean on) {
        if (on == enabled) {
            return;
        }
        enabled = on;
        try {
            if (on) {
                onEnable();
            } else {
                onDisable();
            }
        } catch (RuntimeException e) {
            Failures.report(this, e);
        }
    }

    protected void onEnable() {
    }

    protected void onDisable() {
    }

    /** Called every client tick (end phase) while on and a world is loaded. */
    public void tick() {
    }
}
