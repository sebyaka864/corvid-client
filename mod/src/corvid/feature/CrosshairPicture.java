package corvid.feature;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;

import javax.imageio.ImageIO;

/** A crosshair drawn in pixels, `size` a side, and the ones that come with Corvid or were saved. */
public final class CrosshairPicture {
    public static final int LARGEST = 64;
    /** Corvid's own, each a quarter of 15 x 15 pixels: bit y * 8 + x is the pixel x across and y down from the middle. */
    private static final long[] BUILT_IN = {
        0x000000010101011fL, 0x01010101010101ffL, 0x000001010101003cL, 0x000001010101003dL, 0x01010101010000f9L,
        0x01010101000000f0L, 0x0000000000000001L, 0x0000000000000303L, 0x0000000000000103L, 0x0000000000030707L,
        0x0000000003040808L, 0x0000070810202020L, 0x0718204040808080L, 0x000000070c181011L, 0x0007183020404143L,
        0x000000060c181000L, 0x0004183020400000L, 0x010101070c1810f0L, 0x010101070c1810f1L, 0x0000070810212127L,
        0x000000000f080808L, 0x0000382020000000L, 0x0070404000000001L, 0x0000382020010107L, 0x0101011d101000f0L,
        0x0000001008040201L, 0x0000201008040000L, 0x0040201008040001L, 0x000101110905007cL, 0x000001010905033fL,
        0x0000000001020408L, 0x0000010204081021L, 0x0000020408102000L, 0x01010101020408f0L, 0x0001000100010055L,
        0x00000000000000f9L};
    public static final List<CrosshairPicture> OWN = new ArrayList<CrosshairPicture>();

    static {
        for (long quarter : BUILT_IN) {
            CrosshairPicture p = new CrosshairPicture(15);
            for (int i = 0; i < 225; i++) {
                if ((quarter >>> Math.abs(i / 15 - 7) * 8 + Math.abs(i % 15 - 7) & 1) != 0) {
                    p.argb[i] = 0xFFFFFFFF;
                }
            }
            OWN.add(p);
        }
    }

    public final int size;
    public final int[] argb;

    public CrosshairPicture(int size) {
        this.size = size;
        this.argb = new int[size * size];
    }

    /** The same picture on `to` pixels a side: each pixel made bigger, or one kept of several. */
    public CrosshairPicture resized(int to) {
        CrosshairPicture p = new CrosshairPicture(to);
        for (int i = 0; i < p.argb.length; i++) {
            p.argb[i] = argb[i / to * size / to * size + i % to * size / to];
        }
        return p;
    }

    /** Onto a canvas of `to` pixels a side, at least as big, in its middle. */
    public CrosshairPicture placed(int to) {
        CrosshairPicture p = new CrosshairPicture(to);
        int in = (to - size) / 2;
        for (int y = 0; y < size; y++) {
            System.arraycopy(argb, y * size, p.argb, (y + in) * to + in, size);
        }
        return p;
    }

    /**
     * Colours the pixel x, y and, by `mirror`, the ones across the middle: 0 none, 1 horizontal (left and right),
     * 2 vertical (top and bottom), 3 quadrant (both).
     */
    public void paint(int x, int y, int color, int mirror) {
        if (x < 0 || y < 0 || x >= size || y >= size) {
            return;
        }
        int right = (mirror & 1) != 0 ? size - 1 - x : x, down = (mirror & 2) != 0 ? size - 1 - y : y;
        argb[y * size + x] = argb[y * size + right] = argb[down * size + x] = argb[down * size + right] = color;
    }

    /**
     * Where the `size` pixels of a side start and end, in whole screen pixels, with each `px` screen pixels wide: the same
     * from both ends, so a symmetric crosshair stays so at any size.
     */
    public static int[] edges(int size, double px) {
        int half = size / 2;
        int total = size % 2 == 0 ? 2 * Math.max(1, (int) Math.round(size * px / 2)) : Math.max(1, (int) Math.round(size * px));
        int[] at = new int[size + 1];
        for (int i = 0; i <= half; i++) {
            at[i] = (int) Math.round(i * total / (double) size);
            at[size - i] = total - at[i];
        }
        return at;
    }

