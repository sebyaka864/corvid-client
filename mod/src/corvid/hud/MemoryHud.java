package corvid.hud;

import corvid.Setting;
import corvid.TextHud;

public final class MemoryHud extends TextHud {
    public MemoryHud() {
        super("memory", "Memory", "Memory the game uses", false, 1.0f, 0.11f);
    }

    private final Setting show = add(Setting.choice("show", "Show", 0, "Percent and MB", "Percent", "MB"));

    @Override
    public String text(boolean editing) {
        // The heap in use (as F3 shows it) plus code, classes and the buffers chunks are drawn from, which live outside the heap.
        Runtime rt = Runtime.getRuntime();
        long bytes = rt.totalMemory() - rt.freeMemory()
                + java.lang.management.ManagementFactory.getMemoryMXBean().getNonHeapMemoryUsage().getUsed();
        for (java.lang.management.BufferPoolMXBean pool : java.lang.management.ManagementFactory.getPlatformMXBeans(java.lang.management.BufferPoolMXBean.class)) {
            bytes += pool.getMemoryUsed();
        }
        long used = bytes >> 20;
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
