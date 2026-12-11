package corvid;

import net.minecraft.client.renderer.GlStateManager;

/**
 * A module drawn on the HUD at a place the player picks in the HUD editor. The place is kept as a fraction of the free
 * space on each axis, so it stays in the same corner when the window or GUI scale changes.
 */
public abstract class HudModule extends Module {
    public float x, y, scale = 1;
    private final float defaultX, defaultY;

    public float defaultX() {
        return defaultX;
    }

    public float defaultY() {
        return defaultY;
    }

    protected HudModule(String id, String name, String description, boolean on, float x, float y) {
        super(id, name, description, on);
        this.category = "HUD";
        this.x = this.defaultX = x;
        this.y = this.defaultY = y;
    }

    /** Size before scaling, in GUI pixels. */
    public abstract int width();

    public abstract int height();

    /** Draws at 0, 0; `editing` draws sample values where there is nothing to show (no server, no effects). */
    public abstract void draw(boolean editing);

    /** False hides it, outside the editor. */
    public boolean visible() {
        return true;
    }

    public int left(int screenWidth) {
        return Math.round(x * Math.max(0, screenWidth - width() * scale));
    }

    public int top(int screenHeight) {
        return Math.round(y * Math.max(0, screenHeight - height() * scale));
    }

    public void moveTo(int left, int top, int screenWidth, int screenHeight) {
        float freeX = screenWidth - width() * scale, freeY = screenHeight - height() * scale;
        x = freeX <= 0 ? 0 : Math.max(0, Math.min(1, left / freeX));
        y = freeY <= 0 ? 0 : Math.max(0, Math.min(1, top / freeY));
    }

    public void render(int screenWidth, int screenHeight, boolean editing) {
        GlStateManager.pushMatrix();
        GlStateManager.translate(left(screenWidth), top(screenHeight), 0);
        GlStateManager.scale(scale, scale, 1);
        draw(editing);
        GlStateManager.popMatrix();
    }
}
