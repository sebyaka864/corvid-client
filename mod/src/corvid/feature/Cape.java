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
 * A cape on your own player: Corvid's, or the one you shared from the launcher's Accounts page (saved as
 * config/corvid/cape.png; Corvid players see it through SharedCapes).
 * Minecraft shows capes only with Skin Customization → Cape on.
 */
public final class Cape extends Module {
    private final Setting own = add(Setting.choice("style", "Cape", 0, "Corvid", "Yours (from the launcher)"));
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
