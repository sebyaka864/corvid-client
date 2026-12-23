package corvid.gui;

import java.util.Map;
import java.util.WeakHashMap;

import corvid.Modules;
import corvid.Render;
import corvid.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;

public final class Draw {
    static final int CARD = 0x2CFFFFFF, CARD_HOVER = 0x40FFFFFF, OFF = 0xFF4A4A52, TEXT = 0xFFFFFFFF, WEAK = 0xFF9A9AA4;

    private Draw() {
    }

    static int accent() {
        return Modules.theme.accent();
    }

    static void rect(int x1, int y1, int x2, int y2, int color) {
        Render.rect(x1, y1, x2, y2, color);
    }

    static void outline(int x1, int y1, int x2, int y2, int color) {
        Render.outline(x1, y1, x2, y2, color, false);
    }

    static void text(String s, int x, int y, int color) {
        Minecraft.getMinecraft().fontRendererObj.drawStringWithShadow(s, x, y, color);
    }

    static void centered(String s, int cx, int y, int color) {
        text(s, cx - width(s) / 2, y, color);
    }

    static int width(String s) {
        return Minecraft.getMinecraft().fontRendererObj.getStringWidth(s);
    }

    static void small(String s, int x, int y, int color) {
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, 0);
        GlStateManager.scale(0.75f, 0.75f, 1);
        Minecraft.getMinecraft().fontRendererObj.drawString(s, 0, 0, color);
        GlStateManager.popMatrix();
    }

    private static final Map<Object, Motion> MOTION = new WeakHashMap<>();
    private static final Map<Object, Motion> NAMED = new java.util.HashMap<>();

    private static final class Motion {
        float value;
        long time;
    }

    /**
     * 0 to 1, following `on` smoothly for whatever `key` stands for (a module, a setting, a card): toggles slide and
     * hovers fade instead of jumping. Off when the theme's menu animations are.
     */
    public static float motion(Object key, boolean on) {
        return glide(key, on ? 1 : 0, 0.01f);
    }

    /** Any value following `target` smoothly for `key` (a highlight's place, a slider's fill); `snap` is how close counts as there. */
    public static float glide(Object key, float target, float snap) {
        return glide(key, target, snap, 1);
    }

    /** As glide, `speed` times as quick. */
    public static float glide(Object key, float target, float snap, float speed) {
        if (key == null || !Modules.theme.menuAnimations.on()) {
            return target;
        }
        long now = System.currentTimeMillis();
        // Names made while drawing are new strings each frame: kept by their text, not weakly by the object.
        Map<Object, Motion> map = key instanceof String ? NAMED : MOTION;
        Motion m = map.get(key);
        if (m == null) {
            m = new Motion();
            m.value = target;
            m.time = now;
            map.put(key, m);
            return target;
        }
        float dt = Math.max(0, Math.min(100, now - m.time)) / 1000f * (float) Modules.theme.menuSpeed.get();
        m.time = now;
        m.value += (target - m.value) * (1 - (float) Math.exp(-dt * 16 * speed));
        if (Math.abs(target - m.value) < snap) {
            m.value = target;
        }
        return m.value;
    }

    /**
     * A highlight moving like a drop of liquid from one place to another: its front runs ahead and its back follows,
     * so it stretches on the way and draws together when it lands. Returns its start, its end and how much to thin it
     * across (0 at rest).
     */
    public static float[] droplet(String key, float start, float length) {
        Motion back = NAMED.get(key + "-a");
        boolean forward = back == null || start >= back.value;
        float a = glide(key + "-a", start, 0.5f, forward ? 0.65f : 1.7f);
        float b = glide(key + "-b", start + length, 0.5f, forward ? 1.7f : 0.65f);
        float squeeze = Math.min(3, Math.max(0, (b - a - length) / length * 8));
        return new float[] {a, b, squeeze};
    }

    /** A selected item's highlight: the accent. */
    public static void highlight(float x1, float y1, float x2, float y2) {
        int accent = accent();
        if (Modules.theme.cleanAccent(x1, y1, x2, y2, 0)) {
            return;
        }
        Render.box(Math.round(x1), Math.round(y1), Math.round(x2), Math.round(y2), accent, Render.mix(accent, 0xFF000000, 0.25f), true);
    }

    /** An on/off pill in the accent colour; with a key, its knob slides and its colour fades. */
    static void toggle(int x, int y, boolean on) {
        toggle(null, x, y, on);
    }

    static void toggle(Object key, int x, int y, boolean on) {
        float t = motion(key, on);
        if (Modules.theme.cleanToggle(x, y, t)) {
            mark(x + 5 + 10 * t, y + 5, on);
            return;
        }
        int accent = accent();
        if (t > 0 && Modules.theme.enabled() && Modules.theme.glow.on()) {
            Render.glow(x, y, x + 20, y + 10, accent, 2, 0.35f * t * Modules.theme.pulse());
        }
        int top = Render.mix(OFF, accent, t), bottom = Render.mix(0xFF3A3A40, Render.mix(accent, 0xFF000000, 0.3f), t);
        Render.box(x, y, x + 20, y + 10, top, bottom, true);
        float knob = x + 1 + 10 * t, grow = 1.5f * (float) Math.sin(Math.PI * t);
        Render.roundRect(knob - grow / 2, y + 1, knob + 8 + grow / 2, y + 9, 3, 0xFFF4F4F8);
        mark(knob + 4, y + 5, on);
    }

    /** The check or the cross on a switch's knob. */
    private static void mark(float cx, float cy, boolean on) {
        int c = on ? Render.mix(accent(), 0xFF000000, 0.25f) : 0xFF50505A;
        if (on) {
            Render.line(cx - 2, cy, cx - 0.5f, cy + 1.75f, c);
            Render.line(cx - 0.5f, cy + 1.75f, cx + 2.25f, cy - 1.75f, c);
        } else {
            Render.line(cx - 1.5f, cy - 1.5f, cx + 1.5f, cy + 1.5f, c);
            Render.line(cx - 1.5f, cy + 1.5f, cx + 1.5f, cy - 1.5f, c);
        }
    }

    /** How wide a choice() is. */
    static final int CHOICE = 110;

    /** A choice's value between two arrows, over a bar with a part for each value. */
    static void choice(Setting s, int x, int y, int all) {
        text("‹", x, y + 3, TEXT);
        text("›", x + all - 4, y + 3, TEXT);
        String value = s.display();
        int wide = Math.min(all - 20, width(value));
        fitted(value, x + (all - wide) / 2, y + 2, wide, TEXT);
        int n = s.choices.length, seg = (all - 20) / Math.max(1, n);
        for (int i = 0; i < n; i++) {
            int sx = x + 10 + i * seg;
            rect(sx + 1, y + 13, sx + seg - 1, y + 14, 0xFF4A4A52);
        }
        int at = x + 10 + Math.round(glide(System.identityHashCode(s) + "-choice", s.index() * seg, 0.5f));
        rect(at + 1, y + 13, at + seg - 1, y + 14, accent());
    }

    /** Heights of a page's rows: a switch or a colour, a slider under its name, a heading, and anything with a box. */
    static final int ROW = 16, SLIDER = 26, HEADING = 18, BOXED = 20;

    static int rowH(Setting s) {
        return s.kind == Setting.Kind.NUMBER ? SLIDER : s.kind == Setting.Kind.BOOLEAN || s.kind == Setting.Kind.COLOR ? ROW : BOXED;
    }

    /** A section's heading: an arrow that turns as the section folds, and its name. */
    static void heading(String key, String name, boolean open, int x, int y) {
        double a = Math.PI / 2 * motion(key + "-open", open);
        float cx = x + 8, cy = y + 10, c = (float) Math.cos(a) * 3, s = (float) Math.sin(a) * 3, px = cx + c * 0.6f, py = cy + s * 0.6f;
        int accent = accent();
        Render.line(px - c - s, py - s + c, px, py, accent);
        Render.line(px - c + s, py - s - c, px, py, accent);
        text(name, x + 16, y + 6, WEAK);
    }

    /** A slider's thin track, filled up to `f`, with a round knob; cy is its middle. */
    static void bar(float x, float cy, float w, float f) {
        float at = x + 4 + (w - 8) * Math.max(0, Math.min(1, f));
        Render.smoothBox(x, cy - 2, x + w, cy + 2, 2, 0x60000000, 0x40FFFFFF, 1);
        Render.smoothBox(x, cy - 2, at, cy + 2, 2, accent(), 0, 0);
        Render.smoothBox(at - 4, cy - 4, at + 4, cy + 4, 4, 0xFFFFFFFF, 0, 0);
    }

    /** Left edge and width of a slider's bar in a row at x, w wide; `inline` puts it beside the name. */
    private static int[] barAt(Setting s, int x, int w, boolean inline) {
        int from = inline ? x + 12 + width(s.name) : x + 4;
        return new int[] {from, x + w - (inline ? 32 : 8) - from};
    }

    /** A number's name and value over its slider, or all in one line. */
    static void slider(Setting s, String label, int x, int y, int w, boolean inline) {
        text(label, x + 4, y + (inline ? 4 : 2), TEXT);
        String v = s.display();
        text(v, x + w - 6 - width(v), y + (inline ? 4 : 2), WEAK);
        float f = glide(System.identityHashCode(s) + "-fill", (float) ((s.get() - s.min) / (s.max - s.min)), 0.002f);
        int[] at = barAt(s, x, w, inline);
        bar(at[0], y + (inline ? 8 : 18), at[1], f);
    }

    /** Where a slider() pressed or dragged at mouseX puts its value. */
    static void slide(Setting s, int x, int w, int mouseX, boolean inline) {
        int[] at = barAt(s, x, w, inline);
        s.set(s.min + Math.max(0, Math.min(1, (mouseX - at[0] - 4) / (at[1] - 8.0))) * (s.max - s.min));
    }

    /** The box a key shows in, at the right end of its row. */
    static void key(String name, int right, int y, boolean waiting) {
        String k = waiting ? "> press a key <" : name;
        int w = Math.max(70, width(k) + 12), x = right - w;
        if (!Modules.theme.clean(x, y + 1, x + w, y + 16, 0, waiting ? accent() : 0)) {
            Render.box(x, y + 1, x + w, y + 16, 0x50000000, 0x50000000, true);
            Render.outline(x, y + 1, x + w, y + 16, waiting ? accent() : 0x50FFFFFF, true);
        }
        centered(k, x + w / 2, y + 5, TEXT);
    }

    static final int SWATCH = 22;

    /** A colour's swatch in a ROW, ending at `right`. */
    static void swatch(Setting s, int right, int y, boolean lit) {
        rect(right - SWATCH, y + 3, right, y + 13, s.color());
        outline(right - SWATCH - 1, y + 2, right + 1, y + 14, lit ? accent() : 0x90FFFFFF);
    }

    /** A setting's name with every word in capitals, but the little ones and what is in brackets. */
    static String title(String name) {
        StringBuilder out = new StringBuilder(name);
        for (int i = 1; i < out.length() && out.charAt(i) != '('; i++) {
            if (out.charAt(i - 1) == ' ' && !name.substring(i).matches("(a|an|and|as|at|by|for|from|in|of|on|or|the|to|when|with)( .*|)")) {
                out.setCharAt(i, Character.toUpperCase(out.charAt(i)));
            }
        }
        return out.toString();
    }

    /** Text no wider than `width`: drawn smaller when it would not fit, so a long label stays whole. */
    static void fitted(String s, int x, int y, int width, int color) {
        int w = width(s);
        if (w <= width) {
            text(s, x, y, color);
            return;
        }
        float k = width / (float) w;
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y + 4 * (1 - k), 0);
        GlStateManager.scale(k, k, 1);
        text(s, 0, 0, color);
        GlStateManager.popMatrix();
    }

    private static Object tipKey;
    private static long tipSince;
    /** Self-test: what the last bubble drawn was for. */
    public static Object tipDrawn;

    /**
     * A bubble by the mouse once it rests on `key` (null: nothing hovered): `title` (a name the row cuts short) and, under
     * it, what the setting does. Kept left of `right`.
     */
    static void tip(Object key, String title, String about, int mouseX, int mouseY, int right) {
        if (key != tipKey) {
            tipKey = key;
            tipSince = System.currentTimeMillis();
        }
        if (key == null || title == null && about == null) {
            return;
        }
        float in = ease(tipSince + 350, 180);
        if (in < 0.02f) {
            return;
        }
        java.util.List<String> lines = new java.util.ArrayList<>();
        int max = 200;
        if (title != null) {
            lines.addAll(wrap(title, max));
        }
        int firstAbout = lines.size();
        if (about != null) {
            lines.addAll(wrap(about, max));
        }
        int w = 0;
        for (String l : lines) {
            w = Math.max(w, width(l));
        }
        int h = lines.size() * 10 - 2;
        int x = Math.max(4, Math.min(mouseX + 10, right - w - 8)), y = mouseY + 12 + Math.round((1 - in) * 3);
        tipDrawn = key;
        GlStateManager.pushMatrix();
        GlStateManager.translate(0, 0, 300);
        Render.box(x - 4, y - 4, x + w + 4, y + h + 4, Render.alpha(0xF0101014, in), Render.alpha(0xF0101014, in), true);
        Render.outline(x - 4, y - 4, x + w + 4, y + h + 4, Render.alpha(accent(), 0.6f * in), true);
        GlStateManager.enableBlend();
        int alpha = Math.max(5, Math.round(in * 255));
        for (int i = 0; i < lines.size(); i++) {
            text(lines.get(i), x, y + i * 10, Render.withAlpha(i < firstAbout ? TEXT : WEAK, alpha));
        }
        GlStateManager.popMatrix();
    }

    private static java.util.List<String> wrap(String s, int max) {
        java.util.List<String> out = new java.util.ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : s.split(" ")) {
            if (line.length() > 0 && width(line + " " + word) > max) {
                out.add(line.toString());
                line.setLength(0);
            }
            line.append(line.length() > 0 ? " " : "").append(word);
        }
        out.add(line.toString());
        return out;
    }

    static String fit(String s, int width) {
        if (width(s) <= width) {
            return s;
        }
        while (s.length() > 1 && width(s + "...") > width) {
            s = s.substring(0, s.length() - 1);
        }
        return s + "...";
    }

    /** 0 to 1 over `ms` since `start`, easing out. */
    public static float ease(long start, float ms) {
        if (!Modules.theme.menuAnimations.on()) {
            return 1;
        }
        ms /= (float) Modules.theme.menuSpeed.get();
        float t = Math.min(1, (System.currentTimeMillis() - start) / ms);
        return apple(t);
    }

    /**
     * Apple's curve, cubic-bezier(0.32, 0.72, 0, 1) as iOS moves its sheets: quick to start, long soft landing. `t` is
     * time from 0 to 1; the curve's x is solved for it by Newton's method, then its y returned.
     */
    public static float apple(float t) {
        if (t <= 0) {
            return 0;
        }
        if (t >= 1) {
            return 1;
        }
        float u = t;
        for (int i = 0; i < 6; i++) {
            float x = bezier(u, 0.32f, 0) - t, dx = slope(u, 0.32f, 0);
            if (Math.abs(x) < 1e-4f || dx == 0) {
                break;
            }
            u = Math.max(0, Math.min(1, u - x / dx));
        }
        return bezier(u, 0.72f, 1);
    }

    private static float bezier(float u, float p1, float p2) {
        float v = 1 - u;
        return 3 * v * v * u * p1 + 3 * v * u * u * p2 + u * u * u;
    }

    private static float slope(float u, float p1, float p2) {
        float v = 1 - u;
        return 3 * v * v * p1 + 6 * v * u * (p2 - p1) + 3 * u * u * (1 - p2);
    }
}
