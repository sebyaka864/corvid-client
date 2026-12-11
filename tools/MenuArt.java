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

    /** 5x7 pixel letters of CORVID. */
    static final String[][] GLYPHS = {
        {".###.", "#...#", "#....", "#....", "#....", "#...#", ".###."},
        {".###.", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."},
        {"####.", "#...#", "#...#", "####.", "#.#..", "#..#.", "#...#"},
        {"#...#", "#...#", "#...#", "#...#", ".#.#.", ".#.#.", "..#.."},
        {"#####", "..#..", "..#..", "..#..", "..#..", "..#..", "#####"},
        {"####.", "#...#", "#...#", "#...#", "#...#", "#...#", "####."},
    };

    /**
     * The logo, in the layout of Minecraft's title texture (256 units square, drawn as two 155x44 halves: the left at
     * 0,0 and the right at 0,45), here at 4 pixels a unit.
     */
    static BufferedImage logo() {
        int unit = 4, block = 22, depth = 8;
        int cols = GLYPHS.length * 6 - 1, rows = 7;
        int width = 310 * unit, height = 44 * unit;
        int[] full = new int[width * height];
        int left = (width - cols * block - depth) / 2, top = (height - rows * block - depth) / 2;
        boolean[][] on = new boolean[rows][cols];
        for (int g = 0; g < GLYPHS.length; g++) {
            for (int r = 0; r < rows; r++) {
                for (int c = 0; c < 5; c++) {
                    on[r][g * 6 + c] = GLYPHS[g][r].charAt(c) == '#';
                }
            }
        }
        for (int py = 0; py < height; py++) {
            for (int px = 0; px < width; px++) {
                int bx = Math.floorDiv(px - left, block), by = Math.floorDiv(py - top, block);
                int sx = Math.floorDiv(px - left - depth, block), sy = Math.floorDiv(py - top - depth, block);
                int color = 0;
                if (in(on, bx, by)) {
                    int lx = px - left - bx * block, ly = py - top - by * block;
                    double t = (py - top) / (double) (rows * block);
                    double r = mix(255, 150, t), g = mix(70, 14, t), b = mix(84, 28, t);
                    boolean edgeTop = ly < 3 && !in(on, bx, by - 1), edgeLeft = lx < 3 && !in(on, bx - 1, by);
                    boolean edgeBottom = ly >= block - 3 && !in(on, bx, by + 1), edgeRight = lx >= block - 3 && !in(on, bx + 1, by);
                    if (edgeTop || edgeLeft) {
                        r = Math.min(255, r + 60);
                        g += 70;
                        b += 70;
                    } else if (edgeBottom || edgeRight) {
                        r *= 0.6;
                        g *= 0.6;
                        b *= 0.6;
                    }
                    color = 0xFF000000 | rgb(r, g, b);
                } else if (in(on, sx, sy) || in(on, sx, by) || in(on, bx, sy)) {
                    color = 0xFF2A0609;
                } else if (near(on, px - left, py - top, block, 3)) {
                    color = 0xFF000000;
                }
                full[py * width + px] = color;
            }
        }
        BufferedImage image = new BufferedImage(256 * unit, 256 * unit, BufferedImage.TYPE_INT_ARGB);
        int half = 155 * unit;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int c = full[y * width + x];
                if (x < half) {
                    image.setRGB(x, y, c);
                } else {
                    image.setRGB(x - half, y + 45 * unit, c);
                }
            }
        }
        return image;
    }

    static boolean in(boolean[][] on, int x, int y) {
        return y >= 0 && y < on.length && x >= 0 && x < on[0].length && on[y][x];
    }

    /** Within `r` pixels of a block, for the black outline. */
    static boolean near(boolean[][] on, int px, int py, int block, int r) {
        for (int dy = -r; dy <= r; dy += r) {
            for (int dx = -r; dx <= r; dx += r) {
                if (in(on, Math.floorDiv(px + dx, block), Math.floorDiv(py + dy, block))) {
                    return true;
                }
            }
        }
        return false;
    }
}
