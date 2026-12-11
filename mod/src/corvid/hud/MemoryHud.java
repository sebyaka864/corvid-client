package corvid.hud;

import corvid.TextHud;

public final class MemoryHud extends TextHud {
    public MemoryHud() {
        super("memory", "Memory", "Memory the game uses", false, 1.0f, 0.11f);
    }

    @Override
    protected String text(boolean editing) {
        Runtime rt = Runtime.getRuntime();
        long used = (rt.totalMemory() - rt.freeMemory()) >> 20, max = rt.maxMemory() >> 20;
        return used * 100 / max + "% " + used + "/" + max + " MB";
    }
}
