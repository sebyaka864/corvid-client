package corvid.feature;

/**
 * AbstractClientPlayer.getPlayerInfo looks the player up in the tab list on every call until it is there, and players
 * the tab list never has (lobby NPCs) are asked for several times a frame. Each one is looked up again only after a
 * tick has passed (the field corvid$infoTick, added to AbstractClientPlayer, holds the tick after its last lookup).
 */
public final class PlayerInfoTick {
    /** Off only to measure the difference (self-test). */
    public static volatile boolean enabled = true;
    public static long skipped;

    private PlayerInfoTick() {
    }
}
