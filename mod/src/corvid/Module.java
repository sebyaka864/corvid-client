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
