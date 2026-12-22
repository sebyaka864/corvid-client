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
 * Here the wait ends once the server is stopping: it saves and removes the players itself.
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

    private static volatile MinecraftServer leaving;
    private static boolean hooked;
    /** Self-test: worlds left before they were saved, and how long the last wait for one was. */
    public static int left;
    public static long waited;

    /**
     * In place of isServerStopped in the loop where Minecraft.loadWorld waited for the whole world to be saved: the server
     * thread saves it on its own while the menu shows. Whatever needs it saved calls finish().
     */
    public static boolean leave(MinecraftServer server) {
        if (!server.isServerStopped()) {
            leaving = server;
            left++;
            if (!hooked) {
                hooked = true;
                Runtime.getRuntime().addShutdownHook(new Thread(ServerStop::finish, "Corvid world save"));
            }
        }
        return true;
    }

    /** Waits until the world left last is saved: before another world or server, the world list, and closing the game. */
    public static void finish() {
        MinecraftServer server = leaving;
        if (server == null) {
            return;
        }
        long from = System.currentTimeMillis();
        while (!server.isServerStopped() && serverThreadAlive()) {
            try {
                Thread.sleep(10);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
        waited = System.currentTimeMillis() - from;
        leaving = null;
    }

    /** In place of Futures.getUnchecked in IntegratedServer.initiateShutdown. */
    public static Object await(Future<?> task) {
        MinecraftServer server = Minecraft.getMinecraft().getIntegratedServer();
        while (true) {
            try {
                return task.get(10, TimeUnit.MILLISECONDS);
            } catch (TimeoutException e) {
                if (server == null || server.isServerStopped() || !server.isServerRunning()) {
                    abandoned++;
                    System.out.println("[corvid] the integrated server is stopping and logs the players out itself; not waiting for it");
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
