package corvid.hud;

import corvid.TextHud;

public final class MemoryHud extends TextHud {
    public MemoryHud() {
        super("memory", "Memory", "Memory the game uses", false, 1.0f, 0.11f);
    }

    @Override
    protected String text(boolean editing) {
        // What stays in use after the last collection, plus code and classes: steady like Task Manager, while the heap in use
        // climbs and drops with each collection.
        long live = 0;
        for (java.lang.management.MemoryPoolMXBean pool : java.lang.management.ManagementFactory.getMemoryPoolMXBeans()) {
            java.lang.management.MemoryUsage after = pool.getCollectionUsage();
            if (pool.getType() == java.lang.management.MemoryType.HEAP) {
                live += after != null ? after.getUsed() : pool.getUsage().getUsed();
            } else {
                live += pool.getUsage().getUsed();
            }
        }
        long used = live >> 20;
        long max = Runtime.getRuntime().maxMemory() >> 20;
        return used * 100 / max + "% " + used + "/" + max + " MB";
    }
}
