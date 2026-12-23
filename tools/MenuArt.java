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
 * a red moon over dark mountains), the logo in the layout of Minecraft's title texture, the menu background, the
 * list tile, the window icons and the Mods list's picture (pack.png at the root of the resources). Everything is
 * computed, so it can be changed here and drawn again:
 * java tools/MenuArt.java mod/resources/assets/corvid/textures/gui
 */
public class MenuArt {
    static final int FACE = 1024;
    static final double[] MOON = norm(new double[] {0.55, 0.30, 0.78});

    public static void main(String[] args) throws IOException {
        File out = new File(args.length > 0 ? args[0] : "mod/resources/assets/corvid/textures/gui");
        out.mkdirs();
        for (int face = 0; face < 6; face++) {
            BufferedImage image = new BufferedImage(FACE, FACE, BufferedImage.TYPE_INT_RGB);
            int side = face;
            java.util.stream.IntStream.range(0, FACE).parallel().forEach(y -> {
                for (int x = 0; x < FACE; x++) {
                    double r = 0, g = 0, b = 0;
                    // Four samples a pixel: the ridges and the moon have no steps.
                    for (int s = 0; s < 4; s++) {
                        double u = 2 * (x + 0.25 + 0.5 * (s & 1)) / FACE - 1, v = 1 - 2 * (y + 0.25 + 0.5 * (s >> 1)) / FACE;
                        int p = sky(norm(direction(side, u, v)));
                        r += p >> 16 & 255;
                        g += p >> 8 & 255;
                        b += p & 255;
                    }
                    image.setRGB(x, y, rgb(r / 4, g / 4, b / 4));
                }
            });
            ImageIO.write(image, "png", new File(out, "panorama_" + face + ".png"));
        }
        ImageIO.write(background(), "png", new File(out, "background.png"));
        ImageIO.write(tile(), "png", new File(out, "tile.png"));
        ImageIO.write(logo(), "png", new File(out, "logo.png"));
        ImageIO.write(title(new File(out, "../../fonts/Montserrat-Bold.ttf")), "png", new File(out, "title.png"));
        for (int size : new int[] {16, 32, 64}) {
            ImageIO.write(icon(size), "png", new File(out, "icon_" + size + ".png"));
        }
        for (boolean dev : new boolean[] {false, true}) {
            ImageIO.write(badge(dev), "png", new File(out, dev ? "badge_dev.png" : "badge_user.png"));
        }
        // The launcher's icon is the biggest copy of the crow there is.
        BufferedImage crow = ImageIO.read(new File("launcher/art/icon.png"));
        ImageIO.write(scaled(crow, 512, 512), "png", new File(out, "emblem.png"));
        ImageIO.write(onBlack(scaled(crow, 1024, 480)), "png", new File(out, "splash.png"));
        File resources = out.getAbsoluteFile().getParentFile().getParentFile().getParentFile().getParentFile();
        ImageIO.write(wordmark(), "png", new File(resources, "pack.png"));
    }

    /** The picture `inner` pixels square in the middle of a clear square of `size`. */
    static BufferedImage scaled(BufferedImage picture, int size, int inner) {
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        int at = (size - inner) / 2;
        g.drawImage(picture, at, at, inner, inner, null);
        g.dispose();
        return image;
    }

    static BufferedImage onBlack(BufferedImage picture) {
        BufferedImage image = new BufferedImage(picture.getWidth(), picture.getHeight(), BufferedImage.TYPE_INT_RGB);
        image.createGraphics().drawImage(picture, 0, 0, null);
        return image;
    }

