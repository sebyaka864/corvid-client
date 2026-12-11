import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** The square logo for Discord's Rich Presence: the raven emblem on the launcher's art. */
public class DiscordLogo {
    public static void main(String[] args) throws Exception {
        BufferedImage title = ImageIO.read(new File(args[0])), art = ImageIO.read(new File(args[1]));
        int size = 1024;
        BufferedImage out = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        int side = art.getHeight(), x = (int) (art.getWidth() * 0.82) - side / 2;
        x = Math.max(0, Math.min(art.getWidth() - side, x));
        g.drawImage(art, 0, 0, size, size, x, 0, x + side, side, null);
        g.setPaint(new RadialGradientPaint(size / 2f, size / 2f, size * 0.7f, new float[]{0f, 1f},
                new Color[]{new Color(0, 0, 0, 60), new Color(0, 0, 0, 190)}));
        g.fillRect(0, 0, size, size);
        int ex = 328, ey = 4, ew = 190, eh = 174;
        int w = (int) (size * 0.86), h = w * eh / ew;
        BufferedImage emblem = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D e = emblem.createGraphics();
        e.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        e.drawImage(title, 0, 0, w, h, ex, ey, ex + ew, ey + eh, null);
        e.dispose();
        for (int py = 0; py < h; py++) {
            for (int px = 0; px < w; px++) {
                double dx = (px - w / 2.0) / (w / 2.0), dy = (py - h / 2.0) / (h / 2.0);
                double fade = Math.max(0, Math.min(1, (1 - Math.hypot(dx, dy)) / 0.12));
                int argb = emblem.getRGB(px, py);
                int a = (int) (((argb >>> 24) & 255) * fade);
                emblem.setRGB(px, py, (a << 24) | (argb & 0xFFFFFF));
            }
        }
        g.drawImage(emblem, (size - w) / 2, (size - h) / 2, null);
        g.dispose();
        ImageIO.write(out, "png", new File(args[2]));
    }
}
