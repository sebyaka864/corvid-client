package corvid.feature;

import corvid.Module;

/** 2D Items: dropped items face you and stay still, as flat pictures. Drawn by ItemPhysics.place. */
public final class FlatItems extends Module {
    /** Dropped items drawn facing the camera, for the self-test. */
    public static int drawn;

    public FlatItems() {
        super("flatitems", "2D Items", "Dropped items face you and stay still; Item Physics wins when both are on", false);
        category = "Visual";
    }
}
