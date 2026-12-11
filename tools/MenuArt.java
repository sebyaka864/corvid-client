import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Arc2D;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;

import javax.imageio.ImageIO;

/**
 * Draws the client's menu art into mod/resources/assets/corvid/textures/gui: the six panorama faces (a night sky with
 * a red moon over dark mountains), the logo in the layout of Minecraft's title texture, the menu background and the
 * list tile. Everything is computed, so it can be changed here and drawn again:
 * java tools/MenuArt.java mod/resources/assets/corvid/textures/gui
 */
public class MenuArt {
    static final int FACE = 512;
    static final double[] MOON = norm(new double[] {0.55, 0.30, 0.78});

    public static void main(String[] args) throws IOException {
        File out = new File(args.length > 0 ? args[0] : "mod/resources/assets/corvid/textures/gui");
        out.mkdirs();
        for (int face = 0; face < 6; face++) {
            BufferedImage image = new BufferedImage(FACE, FACE, BufferedImage.TYPE_INT_RGB);
            for (int y = 0; y < FACE; y++) {
                for (int x = 0; x < FACE; x++) {
                    double u = 2 * (x + 0.5) / FACE - 1, v = 1 - 2 * (y + 0.5) / FACE;
                    image.setRGB(x, y, sky(norm(direction(face, u, v))));
                }
            }
            ImageIO.write(image, "png", new File(out, "panorama_" + face + ".png"));
        }
        ImageIO.write(background(), "png", new File(out, "background.png"));
        ImageIO.write(tile(), "png", new File(out, "tile.png"));
        ImageIO.write(logo(), "png", new File(out, "logo.png"));
    }

    /** Faces as Minecraft draws them: 0 ahead, 1 right, 2 behind, 3 left, 4 up, 5 down. */
    static double[] direction(int face, double u, double v) {
        if (face < 4) {
            double a = Math.toRadians(face * 90);
            double[] f = {Math.sin(a), 0, Math.cos(a)}, r = {Math.cos(a), 0, -Math.sin(a)};
            return new double[] {f[0] + u * r[0], v, f[2] + u * r[2]};
        }
        return face == 4 ? new double[] {u, 1, -v} : new double[] {u, -1, v};
    }

