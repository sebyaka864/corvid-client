package corvid.hud;

import corvid.TextHud;

public final class EntityCountHud extends TextHud {
    public EntityCountHud() {
        super("entities", "Entity Count", "Entities drawn and loaded, as on F3", false, 0.0f, 0.70f);
    }

    @Override
    protected String text(boolean editing) {
        if (mc.theWorld == null) {
            return editing ? "Entities 12/40" : null;
        }
        String f3 = mc.renderGlobal.getDebugInfoEntities();
        int slash = f3.indexOf('/'), comma = f3.indexOf(',');
        String drawn = f3.substring(3, slash > 3 ? slash : f3.length());
        String total = slash > 0 && comma > slash ? f3.substring(slash + 1, comma) : String.valueOf(mc.theWorld.loadedEntityList.size());
        return "Entities " + drawn.trim() + "/" + total.trim();
    }
}
