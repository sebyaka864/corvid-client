package corvid.feature;

import java.lang.reflect.Field;

import corvid.Failures;
import corvid.Module;
import corvid.Modules;
import corvid.Render;
import corvid.Setting;
import corvid.theme.Menus;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiPlayerTabOverlay;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;

/**
 * The player list (Tab): size, position, background opacity, and the server's header and footer hidden. The
 * background goes through {@link #rect}, called from GuiPlayerTabOverlay (see corvid.core.ScreenTransformer).
 */
public final class TabList extends Module {
    /** Lists drawn so far; the self test checks it works. */
    public static int drawn;
    private final Setting scale = add(Setting.number("scale", "Size (%)", 100, 50, 150, 5));
    private final Setting down = add(Setting.number("down", "Move down (pixels)", 0, 0, 100, 2));
    private final Setting background = add(Setting.number("background", "Background opacity (%)", 100, 0, 200, 10));
    private final Setting header = add(Setting.bool("header", "Show the server's header", true));
    private final Setting footer = add(Setting.bool("footer", "Show the server's footer", true));
    private boolean pushed;
    private Field headerField, footerField;
    private Object savedHeader, savedFooter;

    public TabList() {
        super("tablist", "Tab List", "Size, position and background of the player list; hide its header and footer", false);
        category = "Visual";
    }

    public void begin(ScaledResolution res) {
        drawn++;
        float f = (float) scale.get() / 100;
        GlStateManager.pushMatrix();
        GlStateManager.translate(res.getScaledWidth() / 2f, (float) down.get(), 0);
        GlStateManager.scale(f, f, 1);
        GlStateManager.translate(-res.getScaledWidth() / 2f, 0, 0);
        pushed = true;
        try {
            if (headerField == null) {
                headerField = field("field_175256_i", "header");
                footerField = field("field_175255_h", "footer");
            }
            savedHeader = headerField.get(mc.ingameGUI.getTabList());
            savedFooter = footerField.get(mc.ingameGUI.getTabList());
            if (!header.on()) {
                headerField.set(mc.ingameGUI.getTabList(), null);
            }
            if (!footer.on()) {
                footerField.set(mc.ingameGUI.getTabList(), null);
            }
        } catch (ReflectiveOperationException e) {
            Failures.report(this, e);
        }
    }

    public void end() {
        if (pushed) {
            pushed = false;
            GlStateManager.popMatrix();
            try {
                headerField.set(mc.ingameGUI.getTabList(), savedHeader);
                footerField.set(mc.ingameGUI.getTabList(), savedFooter);
            } catch (ReflectiveOperationException | RuntimeException e) {
                Failures.report(this, e);
            }
            savedHeader = savedFooter = null;
        }
    }

    private static Field field(String... names) throws NoSuchFieldException {
        for (String name : names) {
            try {
                Field f = GuiPlayerTabOverlay.class.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException e) {
                continue;
            }
        }
        throw new NoSuchFieldException("GuiPlayerTabOverlay." + names[1]);
    }

    /** GuiPlayerTabOverlay's background and row rectangles, with the opacity setting applied. */
    public static void rect(int left, int top, int right, int bottom, int color) {
        if (Menus.ready && Modules.tabList.enabled()) {
            float f = (float) Modules.tabList.background.get() / 100;
            color = Render.withAlpha(color, Math.min(255, Math.round((color >>> 24) * f)));
        }
        Gui.drawRect(left, top, right, bottom, color);
    }
}
