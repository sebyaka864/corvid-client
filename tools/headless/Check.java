import java.lang.reflect.*; import java.util.*;
import net.minecraft.block.Block; import net.minecraft.block.state.IBlockState; import net.minecraft.init.*; import net.minecraft.util.*; import net.minecraft.world.*;
import net.minecraft.world.chunk.*; import net.minecraft.world.chunk.storage.*; import net.minecraft.world.gen.ChunkProviderServer; import net.minecraft.world.storage.WorldInfo;
/** Run by tools/check-headless.ps1 inside the game's class loader, with and without Corvid: prints what the two must agree on. */
public class Check {
    static sun.misc.Unsafe U;
    static void set(Object o, Class<?> owner, Class<?> type, int nth, Object v) {
        for (Field f : owner.getDeclaredFields()) if (f.getType() == type && !Modifier.isStatic(f.getModifiers()) && nth-- == 0) { U.putObject(o, U.objectFieldOffset(f), v); return; }
        throw new IllegalStateException(owner + " has no " + type);
    }
    static Object raw(Class<?> c) throws Exception { return U.allocateInstance(c); }
    static WorldServer world(WorldInfo info) throws Exception {
        WorldServer w = (WorldServer) raw(WorldServer.class);
        set(w, World.class, WorldProvider.class, 0, new WorldProviderSurface());
        set(w, World.class, WorldInfo.class, 0, info);
        set(w, World.class, net.minecraft.profiler.Profiler.class, 0, new net.minecraft.profiler.Profiler());
        set(w, World.class, Random.class, 0, new Random(5));
        return w;
    }
    public static void main(String[] a) throws Throwable {
        Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe"); f.setAccessible(true); U = (sun.misc.Unsafe) f.get(null);
        Bootstrap.register();
        tick();
        unload();
        titleTwice();
    }
    /** The game over screen's "Title screen" clicked again after the world is gone. */
    static void titleTwice() throws Exception {
        Object screen = raw(net.minecraft.client.gui.GuiGameOver.class);
        set(screen, net.minecraft.client.gui.GuiScreen.class, net.minecraft.client.Minecraft.class, 0, raw(net.minecraft.client.Minecraft.class));
        for (boolean yes : new boolean[] {true, false}) {
            String r = "nothing";
            try { ((net.minecraft.client.gui.GuiGameOver) screen).confirmClicked(yes, 0); } catch (NullPointerException e) { r = "crash"; }
            System.out.println("CHECK title screen clicked twice (" + yes + "): " + r);
        }
    }
    static final class Kept extends HashSet<ChunkCoordIntPair> { public void clear() { } }
    static void tick() throws Exception {
        WorldInfo info = new WorldInfo(new net.minecraft.nbt.NBTTagCompound()); info.setTerrainType(WorldType.DEFAULT);
        final WorldServer w = world(info);
        final List<String> asked = new ArrayList<String>();
        set(w, World.class, IChunkProvider.class, 0, Proxy.newProxyInstance(Check.class.getClassLoader(), new Class<?>[] {IChunkProvider.class}, new InvocationHandler() {
            public Object invoke(Object p, Method m, Object[] x) {
                if (m.getReturnType() == Chunk.class && x.length == 2) { asked.add(x[0] + "," + x[1]); return new Chunk(w, (Integer) x[0], (Integer) x[1]); }
                return m.getReturnType() == boolean.class ? (Object) true : null;
            }}));
        ChunkProviderServer cps = (ChunkProviderServer) raw(ChunkProviderServer.class); LongHashMap<Chunk> map = new LongHashMap<Chunk>();
        set(cps, ChunkProviderServer.class, LongHashMap.class, 0, map); w.theChunkProviderServer = cps;
        for (Field g : World.class.getDeclaredFields()) if (g.getType() == List.class && !Modifier.isStatic(g.getModifiers())) U.putObject(w, U.objectFieldOffset(g), new ArrayList<Object>());
        Kept near = new Kept(); for (int x = 0; x < 4; x++) near.add(new ChunkCoordIntPair(x, 0));
        set(w, World.class, Set.class, 0, near);
        Method wait = corvid.feature.WorldLoad.class.getDeclaredMethod("wait", WorldServer.class, int.class, int.class); wait.setAccessible(true);
        wait.invoke(null, w, 1, 0); wait.invoke(null, w, 2, 0); map.add(ChunkCoordIntPair.chunkXZ2Int(2, 0), new Chunk(w, 2, 0));
        Method ub = null; for (Method m : WorldServer.class.getDeclaredMethods()) if (m.getName().equals("func_147456_g")) ub = m;
        ub.setAccessible(true); ub.invoke(w); Collections.sort(asked);
        System.out.println("CHECK tick asked for " + asked + " (1,0 is queued; 2,0 is queued but already there)");
    }
    static void unload() throws Exception {
        for (int run = 0; run < 3; run++) for (final int chunks : new int[] {1, 100}) {
            final WorldServer w = world(new WorldInfo(new net.minecraft.nbt.NBTTagCompound()));
            Random r = new Random(3); TreeSet<NextTickListEntry> tree = new TreeSet<NextTickListEntry>();
            for (int i = 0; i < 40000; i++) { NextTickListEntry e = new NextTickListEntry(new BlockPos(r.nextInt(640) - 160, r.nextInt(256), r.nextInt(640) - 160), Blocks.water); e.setScheduledTime(r.nextInt(50)); tree.add(e); }
            set(w, WorldServer.class, TreeSet.class, 0, tree);
            for (Field g : World.class.getDeclaredFields()) if (g.getType() == List.class && !Modifier.isStatic(g.getModifiers())) U.putObject(w, U.objectFieldOffset(g), new ArrayList<Object>());
            for (Field g : WorldServer.class.getDeclaredFields()) if (g.getType() == List.class && !Modifier.isStatic(g.getModifiers())) U.putObject(w, U.objectFieldOffset(g), new ArrayList<Object>());
            ChunkProviderServer cps = (ChunkProviderServer) raw(ChunkProviderServer.class); LongHashMap<Chunk> map = new LongHashMap<Chunk>(); Set<Long> dropped = new LinkedHashSet<Long>();
            final long[] sum = {7}; final int[] found = {0};
            set(cps, ChunkProviderServer.class, LongHashMap.class, 0, map); set(cps, ChunkProviderServer.class, Set.class, 0, dropped); set(cps, ChunkProviderServer.class, List.class, 0, new ArrayList<Object>()); set(cps, ChunkProviderServer.class, WorldServer.class, 0, w);
            set(cps, ChunkProviderServer.class, IChunkLoader.class, 0, new IChunkLoader() {
                public Chunk loadChunk(World q, int x, int z) { return null; }
                public void saveChunk(World q, Chunk c) { List<NextTickListEntry> l = w.getPendingBlockUpdates(c, false); if (l != null) for (NextTickListEntry e : l) { found[0]++; sum[0] = sum[0] * 31 + e.position.hashCode() + e.scheduledTime; } else sum[0] = sum[0] * 31 + 1; }
                public void saveExtraChunkData(World q, Chunk c) { } public void chunkTick() { } public void saveExtraData() { }});
            set(cps, ChunkProviderServer.class, IChunkProvider.class, 0, Proxy.newProxyInstance(Check.class.getClassLoader(), new Class<?>[] {IChunkProvider.class}, new InvocationHandler() {
                public Object invoke(Object p, Method m, Object[] x) { return m.getReturnType() == boolean.class ? (Object) true : null; }}));
            w.theChunkProviderServer = cps;
            for (int i = 0; i < chunks; i++) { Chunk c = new Chunk(w, i % 10, i / 10); long key = ChunkCoordIntPair.chunkXZ2Int(c.xPosition, c.zPosition); map.add(key, c); dropped.add(key); }
            long t = System.nanoTime(); cps.unloadQueuedChunks(); double ms = (System.nanoTime() - t) / 1e6;
            System.out.printf(Locale.ROOT, "CHECK unload %d chunks: saved %d updates, checksum %x, %.2f ms%n", chunks, found[0], sum[0], ms);
        }
    }
}
