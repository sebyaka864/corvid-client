package corvid.gui;

import java.util.Arrays;
import java.util.List;

import corvid.Render;
import corvid.theme.Tint;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ResourceLocation;

/** Each module's icon in the mod menu, and the categories': white drawings in one picture, made by tools/icons.py. */
public final class Icons {
    private static final ResourceLocation SHEET = new ResourceLocation("corvid", "textures/gui/icons.png");
    private static final int COLUMNS = 10;
    /** The picture's icons, row by row; tools/icons.py reads this. A leading + is not a module. */
    private static final List<String> ORDER = Arrays.asList(("fps cps keystrokes armor potions shinypots coords ping clock server combo reach speed memory items compass "
            + "inventory saturation session stopwatch day pack players customtext cooldowns pickups mousestrokes togglesprint "
            + "oldanimations zoom staticfov crosshair outline particles hitcolor hitboxes hitsounds killeffects perspective "
            + "chunkborders glintcolour itemsize itemphysics nametags ownnametag skinlayers fog scoreboard tablist corvidusers "
            + "bossbar debugmenu menublur backgroundblur motionblur fullbright dynamiclights cleanscreen damagetint tnttimer time "
            + "chat autogg autotext friends sharecoords nickhider invites soundfilter reconnect durabilitywarn durability "
            + "foodtooltip backgroundfps waypoints +All +HUD +PvP +Visual +Chat +Utility +settings +disable +save +folder +reset +undo +yes +no +bukkit +vanilla +unknown +blocked +cross +join +up +down +helmet +chestplate +leggings +boots").split(" "));
    private static final int ROWS = (ORDER.size() + COLUMNS - 1) / COLUMNS;

    /** Not modules: the HUD editor's settings and switch-off buttons. */
    static final String SETTINGS = "+settings", DISABLE = "+disable";

    private Icons() {
    }

    /** Self-test: whether a module or category has its own icon. */
    public static boolean has(String name) {
        return ORDER.contains(name);
    }

    /** The icon centred on cx, cy, size pixels wide. */
    static void draw(String module, int cx, int cy, int size) {
        draw(module, cx, cy, size, Draw.TEXT);
    }

    public static void draw(String module, int cx, int cy, int size, int color) {
        int i = ORDER.indexOf(module);
        if (i < 0) {
            return;
        }
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.color((color >> 16 & 0xFF) / 255f, (color >> 8 & 0xFF) / 255f, (color & 0xFF) / 255f, (color >>> 24) / 255f * Render.fade);
        Tint.bind(SHEET);
        Gui.drawModalRectWithCustomSizedTexture(cx - size / 2, cy - size / 2, i % COLUMNS * size, i / COLUMNS * size, size, size,
                COLUMNS * size, ROWS * size);
        GlStateManager.color(1, 1, 1, 1);
    }
}
