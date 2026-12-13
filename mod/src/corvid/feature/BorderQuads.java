package corvid.feature;

/**
 * The world border's force field: RenderGlobal.renderWorldBorder builds each wall in view from one quad per block (with
 * the texture running on half a unit a block), thousands of vertices a frame where a map's border is near, as on Bed
 * Wars maps. With step at infinity (see corvid.core.ScreenTransformer) each wall is one quad from end to end: the same
 * plane and the same texture coordinates, which run straight along the wall, so the same picture.
 */
public final class BorderQuads {
    /** The wall piece's longest length and the loop's step: 1 draws block by block as Minecraft does. */
    public static double step = Double.POSITIVE_INFINITY;

    private BorderQuads() {
    }
}
