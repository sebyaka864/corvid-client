package corvid.feature;

import corvid.Module;
import corvid.Modules;
import corvid.Setting;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.GlStateManager;

/** Smooth hotbar selection, a bounce on the newly selected item, and inventories that spring open; each can be off. */
public final class Animations extends Module {
    private final Setting hotbarSlide = add(Setting.bool("hotbarslide", "Smooth hotbar selection", true));
    private final Setting hotbarBounce = add(Setting.bool("hotbarbounce", "Hotbar item bounce", true));
    private final Setting inventoryOpen = add(Setting.bool("inventoryopen", "Inventory open animation", true));
    private final Setting tabOpen = add(Setting.bool("tabopen", "Tab list drop-down", true));
    private long tabFrame = -2, tabAt;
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
        return m.enabled() && (m.hotbarSlide.on() || m.hotbarBounce.on());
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
        if (!m.enabled() || !m.hotbarSlide.on() || m.selector < 0) {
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
        if (!m.enabled() || !m.hotbarBounce.on() || t >= 1) {
            return 1;
        }
        return 1 + 0.22f * (float) Math.sin(t * Math.PI) * (1 - t * 0.4f);
    }

    /** After an inventory's dimmed background (so the dimming stays full screen): it grows from 90% with a soft overshoot. */
    public void inventoryBackground(GuiScreen screen) {
        if (!enabled() || !inventoryOpen.on() || !(screen instanceof GuiContainer)) {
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

    /** The tab list's unfolding when it appears: 0 to 1 over 180 ms, 1 when off. */
    public static float tabList() {
        Animations m = Modules.animations;
        long frame = corvid.Events.renderFrames;
        if (frame > m.tabFrame + 1) {
            m.tabAt = System.nanoTime();
        }
        m.tabFrame = frame;
        float t = Math.min(1, (System.nanoTime() - m.tabAt) / 180e6f);
        if (!m.enabled() || !m.tabOpen.on()) {
            return 1;
        }
        return 1 - (1 - t) * (1 - t) * (1 - t);
    }

    /** After the screen is drawn. */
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
