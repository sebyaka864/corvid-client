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
 * A cape on your own player, seen only by you (other players see your Minecraft cape, if any). It uses
 * config/corvid/cape.png (64x32, the usual cape layout) if there is one, otherwise Corvid's.
 * Minecraft shows capes only with Skin Customization → Cape on.
 */
public final class Cape extends Module {
    private final Setting own = add(Setting.choice("style", "Cape", 0, "Corvid", "Your own image"));
    private final Setting choose = add(Setting.bool("choose", "Choose an image...", false));
    private volatile boolean picked;
    private Field field;
    private ResourceLocation texture;
    private int loaded = -1;
    private NetworkPlayerInfo info;
    private ResourceLocation original;

    public Cape() {
        super("cape", "Cape", "A cape on yourself, visible only to you", false);
        category = "Visual";
    }

    @Override
    public void tick() {
        NetworkPlayerInfo now = mc.getNetHandler() == null ? null : mc.getNetHandler().getPlayerInfo(mc.thePlayer.getUniqueID());
        if (now == null) {
            return;
        }
        try {
            if (field == null) {
                field = field();
            }
            if (choose.on()) {
                choose.set(0);
                pick();
            }
            if (picked) {
                picked = false;
                loaded = -1;
            }
            if (loaded != own.index()) {
                texture = load();
                loaded = own.index();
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

    /** A file dialog on its own thread (the game keeps drawing); the image chosen is copied to config/corvid/cape.png. */
    private void pick() {
        Thread t = new Thread(() -> {
            java.awt.Frame owner = new java.awt.Frame();
            owner.setAlwaysOnTop(true);
            java.awt.FileDialog dialog = new java.awt.FileDialog(owner, "Choose a cape image", java.awt.FileDialog.LOAD);
            dialog.setFilenameFilter((dir, name) -> name.toLowerCase().matches(".*\\.(png|jpe?g|gif|bmp)"));
            dialog.setFile("*.png;*.jpg;*.jpeg;*.gif;*.bmp");
            dialog.setVisible(true);
            String file = dialog.getFile();
            File chosen = file == null ? null : new File(dialog.getDirectory(), file);
            owner.dispose();
            if (chosen != null) {
                use(chosen);
            }
        }, "corvid cape picker");
        t.setDaemon(true);
        t.start();
    }

    /** Copies an image as the cape and switches to it; any picture works, see shape. */
    public void use(File chosen) {
        try {
            BufferedImage image = ImageIO.read(chosen);
            if (image == null) {
                System.out.println("[corvid] cape: not an image: " + chosen.getName());
                return;
            }
            File target = new File(mc.mcDataDir, "config/corvid/cape.png");
            target.getParentFile().mkdirs();
            ImageIO.write(image, "png", target);
            own.set(1);
            corvid.Config.save();
            picked = true;
        } catch (java.io.IOException e) {
            System.out.println("[corvid] cape: " + e);
        }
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

    private ResourceLocation load() {
        BufferedImage image = null;
        if (own.index() == 1) {
            File file = new File(mc.mcDataDir, "config/corvid/cape.png");
            try {
                image = file.isFile() ? ImageIO.read(file) : null;
                image = image == null ? null : shape(image);
            } catch (java.io.IOException e) {
                System.out.println("[corvid] cape.png: " + e);
            }
        }
        if (image == null) {
            image = corvid();
        }
        return mc.getTextureManager().getDynamicTextureLocation("corvid_cape", new DynamicTexture(image));
    }

    /** Dark with a red edge and a red V, in the cape layout: front at 1,1 and back at 12,1, each 10x16. */
    private static BufferedImage corvid() {
        BufferedImage image = new BufferedImage(64, 32, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 32; y++) {
            for (int x = 0; x < 64; x++) {
                int shade = 18 + (y * 2);
                image.setRGB(x, y, 0xFF000000 | shade << 16 | (shade / 3) << 8 | (shade / 3));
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
                        image.setRGB(left + x, 1 + y, edge ? 0xFF8E1A24 : 0xFFE0303C);
                    }
                }
            }
        }
        return image;
    }

    private static Field field() throws NoSuchFieldException {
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
