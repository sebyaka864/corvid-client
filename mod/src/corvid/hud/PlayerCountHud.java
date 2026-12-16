package corvid.hud;

import corvid.Setting;
import corvid.TextHud;

public final class PlayerCountHud extends TextHud {
    public PlayerCountHud() {
        super("players", "Player Count", "Players on the server, as the player list shows", false, 1.0f, 0.65f);
    }

    private final Setting count = add(Setting.choice("count", "Count", 0, "Player list", "Players near you", "Both"));

    @Override
    protected String text(boolean editing) {
        if (mc.getNetHandler() == null || mc.theWorld == null) {
            return editing ? "Players 57" : null;
        }
        int list = mc.getNetHandler().getPlayerInfoMap().size(), near = Math.max(0, mc.theWorld.playerEntities.size() - 1);
        switch (count.index()) {
            case 1:
                return "Nearby " + near;
            case 2:
                return "Players " + list + " §7(" + near + " near)";
            default:
                return "Players " + list;
        }
    }
}
