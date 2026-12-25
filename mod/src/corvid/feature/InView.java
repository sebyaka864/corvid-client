package corvid.feature;

/** OptiFine's ClippingHelper.isBoxInFrustum, asked for every entity, chest and beacon near on every frame. */
public final class InView {
    private InView() {
    }

    /**
     * False when all eight corners are behind one of the six planes. Only the corner furthest along each plane is worked
     * out, not one after another: the products and sums are the ones OptiFine makes for it, and rounding never puts a
     * larger sum below a smaller one, so the answer is the same. A NaN is in view, as there.
     */
    public static boolean box(float[][] planes, boolean disabled, double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        if (disabled) {
            return true;
        }
        float x1 = (float) minX, y1 = (float) minY, z1 = (float) minZ, x2 = (float) maxX, y2 = (float) maxY, z2 = (float) maxZ;
        // All six without stopping: which plane a box is behind changes from one to the next, and guessing it cost more.
        return !(behind(planes[0], x1, y1, z1, x2, y2, z2) | behind(planes[1], x1, y1, z1, x2, y2, z2) | behind(planes[2], x1, y1, z1, x2, y2, z2)
                | behind(planes[3], x1, y1, z1, x2, y2, z2) | behind(planes[4], x1, y1, z1, x2, y2, z2) | behind(planes[5], x1, y1, z1, x2, y2, z2));
    }

    private static boolean behind(float[] p, float x1, float y1, float z1, float x2, float y2, float z2) {
        float x = p[0], y = p[1], z = p[2];
        return Math.max(x * x1, x * x2) + Math.max(y * y1, y * y2) + Math.max(z * z1, z * z2) + p[3] <= 0;
    }
}
