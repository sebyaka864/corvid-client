package corvid.hud;

import corvid.Combat;
import corvid.Setting;
import corvid.TextHud;

public final class ComboHud extends TextHud {
    private final Setting from = add(Setting.number("from", "Shown from (hits)", 1, 1, 10, 1));
    private final Setting best = add(Setting.bool("best", "Best combo this session", false));
    public static int top;
    public ComboHud() {
        super("combo", "Combo Counter", "Hits landed in a row without being hit", false, 0.0f, 0.44f);
    }

    @Override
    protected String text(boolean editing) {
        top = Math.max(top, Combat.combo);
        String tail = best.on() && top > 0 ? " §7(best " + top + ")" : "";
        if (Combat.combo == 0 || Combat.combo < from.get()) {
            return editing ? "3 Combo" + tail : best.on() && top > 0 ? "§7Best " + top + " Combo" : null;
        }
        return Combat.combo + " Combo" + tail;
    }

    /** Each new hit makes the counter pop: up to 125% and back over 250 ms. */
    @Override
    public void draw(boolean editing) {
        float t = (System.currentTimeMillis() - Combat.lastHit) / 250f;
        if (editing || Combat.combo == 0 || t >= 1) {
            super.draw(editing);
            return;
        }
        float s = 1 + 0.25f * (float) Math.sin(Math.PI * t) * (1 - t * 0.4f);
        net.minecraft.client.renderer.GlStateManager.pushMatrix();
        net.minecraft.client.renderer.GlStateManager.translate(width() / 2f, height() / 2f, 0);
        net.minecraft.client.renderer.GlStateManager.scale(s, s, 1);
        net.minecraft.client.renderer.GlStateManager.translate(-width() / 2f, -height() / 2f, 0);
        try {
            super.draw(editing);
        } finally {
            net.minecraft.client.renderer.GlStateManager.popMatrix();
        }
    }
}
