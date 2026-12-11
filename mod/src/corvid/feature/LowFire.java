package corvid.feature;

import java.lang.reflect.Method;

import corvid.Module;
import corvid.Setting;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.ItemRenderer;

/** The fire on your screen when burning is drawn lower, so it covers less. */
public final class LowFire extends Module {
    private final Setting height = add(Setting.number("height", "Lower by (%)", 30, 0, 60, 5));
    private Method fire;

    public LowFire() {
        super("lowfire", "Low Fire", "Fire on your screen sits lower when you burn", false);
        category = "Visual";
    }

    /** Draws the fire lower; false if Minecraft should draw it as usual. */
    public boolean draw(float partialTicks) throws ReflectiveOperationException {
        if (fire == null) {
            for (String name : new String[] {"func_78442_d", "renderFireInFirstPerson"}) {
                try {
                    fire = ItemRenderer.class.getDeclaredMethod(name, float.class);
                    fire.setAccessible(true);
                    break;
                } catch (NoSuchMethodException e) {
                    continue;
                }
            }
            if (fire == null) {
                throw new NoSuchMethodException("ItemRenderer.renderFireInFirstPerson");
            }
        }
        GlStateManager.pushMatrix();
        GlStateManager.translate(0, -(float) height.get() / 100, 0);
        try {
            fire.invoke(mc.getItemRenderer(), partialTicks);
        } finally {
            GlStateManager.popMatrix();
        }
        return true;
    }
}
