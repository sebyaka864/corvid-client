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
    /** The flag's getter: a method handle the JIT calls directly (Field.getBoolean was a hundredth of a lobby frame). */
    private static java.lang.invoke.MethodHandle on;
    /** Self-test: lighting set-ups left out, chunk lookups left out. */
    public static int skipped, sameChunk;
    private static int generation, loadedGeneration;
    private static int chunkX, chunkZ;
    private static boolean chunkLoaded;
    private static java.lang.ref.WeakReference<net.minecraft.world.World> loadedWorld = new java.lang.ref.WeakReference<net.minecraft.world.World>(null);

    private TileLight() {
    }

    public static void changed() {
        valid = false;
        generation++;
    }

    /**
     * World.isBlockLoaded(pos, false) for each tile entity (OptiFine's check): a hash lookup of its chunk. Tile entities
     * come chunk by chunk, so the last chunk's answer is kept. Chunks load and unload between frames, never during the
     * loop, and every frame calls RenderHelper (changed()) before it, so the answer never outlives a frame.
     */
    public static boolean loaded(net.minecraft.world.World world, net.minecraft.util.BlockPos pos, boolean allowEmpty) {
        int x = pos.getX() >> 4, z = pos.getZ() >> 4, y = pos.getY();
        if (allowEmpty || y < 0 || y >= 256) {
            return world.isBlockLoaded(pos, allowEmpty);
        }
        if (loadedGeneration == generation && x == chunkX && z == chunkZ && loadedWorld.get() == world) {
            sameChunk++;
            return chunkLoaded;
        }
        chunkLoaded = world.isBlockLoaded(pos, false);
        chunkX = x;
        chunkZ = z;
        if (loadedWorld.get() != world) {
            loadedWorld = new java.lang.ref.WeakReference<net.minecraft.world.World>(world);
        }
        loadedGeneration = generation;
        return chunkLoaded;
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
            return (boolean) on.invokeExact(lighting) && (boolean) on.invokeExact(light0) && (boolean) on.invokeExact(light1)
                    && (boolean) on.invokeExact(colorMaterial);
        } catch (Throwable e) {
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
            on = java.lang.invoke.MethodHandles.lookup().unreflectGetter(f)
                    .asType(java.lang.invoke.MethodType.methodType(boolean.class, Object.class));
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
