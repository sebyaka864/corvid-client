package corvid.feature;

import corvid.Module;
import corvid.Setting;

/** Mutes sounds you do not want to hear: rain, thunder, explosions, pistons, mobs, note blocks. */
public final class SoundFilter extends Module {
    private final Setting rain = add(Setting.bool("rain", "Rain", true));
    private final Setting thunder = add(Setting.bool("thunder", "Thunder", true));
    private final Setting explosions = add(Setting.bool("explosions", "Explosions", false));
    private final Setting pistons = add(Setting.bool("pistons", "Pistons", false));
    private final Setting mobs = add(Setting.bool("mobs", "Mob sounds", false));
    private final Setting notes = add(Setting.bool("notes", "Note blocks", false));
    private final Setting portals = add(Setting.bool("portals", "Nether portals", true));

    public SoundFilter() {
        super("soundfilter", "Sound Filter", "Mute rain, thunder, explosions and other noise", false);
        category = "Utility";
    }

    public boolean mutes(String name) {
        return rain.on() && name.startsWith("ambient.weather.rain")
                || thunder.on() && name.startsWith("ambient.weather.thunder")
                || explosions.on() && (name.equals("random.explode") || name.equals("game.tnt.primed"))
                || pistons.on() && name.startsWith("tile.piston")
                || mobs.on() && name.startsWith("mob.")
                || notes.on() && name.startsWith("note.")
                || portals.on() && name.startsWith("portal.portal");
    }
}
