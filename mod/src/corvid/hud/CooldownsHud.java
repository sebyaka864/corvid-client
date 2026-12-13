package corvid.hud;

import corvid.Setting;
import corvid.TextHud;

/**
 * Seconds until you can throw an ender pearl or eat a golden apple again. Minecraft 1.8 has no cooldowns of its own and
 * servers do not send theirs, so the lengths are set here to match the server you play on (0 turns one off).
 */
public final class CooldownsHud extends TextHud {
    private final Setting pearl = add(Setting.number("pearl", "Ender pearl (seconds)", 15, 0, 60, 1));
    private final Setting apple = add(Setting.number("apple", "Golden apple (seconds)", 0, 0, 60, 1));
    private long pearlUntil, appleUntil;

    public CooldownsHud() {
        super("cooldowns", "Cooldowns", "Seconds until you can throw a pearl or eat a golden apple again", false, 0.5f, 0.62f);
    }

    /** You threw a pearl: started unless one is still running (the server ignores a throw then). */
    public void threwPearl() {
        long now = System.currentTimeMillis();
        if (now >= pearlUntil) {
            pearlUntil = now + Math.round(pearl.get() * 1000);
        }
    }

    public void ateApple() {
        appleUntil = System.currentTimeMillis() + Math.round(apple.get() * 1000);
    }

    @Override
    protected String text(boolean editing) {
        long now = System.currentTimeMillis();
        StringBuilder line = new StringBuilder();
        if (editing || now < pearlUntil) {
            line.append(String.format("Pearl %.1fs", editing ? 12.3 : (pearlUntil - now) / 1000.0));
        }
        if (editing || now < appleUntil) {
            line.append(line.length() > 0 ? "  " : "").append(String.format("Gapple %.1fs", editing ? 4.5 : (appleUntil - now) / 1000.0));
        }
        return line.length() > 0 ? line.toString() : null;
    }
}
