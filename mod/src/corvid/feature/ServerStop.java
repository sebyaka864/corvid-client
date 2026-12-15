package corvid.feature;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;

/**
 * IntegratedServer.initiateShutdown queues "log the players out" on the server thread and waits for it. Save and Quit
 * first tells the server the player left; the server then stops by itself, and when the world takes a moment to close
 * (mods unloading), its loop has ended before that task is queued: nothing ever runs it and the game waits forever.
 * Here the wait ends when the server thread has finished; stopping, the server saved and removed the players itself.
 */
public final class ServerStop {
    /** Self-test: waits that ended because the server had already stopped. */
    public static volatile int abandoned;

    /** System.gc() calls skipped on world changes; the collector frees the old world by itself, without the pause. */
    public static int worldGcSkipped;

    /** Minecraft.loadWorld's System.gc(): a full stop of the game for hundreds of ms on every server switch. */
    public static void worldGc() {
        worldGcSkipped++;
    }

    private ServerStop() {
    }

    /** In place of Futures.getUnchecked in IntegratedServer.initiateShutdown. */
    public static Object await(Future<?> task) {
        MinecraftServer server = Minecraft.getMinecraft().getIntegratedServer();
        while (true) {
            try {
                return task.get(50, TimeUnit.MILLISECONDS);
            } catch (TimeoutException e) {
                if (server == null || server.isServerStopped() || !server.isServerRunning() && !serverThreadAlive()) {
                    abandoned++;
                    System.out.println("[corvid] the integrated server stopped before logging the players out; not waiting for it");
                    return null;
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return null;
            } catch (ExecutionException e) {
                throw new com.google.common.util.concurrent.UncheckedExecutionException(e.getCause());
            }
        }
    }

    private static boolean serverThreadAlive() {
        for (Thread t : Thread.getAllStackTraces().keySet()) {
            if (t.getName().equals("Server thread") && t.isAlive()) {
                return true;
            }
        }
        return false;
    }
}
