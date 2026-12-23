package corvid;

import corvid.feature.HdFont;
import net.minecraft.client.renderer.GlStateManager;

/**
 * A module drawn on the HUD at a place the player picks in the HUD editor. The place is kept as a fraction of the free
 * space on each axis, so it stays in the same corner when the window or GUI scale changes.
 */
public abstract class HudModule extends Module {
    public float x, y, scale = 1;
    private final float defaultX, defaultY;
    public Setting textColor, font, textShadow, background, backgroundColor, rounded, border, borderColor, borderWidth;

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

    protected int backgroundDefault() {
        return 0x80000000;
    }

    private static final java.util.List<String> UNDER_COLOR = java.util.Arrays.asList("softedge", "edgesize", "blur", "blurstrength");

    /** False leaves out Soft edge shadow: a background in many pieces, whose edges would darken each other. */
    protected boolean softEdges() {
        return true;
    }

    void addStyle() {
        textColor = add(Setting.color("textcolor", "Text color", 0));
        font = add(HdFont.own());
        textShadow = add(Setting.bool("textshadow", "Text shadow", true));
        rounded = addCorners(3);
        background = add(Setting.bool("background", "Background", true));
        backgroundColor = add(Setting.colorArgb("bgcolor", "Background color", backgroundDefault()).showIf(() -> background.on()));
        if (softEdges()) {
            addSoftEdge(() -> background.on());
        }
        addBlur(() -> background.on());
        border = add(Setting.bool("border", "Background Border", false));
        borderColor = add(Setting.colorArgb("bordercolor", "Border color", borderDefault()).showIf(() -> border.on()));
        background.swatch(backgroundColor);
        border.swatch(borderColor);
        borderWidth = add(Setting.number("borderwidth", "Border width", 1, 1, 10, 1).showIf(() -> border.on()));
        String[] layout = layout();
        if (layout != null) {
            java.util.List<Setting> kept = new java.util.ArrayList<Setting>();
            for (String id : layout) {
                for (Setting s : settings) {
                    if (s.id.equals(id) || id.equals("bgcolor") && UNDER_COLOR.contains(s.id) || id.equals("textcolor") && s == font) {
                        kept.add(s);
                    }
                }
            }
            // A setting the layout does not name (Text shadow) still belongs in the menu, after the rest.
            for (Setting s : settings) {
                if (!kept.contains(s)) {
                    kept.add(s);
                }
            }
            settings.clear();
            settings.addAll(kept);
        }
        styled();
    }

    /** After the look's settings are added: a module renames, links or hides them here. */
    protected void styled() {
    }

    /** False leaves out the Size row its settings get: the module has its own size setting. */
    public boolean sizeRow() {
        return true;
    }

    protected int borderDefault() {
        return 0xFFE8303A;
    }

    /** Before 0.11 the look had an opacity apart from the background colour. */
    @Override
    protected void migrate(com.google.gson.JsonObject settings) {
        foldAlpha(settings, "bgopacity", "bgcolor");
        cornersToSwitch(settings);
    }

    /** The ids of the settings this module shows, in their order; null keeps them all, its own first, then the look. */
    protected String[] layout() {
        return null;
    }

    /** How much bigger than its own size it is drawn: the editor's scale, times a module's own size setting. */
    public float size() {
        return scale * sizeFactor();
    }

    protected float sizeFactor() {
        return 1;
    }

    /** True when something is drawn behind the content (a background or a border), so it needs room around it. */
    public boolean hasBackground() {
        return background.on() || border.on();
    }

    public int textColor() {
        return textColor.color();
    }

    public int backgroundArgb() {
        return backgroundColor.color();
    }

    public void background(int w, int h) {
        if (background.on()) {
            float r = roundness();
            blur(0, 0, w, h, r, r, edge(), true);
            Render.softEdge(0, 0, w, h, r, r, edge(), backgroundArgb());
        }
        box(0, 0, w, h, background.on() ? backgroundArgb() : 0);
    }

    public void box(int x1, int y1, int x2, int y2, int argb) {
        float r = Math.min(roundness(), Math.min(x2 - x1, y2 - y1) / 2f);
        if (argb >>> 24 == 0) {
        } else if (r > 0) {
            Render.roundRect(x1, y1, x2, y2, r, argb);
        } else {
            net.minecraft.client.gui.Gui.drawRect(x1, y1, x2, y2, argb);
        }
        if (border.on()) {
            float t = (float) (borderWidth.get() / (new net.minecraft.client.gui.ScaledResolution(mc).getScaleFactor() * size()));
            int c = borderColor.color();
            if (r > 0) {
                Render.roundOutline(x1, y1, x2, y2, r, 0, t, c);
            } else {
                Render.roundRect(x1 - t, y1 - t, x2 + t, y1, 0, c);
                Render.roundRect(x1 - t, y2, x2 + t, y2 + t, 0, c);
                Render.roundRect(x1 - t, y1, x1, y2, 0, c);
                Render.roundRect(x2, y1, x2 + t, y2, 0, c);
            }
        }
    }

    public void text(String text, float x, float y, int color) {
        mc.fontRendererObj.drawString(text, x, y, color, textShadow.on());
    }

    /** The width in the module's own font. */
    public int fontedWidth() {
        int was = HdFont.use(settingsModule() instanceof HudModule ? ((HudModule) settingsModule()).font : font);
        try {
            return width();
        } finally {
            HdFont.back(was);
        }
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

    public void switchOff() {
        setEnabled(false);
    }

    public Module settingsModule() {
        return this;
    }

    /** False hides it, outside the editor. */
    public boolean visible() {
        return true;
    }

    public int left(int screenWidth) {
        return Math.round(x * Math.max(0, screenWidth - fontedWidth() * size()));
    }

    public int top(int screenHeight) {
        return Math.round(y * Math.max(0, screenHeight - height() * size()));
    }

    public void moveTo(int left, int top, int screenWidth, int screenHeight) {
        float freeX = screenWidth - fontedWidth() * size(), freeY = screenHeight - height() * size();
        x = freeX <= 0 ? 0 : Math.max(0, Math.min(1, left / freeX));
        y = freeY <= 0 ? 0 : Math.max(0, Math.min(1, top / freeY));
    }

    public void render(int screenWidth, int screenHeight, boolean editing) {
        GlStateManager.pushMatrix();
        GlStateManager.translate(left(screenWidth), top(screenHeight), 0);
        GlStateManager.scale(size(), size(), 1);
        int was = HdFont.use(settingsModule() instanceof HudModule ? ((HudModule) settingsModule()).font : font);
        try {
            draw(editing);
        } finally {
            HdFont.back(was);
        }
        GlStateManager.popMatrix();
    }
}
