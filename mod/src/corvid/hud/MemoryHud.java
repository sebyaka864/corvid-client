package corvid.hud;

import corvid.Setting;
import corvid.TextHud;

public final class MemoryHud extends TextHud {
    public MemoryHud() {
        super("memory", "Memory", "Memory the game uses", false, 1.0f, 0.11f);
    }

    private final Setting show = add(Setting.choice("show", "Show", 0, "Percent and MB", "Percent", "MB"));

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
        switch (show.index()) {
            case 1:
                return used * 100 / max + "%";
            case 2:
                return used + "/" + max + " MB";
            default:
                return used * 100 / max + "% " + used + "/" + max + " MB";
        }
    }
}
