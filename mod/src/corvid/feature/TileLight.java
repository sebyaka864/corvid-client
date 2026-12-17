package corvid.feature;

import java.lang.reflect.Field;

import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;

/**
 * Forge's TileEntityRendererDispatcher.renderTileEntity turns item lighting on again for every tile entity: eight
 * glLight calls each, the same values every time. Here it is done only when something may have changed it since: any
 * RenderHelper call (ScreenTransformer puts changed() at their start) or lighting, a light or colour material switched
 * off in GlStateManager. The lights are placed by the modelview at the call, which is the camera's for the whole loop.
 */
public final class TileLight {
    private static boolean valid, failed;
    private static Object lighting, light0, light1, colorMaterial;
    private static Field on;
    /** Self-test: lighting set-ups left out. */
    public static int skipped;

    private TileLight() {
    }

    public static void changed() {
        valid = false;
    }

    public static void enable() {
        if (valid && still()) {
            skipped++;
            return;
        }
        RenderHelper.enableStandardItemLighting();
        valid = ready();
    }

    private static boolean still() {
        try {
            return on.getBoolean(lighting) && on.getBoolean(light0) && on.getBoolean(light1) && on.getBoolean(colorMaterial);
        } catch (IllegalAccessException | RuntimeException e) {
            failed = true;
            return false;
        }
    }

    private static boolean ready() {
        if (on != null || failed) {
            return !failed;
        }
        try {
            lighting = get(GlStateManager.class, null, "field_179158_b", "lightingState");
            Object[] lights = (Object[]) get(GlStateManager.class, null, "field_179159_c", "lightState");
            light0 = lights[0];
            light1 = lights[1];
            Object material = get(GlStateManager.class, null, "field_179156_d", "colorMaterialState");
            colorMaterial = get(material.getClass(), material, "field_179191_a", "colorMaterial");
            Field f;
            try {
                f = lighting.getClass().getDeclaredField("field_179201_b");
            } catch (NoSuchFieldException e) {
                f = lighting.getClass().getDeclaredField("currentState");
            }
            f.setAccessible(true);
            on = f;
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            System.out.println("[corvid] tile lighting left as it was: " + e);
            failed = true;
            return false;
        }
    }

    private static Object get(Class<?> owner, Object from, String srg, String name) throws ReflectiveOperationException {
        Field f;
        try {
            f = owner.getDeclaredField(srg);
        } catch (NoSuchFieldException e) {
            f = owner.getDeclaredField(name);
        }
        f.setAccessible(true);
        return f.get(from);
    }
}
