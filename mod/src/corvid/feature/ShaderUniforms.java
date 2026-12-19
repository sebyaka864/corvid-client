package corvid.feature;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * OptiFine works out a shader pack's custom uniforms (dozens of expressions in BSL) each time a program is put to use,
 * hundreds of times a frame: a seventh of the frame. Their inputs are the program's uniforms that expressions can name
 * (ShaderParameterFloat: not entityId, blendFunc or fog, which change from one entity to the next), the matrices and the
 * biome at the camera; when none of them changed since the program last had them worked out, the values it holds are
 * still the ones the expressions give.
 */
public final class ShaderUniforms {
    private static final String[] MATRIX_NAMES = {"uniform_gbufferModelView", "uniform_gbufferModelViewInverse",
        "uniform_gbufferPreviousModelView", "uniform_gbufferProjection", "uniform_gbufferProjectionInverse",
        "uniform_gbufferPreviousProjection", "uniform_shadowModelView", "uniform_shadowModelViewInverse",
        "uniform_shadowProjection", "uniform_shadowProjectionInverse"};
    private static final MethodHandle UPDATE, ACTIVE, CAMERA, WORLD, MATRIX;
    private static final MethodHandle[] MATRICES = new MethodHandle[MATRIX_NAMES.length];
    /** The uniform objects expressions can read. */
    private static final java.util.Set<Object> INPUTS = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<Object, Boolean>());
    private static Object owner;
    private static boolean[] valid = new boolean[0], dirty = new boolean[0];
    private static float[][] matrices = new float[0][];
    private static Object[] camera = new Object[0], world = new Object[0];
    private static boolean inside, checking;
    /** Self-test: off to work them out every time, as OptiFine does. */
    public static volatile boolean on = true;
    /** Self-test: work them out even when left alone, and count the values that would have been out of date. */
    public static volatile boolean check;
    public static long skipped, worked, stale, nanos;
    public static String staleNames = "";

    static {
        MethodHandle update = null, active = null, cam = null, w = null, matrix = null;
        try {
            MethodHandles.Lookup lookup = MethodHandles.lookup();
            Class<?> shaders = Class.forName("net.optifine.shaders.Shaders");
            java.lang.reflect.Method u = Class.forName("net.optifine.shaders.uniform.CustomUniforms").getMethod("update");
            update = lookup.unreflect(u).asType(MethodType.methodType(void.class, Object.class));
            java.lang.reflect.Field f = Class.forName("net.optifine.shaders.uniform.ShaderUniformM4").getDeclaredField("matrix");
            f.setAccessible(true);
            matrix = lookup.unreflectGetter(f).asType(MethodType.methodType(Object.class, Object.class));
            for (int i = 0; i < MATRIX_NAMES.length; i++) {
                java.lang.reflect.Field m = shaders.getDeclaredField(MATRIX_NAMES[i]);
                m.setAccessible(true);
                MATRICES[i] = lookup.unreflectGetter(m).asType(MethodType.methodType(Object.class));
            }
            active = lookup.unreflectGetter(shaders.getField("activeProgramID"));
            java.lang.reflect.Method c = shaders.getDeclaredMethod("getCameraPosition");
            c.setAccessible(true);
            cam = lookup.unreflect(c).asType(MethodType.methodType(Object.class));
            java.lang.reflect.Method cw = shaders.getDeclaredMethod("getCurrentWorld");
            cw.setAccessible(true);
            w = lookup.unreflect(cw).asType(MethodType.methodType(Object.class));
            Class<?> parameters = Class.forName("net.optifine.shaders.uniform.ShaderParameterFloat");
            java.lang.reflect.Field uniform = parameters.getDeclaredField("uniform");
            uniform.setAccessible(true);
            for (Object parameter : parameters.getEnumConstants()) {
                Object named = uniform.get(parameter);
                if (named != null) {
                    INPUTS.add(named);
                }
            }
            if (INPUTS.isEmpty()) {
                throw new IllegalStateException("no uniforms named by expressions");
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            System.out.println("[corvid] custom shader uniforms worked out every time: " + e);
            active = null;
        }
        UPDATE = update;
        ACTIVE = active;
        CAMERA = cam;
        WORLD = w;
        MATRIX = matrix;
    }

    private ShaderUniforms() {
    }

    /** Shaders.useProgram, in place of customUniforms.update(), with every uniform of the program already set. */
    public static void update(Object uniforms) throws Throwable {
        long start = System.nanoTime();
        try {
            updateTimed(uniforms);
        } finally {
            nanos += System.nanoTime() - start;
        }
    }

    private static void updateTimed(Object uniforms) throws Throwable {
        if (ACTIVE == null) {
            UPDATE.invokeExact(uniforms);
            return;
        }
        if (uniforms != owner) {
            owner = uniforms;
            java.util.Arrays.fill(valid, false);
        }
        int p = (int) ACTIVE.invokeExact();
        if (p < 0) {
            UPDATE.invokeExact(uniforms);
            return;
        }
        if (p >= valid.length) {
            int n = Math.max(64, p * 2);
            valid = java.util.Arrays.copyOf(valid, n);
            dirty = java.util.Arrays.copyOf(dirty, n);
            matrices = java.util.Arrays.copyOf(matrices, n);
            camera = java.util.Arrays.copyOf(camera, n);
            world = java.util.Arrays.copyOf(world, n);
        }
        boolean same = inputsKept(p) && valid[p] && !dirty[p];
        if (same && on && !check) {
            skipped++;
            return;
        }
        inside = true;
        checking = same && on;
        try {
            UPDATE.invokeExact(uniforms);
        } finally {
            inside = false;
            checking = false;
        }
        worked++;
        valid[p] = true;
        dirty[p] = false;
    }

    /** Records the program's matrices, camera block and world; true when they are the ones recorded before. */
    private static boolean inputsKept(int p) throws Throwable {
        float[] m = matrices[p];
        if (m == null) {
            m = matrices[p] = new float[MATRICES.length * 16];
        }
        boolean same = true;
        for (int i = 0; i < MATRICES.length; i++) {
            Object uniform = (Object) MATRICES[i].invokeExact();
            java.nio.FloatBuffer b = uniform == null ? null : (java.nio.FloatBuffer) (Object) MATRIX.invokeExact(uniform);
            for (int j = 0; j < 16; j++) {
                float v = b == null || b.limit() <= j ? 0 : b.get(j);
                if (m[i * 16 + j] != v) {
                    same = false;
                    m[i * 16 + j] = v;
                }
            }
        }
        Object c = (Object) CAMERA.invokeExact(), w = (Object) WORLD.invokeExact();
        if (!java.util.Objects.equals(c, camera[p]) || w != world[p]) {
            same = false;
            camera[p] = c;
            world[p] = w;
        }
        return same;
    }

    /** A uniform's setValue, when the value for its program changed. */
    public static void changed(Object uniform, int program) {
        if (!inside) {
            if (program >= 0 && program < dirty.length && INPUTS.contains(uniform)) {
                dirty[program] = true;
            }
        } else if (checking) {
            stale++;
            if (staleNames.length() < 300 && !staleNames.contains(String.valueOf(uniform))) {
                staleNames += uniform + " ";
            }
        }
    }
}
