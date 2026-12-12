package corvid.feature;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.ArrayList;
import java.util.Set;

/**
 * RenderGlobal.setupTerrain swaps its chunk update queue for a new set every frame, adds the chunks it saw this frame,
 * then copies the whole old queue after them: thousands of chunks per frame at high render distances. Moving the few
 * new ones to the front of the old queue gives the same order.
 */
public final class ChunkQueue {
    private static final MethodHandle ADD_FIRST = addFirst();

    private ChunkQueue() {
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
