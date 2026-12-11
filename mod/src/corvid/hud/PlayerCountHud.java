package corvid.hud;

import corvid.TextHud;

public final class PlayerCountHud extends TextHud {
    public PlayerCountHud() {
        super("players", "Player Count", "Players on the server, as the player list shows", false, 1.0f, 0.65f);
    }

    @Override
    protected String text(boolean editing) {
        if (mc.getNetHandler() == null) {
            return editing ? "Players 57" : null;
        }
        return "Players " + mc.getNetHandler().getPlayerInfoMap().size();
    }
}
