package corvid.feature;

import org.lwjgl.opengl.GL11;

import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;

/**
 * A resource pack's custom sky, a cube: OptiFine draws each of its six sides on its own, turning the matrix in between.
 * Here the sides are turned beforehand and go in one draw, in OptiFine's order.
 */
public final class SkyBox {
    /** x, y, z, u, v of the 24 corners. */
    private static final float[] CORNERS = new float[24 * 5];

    static {
        int at = 0;
        // CustomSkyLayer.render: side 4 as it is, 1 and 0 a quarter turn about x either way, 5, 2 and 3 quarter turns about z.
        for (int side : new int[] {4, 1, 0, 5, 2, 3}) {
            for (int corner = 0; corner < 4; corner++) {
                float x = corner < 2 ? -100 : 100, y = -100, z = corner == 1 || corner == 2 ? 100 : -100;
                if (side == 1 || side == 0) {
                    float was = y, way = side == 1 ? 1 : -1;
                    y = -z * way;
                    z = was * way;
                }
                for (int turn = side == 5 ? 1 : side == 2 ? 2 : side == 3 ? 3 : 0; turn > 0; turn--) {
                    float was = x;
                    x = -y;
                    y = was;
                }
                CORNERS[at++] = x;
                CORNERS[at++] = y;
                CORNERS[at++] = z;
                CORNERS[at++] = (float) (side % 3 / 3.0 + (corner < 2 ? 0 : 1 / 3.0));
                CORNERS[at++] = (float) (side / 3 / 2.0 + (corner == 1 || corner == 2 ? 0.5 : 0));
            }
        }
    }

    private SkyBox() {
    }

    public static void draw(Tessellator tessellator) {
        WorldRenderer w = tessellator.getWorldRenderer();
        w.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
        for (int i = 0; i < CORNERS.length; i += 5) {
            w.pos(CORNERS[i], CORNERS[i + 1], CORNERS[i + 2]).tex(CORNERS[i + 3], CORNERS[i + 4]).endVertex();
        }
        tessellator.draw();
    }
}