    /** The mark beside a Corvid user's name: the icon in grey (tinted in game), or in gold for a dev. */
    static BufferedImage badge(boolean dev) {
        int size = 64;
        BufferedImage image = icon(size);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                int c = image.getRGB(x, y);
                double light = Math.min(1, Math.max(c >> 16 & 255, Math.max(c >> 8 & 255, c & 255)) / 170.0);
                image.setRGB(x, y, c & 0xFF000000 | (dev ? rgb(255 * light, 190 * light, 20 * light) : rgb(200 * light, 200 * light, 200 * light)));
            }
        }
        return image;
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
            double sx = d[0] * 260 - Math.floor(d[0] * 260) - 0.5, sy = d[1] * 260 - Math.floor(d[1] * 260) - 0.5,
                    sz = d[2] * 260 - Math.floor(d[2] * 260) - 0.5;
            // A round star in its cell instead of the whole square cell.
            double s = (120 + (cell >>> 12 & 127)) * Math.max(0, Math.min(1, 2 - 2.6 * Math.sqrt(sx * sx + sy * sy + sz * sz)));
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
        int w = 1920, h = 1080;
        double[][][] c = new double[h][w][];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                double u = (2 * (x + 0.5) / w - 1) * 1.25, v = (1 - 2 * (y + 0.5) / h) * 0.7 + 0.30;
                int p = sky(norm(direction(0, u, v)));
                c[y][x] = new double[] {p >> 16 & 255, p >> 8 & 255, p & 255};
            }
        }
        BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        int k = 6;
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
        return logo(274);
    }

    /** The logo with its letters centred in the first `centre` units of the 310 the two halves cover. */
    static BufferedImage logo(int centre) {
        int unit = 4, width = 310 * unit, height = 44 * unit;
        BufferedImage full = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = full.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        float s = 30, h = 150, top = (height - h) / 2f, gap = 30;
        float[] widths = {130, 140, 130, 140, 30, 130};
        float total = gap * (widths.length - 1);
        for (float w : widths) {
            total += w;
        }
        // Minecraft centres the title as if it were 274 units wide (its own is), not the 310 of the two halves.
        float x = (centre * unit - total) / 2f;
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

        crowDisc(g, hole);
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

    /** The crow in a disc: black, backlit by a red glow behind its head, its eye glowing, smoke at its feet. */
    static void crowDisc(Graphics2D g, Shape hole) {
        Rectangle2D o = hole.getBounds2D();
        Shape eye = crowEye(o.getX() + o.getWidth() * 0.06, o.getY() + o.getHeight() * 0.06, o.getWidth() * 0.86, o.getHeight() * 0.86);
        Area crow = crow(o.getX() + o.getWidth() * 0.06, o.getY() + o.getHeight() * 0.06, o.getWidth() * 0.86, o.getHeight() * 0.86);
        g.setPaint(new RadialGradientPaint((float) (o.getX() + o.getWidth() * 0.62), (float) (o.getY() + o.getHeight() * 0.36), (float) o.getWidth() * 0.7f,
                new float[] {0, 0.35f, 0.75f, 1}, new Color[] {new Color(255, 120, 110), new Color(205, 34, 48),
                new Color(70, 6, 16), new Color(12, 2, 4)}));
        g.fill(hole);
        Shape outside = g.getClip();
        g.clip(hole);
        java.util.Random smoke = new java.util.Random(189);
        for (int i = 0; i < 14; i++) {
            float cx = (float) (o.getX() + o.getWidth() * (0.1 + 0.8 * smoke.nextDouble()));
            float cy = (float) (o.getY() + o.getHeight() * (0.92 + 0.25 * smoke.nextDouble()));
            float r = (float) (o.getWidth() * (0.12 + 0.18 * smoke.nextDouble()));
            g.setPaint(new RadialGradientPaint(cx, cy, r, new float[] {0, 1}, new Color[] {new Color(0, 0, 0, 130), new Color(0, 0, 0, 0)}));
            g.fill(new Ellipse2D.Float(cx - r, cy - r, 2 * r, 2 * r));
        }
        for (int i = 4; i >= 1; i--) {
            g.setColor(new Color(0, 0, 0, 40));
            g.setStroke(new BasicStroke(i * 3, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(crow);
        }
        g.setPaint(new GradientPaint(0, (float) o.getY(), new Color(14, 8, 10), 0, (float) o.getMaxY(), new Color(0, 0, 0)));
        g.fill(crow);
        Rectangle2D e = eye.getBounds2D();
        float er = (float) e.getWidth() * 2.4f;
        g.setPaint(new RadialGradientPaint((float) e.getCenterX(), (float) e.getCenterY(), er,
                new float[] {0, 1}, new Color[] {new Color(255, 30, 45, 170), new Color(255, 30, 45, 0)}));
        g.fill(new Ellipse2D.Double(e.getCenterX() - er, e.getCenterY() - er, 2 * er, 2 * er));
        g.setColor(new Color(255, 70, 80));
        g.fill(eye);
        g.setColor(new Color(255, 225, 225));
        g.fill(new Ellipse2D.Double(e.getCenterX() - 1, e.getCenterY() - 1.5, 2.2, 2.2));
        g.setClip(outside);
    }

    /** The menu's name, white, 8 times as big as the header draws it. */
    static BufferedImage title(File font) throws IOException {
        BufferedImage image = new BufferedImage(960, 112, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        // Every pixel white, also the clear ones: the edges stay white when the picture is made smaller.
        for (int i = 0; i < 960 * 112; i++) {
            image.setRGB(i % 960, i / 960, 0xFFFFFF);
        }
        try {
            Shape letters = java.awt.Font.createFont(java.awt.Font.TRUETYPE_FONT, font).deriveFont(120f)
                    .createGlyphVector(new java.awt.font.FontRenderContext(null, true, true), "CORVID CLIENT").getOutline();
            Rectangle2D box = letters.getBounds2D();
            double k = Math.min(944 / box.getWidth(), 96 / box.getHeight());
            g.translate(8, 8);
            g.scale(k, k);
            g.translate(-box.getX(), -box.getY());
            g.setColor(Color.WHITE);
            g.fill(letters);
        } catch (java.awt.FontFormatException e) {
            throw new IOException(e);
        }
        g.dispose();
        return image;
    }

    /** The window icon: the crow disc, size pixels square. */
    static BufferedImage icon(int size) {
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        float edge = Math.max(1, size / 16f);
        Ellipse2D disc = new Ellipse2D.Float(edge, edge, size - 2 * edge, size - 2 * edge);
        g.setColor(new Color(130, 12, 30));
        g.fill(new Ellipse2D.Float(0, 0, size, size));
        crowDisc(g, disc);
        g.dispose();
        return image;
    }

    /** The logo's wide picture, without the title texture's layout, for the Mods list. */
    static BufferedImage wordmark() {
        BufferedImage logo = logo(310);
        int unit = 4, half = 155 * unit, height = 44 * unit;
        BufferedImage image = new BufferedImage(2 * half, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.drawImage(logo, 0, 0, half, height, 0, 0, half, height, null);
        g.drawImage(logo, half, 0, 2 * half, height, 0, 45 * unit, half, 45 * unit + height, null);
        g.dispose();
        return image;
    }

    static Shape crowEye(double x, double y, double w, double h) {
        return new Ellipse2D.Double(x + 0.67 * w, y + 0.19 * h, 0.065 * w, 0.055 * h);
    }

    /** A hunched crow perched facing right, in the box x, y, w, h: hooked beak, ruffled throat, ragged tail. */
    static Area crow(double x, double y, double w, double h) {
        double[][] outline = {
            {0.79, 0.19}, {0.70, 0.12}, {0.62, 0.12}, {0.55, 0.18}, {0.48, 0.24}, {0.36, 0.30}, {0.28, 0.40},
            {0.22, 0.54}, {0.17, 0.64}, {0.02, 0.92}, {0.11, 0.86}, {0.06, 0.99}, {0.17, 0.89}, {0.19, 0.98},
            {0.27, 0.86}, {0.38, 0.80}, {0.56, 0.80}, {0.70, 0.70}, {0.77, 0.58}, {0.74, 0.52}, {0.81, 0.48},
            {0.80, 0.42}, {0.84, 0.38},
        };
        Path2D p = new Path2D.Double();
        p.moveTo(x + outline[0][0] * w, y + outline[0][1] * h);
        for (int i = 1; i < outline.length; i++) {
            p.lineTo(x + outline[i][0] * w, y + outline[i][1] * h);
        }
        p.quadTo(x + 0.93 * w, y + 0.37 * h, x + 1.0 * w, y + 0.36 * h);
        p.quadTo(x + 0.95 * w, y + 0.20 * h, x + 0.79 * w, y + 0.19 * h);
        p.closePath();
        Area crow = new Area(p);
        BasicStroke leg = new BasicStroke((float) (w * 0.045), BasicStroke.CAP_ROUND, BasicStroke.JOIN_MITER);
        Path2D legs = new Path2D.Double();
        legs.moveTo(x + 0.50 * w, y + 0.78 * h);
        legs.lineTo(x + 0.47 * w, y + 0.94 * h);
        legs.lineTo(x + 0.55 * w, y + 0.97 * h);
        legs.moveTo(x + 0.47 * w, y + 0.94 * h);
        legs.lineTo(x + 0.41 * w, y + 0.97 * h);
        legs.moveTo(x + 0.60 * w, y + 0.76 * h);
        legs.lineTo(x + 0.61 * w, y + 0.93 * h);
        legs.lineTo(x + 0.69 * w, y + 0.96 * h);
        legs.moveTo(x + 0.61 * w, y + 0.93 * h);
        legs.lineTo(x + 0.55 * w, y + 0.96 * h);
        crow.add(new Area(leg.createStrokedShape(legs)));
        return crow;
    }
}
