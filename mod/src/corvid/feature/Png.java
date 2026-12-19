package corvid.feature;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

/**
 * ImageIO.read for textures: the 8-bit RGB, RGBA and palette PNGs resource packs are made of are decoded here into the
 * same pixels, without ImageIO's reader lookup, stream cache and per-row copies. Anything else goes to ImageIO.
 */
public final class Png {
    /** Off only to compare with ImageIO in the self-test. */
    public static boolean fast = true;

    private Png() {
    }

    public static BufferedImage read(InputStream in) throws IOException {
        if (!fast || in == null) {
            return javax.imageio.ImageIO.read(in);
        }
        byte[] file = readAll(in);
        BufferedImage image = null;
        try {
            image = decode(file);
        } catch (RuntimeException | DataFormatException e) {
            image = null;
        }
        return image != null ? image : javax.imageio.ImageIO.read(new ByteArrayInputStream(file));
    }

    private static byte[] readAll(InputStream in) throws IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream(Math.max(in.available(), 8192));
        byte[] buffer = new byte[16384];
        for (int n; (n = in.read(buffer)) > 0;) {
            out.write(buffer, 0, n);
        }
        return out.toByteArray();
    }

    private static int int32(byte[] b, int at) {
        return (b[at] & 0xFF) << 24 | (b[at + 1] & 0xFF) << 16 | (b[at + 2] & 0xFF) << 8 | b[at + 3] & 0xFF;
    }

    /** The image, or null for what this does not decode (ImageIO does). */
    static BufferedImage decode(byte[] f) throws DataFormatException {
        if (f.length < 33 || int32(f, 0) != 0x89504E47 || int32(f, 4) != 0x0D0A1A0A || int32(f, 12) != 0x49484452) {
            return null;
        }
        int w = int32(f, 16), h = int32(f, 20), depth = f[24], colour = f[25];
        if (w <= 0 || h <= 0 || (long) w * h > 1 << 26 || depth != 8 || f[26] != 0 || f[27] != 0 || f[28] != 0
                || colour != 2 && colour != 3 && colour != 6) {
            return null;
        }
        int channels = colour == 6 ? 4 : colour == 2 ? 3 : 1;
        int[] palette = null;
        Inflater inflater = new Inflater();
        int stride = w * channels, rowBytes = stride + 1;
        byte[] raw = new byte[rowBytes * h];
        int got = 0;
        try {
            for (int at = 8; at + 8 <= f.length;) {
                int length = int32(f, at), type = int32(f, at + 4), data = at + 8;
                if (length < 0 || data + length > f.length) {
                    return null;
                }
                if (type == 0x504C5445) { // PLTE
                    palette = new int[256];
                    for (int i = 0; i < length / 3 && i < 256; i++) {
                        palette[i] = 0xFF000000 | (f[data + i * 3] & 0xFF) << 16 | (f[data + i * 3 + 1] & 0xFF) << 8 | f[data + i * 3 + 2] & 0xFF;
                    }
                } else if (type == 0x74524E53) { // tRNS
                    if (colour != 3 || palette == null) {
                        return null;
                    }
                    for (int i = 0; i < length && i < 256; i++) {
                        palette[i] = palette[i] & 0xFFFFFF | (f[data + i] & 0xFF) << 24;
                    }
                } else if (type == 0x49444154) { // IDAT
                    inflater.setInput(f, data, length);
                    while (got < raw.length && !inflater.needsInput() && !inflater.finished()) {
                        int n = inflater.inflate(raw, got, raw.length - got);
                        got += n;
                        if (n == 0 && inflater.needsDictionary()) {
                            return null;
                        }
                    }
                } else if (type == 0x49454E44) { // IEND
                    break;
                } else if (type == 0x69434350 || type == 0x67414D41 || type == 0x63485248 || type == 0x73424954 && colour != 3) {
                    // iCCP, gAMA, cHRM, sBIT: colour handling ImageIO may apply differently.
                    return null;
                }
                at = data + length + 4;
            }
        } finally {
            inflater.end();
        }
        if (got != raw.length || colour == 3 && palette == null) {
            return null;
        }
        unfilter(raw, h, stride, channels);
        BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        int[] out = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
        for (int y = 0, o = 0; y < h; y++) {
            int i = y * rowBytes + 1;
            if (colour == 6) {
                for (int x = 0; x < w; x++, i += 4) {
                    out[o++] = (raw[i + 3] & 0xFF) << 24 | (raw[i] & 0xFF) << 16 | (raw[i + 1] & 0xFF) << 8 | raw[i + 2] & 0xFF;
                }
            } else if (colour == 2) {
                for (int x = 0; x < w; x++, i += 3) {
                    out[o++] = 0xFF000000 | (raw[i] & 0xFF) << 16 | (raw[i + 1] & 0xFF) << 8 | raw[i + 2] & 0xFF;
                }
            } else {
                for (int x = 0; x < w; x++) {
                    out[o++] = palette[raw[i++] & 0xFF];
                }
            }
        }
        return image;
    }

    private static void unfilter(byte[] raw, int h, int stride, int bpp) {
        int rowBytes = stride + 1;
        for (int y = 0; y < h; y++) {
            int row = y * rowBytes + 1, up = row - rowBytes, filter = raw[row - 1];
            switch (filter) {
            case 0:
                break;
            case 1:
                for (int x = bpp; x < stride; x++) {
                    raw[row + x] += raw[row + x - bpp];
                }
                break;
            case 2:
                if (y > 0) {
                    for (int x = 0; x < stride; x++) {
                        raw[row + x] += raw[up + x];
                    }
                }
                break;
            case 3:
                for (int x = 0; x < stride; x++) {
                    int left = x >= bpp ? raw[row + x - bpp] & 0xFF : 0, above = y > 0 ? raw[up + x] & 0xFF : 0;
                    raw[row + x] += (left + above) >> 1;
                }
                break;
            case 4:
                for (int x = 0; x < stride; x++) {
                    int a = x >= bpp ? raw[row + x - bpp] & 0xFF : 0, b = y > 0 ? raw[up + x] & 0xFF : 0;
                    int c = x >= bpp && y > 0 ? raw[up + x - bpp] & 0xFF : 0;
                    int p = a + b - c, pa = Math.abs(p - a), pb = Math.abs(p - b), pc = Math.abs(p - c);
                    raw[row + x] += pa <= pb && pa <= pc ? a : pb <= pc ? b : c;
                }
                break;
            default:
                throw new IllegalStateException("PNG filter " + filter);
            }
        }
    }
}
