package corvid;

import net.minecraft.client.renderer.GlStateManager;

/**
 * A module drawn on the HUD at a place the player picks in the HUD editor. The place is kept as a fraction of the free
 * space on each axis, so it stays in the same corner when the window or GUI scale changes.
 */
public abstract class HudModule extends Module {
    public float x, y, scale = 1;
    private final float defaultX, defaultY;
    /** Each HUD module's own look, added after its other settings (see {@link #addStyle}). */
    public Setting textColor, textShadow, background, backgroundColor, opacity, radius, border;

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

    void addStyle() {
        textColor = add(Setting.color("textcolor", "Text colour", 0));
        textShadow = add(Setting.bool("textshadow", "Text shadow", true));
        background = add(Setting.bool("background", "Background", true));
        backgroundColor = add(Setting.color("bgcolor", "Background colour", 10).showIf(() -> background.on()));
        opacity = add(Setting.number("bgopacity", "Background opacity (%)", 40, 0, 100, 5).showIf(() -> background.on()));
        radius = add(Setting.number("radius", "Corner radius", 3, 0, 8, 1).showIf(() -> background.on()));
        border = add(Setting.bool("border", "Accent border", false).showIf(() -> background.on()));
    }

    public boolean hasBackground() {
        return background.on();
    }

    public int textColor() {
        return textColor.color();
    }

    public int backgroundArgb() {
        return (int) Math.round(opacity.get() * 2.55) << 24 | backgroundColor.color() & 0xFFFFFF;
    }

    /** This module's background over 0, 0 to w, h, when it has one. */
    public void background(int w, int h) {
        if (background.on()) {
            box(0, 0, w, h, backgroundArgb());
        }
    }

    /** A box in this module's corner radius, with its border if it has one. */
    public void box(int x1, int y1, int x2, int y2, int argb) {
        float r = (float) radius.get();
        if (r > 0) {
            Render.roundRect(x1, y1, x2, y2, r, argb);
        } else {
            net.minecraft.client.gui.Gui.drawRect(x1, y1, x2, y2, argb);
        }
        if (border.on()) {
            Render.outline(x1, y1, x2, y2, Modules.theme.accent(), r > 0);
        }
    }

    public void text(String text, float x, float y, int color) {
        mc.fontRendererObj.drawString(text, x, y, color, textShadow.on());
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
