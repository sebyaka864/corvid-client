package corvid.hud;

import corvid.HudModule;
import corvid.Setting;
import net.minecraft.client.Minecraft;

/** Mouse Strokes: a dot that follows how the camera turns, with a fading trail. Read from the player's turning, not the mouse. */
public final class MouseStrokesHud extends HudModule {
    private static final int SIZE = 40, TRAIL = 12;
    private final Setting sensitivity = add(Setting.number("sens", "Sensitivity", 1, 0.2, 4, 0.1));
    private final Setting dot = add(Setting.colorArgb("dot", "Dot color", 0xFFFFFFFF));
    private final float[] trailX = new float[TRAIL], trailY = new float[TRAIL];
    private float x, y, lastYaw, lastPitch;
    private int at;
    private long stepped;

    public MouseStrokesHud() {
        super("mousestrokes", "Mouse Strokes", "A dot showing how you move the mouse", false, 0.0f, 0.55f);
    }

    @Override
    protected void styled() {
        font.showIf(() -> false);
        textColor.showIf(() -> false);
        textShadow.showIf(() -> false);
    }

    @Override
    public int width() {
        return SIZE;
    }

    @Override
    public int height() {
        return SIZE;
    }

    @Override
    public void draw(boolean editing) {
        background(SIZE, SIZE);
        Minecraft mc = Minecraft.getMinecraft();
        // By the clock, not by the frame: at a thousand frames a second the turn in one frame is too small to see.
        long now = System.nanoTime();
        if (now - stepped < 15_000_000L) {
            trail();
            return;
        }
        stepped = now;
        if (mc.thePlayer != null) {
            float yaw = mc.thePlayer.rotationYaw, pitch = mc.thePlayer.rotationPitch;
            float s = (float) sensitivity.get();
            x = Math.max(-1, Math.min(1, x * 0.8f + (yaw - lastYaw) * s * 0.05f));
            y = Math.max(-1, Math.min(1, y * 0.8f + (pitch - lastPitch) * s * 0.05f));
            lastYaw = yaw;
            lastPitch = pitch;
        }
        trailX[at] = x;
        trailY[at] = y;
        at = (at + 1) % TRAIL;
        trail();
    }

    private void trail() {
        int c = dot.color(), half = SIZE / 2 - 3;
        for (int i = 0; i < TRAIL; i++) {
            int k = (at + i) % TRAIL, alpha = (c >>> 24) * (i + 1) / (TRAIL + 1);
            int px = SIZE / 2 + Math.round(trailX[k] * half), py = SIZE / 2 + Math.round(trailY[k] * half);
            box(px - 1, py - 1, px + 1, py + 1, alpha << 24 | c & 0xFFFFFF);
        }
        int px = SIZE / 2 + Math.round(x * half), py = SIZE / 2 + Math.round(y * half);
        box(px - 2, py - 2, px + 2, py + 2, c);
    }
}
