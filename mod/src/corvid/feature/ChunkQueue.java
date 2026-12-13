package corvid.feature;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.ArrayList;
import java.util.Set;

/**
 * RenderGlobal.setupTerrain searches the visible chunks again every frame while any chunk waits to be built: at high
 * render distances some always wait, so the search (most of the frame) ran even standing still. A search finds
 * something new only when the camera moves or a chunk's visibility changes, which happens when a chunk is built
 * (RenderChunk.setCompiledChunk, on any thread): it now runs then.
 *
 * RenderGlobal.setupTerrain also swaps its chunk update queue for a new set every frame, adds the chunks it saw this frame,
 * then copies the whole old queue after them: thousands of chunks per frame at high render distances. Moving the few
 * new ones to the front of the old queue gives the same order.
 */
public final class ChunkQueue {
    private static final MethodHandle ADD_FIRST = addFirst();
    private static final java.util.concurrent.atomic.AtomicBoolean COMPILED = new java.util.concurrent.atomic.AtomicBoolean(true);
    /** Set by RenderChunk's constructor once its setCompiledChunk reports here; until then the queue test stays. */
    private static volatile boolean hooked;

    private ChunkQueue() {
    }

    /** Milliseconds of chunk uploads a frame may take for each Lazy Chunk Loading mode (none for Off). */
    private static final double[] UPLOAD_MS = {0, 6, 3, 1};

    /**
     * ChunkRenderDispatcher.runChunkUploads: uploads built chunks to the graphics card until this time. OptiFine gives
     * it 100 ms, so when many chunks arrive one frame uploads them all and stutters; Lazy Chunk Loading spreads them
     * over frames. The first upload of a frame always happens, so loading never stops.
     */
    public static long uploadDeadline(long finish) {
        int mode = Visuals.lazyChunks();
        if (mode == 0 || finish == 0) {
            return finish;
        }
        return Math.min(finish, System.nanoTime() + (long) (UPLOAD_MS[mode] * 1e6));
    }

    /** RenderChunk's constructor. */
    public static void hooked() {
        hooked = true;
    }

    /** RenderChunk.setCompiledChunk: a chunk was built, so what can be seen may have changed. */
    public static void compiled() {
        ChunkSearch.changed();
        COMPILED.set(true);
    }

    /** setupTerrain's "nothing waits to be built": now "nothing was built since the last search". */
    public static boolean settled(Set<?> queue) {
        return hooked ? !COMPILED.getAndSet(false) : queue.isEmpty();
    }

    /** setupTerrain marked the search due again for every chunk still waiting: only without the hook. */
    public static boolean unhooked() {
        return !hooked;
    }

    public static Set<Object> merge(Set<Object> front, Set<Object> old) {
        if (ADD_FIRST == null || !(old instanceof LinkedHashSet)) {
            front.addAll(old);
            return front;
        }
        if (!front.isEmpty()) {
            List<Object> list = new ArrayList<Object>(front);
            try {
                for (int i = list.size() - 1; i >= 0; i--) {
                    ADD_FIRST.invoke(old, list.get(i));
                }
            } catch (Throwable t) {
                throw new IllegalStateException(t);
            }
        }
        return old;
    }

    private static MethodHandle addFirst() {
        try {
            return MethodHandles.publicLookup().findVirtual(LinkedHashSet.class, "addFirst", MethodType.methodType(void.class, Object.class));
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }
}
