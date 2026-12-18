package corvid.feature;

import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.Field;

import javax.imageio.ImageIO;

import corvid.Module;
import corvid.Setting;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.ResourceLocation;

/**
 * A cape on your own player: Corvid's, the one you shared from the launcher's Accounts page (saved as
 * config/corvid/cape.png; Corvid players see it through SharedCapes), your OptiFine cape, or your Minecraft cape as is.
 * The launcher picks one by writing config/corvid/cape-choice.
 * Minecraft shows capes only with Skin Customization → Cape on.
 */
public final class Cape extends Module {
    public static final String[] CHOICES = {"corvid", "yours", "optifine", "minecraft"};
    private final Setting own = add(Setting.choice("style", "Cape", 0, "Corvid", "Yours (from the launcher)", "OptiFine", "Minecraft"));
    private final Setting color = add(Setting.colorArgb("color", "Corvid cape color", 0xFFE0303C).showIf(() -> own.index() == 0));
    private int loadedColor;
    private volatile BufferedImage downloaded;
    private volatile boolean downloading;
    private long checked;
    private Field field;
    private ResourceLocation texture;
    private int loaded = -1;
    private NetworkPlayerInfo info;
    private ResourceLocation original;

    public Cape() {
        super("cape", "Cape", "A cape on yourself, visible only to you", false);
        category = "Visual";
        // Chosen in the launcher (Accounts → Cape), which switches it on: not in the mod menu.
        listed = false;
    }

    /** A choice the launcher left: applied and the file taken away. Checked every two seconds, on or off. */
    public void launcherChoice() {
        long time = System.currentTimeMillis();
        if (time - checked < 2000) {
            return;
        }
        checked = time;
        File colorFile = new File(mc.mcDataDir, "config/corvid/cape-color");
        if (colorFile.isFile()) {
            try {
                String hex = new String(java.nio.file.Files.readAllBytes(colorFile.toPath()), "UTF-8").trim();
                colorFile.delete();
                if (hex.matches("[0-9a-fA-F]{6}")) {
                    color.set(0xFF000000L | Long.parseLong(hex, 16));
                    corvid.Config.save();
                }
            } catch (java.io.IOException e) {
                System.out.println("[corvid] cape-color: " + e);
            }
        }
        File file = new File(mc.mcDataDir, "config/corvid/cape-choice");
        if (!file.isFile()) {
            return;
        }
        try {
            String choice = new String(java.nio.file.Files.readAllBytes(file.toPath()), "UTF-8").trim();
            file.delete();
            int i = java.util.Arrays.asList(CHOICES).indexOf(choice);
            if (i >= 0) {
                own.set(i);
                loaded = -1;
                setEnabled(true);
                corvid.Config.save();
            }
        } catch (java.io.IOException e) {
            System.out.println("[corvid] cape-choice: " + e);
        }
    }

    public int choice() {
        return own.index();
    }

