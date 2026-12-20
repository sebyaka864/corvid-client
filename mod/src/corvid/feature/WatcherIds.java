package corvid.feature;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import net.minecraft.entity.DataWatcher;
import net.minecraft.entity.DataWatcher.WatchableObject;

/**
 * DataWatcher.getWatchedObject took a read lock and looked the id up in a HashMap on every read: name tags, sneaking,
 * health and armor stands read it many times an entity a frame. Ids are 0 to 31, so a watcher keeps the objects it found
 * in an array (ScreenTransformer adds the field); a miss goes to the original, locked lookup. Objects are never removed,
 * and their value is read outside the lock in vanilla too, so this answers as vanilla does on any thread.
 */
public final class WatcherIds {
    /** Self-test: false always takes the original lookup. */
    public static boolean on = true;
    private static final MethodHandle ORIGINAL, IDS, SET_IDS;

    static {
        MethodHandle original = null, ids = null, setIds = null;
        try {
            MethodHandles.Lookup lookup = MethodHandles.lookup();
            java.lang.reflect.Method method = DataWatcher.class.getDeclaredMethod("corvid$watched", int.class);
            method.setAccessible(true);
            java.lang.reflect.Field field = DataWatcher.class.getDeclaredField("corvid$ids");
            field.setAccessible(true);
            original = lookup.unreflect(method);
            ids = lookup.unreflectGetter(field);
            setIds = lookup.unreflectSetter(field);
        } catch (ReflectiveOperationException e) {
            System.out.println("[corvid] watched objects not kept by id: " + e);
        }
        ORIGINAL = original;
        IDS = ids;
        SET_IDS = setIds;
    }

    private WatcherIds() {
    }

    /** The new DataWatcher.getWatchedObject. */
    public static WatchableObject get(DataWatcher watcher, int id) throws Throwable {
        if (on && IDS != null && id >= 0 && id < 32) {
            WatchableObject[] ids = (WatchableObject[]) IDS.invokeExact(watcher);
            WatchableObject found = ids == null ? null : ids[id];
            if (found != null) {
                return found;
            }
            found = (WatchableObject) ORIGINAL.invokeExact(watcher, id);
            if (found != null) {
                if (ids == null) {
                    ids = new WatchableObject[32];
                    SET_IDS.invokeExact(watcher, ids);
                }
                ids[id] = found;
            }
            return found;
        }
        return (WatchableObject) ORIGINAL.invokeExact(watcher, id);
    }
}
