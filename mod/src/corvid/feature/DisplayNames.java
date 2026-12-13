package corvid.feature;

import java.lang.ref.WeakReference;
import java.util.IdentityHashMap;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;

/**
 * The text over an entity's head (RendererLivingEntity.renderName): getDisplayName().getFormattedText() built once per
 * entity per tick instead of every frame. For a player that call fires Forge's name event, joins the team's prefix and
 * suffix and writes a new NBT tag for the hover text, on every frame for every player in view. A changed name shows
 * from the next tick.
 */
public final class DisplayNames {
    private static final IdentityHashMap<Entity, String> NAMES = new IdentityHashMap<Entity, String>();
    private static long time = Long.MIN_VALUE;
    private static WeakReference<World> world = new WeakReference<World>(null);
    public static long reused;

    private DisplayNames() {
    }

    public static String formatted(Entity entity) {
        World w = entity.worldObj;
        if (w == null || !Minecraft.getMinecraft().isCallingFromMinecraftThread()) {
            return entity.getDisplayName().getFormattedText();
        }
        long now = w.getTotalWorldTime();
        if (now != time || world.get() != w) {
            time = now;
            if (world.get() != w) {
                world = new WeakReference<World>(w);
            }
            NAMES.clear();
        }
        String name = NAMES.get(entity);
        if (name == null) {
            name = entity.getDisplayName().getFormattedText();
            NAMES.put(entity, name);
        } else {
            reused++;
        }
        return name;
    }
}