    static double[] norm(double[] d) {
        double l = Math.sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2]);
        return new double[] {d[0] / l, d[1] / l, d[2] / l};
    }

    static int sky(double[] d) {
        double elevation = Math.asin(d[1]), azimuth = Math.atan2(d[0], d[2]);
        double h = Math.max(0, elevation);
        double r = mix(58, 6, Math.pow(h / (Math.PI / 2), 0.35));
        double g = mix(10, 6, Math.pow(h / (Math.PI / 2), 0.35));
        double b = mix(18, 12, Math.pow(h / (Math.PI / 2), 0.35));
        double band = noise(d[0] * 2.2 + 3, d[1] * 2.2, d[2] * 2.2) * Math.exp(-Math.pow((d[1] - 0.35 + 0.25 * d[0]) / 0.22, 2));
        r += 70 * band;
        g += 8 * band;
        b += 30 * band;
        long cell = hash((int) Math.floor(d[0] * 260), (int) Math.floor(d[1] * 260), (int) Math.floor(d[2] * 260));
        if (elevation > 0.04 && (cell & 1023) < 3) {
            double s = 120 + (cell >>> 12 & 127);
            r += s;
            g += s;
            b += s;
        }
        double moon = Math.acos(Math.min(1, d[0] * MOON[0] + d[1] * MOON[1] + d[2] * MOON[2]));
        if (moon < 0.11) {
            double crater = noise(d[0] * 30, d[1] * 30, d[2] * 30);
            r = 215 - 40 * crater;
            g = 52 - 15 * crater;
            b = 58 - 15 * crater;
        } else {
            double glow = Math.exp(-(moon - 0.11) / 0.12);
            r += 120 * glow;
            g += 20 * glow;
            b += 26 * glow;
        }
        double ridge = 0.03 + 0.12 * fbm(azimuth * 2.5, 1.7) + 0.05 * fbm(azimuth * 9, 4.2);
        double near = -0.02 + 0.07 * fbm(azimuth * 4 + 10, 8.1) + 0.03 * fbm(azimuth * 16, 2.3);
        if (elevation < near) {
            return rgb(4, 3, 5);
        }
        if (elevation < ridge) {
            double rim = Math.max(0, 1 - (ridge - elevation) / 0.006);
            return rgb(14 + 60 * rim, 6 + 8 * rim, 9 + 10 * rim);
        }
        double haze = Math.exp(-(elevation - ridge) / 0.05);
        return rgb(r + 50 * haze, g + 6 * haze, b + 10 * haze);
    }

    /** Smooth 1D noise around the circle (periodic in azimuth), 0..1. */
    static double fbm(double x, double seed) {
        double sum = 0, amp = 0.5, scale = 1;
        for (int i = 0; i < 4; i++) {
            sum += amp * noise(Math.cos(x / 2.5 * scale) * scale * 1.3 + seed, Math.sin(x / 2.5 * scale) * scale * 1.3, seed * 3);
            amp /= 2;
            scale *= 2;
        }
        return sum;
    }

    static long hash(int x, int y, int z) {
        long h = x * 374761393L + y * 668265263L + z * 2147483647L;
        h = (h ^ (h >>> 13)) * 1274126177L;
        return h ^ (h >>> 16);
    }

    static double lattice(int x, int y, int z) {
        return (hash(x, y, z) & 0xFFFF) / 65535.0;
    }

    /** Value noise in 3D, 0..1. */
    static double noise(double x, double y, double z) {
        int xi = (int) Math.floor(x), yi = (int) Math.floor(y), zi = (int) Math.floor(z);
        double xf = fade(x - xi), yf = fade(y - yi), zf = fade(z - zi);
        double sum = 0;
        for (int i = 0; i < 8; i++) {
            int dx = i & 1, dy = i >> 1 & 1, dz = i >> 2 & 1;
            sum += lattice(xi + dx, yi + dy, zi + dz) * (dx == 1 ? xf : 1 - xf) * (dy == 1 ? yf : 1 - yf) * (dz == 1 ? zf : 1 - zf);
        }
        return sum;
    }

    static double fade(double t) {
        return t * t * (3 - 2 * t);
    }

    static double mix(double a, double b, double t) {
        return a + (b - a) * t;
    }

    static int rgb(double r, double g, double b) {
        return clamp(r) << 16 | clamp(g) << 8 | clamp(b);
    }

    static int clamp(double v) {
        return (int) Math.max(0, Math.min(255, Math.round(v)));
    }

    /** The menu background: the view ahead at 16:9, softened. */
    static BufferedImage background() {
        int w = 960, h = 540;
        double[][][] c = new double[h][w][];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                double u = (2 * (x + 0.5) / w - 1) * 1.25, v = (1 - 2 * (y + 0.5) / h) * 0.7 + 0.30;
                int p = sky(norm(direction(0, u, v)));
                c[y][x] = new double[] {p >> 16 & 255, p >> 8 & 255, p & 255};
            }
        }
        BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        int k = 3;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                double r = 0, g = 0, b = 0;
                int n = 0;
                for (int j = -k; j <= k; j++) {
                    for (int i = -k; i <= k; i++) {
                        int yy = Math.max(0, Math.min(h - 1, y + j)), xx = Math.max(0, Math.min(w - 1, x + i));
                        r += c[yy][xx][0];
                        g += c[yy][xx][1];
                        b += c[yy][xx][2];
                        n++;
                    }
                }
                image.setRGB(x, y, rgb(r / n, g / n, b / n));
            }
        }
        return image;
    }

    /** Lists' background, repeated every 32 pixels and darkened by Minecraft: a fine carbon weave with a red tint. */
    static BufferedImage tile() {
        int s = 64;
        BufferedImage image = new BufferedImage(s, s, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < s; y++) {
            for (int x = 0; x < s; x++) {
                int cx = x / 8, cy = y / 8;
                boolean across = (cx + cy) % 2 == 0;
                double t = across ? (y % 8) / 7.0 : (x % 8) / 7.0;
                double shade = 70 + 45 * Math.sin(t * Math.PI);
                image.setRGB(x, y, rgb(shade * 1.08, shade * 0.9, shade * 0.95));
            }
        }
        return image;
    }

    /**
     * The logo, in the layout of Minecraft's title texture (256 units square, drawn as two 155x44 halves: the left at
     * 0,0 and the right at 0,45), here at 4 pixels a unit: CORVID in rounded strokes, red to dark red, with a crow
     * perched inside the O.
     */
    static BufferedImage logo() {
        int unit = 4, width = 310 * unit, height = 44 * unit;
        BufferedImage full = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = full.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        float s = 30, h = 150, top = (height - h) / 2f, gap = 30;
        float[] widths = {130, 175, 130, 140, 30, 130};
        float total = gap * (widths.length - 1);
        for (float w : widths) {
            total += w;
        }
        float x = (width - total) / 2f;
        Area letters = new Area();
        Shape hole = null;
        BasicStroke pen = new BasicStroke(s, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
        for (int i = 0; i < widths.length; i++) {
            float w = widths[i], l = x + s / 2, r = x + w - s / 2, t = top + s / 2, b = top + h - s / 2, m = top + h / 2;
            Path2D p = new Path2D.Float();
            switch (i) {
                case 0:
                    p.append(new Arc2D.Float(l, t, r - l, b - t, 40, 280, Arc2D.OPEN), false);
                    break;
                case 1:
                    p.append(new Ellipse2D.Float(l, t, r - l, b - t), false);
                    hole = new Ellipse2D.Float(l + s / 2, t + s / 2, r - l - s, b - t - s);
                    break;
                case 2:
                    p.moveTo(l, b);
                    p.lineTo(l, t);
                    p.lineTo(x + w * 0.55f, t);
                    p.curveTo(r + 4, t, r + 4, m, x + w * 0.55f, m);
                    p.lineTo(l, m);
                    p.moveTo(x + w * 0.5f, m);
                    p.lineTo(r, b);
                    break;
                case 3:
                    p.moveTo(l, t);
                    p.lineTo(x + w / 2, b);
                    p.lineTo(r, t);
                    break;
                case 4:
                    p.moveTo(x + w / 2, t);
                    p.lineTo(x + w / 2, b);
                    break;
                default:
                    p.moveTo(l, t);
                    p.lineTo(l, b);
                    p.lineTo(x + w * 0.4f, b);
                    p.curveTo(r + 2, b, r + 2, t, x + w * 0.4f, t);
                    p.closePath();
                    break;
            }
            letters.add(new Area(pen.createStrokedShape(p)));
            x += w + gap;
        }
        Rectangle2D o = hole.getBounds2D();
        Shape eye = crowEye(o.getX() + o.getWidth() * 0.06, o.getY() + o.getHeight() * 0.06, o.getWidth() * 0.86, o.getHeight() * 0.86);
        Area crow = crow(o.getX() + o.getWidth() * 0.06, o.getY() + o.getHeight() * 0.06, o.getWidth() * 0.86, o.getHeight() * 0.86);

        for (int i = 10; i >= 1; i--) {
            g.setColor(new Color(255, 40, 60, 7));
            g.setStroke(new BasicStroke(i * 3, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(letters);
        }
        g.setColor(new Color(20, 2, 6, 230));
        g.fill(letters.createTransformedArea(AffineTransform.getTranslateInstance(5, 7)));
        g.setStroke(new BasicStroke(8, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(16, 2, 5));
        g.draw(letters);
        g.setPaint(new GradientPaint(0, top, new Color(255, 92, 108), 0, top + h, new Color(130, 12, 30)));
        g.fill(letters);
        Shape clip = g.getClip();
        g.clip(letters);
        g.setStroke(new BasicStroke(5));
        g.setColor(new Color(255, 220, 225, 120));
        g.draw(letters.createTransformedArea(AffineTransform.getTranslateInstance(0, 5)));
        g.setClip(clip);

        g.setPaint(new RadialGradientPaint((float) o.getCenterX(), (float) o.getCenterY() + 10, (float) o.getWidth() * 0.6f,
                new float[] {0, 1}, new Color[] {new Color(120, 16, 32), new Color(22, 4, 8)}));
        g.fill(hole);
        g.setColor(new Color(255, 110, 125));
        g.setStroke(new BasicStroke(5, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(crow);
        g.setPaint(new GradientPaint(0, (float) o.getY(), new Color(30, 16, 22), 0, (float) o.getMaxY(), new Color(8, 3, 5)));
        g.fill(crow);
        g.setColor(new Color(255, 60, 75));
        g.fill(eye);
        g.dispose();

        BufferedImage image = new BufferedImage(256 * unit, 256 * unit, BufferedImage.TYPE_INT_ARGB);
        int half = 155 * unit;
        for (int y = 0; y < height; y++) {
            for (int px = 0; px < width; px++) {
                int c = full.getRGB(px, y);
                if (px < half) {
                    image.setRGB(px, y, c);
                } else {
                    image.setRGB(px - half, y + 45 * unit, c);
                }
            }
        }
        return image;
    }

    static Shape crowEye(double x, double y, double w, double h) {
        return new Ellipse2D.Double(x + 0.67 * w, y + 0.18 * h, 0.07 * w, 0.07 * h);
    }

    /** A crow perched facing right, in the box x, y, w, h; the line of its wing is cut out. */
    static Area crow(double x, double y, double w, double h) {
        Path2D p = new Path2D.Double();
        double[][] body = {
            {0.84, 0.24}, {0.83, 0.40}, {0.80, 0.58}, {0.66, 0.76}, {0.42, 0.80}, {0.10, 0.98}, {0.03, 0.90},
            {0.28, 0.66}, {0.42, 0.42}, {0.55, 0.22}, {0.70, 0.11},
        };
        double[] last = body[body.length - 1];
        p.moveTo(x + (last[0] + body[0][0]) / 2 * w, y + (last[1] + body[0][1]) / 2 * h);
        for (int i = 0; i < body.length; i++) {
            double[] a = body[i], b = body[(i + 1) % body.length];
            p.quadTo(x + a[0] * w, y + a[1] * h, x + (a[0] + b[0]) / 2 * w, y + (a[1] + b[1]) / 2 * h);
        }
        p.closePath();
        Area crow = new Area(p);
        Path2D beak = new Path2D.Double();
        beak.moveTo(x + 0.76 * w, y + 0.17 * h);
        beak.quadTo(x + 0.92 * w, y + 0.20 * h, x + 1.0 * w, y + 0.31 * h);
        beak.quadTo(x + 0.90 * w, y + 0.33 * h, x + 0.78 * w, y + 0.37 * h);
        beak.closePath();
        crow.add(new Area(beak));
        BasicStroke leg = new BasicStroke((float) (w * 0.035), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
        Path2D legs = new Path2D.Double();
        legs.moveTo(x + 0.52 * w, y + 0.76 * h);
        legs.lineTo(x + 0.50 * w, y + 0.93 * h);
        legs.lineTo(x + 0.56 * w, y + 0.95 * h);
        legs.moveTo(x + 0.60 * w, y + 0.71 * h);
        legs.lineTo(x + 0.61 * w, y + 0.93 * h);
        legs.lineTo(x + 0.67 * w, y + 0.95 * h);
        crow.add(new Area(leg.createStrokedShape(legs)));
        Path2D wing = new Path2D.Double();
        wing.moveTo(x + 0.72 * w, y + 0.40 * h);
        wing.quadTo(x + 0.60 * w, y + 0.64 * h, x + 0.30 * w, y + 0.76 * h);
        crow.subtract(new Area(new BasicStroke((float) (w * 0.03), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
                .createStrokedShape(wing)));
        return crow;
    }
}