    @Override
    public void tick() {
        if (own.index() == 3) {
            // Minecraft's own cape: Corvid leaves it alone.
            onDisable();
            return;
        }
        if (own.index() == 2 && downloaded == null) {
            // Until it is downloaded (or if there is none) Minecraft's own cape shows.
            optifine();
            onDisable();
            return;
        }
        NetworkPlayerInfo now = mc.getNetHandler() == null ? null : mc.getNetHandler().getPlayerInfo(mc.thePlayer.getUniqueID());
        if (now == null) {
            return;
        }
        try {
            if (field == null) {
                field = field();
            }
            if (loaded != own.index() || own.index() == 0 && loadedColor != color.argb()) {
                texture = load();
                loaded = own.index();
                loadedColor = color.argb();
            }
            ResourceLocation current = (ResourceLocation) field.get(now);
            if (now != info) {
                info = now;
                original = current;
            } else if (current != texture) {
                original = current;
            }
            field.set(now, texture);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    protected void onDisable() {
        if (info != null && field != null) {
            try {
                field.set(info, original);
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }
        info = null;
    }

    /**
     * A cape texture is 2:1 (64x32 or a multiple): used as it is. Any other picture is drawn over both faces of a dark
     * cape, so a logo or a photo works too.
     */
    public static BufferedImage shape(BufferedImage image) {
        if (image.getWidth() == image.getHeight() * 2) {
            return image;
        }
        int k = 16;
        BufferedImage cape = new BufferedImage(64 * k, 32 * k, BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D g = cape.createGraphics();
        g.setColor(new java.awt.Color(0x1A1A20));
        g.fillRect(0, 0, 64 * k, 32 * k);
        g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        for (int left : new int[] {1, 12}) {
            g.drawImage(image, left * k, k, 10 * k, 16 * k, null);
        }
        g.dispose();
        return cape;
    }

    /** The OptiFine cape of this name, from OptiFine's server, once; none if there is none. */
    private void optifine() {
        if (downloading) {
            return;
        }
        downloading = true;
        String name = mc.getSession().getUsername();
        Thread t = new Thread(() -> {
            try {
                java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL("http://s.optifine.net/capes/" + name + ".png").openConnection();
                c.setConnectTimeout(5000);
                c.setReadTimeout(5000);
                BufferedImage image = c.getResponseCode() == 200 ? ImageIO.read(c.getInputStream()) : null;
                if (image != null) {
                    downloaded = optifineLayout(image);
                    loaded = -1;
                } else {
                    System.out.println("[corvid] no OptiFine cape for " + name);
                }
            } catch (java.io.IOException e) {
                System.out.println("[corvid] OptiFine cape: " + e);
            }
        }, "Corvid OptiFine cape");
        t.setDaemon(true);
        t.start();
    }

    /** OptiFine's capes are 46x22 (or a multiple): drawn at the top left of a 64x32 cape canvas, as OptiFine does. */
    public static BufferedImage optifineLayout(BufferedImage image) {
        int w = 64, h = 32;
        while (w < image.getWidth() || h < image.getHeight()) {
            w *= 2;
            h *= 2;
        }
        BufferedImage cape = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D g = cape.createGraphics();
        g.drawImage(image, 0, 0, null);
        g.dispose();
        return cape;
    }

    private ResourceLocation load() {
        BufferedImage image = own.index() == 2 ? downloaded : null;
        if (own.index() == 1) {
            File file = new File(mc.mcDataDir, "config/corvid/cape.png");
            try {
                image = file.isFile() ? ImageIO.read(file) : null;
                image = image == null ? null : shape(image);
            } catch (java.io.IOException e) {
                System.out.println("[corvid] cape.png: " + e);
            }
        }
        if (image == null && own.index() != 2) {
            image = corvid(color.argb());
        }
        if (image == null) {
            return original;
        }
        return mc.getTextureManager().getDynamicTextureLocation("corvid_cape", new DynamicTexture(image));
    }

    /**
     * Dark in its colour, with an edge and a V in it, in the cape layout: front at 1,1 and back at 12,1, each 10x16.
     * The launcher draws the same picture for its preview (cosmetics::corvid_cape): keep the two alike.
     */
    public static BufferedImage corvid(int argb) {
        int cr = argb >> 16 & 0xFF, cg = argb >> 8 & 0xFF, cb = argb & 0xFF, max = Math.max(1, Math.max(cr, Math.max(cg, cb)));
        int edgeColor = 0xFF000000 | (cr * 5 / 8) << 16 | (cg * 5 / 8) << 8 | cb * 5 / 8;
        BufferedImage image = new BufferedImage(64, 32, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 32; y++) {
            for (int x = 0; x < 64; x++) {
                int shade = 18 + (y * 2);
                int r = shade * (64 + 192 * cr / max) / 256, g = shade * (64 + 192 * cg / max) / 256, b = shade * (64 + 192 * cb / max) / 256;
                image.setRGB(x, y, 0xFF000000 | r << 16 | g << 8 | b);
            }
        }
        for (int face = 0; face < 2; face++) {
            int left = face == 0 ? 1 : 12;
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 10; x++) {
                    boolean edge = x == 0 || x == 9 || y == 15;
                    int d = Math.abs(2 * x - 9);
                    boolean v = y >= 3 && y <= 11 && Math.abs(d - (12 - y)) <= 1 && d <= 9;
                    if (edge || v) {
                        image.setRGB(left + x, 1 + y, edge ? edgeColor : 0xFF000000 | argb);
                    }
                }
            }
        }
        return image;
    }

    static Field field() throws NoSuchFieldException {
        for (String name : new String[] {"field_178862_f", "locationCape"}) {
            try {
                Field f = NetworkPlayerInfo.class.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException e) {
                continue;
            }
        }
        throw new NoSuchFieldException("NetworkPlayerInfo.locationCape");
    }
}
