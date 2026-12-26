package corvid.feature;

import corvid.Module;
import corvid.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.WorldProvider;
import net.minecraftforge.client.IRenderHandler;

/**
 * The sky at a time of your choice, frozen or running at your own speed, and the overworld's sky as the Nether's or
 * the End's if you like; on your screen only, the server's time is unchanged.
 */
public final class TimeChanger extends Module {
    private static final int[] PRESETS = {-1, 0, 15000, 18000, 13150};
    private final Setting sky = add(Setting.choice("sky", "Overworld sky type", 0, "Default", "Nether", "End"));
    private final Setting freeze = add(Setting.bool("freeze", "Freeze time", true).showIf(this::ownTime));
    private final Setting preset = add(Setting.choice("preset", "Preset", 0, "Custom", "Always Day", "Always Night",
            "Always Midnight", "Always Sunset").showIf(() -> ownTime() && freeze.on()));
    private final Setting time = add(Setting.number("time", "Time (ticks)", 6000, 0, 24000, 50)
            .showIf(() -> ownTime() && freeze.on() && preset.index() == 0));
    private final Setting speed = add(Setting.number("speed", "Time speed", 1, 0, 20, 0.5).showIf(() -> ownTime() && !freeze.on()));
    private double clock = -1;
    private long last;

    public TimeChanger() {
        super("time", "Time Changer", "Your own time of day, speed and sky, on your screen only", false);
    }

    /** The Nether's and the End's sky have no time of day: the time settings hide and do nothing there. */
    private boolean ownTime() {
        return sky.index() == 0;
    }

    /** Runs every frame. */
    public void apply() {
        WorldClient world = mc.theWorld;
        if (world == null) {
            clock = -1;
            return;
        }
        long now = System.nanoTime();
        if (!ownTime()) {
            clock = -1;
        } else if (freeze.on()) {
            int p = PRESETS[preset.index()];
            world.setWorldTime(p >= 0 ? p : Math.round(time.get()));
            clock = -1;
        } else {
            if (clock < 0) {
                clock = world.getWorldTime();
            } else {
                clock += (now - last) / 50e6 * speed.get();
            }
            world.setWorldTime((long) clock);
        }
        last = now;
        sky(world.provider);
    }

    private void sky(WorldProvider provider) {
        if (provider.getDimensionId() != 0) {
            return;
        }
        IRenderHandler want = sky.index() == 1 ? NONE : sky.index() == 2 ? END : null;
        Object current = forge(provider, "getSkyRenderer", null, false);
        if (current != want && (current == null || current == NONE || current == END)) {
            forge(provider, "setSkyRenderer", want, true);
            forge(provider, "setCloudRenderer", want == null ? null : NONE, true);
        }
    }

    private static final java.util.Map<String, java.lang.reflect.Method> FORGE = new java.util.HashMap<String, java.lang.reflect.Method>();

    /** Forge's sky and cloud renderers of a world, which Corvid's compile classes do not list. */
    private Object forge(WorldProvider provider, String method, IRenderHandler value, boolean set) {
        try {
            java.lang.reflect.Method m = FORGE.get(method);
            if (m == null) {
                FORGE.put(method, m = set ? WorldProvider.class.getMethod(method, IRenderHandler.class) : WorldProvider.class.getMethod(method));
            }
            return set ? m.invoke(provider, value) : m.invoke(provider);
        } catch (ReflectiveOperationException e) {
            corvid.Failures.report(this, new IllegalStateException(e));
            sky.set(0);
            return null;
        }
    }

    @Override
    protected void onDisable() {
        if (mc.theWorld != null) {
            Object current = forge(mc.theWorld.provider, "getSkyRenderer", null, false);
            if (current == NONE || current == END) {
                forge(mc.theWorld.provider, "setSkyRenderer", null, true);
                forge(mc.theWorld.provider, "setCloudRenderer", null, true);
            }
        }
        clock = -1;
    }

    /** The fog's colour with the Nether sky (there is no sky, so the fog is what you see). */
    public float[] fog() {
        return enabled() && sky.index() == 1 && mc.theWorld != null && mc.theWorld.provider.getDimensionId() == 0
                ? new float[] {0.2f, 0.03f, 0.03f} : null;
    }

    private static final IRenderHandler NONE = new IRenderHandler() {
        @Override
        public void render(float partialTicks, WorldClient world, Minecraft mc) {
        }
    };

    /** The End's sky: its texture on the six faces of a box around you. */
    private static final IRenderHandler END = new IRenderHandler() {
        private final ResourceLocation texture = new ResourceLocation("textures/environment/end_sky.png");

        @Override
        public void render(float partialTicks, WorldClient world, Minecraft mc) {
            GlStateManager.disableFog();
            GlStateManager.disableAlpha();
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
            RenderHelper.disableStandardItemLighting();
            GlStateManager.depthMask(false);
            mc.getTextureManager().bindTexture(texture);
            Tessellator tessellator = Tessellator.getInstance();
            WorldRenderer w = tessellator.getWorldRenderer();
            float[][] turns = {{0, 1, 0, 0}, {90, 1, 0, 0}, {-90, 1, 0, 0}, {180, 1, 0, 0}, {90, 0, 0, 1}, {-90, 0, 0, 1}};
            for (float[] turn : turns) {
                GlStateManager.pushMatrix();
                GlStateManager.rotate(turn[0], turn[1], turn[2], turn[3]);
                w.begin(7, DefaultVertexFormats.POSITION_TEX_COLOR);
                w.pos(-100, -100, -100).tex(0, 0).color(40, 40, 40, 255).endVertex();
                w.pos(-100, -100, 100).tex(0, 16).color(40, 40, 40, 255).endVertex();
                w.pos(100, -100, 100).tex(16, 16).color(40, 40, 40, 255).endVertex();
                w.pos(100, -100, -100).tex(16, 0).color(40, 40, 40, 255).endVertex();
                tessellator.draw();
                GlStateManager.popMatrix();
            }
            GlStateManager.depthMask(true);
            GlStateManager.enableTexture2D();
            GlStateManager.enableAlpha();
        }
    };
}
