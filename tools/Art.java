import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Random;
import javax.imageio.ImageIO;

/** Draws the launcher's background art: a blood moon over layered ridges. `java tools/Art.java out.png [width height]`. */
public class Art {
    static final Random RANDOM = new Random(189);
    static final double[] NOISE = new double[4096];

    static double noise(double x) {
        int i = (int) Math.floor(x);
        double f = x - i, t = f * f * (3 - 2 * f);
        return NOISE[i & 4095] * (1 - t) + NOISE[(i + 1) & 4095] * t;
    }

    static double ridge(double x, double seed) {
        double sum = 0, amp = 1, freq = 1;
        for (int o = 0; o < 6; o++) {
            sum += amp * noise(x * freq + seed * 97 + o * 31);
            amp *= 0.5;
            freq *= 2.1;
        }
        return sum;
    }

    public static void main(String[] args) throws Exception {
        for (int i = 0; i < NOISE.length; i++) NOISE[i] = RANDOM.nextDouble();
        int w = args.length > 2 ? Integer.parseInt(args[1]) : 1920, h = args.length > 2 ? Integer.parseInt(args[2]) : 1080;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);

        g.setPaint(new LinearGradientPaint(0, 0, 0, h * 0.75f, new float[]{0f, 0.55f, 1f},
                new Color[]{new Color(10, 6, 12), new Color(46, 10, 20), new Color(120, 22, 32)}));
        g.fillRect(0, 0, w, h);

        float mx = w * 0.82f, my = h * 0.30f, mr = h * 0.12f;
        g.setPaint(new RadialGradientPaint(mx, my, mr * 5, new float[]{0f, 0.25f, 1f},
                new Color[]{new Color(255, 70, 60, 120), new Color(200, 30, 40, 50), new Color(0, 0, 0, 0)}));
        g.fillRect(0, 0, w, h);

        for (int i = 0; i < w * h / 2500; i++) {
            float x = RANDOM.nextFloat() * w, y = RANDOM.nextFloat() * h * 0.62f;
            float s = RANDOM.nextFloat() < 0.08f ? 2.4f : 1.2f + RANDOM.nextFloat();
            double fade = Math.max(0, 1 - Math.hypot(x - mx, y - my) / (mr * 2.2));
            int a = (int) ((60 + RANDOM.nextInt(160)) * (1 - fade));
            g.setColor(new Color(255, 225, 225, Math.max(0, a)));
            g.fill(new Ellipse2D.Float(x, y, s, s));
        }

        g.setPaint(new RadialGradientPaint(mx - mr * 0.3f, my - mr * 0.3f, mr * 1.3f, new float[]{0f, 0.7f, 1f},
                new Color[]{new Color(255, 120, 100), new Color(215, 45, 45), new Color(150, 20, 30)}));
        g.fill(new Ellipse2D.Float(mx - mr, my - mr, mr * 2, mr * 2));
        Shape moon = new Ellipse2D.Float(mx - mr, my - mr, mr * 2, mr * 2);
        g.setClip(moon);
        for (int i = 0; i < 26; i++) {
            float cr = mr * (0.03f + RANDOM.nextFloat() * 0.12f);
            float cx = mx + (RANDOM.nextFloat() * 2 - 1) * mr, cy = my + (RANDOM.nextFloat() * 2 - 1) * mr;
            g.setColor(new Color(120, 18, 28, 25 + RANDOM.nextInt(35)));
            g.fill(new Ellipse2D.Float(cx - cr, cy - cr, cr * 2, cr * 2));
        }
        g.setClip(null);

        Color[] layers = {new Color(70, 14, 24), new Color(42, 9, 16), new Color(22, 6, 10), new Color(9, 4, 6)};
        double[] base = {0.60, 0.68, 0.77, 0.88}, height = {0.16, 0.24, 0.30, 0.26}, scale = {2.5, 3.5, 4.5, 6};
        for (int l = 0; l < layers.length; l++) {
            Path2D.Double path = new Path2D.Double();
            path.moveTo(0, h);
            for (int x = 0; x <= w; x += 2) {
                double r = ridge(x / (double) w * scale[l], l + 1) / 1.9;
                path.lineTo(x, h * (base[l] - height[l] * Math.max(0, Math.min(1, (r - 0.25) * 1.5))));
            }
            path.lineTo(w, h);
            path.closePath();
            g.setColor(layers[l]);
            g.fill(path);
            float fogTop = (float) (h * (base[l] - height[l] * 0.2));
            g.setPaint(new LinearGradientPaint(0, fogTop, 0, fogTop + h * 0.08f, new float[]{0f, 1f},
                    new Color[]{new Color(190, 40, 50, l == 3 ? 0 : 38), new Color(190, 40, 50, 0)}));
            g.fill(path);
        }

        for (int i = 0; i < 5; i++) {
            float bx = w * (0.58f + RANDOM.nextFloat() * 0.16f), by = h * (0.22f + RANDOM.nextFloat() * 0.14f);
            float s = h * (0.008f + RANDOM.nextFloat() * 0.008f);
            Path2D.Float bird = new Path2D.Float();
            bird.moveTo(bx - s * 2, by - s * 0.4f);
            bird.quadTo(bx - s, by - s, bx, by);
            bird.quadTo(bx + s, by - s, bx + s * 2, by - s * 0.4f);
            bird.quadTo(bx + s, by - s * 0.5f, bx, by + s * 0.35f);
            bird.quadTo(bx - s, by - s * 0.5f, bx - s * 2, by - s * 0.4f);
            g.setColor(new Color(12, 4, 8));
            g.fill(bird);
        }

        g.setPaint(new RadialGradientPaint(w / 2f, h / 2f, w * 0.75f, new float[]{0.55f, 1f},
                new Color[]{new Color(0, 0, 0, 0), new Color(0, 0, 0, 150)}));
        g.fillRect(0, 0, w, h);
        g.dispose();
        ImageIO.write(img, "png", new File(args[0]));
    }
}
