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
    private static ResourceLocation loaded;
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
                wanted = PHOSPHOR;
            }
        }
        if (wanted == loaded) {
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
        } catch (Exception e) {
            Failures.report(wanted == BLUR ? Modules.menuBlur : Modules.motionBlur, new IllegalStateException(e));
        }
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
