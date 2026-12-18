package corvid.feature;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.IdentityHashMap;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.SkinManager;
import net.minecraft.util.ResourceLocation;

/**
 * A player head's skin: TileEntitySkullRenderer.renderSkull asks SkinManager.loadSkin for it on every frame, which
 * makes the texture's name again from its URL each time (a fiftieth of a lobby frame with heads on NPCs). The texture
 * object comes from SkinManager's own cache, the same one frame after frame, so its name is kept by that object, and
 * used while the texture is still loaded; otherwise loadSkin runs as before. See ScreenTransformer#skullSkins.
 */
public final class SkullSkins {
    private static final IdentityHashMap<Object, ResourceLocation> NAMES = new IdentityHashMap<Object, ResourceLocation>();
    private static final MethodHandle LOAD = load();
    public static long hits, misses;

    private SkullSkins() {
    }

    private static MethodHandle load() {
        try {
            Class<?> texture = Class.forName("com.mojang.authlib.minecraft.MinecraftProfileTexture");
            Class<?> type = Class.forName("com.mojang.authlib.minecraft.MinecraftProfileTexture$Type");
            for (String name : new String[] {"func_152792_a", "loadSkin"}) {
                try {
                    return MethodHandles.lookup().findVirtual(SkinManager.class, name, MethodType.methodType(ResourceLocation.class, texture, type))
                            .asType(MethodType.methodType(ResourceLocation.class, SkinManager.class, Object.class, Object.class));
                } catch (NoSuchMethodException ignored) {
                }
            }
        } catch (Throwable e) {
            System.out.println("[corvid] head skins left as they were: " + e);
        }
        return null;
    }

    /** SkinManager.loadSkin(texture, type) as the head renderer calls it. */
    public static ResourceLocation loadSkin(SkinManager skins, Object texture, Object type) throws Throwable {
        Minecraft mc = Minecraft.getMinecraft();
        if (texture != null && mc.isCallingFromMinecraftThread()) {
            ResourceLocation kept = NAMES.get(texture);
            if (kept != null && mc.getTextureManager().getTexture(kept) != null) {
                hits++;
                return kept;
            }
        }
        misses++;
        ResourceLocation name = (ResourceLocation) LOAD.invokeExact(skins, texture, type);
        if (texture != null && mc.isCallingFromMinecraftThread()) {
            if (NAMES.size() > 1024) {
                NAMES.clear();
            }
            NAMES.put(texture, name);
        }
        return name;
    }

    public static boolean ready() {
        return LOAD != null;
    }
}
