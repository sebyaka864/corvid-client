package corvid.feature;

import corvid.Module;
import corvid.Modules;
import corvid.Setting;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.GlStateManager;

/** Smooth hotbar selection, a bounce on the newly selected item, inventories that spring open and menus that fade away; each can be off. */
public final class Animations extends Module {
    private final Setting hotbarSlide = add(Setting.bool("hotbarslide", "Smooth hotbar selection", true));
    private final Setting hotbarBounce = add(Setting.bool("hotbarbounce", "Hotbar item bounce", true));
    private final Setting inventoryOpen = add(Setting.bool("inventoryopen", "Inventory open animation", true));
    public final Setting closing = add(Setting.bool("closing", "Menu and inventory close animation", true));
    private final Setting tabOpen = add(Setting.bool("tabopen", "Tab list slides in and out", true));
    private final Setting backgroundFade = add(Setting.bool("backgroundfade", "Menu background fades in", true));
    private final Setting appearing = add(Setting.bool("appear", "Scoreboard, boss bar and title screen slide in", true));
    private final java.util.Map<String, long[]> shown = new java.util.HashMap<String, long[]>();
    private float selector = -1;
    private int lastSlot = -1;
    private long lastFrame, selectedAt, openedAt;
    private GuiScreen opened;
    private boolean pushed;

    public Animations() {
        super("animations", "Animations", "Smooth hotbar selection, item bounce, and inventories that spring open", true);
        category = "Visual";
    }

    public static boolean hotbar() {
        Animations m = Modules.animations;
        return (m.hotbarSlide.on() || m.hotbarBounce.on());
    }

    /** Once a frame: the selector's place in slots, gliding to the selected one. */
    public static float selector(int slot) {
        Animations m = Modules.animations;
        long now = System.nanoTime();
        if (slot != m.lastSlot) {
            m.selectedAt = now;
            m.lastSlot = slot;
        }
        float dt = m.lastFrame == 0 ? 1 : (now - m.lastFrame) / 1e9f;
        m.lastFrame = now;
        if (!m.hotbarSlide.on() || m.selector < 0) {
            m.selector = slot;
        } else {
            m.selector += (slot - m.selector) * (1 - (float) Math.exp(-dt * 22));
            if (Math.abs(slot - m.selector) < 0.002f) {
                m.selector = slot;
            }
        }
        return m.selector;
    }

    /** The newly selected item's size: up and back with a little overshoot, over 220 ms. */
    public static float bounce() {
        Animations m = Modules.animations;
        float t = (System.nanoTime() - m.selectedAt) / 220e6f;
        if (!m.hotbarBounce.on() || t >= 1) {
            return 1;
        }
        return 1 + 0.22f * (float) Math.sin(t * Math.PI) * (1 - t * 0.4f);
    }

    /** After an inventory's dimmed background (so the dimming stays full screen): it grows from 90% with a soft overshoot. */
    public void inventoryBackground(GuiScreen screen) {
        if (!inventoryOpen.on() || !(screen instanceof GuiContainer)) {
            return;
        }
        if (screen != opened) {
            opened = screen;
            openedAt = System.nanoTime();
        }
        float t = Math.min(1, (System.nanoTime() - openedAt) / 260e6f);
        if (t >= 1) {
            return;
        }
        float c1 = 1.4f, c3 = c1 + 1, u = t - 1;
        float s = 0.9f + 0.1f * (1 + c3 * u * u * u + c1 * u * u);
        GlStateManager.pushMatrix();
        GlStateManager.translate(screen.width / 2f, screen.height / 2f, 0);
        GlStateManager.scale(s, s, 1);
        GlStateManager.translate(-screen.width / 2f, -screen.height / 2f, 0);
        pushed = true;
    }

    private float tab;
    private long tabAt;

    /**
     * How far the tab list has come down, 0 (above the screen) to 1: over 220 ms while the key is held and back up over
     * 160 ms once it is let go, from wherever it is.
     */
    public static float tabList(boolean held, long now) {
        Animations m = Modules.animations;
        if (!m.tabOpen.on()) {
            m.tab = held ? 1 : 0;
        } else if (held || m.tab > 0) {
            float passed = m.tab == 0 ? 0 : (now - m.tabAt) / 1e6f;
            m.tab = Math.max(0, Math.min(1, m.tab + (held ? Math.max(passed / 220, 1e-3f) : -passed / 160)));
        }
        m.tabAt = now;
        float left = 1 - m.tab;
        return 1 - left * left * left;
    }

    /** The scoreboard, the boss bar or the title screen: 0 to 1 over `ms` once it shows, 1 when off. */
    public static float appearing(String what, float ms) {
        Animations m = Modules.animations;
        return m.appearing.on() ? m.appear(what, ms) : 1;
    }

    /**
     * Eased 0 to 1 since `what` began to be drawn. It counts as new only after half a second unseen: servers rebuild the
     * sidebar and the boss bar now and then, gone for a frame, and those should not slide in again.
     */
    private float appear(String what, float ms) {
        long frame = corvid.Events.renderFrames, now = System.nanoTime();
        long[] s = shown.get(what);
        if (s == null) {
            s = new long[] {-2, now, 0};
            shown.put(what, s);
        }
        if (frame > s[0] + 1 && now - s[2] > 500_000_000L) {
            s[1] = now;
        }
        s[0] = frame;
        s[2] = now;
        return corvid.gui.Draw.apple(Math.min(1, (now - s[1]) / (ms * 1e6f)));
    }

    /**
     * GuiScreen.drawWorldBackground in a world: the dimming over the game fades in when a menu opens from the game
     * (not between menus). True when drawn here.
     */
    /** Frames of a fading menu background, for the self-test. */
    public static int faded;

    public static boolean worldBackground(GuiScreen screen) {
        if (corvid.theme.Closing.background(!corvid.theme.Menus.ownBackground(screen))) {
            return true;
        }
        if (corvid.theme.Menus.screenBackground(screen)) {
            return true;
        }
        Animations m = Modules.animations;
        if (!corvid.theme.Menus.ready || net.minecraft.client.Minecraft.getMinecraft().theWorld == null || !m.backgroundFade.on()) {
            return false;
        }
        float in = m.appear("background", 160);
        if (in >= 1) {
            return false;
        }
        corvid.Render.gradient(0, 0, screen.width, screen.height, corvid.Render.alpha(0xC0101010, in), corvid.Render.alpha(0xD0101010, in));
        faded++;
        return true;
    }

    public void inventoryDone(GuiScreen screen) {
        if (pushed) {
            pushed = false;
            GlStateManager.popMatrix();
        }
        if (!(screen instanceof GuiContainer)) {
            opened = null;
        }
    }
}
