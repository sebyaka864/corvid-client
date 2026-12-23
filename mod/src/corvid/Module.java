package corvid;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;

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

    private Setting corners, cornerSize;

    /** The switch and the size of round corners, in GUI pixels; `start` 0: off until switched on. Returns the switch. */
    protected Setting addCorners(double start) {
        return addCorners(start, () -> true);
    }

    protected Setting addCorners(double start, java.util.function.BooleanSupplier shown) {
        corners = add(Setting.bool("rounded", "Rounded corners", start > 0).showIf(shown));
        cornerSize = add(Setting.number("radius", "Corner roundness", start > 0 ? start : 3, 0.5, 10, 0.5)
                .showIf(() -> shown.getAsBoolean() && corners.on()));
        return corners;
    }

    /** How round the corners of the background are; 0 when they are square. */
    protected float roundness() {
        return corners != null && corners.on() ? (float) cornerSize.get() : 0;
    }

    /** From 0.11.221 to 0.11.228 there was only the size, 0 for square. */
    protected static void cornersToSwitch(com.google.gson.JsonObject settings) {
        com.google.gson.JsonElement size = settings.get("radius");
        if (size != null && !settings.has("rounded")) {
            boolean on = size.getAsDouble() > 0;
            settings.addProperty("rounded", on ? 1 : 0);
            if (!on) {
                settings.remove("radius");
            }
        }
    }

    private Setting softEdge, edgeSize;

    /** The settings of a background that fades out around its edge instead of ending in a line. */
    protected void addSoftEdge(java.util.function.BooleanSupplier shown) {
        softEdge = add(Setting.bool("softedge", "Soft edge shadow", false).showIf(shown));
        edgeSize = add(Setting.number("edgesize", "Edge shadow size", 8, 2, 20, 1).showIf(() -> shown.getAsBoolean() && softEdge.on()));
    }

    /** How far the background fades out past its edge; 0 when it ends there. */
    public int edge() {
        return softEdge != null && softEdge.on() ? (int) edgeSize.get() : 0;
    }

    private Setting blur, blurStrength;
    private java.util.function.BooleanSupplier hasBackground;

    /** The settings of a background that blurs the game behind it; `shown`: whether there is a background. */
    protected void addBlur(java.util.function.BooleanSupplier shown) {
        hasBackground = shown;
        blur = add(Setting.bool("blur", "Background blur", false).showIf(shown));
        blurStrength = add(Setting.number("blurstrength", "Blur strength", 4, 1, 10, 1).showIf(() -> shown.getAsBoolean() && blur.on()));
    }

    public boolean blurs() {
        return blur != null && (blur.on() || Modules.backgroundBlur.enabled()) && hasBackground.getAsBoolean();
    }

    /**
     * The game behind x1..y2 blurred, if wanted, for the background to be drawn over: corners rounded by left and right,
     * fading out over edge(). `inside` false draws only that fading rim.
     */
    protected void blur(float x1, float y1, float x2, float y2, float left, float right, int edge, boolean inside) {
        if (blurs()) {
            corvid.theme.Frost.blur(x1, y1, x2, y2, left, right, edge, (float) (blur.on() ? blurStrength : Modules.backgroundBlur.strength).get(), inside);
        }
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
