package corvid.feature;

import net.minecraft.entity.boss.IBossDisplayData;

/**
 * BossStatus.setBossStatus runs on every frame the boss (Bed Wars' wither for its bar) is drawn and built the name each
 * time: getDisplayName makes a hover event whose text is the entity's NBT written out. The name only changes with the
 * entity's data or team, so it is built once a tick per boss.
 */
public final class BossName {
    /** Self-test: false builds the name every time, as vanilla. */
    public static boolean cached = true;
    public static int built;
    private static IBossDisplayData last;
    private static int lastTick = -1;
    private static String text;

    private BossName() {
    }

    public static String text(IBossDisplayData boss) {
        if (!cached || boss != last || lastTick != Culling.ticks) {
            last = boss;
            lastTick = Culling.ticks;
            text = boss.getDisplayName().getFormattedText();
            built++;
        }
        return text;
    }
}
