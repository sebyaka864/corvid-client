package modern189.ports;

import java.io.File;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Bootstrap;
import net.minecraft.profiler.Profiler;
import net.minecraft.util.BlockPos;
import net.minecraft.util.IProgressUpdate;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.storage.SaveHandlerMP;
import net.minecraft.world.storage.WorldInfo;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.relauncher.FMLInjectionData;
import net.minecraftforge.fml.relauncher.FMLRelaunchLog;
import net.minecraftforge.fml.relauncher.Side;

/** The game's registries, a world of empty chunks and a player, with no window and no loader: for the ports' tests. */
public final class Headless {
    private Headless() {
    }

    /** Returns an empty folder that stands for the game's. */
    public static File start() throws Exception {
        File folder = Files.createTempDirectory("port-check").toFile();
        set(FMLInjectionData.class, null, "minecraftHome", folder);
        set(FMLRelaunchLog.class, null, "side", Side.SERVER);
        Loader loader = allocate(Loader.class);
        set(Loader.class, loader, "namedMods", new HashMap<String, Object>());
        set(Loader.class, null, "instance", loader);
        Bootstrap.register();
        return folder;
    }

    public static World world() {
        World world = new EmptyWorld();
        world.initialize(new WorldSettings(1, WorldSettings.GameType.SURVIVAL, false, false, WorldType.FLAT));
        return world;
    }

    public static EntityPlayer player(World world) {
        EntityPlayer player = new EntityPlayer(world, new GameProfile(new UUID(0, 1), "Test")) {
            @Override
            public boolean isSpectator() {
                return false;
            }
        };
        player.capabilities.allowEdit = true;
        return player;
    }

    /** An object whose constructor does not run. */
    @SuppressWarnings("unchecked")
    public static <T> T allocate(Class<T> type) throws Exception {
        Field unsafe = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
        unsafe.setAccessible(true);
        return (T) unsafe.getType().getMethod("allocateInstance", Class.class).invoke(unsafe.get(null), type);
    }

    public static void set(Class<?> owner, Object on, String name, Object value) throws Exception {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        field.set(on, value);
    }

    private static final class EmptyWorld extends World {
        EmptyWorld() {
            super(new SaveHandlerMP(), new WorldInfo(new WorldSettings(1, WorldSettings.GameType.SURVIVAL, false, false, WorldType.FLAT), "test"),
                    new WorldProviderSurface(), new Profiler(), false);
            provider.registerWorld(this);
            chunkProvider = createChunkProvider();
            getWorldInfo().setWorldTime(6000);
            calculateInitialSkylight();
        }

        @Override
        protected int getRenderDistanceChunks() {
            return 8;
        }

        @Override
        protected IChunkProvider createChunkProvider() {
            return new EmptyChunks(this);
        }
    }

    private static final class EmptyChunks implements IChunkProvider {
        private final World world;
        private final Map<Long, Chunk> chunks = new HashMap<>();

        EmptyChunks(World world) {
            this.world = world;
        }

        @Override
        public boolean chunkExists(int x, int z) {
            return chunks.containsKey((long) x << 32 | z & 0xFFFFFFFFL);
        }

        @Override
        public Chunk provideChunk(int x, int z) {
            long key = (long) x << 32 | z & 0xFFFFFFFFL;
            Chunk chunk = chunks.get(key);
            if (chunk == null) {
                chunks.put(key, chunk = new Chunk(world, x, z));
                chunk.generateSkylightMap();
                chunk.setChunkLoaded(true);
            }
            return chunk;
        }

        @Override
        public Chunk provideChunk(BlockPos pos) {
            return provideChunk(pos.getX() >> 4, pos.getZ() >> 4);
        }

        @Override
        public void populate(IChunkProvider provider, int x, int z) {
        }

        @Override
        public boolean func_177460_a(IChunkProvider provider, Chunk chunk, int x, int z) {
            return false;
        }

        @Override
        public boolean saveChunks(boolean all, IProgressUpdate progress) {
            return true;
        }

        @Override
        public boolean unloadQueuedChunks() {
            return false;
        }

        @Override
        public boolean canSave() {
            return false;
        }

        @Override
        public String makeString() {
            return "empty";
        }

        @Override
        public List<BiomeGenBase.SpawnListEntry> getPossibleCreatures(EnumCreatureType type, BlockPos pos) {
            return null;
        }

        @Override
        public BlockPos getStrongholdGen(World in, String name, BlockPos pos) {
            return null;
        }

        @Override
        public int getLoadedChunkCount() {
            return chunks.size();
        }

        @Override
        public void recreateStructures(Chunk chunk, int x, int z) {
        }

        @Override
        public void saveExtraData() {
        }
    }
}
