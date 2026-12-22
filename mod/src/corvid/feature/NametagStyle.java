package corvid.feature;

import org.lwjgl.opengl.GL11;

import corvid.Module;
import corvid.Setting;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;

/** Name tags drawn your way: size, height, background, shadow, through walls, health. Replaces Batched Name Tags while on. */
public final class NametagStyle extends Module {
    private final Setting size = add(Setting.number("size", "Size (%)", 100, 50, 200, 5));
    private final Setting height = add(Setting.number("height", "Height (blocks)", 0, -0.5, 1, 0.05));
    private final Setting background = add(Setting.colorArgb("background", "Background", 0x40000000));
    {
        addSoftEdge(() -> true);
        addBlur(() -> background.argb() >>> 24 != 0);
    }
    private final Setting font = add(HdFont.own());
    private final Setting shadow = add(Setting.bool("shadow", "Text shadow", false));
    private final Setting walls = add(Setting.bool("walls", "Seen through walls", true));
    /**
     * A name's width, kept: the same names are measured every frame (a fifth of the name tags' time). Kept for two seconds
     * and per font, so a font or Unicode setting change shows within two seconds.
     */
    public static int width(FontRenderer fr, String text) {
        long now = System.nanoTime();
        if (fr != widthFont || now - widthSince > 2_000_000_000L || WIDTHS.size() > 512) {
            WIDTHS.clear();
            widthFont = fr;
            widthSince = now;
        }
        Integer w = WIDTHS.get(text);
        if (w == null) {
            w = fr.getStringWidth(text);
            WIDTHS.put(text, w);
        }
        return w;
    }

    private static final java.util.HashMap<String, Integer> WIDTHS = new java.util.HashMap<String, Integer>();
    private static FontRenderer widthFont;
    private static long widthSince;

    /** White text, or black on a mostly opaque light background, where white would vanish. */
    public static int ink(int bg) {
        int luma = (bg >> 16 & 0xFF) * 299 + (bg >> 8 & 0xFF) * 587 + (bg & 0xFF) * 114;
        return (bg >>> 24) >= 0x80 && luma > 150000 ? 0xFF000000 : -1;
    }

    private final Setting health = add(Setting.bool("health", "Players' health", false));
    /** Self-test: tags drawn. */
    public static int drawn, batched;
    public static String last;

    public NametagStyle() {
        super("nametags", "Nametags", "Size, background, shadow and more for the names above players", false);
        category = "Visual";
    }

    /** The tag's text with the options applied. */
    public String text(Entity entity, String text) {
        if (health.on() && entity instanceof EntityPlayer) {
            float hp = ((EntityPlayer) entity).getHealth();
            String color = hp > 13 ? "\u00a7a" : hp > 6 ? "\u00a7e" : "\u00a7c";
            text += " " + color + Math.round(hp) + "\u00a7c\u2764";
        }
        return text;
    }

    /** Render.renderLivingLabel in its place, as vanilla draws it with the options; batched with the frame's other tags when it can be. */
    public boolean draw(Entity entity, String text, double x, double y, double z, int maxDistance, boolean batch) {
        int was = HdFont.use(font);
        try {
            return styled(entity, text, x, y, z, maxDistance, batch);
        } finally {
            HdFont.back(was);
        }
    }

    private boolean styled(Entity entity, String text, double x, double y, double z, int maxDistance, boolean batch) {
        RenderManager rm = mc.getRenderManager();
        if (rm.livingPlayer == null || entity.getDistanceSqToEntity(rm.livingPlayer) > maxDistance * maxDistance) {
            return true;
        }
        text = text(entity, text);
        last = text;
        drawn++;
        int bg = background.color();
        if (batch && edge() == 0 && !blurs() && NameTags.label(entity, text, x, y, z, maxDistance, size.get() / 100, height.get(), bg, ink(bg), shadow.on(), walls.on())) {
            batched++;
            return true;
        }
        FontRenderer fr = mc.fontRendererObj;
        float scale = 0.016666668f * 1.6f * (float) (size.get() / 100);
        GlStateManager.pushMatrix();
        GlStateManager.translate((float) x, (float) y + entity.height + 0.5f + (float) height.get(), (float) z);
        GL11.glNormal3f(0, 1, 0);
        GlStateManager.rotate(-rm.playerViewY, 0, 1, 0);
        GlStateManager.rotate(rm.playerViewX, 1, 0, 0);
        GlStateManager.scale(-scale, -scale, scale);
        GlStateManager.disableLighting();
        GlStateManager.depthMask(false);
        boolean through = walls.on();
        if (through) {
            GlStateManager.disableDepth();
        }
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        int shift = text.equals("deadmau5") ? -10 : 0;
        int half = width(fr, text) / 2;
        if (bg >>> 24 != 0) {
            if (blurs()) {
                corvid.theme.Frost.inWorld(() -> blur(-half - 1, -1 + shift, half + 1, 8 + shift, 0, 0, edge(), true));
                GlStateManager.enableBlend();
            }
            GlStateManager.disableTexture2D();
            Tessellator t = Tessellator.getInstance();
            WorldRenderer wr = t.getWorldRenderer();
            wr.begin(7, DefaultVertexFormats.POSITION_COLOR);
            float a = (bg >>> 24) / 255f, r = (bg >> 16 & 0xFF) / 255f, g = (bg >> 8 & 0xFF) / 255f, b = (bg & 0xFF) / 255f;
            wr.pos(-half - 1, -1 + shift, 0).color(r, g, b, a).endVertex();
            wr.pos(-half - 1, 8 + shift, 0).color(r, g, b, a).endVertex();
            wr.pos(half + 1, 8 + shift, 0).color(r, g, b, a).endVertex();
            wr.pos(half + 1, -1 + shift, 0).color(r, g, b, a).endVertex();
            t.draw();
            GlStateManager.enableTexture2D();
            corvid.Render.softEdge(-half - 1, -1 + shift, half + 1, 8 + shift, 0, 0, edge(), bg);
            GlStateManager.enableBlend();
        }
        int ink = ink(bg);
        if (through) {
            fr.drawString(text, -half, shift, ink & 0xFFFFFF | 0x20000000);
            GlStateManager.enableDepth();
        }
        GlStateManager.depthMask(true);
        if (shadow.on()) {
            fr.drawStringWithShadow(text, -half, shift, ink);
        } else {
            fr.drawString(text, -half, shift, ink);
        }
        GlStateManager.enableLighting();
        GlStateManager.disableBlend();
        GlStateManager.resetColor();
        GlStateManager.color(1, 1, 1, 1);
        GlStateManager.popMatrix();
        return true;
    }
}
