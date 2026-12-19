package corvid.feature;

import java.awt.image.BufferedImage;
import java.awt.image.ColorModel;
import java.awt.image.ComponentColorModel;
import java.awt.image.DataBuffer;
import java.awt.image.IndexColorModel;
import java.awt.image.Raster;

/**
 * BufferedImage.getRGB for the textures a resource pack loads, without its colour conversion per pixel: decoded PNGs
 * are plain 8-bit sRGB or palette images, whose samples are already the ARGB values. Anything else goes to getRGB.
 */
public final class Pixels {
    /** Off only to compare with getRGB in the self-test. */
    public static boolean fast = true;

    private Pixels() {
    }

    public static int[] argb(BufferedImage image, int x, int y, int w, int h, int[] out, int offset, int scan) {
        if (!fast || out == null || w <= 0 || h <= 0) {
            return image.getRGB(x, y, w, h, out, offset, scan);
        }
        ColorModel cm = image.getColorModel();
        Raster raster = image.getRaster();
        int type = image.getType();
        if (type == BufferedImage.TYPE_INT_ARGB || type == BufferedImage.TYPE_INT_RGB) {
            int[] data = (int[]) raster.getDataElements(x, y, w, h, null);
            int alpha = type == BufferedImage.TYPE_INT_RGB ? 0xFF000000 : 0;
            for (int row = 0; row < h; row++) {
                for (int col = 0, at = offset + row * scan, from = row * w; col < w; col++) {
                    out[at + col] = data[from + col] | alpha;
                }
            }
            return out;
        }
        if (cm instanceof ComponentColorModel && cm.getTransferType() == DataBuffer.TYPE_BYTE && cm.getColorSpace().isCS_sRGB()
                && !cm.isAlphaPremultiplied() && (cm.getNumComponents() == 4 && cm.hasAlpha() || cm.getNumComponents() == 3 && !cm.hasAlpha())
                && eightBits(cm) && raster.getNumDataElements() == cm.getNumComponents()) {
            byte[] data = (byte[]) raster.getDataElements(x, y, w, h, null);
            int n = cm.getNumComponents();
            for (int row = 0, i = 0; row < h; row++) {
                for (int col = 0, at = offset + row * scan; col < w; col++, i += n) {
                    int a = n == 4 ? (data[i + 3] & 0xFF) << 24 : 0xFF000000;
                    out[at + col] = a | (data[i] & 0xFF) << 16 | (data[i + 1] & 0xFF) << 8 | data[i + 2] & 0xFF;
                }
            }
            return out;
        }
        if (cm instanceof IndexColorModel && cm.getTransferType() == DataBuffer.TYPE_BYTE && raster.getNumDataElements() == 1) {
            IndexColorModel palette = (IndexColorModel) cm;
            int[] lut = new int[256];
            palette.getRGBs(lut);
            byte[] data = (byte[]) raster.getDataElements(x, y, w, h, null);
            for (int row = 0, i = 0; row < h; row++) {
                for (int col = 0, at = offset + row * scan; col < w; col++) {
                    out[at + col] = lut[data[i++] & 0xFF];
                }
            }
            return out;
        }
        return image.getRGB(x, y, w, h, out, offset, scan);
    }

    private static boolean eightBits(ColorModel cm) {
        for (int bits : cm.getComponentSize()) {
            if (bits != 8) {
                return false;
            }
        }
        return true;
    }
}
