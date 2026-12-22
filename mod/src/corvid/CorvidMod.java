package corvid;

import org.lwjgl.opengl.Display;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.FMLClientHandler;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;

/**
 * Corvid: HUD mods, toggle sprint, zoom and the other client features, built on modern189 and started by its
 * launcher. Client only: a server sees a Forge client with one more mod it does not need to have.
 */
@Mod(modid = "corvid", name = "Corvid", version = Version.VALUE, clientSideOnly = true,
        acceptableRemoteVersions = "*", acceptedMinecraftVersions = "[1.8.9]", guiFactory = "corvid.gui.GuiFactory")
public final class CorvidMod {
    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        Config.load(event.getModConfigurationDirectory());
        Modules.waypoints.load(event.getModConfigurationDirectory());
        skipEntityIdZero();
    }

    /**
     * A shooter with entity id 0 makes the arrow's spawn packet carry no speed (data 0 means "no shooter"), so in
     * singleplayer, where the player is often the first entity, our arrows hung in front of us until the server moved them.
     */
    private static void skipEntityIdZero() {
        try {
            java.lang.reflect.Field next;
            try {
                next = net.minecraft.entity.Entity.class.getDeclaredField("field_70152_a");
            } catch (NoSuchFieldException e) {
                next = net.minecraft.entity.Entity.class.getDeclaredField("nextEntityID");
            }
            next.setAccessible(true);
            if (next.getInt(null) == 0) {
                next.setInt(null, 1);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            System.out.println("[corvid] entity ids not moved off 0: " + e);
        }
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        Keys.register();
        ((net.minecraft.client.resources.IReloadableResourceManager) net.minecraft.client.Minecraft.getMinecraft().getResourceManager())
                .registerReloadListener(new net.minecraft.client.resources.IResourceManagerReloadListener() {
                    @Override
                    public void onResourceManagerReload(net.minecraft.client.resources.IResourceManager manager) {
                        corvid.feature.ItemModelCache.clear();
                        corvid.feature.BlockModelCache.clear();
                        corvid.feature.ModelBatch.clear();
                        corvid.feature.FontBatch.clear();
                        corvid.theme.Tint.reloaded();
                        corvid.theme.Menus.packChanged();
                    }
                });
        Events events = new Events();
        MinecraftForge.EVENT_BUS.register(events);
        MinecraftForge.EVENT_BUS.register(Events.NAME_TAGS);
        if (FMLCommonHandler.instance().bus() != MinecraftForge.EVENT_BUS) {
            FMLCommonHandler.instance().bus().register(events);
        }
        ExtraEvents extra = new ExtraEvents();
        MinecraftForge.EVENT_BUS.register(extra);
        if (FMLCommonHandler.instance().bus() != MinecraftForge.EVENT_BUS) {
            FMLCommonHandler.instance().bus().register(extra);
        }
        FMLCommonHandler.instance().bus().register(corvid.feature.WorldLoad.EVENTS);
        FMLCommonHandler.instance().bus().register(corvid.feature.Reloads.EVENTS);
        Display.setTitle("Corvid 1.8.9");
        corvid.theme.Menus.ready = true;
        try {
            corvid.theme.Menus.window();
            corvid.theme.Menus.warmArt();
        } catch (RuntimeException | LinkageError e) {
            System.out.println("[corvid] window title and icon: " + e);
        }
        SelfTest.registerIfAsked();
    }
}
