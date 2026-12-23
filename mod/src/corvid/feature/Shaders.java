package corvid.feature;

import java.lang.reflect.Method;

import corvid.Failures;
import corvid.Modules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.util.ResourceLocation;

/**
 * Switches Minecraft's post-processing shader for Menu Blur (a menu is open) and Motion Blur (playing). Leaves any
 * shader it did not load alone (spectating a creeper, other mods).
 */
public final class Shaders {
    private static final ResourceLocation BLUR = new ResourceLocation("shaders/post/blur.json");
    private static final ResourceLocation PHOSPHOR = new ResourceLocation("shaders/post/phosphor.json");
    private static final ResourceLocation ACCUMULATION = new ResourceLocation("shaders/post/corvid_accumulation.json");
    private static java.lang.reflect.Field passes;
    private static ResourceLocation loaded;
    private static boolean held;
    private static Method load;

    private Shaders() {
    }

    public static void update() {
        Minecraft mc = Minecraft.getMinecraft();
        ResourceLocation wanted = null;
        if (mc.theWorld != null && OpenGlHelper.shadersSupported) {
            if (mc.currentScreen != null && !(mc.currentScreen instanceof GuiChat) && Modules.menuBlur.enabled()) {
                wanted = BLUR;
            } else if (mc.currentScreen == null && Modules.motionBlur.enabled()) {
                wanted = Modules.motionBlur.mode.index() == 1 ? ACCUMULATION : PHOSPHOR;
            }
        }
        // F5, a respawn and a resource reload throw the shader away (EntityRenderer.loadEntityShader): loaded again. Not when
        // the load itself left none, or it would be tried every frame.
        if (held && mc.entityRenderer.getShaderGroup() == null) {
            loaded = null;
            held = false;
        }
        if (wanted == loaded) {
            if (loaded == PHOSPHOR || loaded == ACCUMULATION) {
                strength(mc.entityRenderer);
            }
            return;
        }
        EntityRenderer renderer = mc.entityRenderer;
        boolean ours = loaded != null && renderer.getShaderGroup() != null
                && loaded.toString().equals(renderer.getShaderGroup().getShaderGroupName());
        if (loaded != null) {
            if (ours) {
                renderer.stopUseShader();
            }
            loaded = null;
        }
        if (wanted == null || renderer.isShaderActive() && !ours && renderer.getShaderGroup() != null) {
            return;
        }
        try {
            if (load == null) {
                load = find();
            }
            load.invoke(renderer, wanted);
            loaded = wanted;
            held = renderer.getShaderGroup() != null;
        } catch (Exception e) {
            Failures.report(wanted == BLUR ? Modules.menuBlur : Modules.motionBlur, new IllegalStateException(e));
        }
    }

    /** Motion Blur's strength, given to the loaded shader every frame (it may have just been reloaded). */
    private static void strength(EntityRenderer renderer) {
        net.minecraft.client.shader.ShaderGroup group = renderer.getShaderGroup();
        if (group == null) {
            return;
        }
        float s = (float) Modules.motionBlur.strength.get() / 100;
        try {
            if (passes == null) {
                try {
                    passes = net.minecraft.client.shader.ShaderGroup.class.getDeclaredField("field_148031_d");
                } catch (NoSuchFieldException e) {
                    passes = net.minecraft.client.shader.ShaderGroup.class.getDeclaredField("listShaders");
                }
                passes.setAccessible(true);
            }
            for (Object o : (java.util.List<?>) passes.get(group)) {
                net.minecraft.client.shader.ShaderManager manager = ((net.minecraft.client.shader.Shader) o).getShaderManager();
                Object phosphor = manager.getShaderUniform("Phosphor");
                if (phosphor != null) {
                    uniform(phosphor, "func_148095_a", s * 0.97f, s * 0.97f, s * 0.97f);
                }
                Object mix = manager.getShaderUniform("Strength");
                if (mix != null) {
                    uniform(mix, "func_148090_a", s * 0.92f);
                }
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            Failures.report(Modules.motionBlur, new IllegalStateException(e));
        }
    }

    /** ShaderUniform.set with 1 or 3 floats (called by name: its other overloads need LWJGL classes Corvid does not build with). */
    private static void uniform(Object uniform, String srg, float... values) throws ReflectiveOperationException {
        Class<?>[] types = new Class<?>[values.length];
        Object[] args = new Object[values.length];
        for (int i = 0; i < values.length; i++) {
            types[i] = float.class;
            args[i] = values[i];
        }
        Method set;
        try {
            set = uniform.getClass().getMethod(srg, types);
        } catch (NoSuchMethodException e) {
            set = uniform.getClass().getMethod("set", types);
        }
        set.invoke(uniform, args);
    }

    private static Method find() throws NoSuchMethodException {
        for (String name : new String[] {"func_175069_a", "loadShader"}) {
            try {
                Method m = EntityRenderer.class.getDeclaredMethod(name, ResourceLocation.class);
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException e) {
                continue;
            }
        }
        throw new NoSuchMethodException("EntityRenderer.loadShader");
    }
}
