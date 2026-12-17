package corvid.hud;

import corvid.Setting;
import corvid.TextHud;

import java.lang.invoke.MethodHandle;
import java.lang.management.BufferPoolMXBean;
import java.lang.management.ManagementFactory;

public final class MemoryHud extends TextHud {
    public MemoryHud() {
        super("memory", "Memory", "Memory the game uses", false, 1.0f, 0.11f);
    }

    private final Setting show = add(Setting.choice("show", "Show", 0, "Percent and MB", "Percent", "MB"));

    private static boolean tried;
    private static MethodHandle memoryInfo;
    private static Object counters;
    private static java.lang.reflect.Method getLong;
    private static Object longLayout;
    private static int size;
    /** The last reading came from Windows, as Task Manager shows it. */
    public static boolean fromWindows;

    @Override
    public String text(boolean editing) {
        long used = processBytes() >> 20;
        long max = totalRam() >> 20;
        switch (show.index()) {
            case 1:
                return used * 100 / max + "%";
            case 2:
                return used + "/" + max + " MB";
            default:
                return used * 100 / max + "% " + used + "/" + max + " MB";
        }
    }

    private static long totalRam() {
        java.lang.management.OperatingSystemMXBean os = ManagementFactory.getOperatingSystemMXBean();
        if (os instanceof com.sun.management.OperatingSystemMXBean) {
            return Math.max(1L << 20, ((com.sun.management.OperatingSystemMXBean) os).getTotalPhysicalMemorySize());
        }
        return Math.max(1L << 20, Runtime.getRuntime().maxMemory());
    }

    /** Task Manager's figure, the process's private working set (its working set on Windows older than that); elsewhere heap, code and buffers. */
    private static long processBytes() {
        long windows = windowsBytes();
        fromWindows = windows > 0;
        if (fromWindows) {
            return windows;
        }
        Runtime rt = Runtime.getRuntime();
        long bytes = rt.totalMemory() - rt.freeMemory() + ManagementFactory.getMemoryMXBean().getNonHeapMemoryUsage().getUsed();
        for (BufferPoolMXBean pool : ManagementFactory.getPlatformMXBeans(BufferPoolMXBean.class)) {
            bytes += pool.getMemoryUsed();
        }
        return bytes;
    }

    // Built for Java 8, so the Java 25 foreign-function API is reached by reflection: K32GetProcessMemoryInfo on this process.
    private static synchronized long windowsBytes() {
        if (!tried) {
            tried = true;
            try {
                if (!System.getProperty("os.name", "").startsWith("Windows")) {
                    return 0;
                }
                Class<?> arenaClass = Class.forName("java.lang.foreign.Arena");
                Class<?> layoutClass = Class.forName("java.lang.foreign.ValueLayout");
                Class<?> memoryLayout = Class.forName("java.lang.foreign.MemoryLayout");
                Class<?> segmentClass = Class.forName("java.lang.foreign.MemorySegment");
                Class<?> descriptor = Class.forName("java.lang.foreign.FunctionDescriptor");
                Class<?> linkerClass = Class.forName("java.lang.foreign.Linker");
                Class<?> lookupClass = Class.forName("java.lang.foreign.SymbolLookup");
                Object arena = arenaClass.getMethod("global").invoke(null);
                Object intLayout = layoutClass.getField("JAVA_INT").get(null);
                longLayout = layoutClass.getField("JAVA_LONG").get(null);
                Object address = layoutClass.getField("ADDRESS").get(null);
                Object lookup = lookupClass.getMethod("libraryLookup", String.class, arenaClass).invoke(null, "kernel32", arena);
                Object symbol = ((java.util.Optional<?>) lookupClass.getMethod("find", String.class).invoke(lookup, "K32GetProcessMemoryInfo")).get();
                Object layouts = java.lang.reflect.Array.newInstance(memoryLayout, 3);
                java.lang.reflect.Array.set(layouts, 0, longLayout);
                java.lang.reflect.Array.set(layouts, 1, address);
                java.lang.reflect.Array.set(layouts, 2, intLayout);
                Object function = descriptor.getMethod("of", memoryLayout, layouts.getClass()).invoke(null, intLayout, layouts);
                Object linker = linkerClass.getMethod("nativeLinker").invoke(null);
                Object options = java.lang.reflect.Array.newInstance(Class.forName("java.lang.foreign.Linker$Option"), 0);
                memoryInfo = (MethodHandle) linkerClass.getMethod("downcallHandle", segmentClass, descriptor, options.getClass())
                        .invoke(linker, symbol, function, options);
                counters = arenaClass.getMethod("allocate", long.class).invoke(arena, 96L);
                getLong = segmentClass.getMethod("get", Class.forName("java.lang.foreign.ValueLayout$OfLong"), long.class);
                // PROCESS_MEMORY_COUNTERS_EX2 (96 bytes) has the private working set; older Windows only takes the 80-byte EX.
                size = (Integer) memoryInfo.invokeWithArguments(-1L, counters, 96) != 0 ? 96 : 80;
            } catch (Throwable e) {
                memoryInfo = null;
            }
        }
        if (memoryInfo == null) {
            return 0;
        }
        try {
            if ((Integer) memoryInfo.invokeWithArguments(-1L, counters, size) == 0) {
                return 0;
            }
            return (Long) getLong.invoke(counters, longLayout, size == 96 ? 80L : 16L);
        } catch (Throwable e) {
            return 0;
        }
    }
}
