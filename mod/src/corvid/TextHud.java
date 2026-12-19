package corvid;

import java.util.ArrayList;
import java.util.List;

public abstract class TextHud extends HudModule {
    protected final Setting brackets = add(Setting.bool("brackets", "Brackets [ ]", false));
    protected final Setting bracketColor = add(Setting.color("bracketcolor", "Bracket color", bracketDefault()).showIf(() -> brackets.on()));
    protected final Setting textSize = add(Setting.number("textsize", "Text size", 1, 0.2, 1.5, textStep()));

    protected int bracketDefault() {
        return 9;
    }

    protected double textStep() {
        return 0.05;
    }

    /** True: Text size changes only the text, the background around it keeps its padding. */
    protected boolean sizesTextOnly() {
        return false;
    }

    protected TextHud(String id, String name, String description, boolean on, float x, float y) {
        super(id, name, description, on, x, y);
    }

    /** The line, or null for nothing to show; `editing` asks for a sample instead of null. */
    protected abstract String text(boolean editing);

    /** The line in parts, each with its colour; by default the whole line in the text colour. */
    protected List<Part> parts(boolean editing) {
        String text = text(editing);
        List<Part> parts = new ArrayList<Part>();
        if (text != null) {
            parts.add(new Part(text, textColor()));
        }
        return parts;
    }

    protected static final class Part {
        public final String text;
        public final int color;

        public Part(String text, int color) {
            this.text = text;
            this.color = color;
        }
    }

    protected List<Part> shown(boolean editing) {
        List<Part> parts = parts(editing);
        if (parts.isEmpty()) {
            return null;
        }
        if (brackets.on()) {
            parts.add(0, new Part("[", bracketColor.color()));
            parts.add(new Part("]", bracketColor.color()));
        }
        return parts;
    }

    @Override
    protected float sizeFactor() {
        return sizesTextOnly() ? 1 : (float) textSize.get();
    }

    private float textScale() {
        return sizesTextOnly() ? (float) textSize.get() : 1;
    }

    @Override
    public boolean visible() {
        return text(false) != null;
    }

    private int textWidth(List<Part> parts) {
        int w = 0;
        for (Part p : parts) {
            w += mc.fontRendererObj.getStringWidth(p.text);
        }
        return w;
    }

    @Override
    public int width() {
        List<Part> parts = shown(true);
        return (parts == null ? 40 : textWidth(parts)) + (hasBackground() ? 8 : 0);
    }

    @Override
    public int height() {
        return hasBackground() ? 16 : 9;
    }

    @Override
    public void draw(boolean editing) {
        List<Part> parts = shown(editing);
        if (parts == null) {
            return;
        }
        if (hasBackground()) {
            background(width(), height());
        }
        // The text grows or shrinks about the middle of the box; the box keeps the size set in the HUD editor.
        float k = textScale();
        net.minecraft.client.renderer.GlStateManager.pushMatrix();
        net.minecraft.client.renderer.GlStateManager.translate(width() / 2f, height() / 2f, 0);
        net.minecraft.client.renderer.GlStateManager.scale(k, k, 1);
        float x = -textWidth(parts) / 2f;
        for (Part p : parts) {
            text(p.text, x, -4, p.color);
            x += mc.fontRendererObj.getStringWidth(p.text);
        }
        net.minecraft.client.renderer.GlStateManager.popMatrix();
    }
}
