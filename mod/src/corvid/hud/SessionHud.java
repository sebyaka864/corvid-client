package corvid.hud;

import corvid.TextHud;

public final class SessionHud extends TextHud {
    private long since;
    private Object world;

    public SessionHud() {
        super("session", "Session Time", "How long you have been in this world or on this server", false, 1.0f, 0.50f);
    }

    @Override
    protected String text(boolean editing) {
        if (mc.theWorld == null) {
            world = null;
            return editing ? "Session 0:42:07" : null;
        }
        Object now = mc.getCurrentServerData() != null ? mc.getCurrentServerData() : mc.theWorld;
        if (now != world) {
            world = now;
            since = System.currentTimeMillis();
        }
        long s = (System.currentTimeMillis() - since) / 1000;
        return String.format("Session %d:%02d:%02d", s / 3600, s / 60 % 60, s % 60);
    }
}
