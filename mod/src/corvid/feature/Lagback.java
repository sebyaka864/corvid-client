package corvid.feature;

import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.network.play.server.S08PacketPlayerPosLook.EnumFlags;

/**
 * Writes each time the server sets the player's position (a lagback, or a teleport) to the log with what tells a slow
 * connection from a slow client: ping, frame rate and the longest wait between two client ticks just before. Only reads.
 */
public final class Lagback {
    public static int count;
    public static String last;
    private static final long[] TICKS = new long[64];
    private static int tickAt;

    private Lagback() {
    }

    /** Each client tick (ExtraEvents). */
    public static void tick() {
        TICKS[tickAt++ & 63] = System.nanoTime();
    }

    /** NetHandlerPlayClient.handlePlayerPosLook's first line: on the Netty thread, then again on the client thread. */
    public static void posLook(S08PacketPlayerPosLook packet) {
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayerSP player = mc.thePlayer;
        if (player == null || !mc.isCallingFromMinecraftThread()) {
            return;
        }
        Set<EnumFlags> flags = packet.func_179834_f();
        double x = packet.getX() + (flags.contains(EnumFlags.X) ? player.posX : 0);
        double y = packet.getY() + (flags.contains(EnumFlags.Y) ? player.posY : 0);
        double z = packet.getZ() + (flags.contains(EnumFlags.Z) ? player.posZ : 0);
        double dx = x - player.posX, dy = y - player.posY, dz = z - player.posZ;
        NetworkPlayerInfo info = mc.getNetHandler() == null ? null : mc.getNetHandler().getPlayerInfo(player.getUniqueID());
        long now = System.nanoTime(), gap = 0, previous = 0;
        for (int i = 0; i < TICKS.length; i++) {
            long t = TICKS[(tickAt + i) & 63];
            if (t != 0 && now - t < 2_000_000_000L) {
                if (previous != 0) {
                    gap = Math.max(gap, t - previous);
                }
                previous = t;
            }
        }
        count++;
        last = String.format(java.util.Locale.ROOT, "moved %.2f blocks, %d ticks after joining, ping %d ms, %d fps, longest wait between ticks in the last"
                + " 2 s %d ms, %s", Math.sqrt(dx * dx + dy * dy + dz * dz), player.ticksExisted, info == null ? -1 : info.getResponseTime(),
                Minecraft.getDebugFPS(), gap / 1_000_000, mc.getCurrentServerData() == null ? "singleplayer" : mc.getCurrentServerData().serverIP);
        System.out.println("[corvid] server set the position " + count + ": " + last);
    }
}