    public byte[] png() {
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, size, size, argb, 0, size);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            ImageIO.write(image, "png", out);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    /** A square picture no bigger than LARGEST, or null. */
    public static CrosshairPicture read(byte[] png) {
        try {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(png));
            if (image == null || image.getWidth() != image.getHeight() || image.getWidth() > LARGEST) {
                return null;
            }
            CrosshairPicture p = new CrosshairPicture(image.getWidth());
            image.getRGB(0, 0, p.size, p.size, p.argb, 0, p.size);
            return p;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** For a shared profile: the picture as text. */
    public String text() {
        return java.util.Base64.getEncoder().encodeToString(png());
    }

    /** A picture that came with a shared profile, from anyone: a png no bigger than LARGEST a side, checked before it is opened; or null. */
    public static CrosshairPicture shared(String text) {
        try {
            byte[] png = java.util.Base64.getDecoder().decode(text);
            java.nio.ByteBuffer b = java.nio.ByteBuffer.wrap(png);
            if (png.length < 33 || png.length > 1 << 16 || b.getLong(0) != 0x89504E470D0A1A0AL || b.getInt(16) < 1 || b.getInt(16) > LARGEST
                    || b.getInt(20) != b.getInt(16)) {
                return null;
            }
            return read(png);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** The file name of the preset with this picture, saved now if there is none; "" when it could not be written. */
    public static String keep(CrosshairPicture picture) {
        for (int round = 0; round < 2; round++) {
            for (Saved s : saved()) {
                if (s.picture != null && Arrays.equals(s.picture.argb, picture.argb)) {
                    return s.file.getName();
                }
            }
            if (round == 0 && !save(picture, null)) {
                break;
            }
        }
        return "";
    }

    /** One saved to presets, in config/corvid-crosshairs: a drawing (.png), or the settings of a Custom one (.txt). */
    public static final class Saved {
        public final File file;
        public final CrosshairPicture picture;
        public final Properties custom;

        private Saved(File file, CrosshairPicture picture, Properties custom) {
            this.file = file;
            this.picture = picture;
            this.custom = custom;
        }
    }

    private static List<Saved> saved;

    private static File folder() {
        return new File(net.minecraft.client.Minecraft.getMinecraft().mcDataDir, "config/corvid-crosshairs");
    }

    public static List<Saved> saved() {
        if (saved == null) {
            reload();
        }
        return saved;
    }

    public static void reload() {
        List<Saved> list = new ArrayList<Saved>();
        File[] files = folder().listFiles();
        if (files != null) {
            Arrays.sort(files);
            for (File file : files) {
                try (InputStream in = new FileInputStream(file)) {
                    if (file.getName().endsWith(".png") && file.length() < 1 << 20) {
                        CrosshairPicture p = read(com.google.common.io.ByteStreams.toByteArray(in));
                        if (p != null) {
                            list.add(new Saved(file, p, null));
                        }
                    } else if (file.getName().endsWith(".txt")) {
                        Properties custom = new Properties();
                        custom.load(in);
                        list.add(new Saved(file, null, custom));
                    }
                } catch (IOException | IllegalArgumentException e) {
                    System.out.println("[corvid] crosshair " + file + " unreadable: " + e);
                }
            }
        }
        saved = list;
    }

    /** Saves a drawing, or the settings of a Custom one, as a new preset; false when it could not be written. */
    public static boolean save(CrosshairPicture picture, Properties custom) {
        File dir = folder();
        dir.mkdirs();
        int n = 1;
        while (new File(dir, String.format("%03d.png", n)).exists() || new File(dir, String.format("%03d.txt", n)).exists()) {
            n++;
        }
        try (OutputStream out = new FileOutputStream(new File(dir, String.format(picture != null ? "%03d.png" : "%03d.txt", n)))) {
            if (picture != null) {
                out.write(picture.png());
            } else {
                custom.store(out, null);
            }
        } catch (IOException e) {
            System.out.println("[corvid] crosshair not saved: " + e);
            return false;
        }
        reload();
        return true;
    }

    public static void delete(Saved preset) {
        preset.file.delete();
        reload();
    }
}
