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
    public Setting textColor, textShadow, background, backgroundColor, opacity, radius, border, borderColor, borderWidth;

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
        border = add(Setting.bool("border", "Border", false).showIf(() -> background.on()));
        borderColor = add(Setting.colorArgb("bordercolor", "Border colour", 0xFFE8303A).showIf(() -> background.on() && border.on()));
        borderWidth = add(Setting.number("borderwidth", "Border width", 1, 1, 10, 1).showIf(() -> background.on() && border.on()));
    }

    /** How much bigger than its own size it is drawn: the editor's scale, times a module's own size setting. */
    public float size() {
        return scale * sizeFactor();
    }

    protected float sizeFactor() {
        return 1;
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
        if (border.on() && r > 0) {
            Render.roundOutline(x1, y1, x2, y2, r, (float) borderWidth.get(), borderColor.color());
        } else if (border.on()) {
            for (int i = 0; i < borderWidth.get(); i++) {
                Render.outline(x1 - i, y1 - i, x2 + i, y2 + i, borderColor.color(), false);
            }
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

    /** False keeps it out of the HUD editor (a part shown only in some layouts). */
    public boolean inEditor() {
        return true;
    }

    /** The HUD editor's switch-off button. */
    public void switchOff() {
        setEnabled(false);
    }

    /** The module whose settings its settings button opens. */
    public Module settingsModule() {
        return this;
    }

    /** False hides it, outside the editor. */
    public boolean visible() {
        return true;
    }

    public int left(int screenWidth) {
        return Math.round(x * Math.max(0, screenWidth - width() * size()));
    }

    public int top(int screenHeight) {
        return Math.round(y * Math.max(0, screenHeight - height() * size()));
    }

    public void moveTo(int left, int top, int screenWidth, int screenHeight) {
        float freeX = screenWidth - width() * size(), freeY = screenHeight - height() * size();
        x = freeX <= 0 ? 0 : Math.max(0, Math.min(1, left / freeX));
        y = freeY <= 0 ? 0 : Math.max(0, Math.min(1, top / freeY));
    }

    public void render(int screenWidth, int screenHeight, boolean editing) {
        GlStateManager.pushMatrix();
        GlStateManager.translate(left(screenWidth), top(screenHeight), 0);
        GlStateManager.scale(size(), size(), 1);
        draw(editing);
        GlStateManager.popMatrix();
    }
}
