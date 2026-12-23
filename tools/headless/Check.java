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
        faces();
        views();
        titleTwice();
        crowd();
        beam();
        tags();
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
    /** FaceOrder: the same quads after grouping, and from any place every quad that shows its front is in a piece. */
    static void faces() throws Exception {
        Class<?> c = Class.forName("corvid.feature.FaceOrder"); Method sort = c.getDeclaredMethod("sort", java.nio.IntBuffer.class, int.class, int.class);
        Method pieces = c.getDeclaredMethod("pieces", int.class, double.class, double.class, double.class, int[].class, int[].class, int.class); sort.setAccessible(true); pieces.setAccessible(true);
        Random r = new Random(2); int quads = 600, lost = 0, hidden = 0; float[][] at = new float[quads][12]; java.nio.IntBuffer data = java.nio.IntBuffer.allocate(quads * 28);
        for (int q = 0; q < quads; q++) {
            int axis = r.nextInt(3), plane = r.nextInt(17), a = r.nextInt(16), b = r.nextInt(16); boolean back = r.nextBoolean(), slanted = r.nextInt(5) == 0;
            for (int i = 0; i < 4; i++) {
                int k = back ? 3 - i : i; at[q][i * 3 + axis] = plane + (slanted && k > 1 ? 1 : 0); at[q][i * 3 + (axis + 1) % 3] = a + (k == 1 || k == 2 ? 1 : 0); at[q][i * 3 + (axis + 2) % 3] = b + (k > 1 ? 1 : 0);
                for (int j = 0; j < 7; j++) data.put(j < 3 ? Float.floatToRawIntBits(at[q][i * 3 + j]) : q);
            }
        }
        data.rewind(); Object order = sort.invoke(null, data, quads * 4, 7); Set<Integer> kept = new HashSet<Integer>(); for (int q = 0; q < quads; q++) kept.add(data.get(q * 28 + 3));
        for (int view = 0; view < 200; view++) {
            double[] eye = {r.nextInt(480) / 10.0 - 16, r.nextInt(480) / 10.0 - 16, r.nextInt(480) / 10.0 - 16}; int[] firsts = new int[9], sizes = new int[9]; BitSet drawn = new BitSet();
            int n = (Integer) pieces.invoke(order, 0, eye[0], eye[1], eye[2], firsts, sizes, 0); for (int i = 0; i < n; i++) drawn.set(firsts[i] / 4, (firsts[i] + sizes[i]) / 4);
            for (int q = 0; q < quads; q++) {
                float[] v = at[data.get(q * 28 + 3)]; double[] s = new double[3], t = new double[3], e = new double[3]; for (int j = 0; j < 3; j++) { s[j] = v[3 + j] - v[j]; t[j] = v[6 + j] - v[j]; e[j] = eye[j] - v[j]; }
                boolean front = (s[1] * t[2] - s[2] * t[1]) * e[0] + (s[2] * t[0] - s[0] * t[2]) * e[1] + (s[0] * t[1] - s[1] * t[0]) * e[2] > 0; if (front && !drawn.get(q)) lost++; if (!drawn.get(q)) hidden++;
            }
        }
        System.out.println("CHECK faces: " + kept.size() + " quads kept, " + lost + " lost, skips some " + (hidden > 0));
    }
    /** ChunkSearch.inside: when it says a view is inside the one the lists are for, no block seen in it is outside that one. */
    static void views() throws Exception {
        Class<?> c = Class.forName("corvid.feature.ChunkSearch"); Method inside = c.getDeclaredMethod("inside", float[][].class, double.class, double.class, double.class, double.class); inside.setAccessible(true);
        Field last = c.getDeclaredField("LAST"), high = c.getDeclaredField("countY"); last.setAccessible(true); high.setAccessible(true); high.setInt(null, 16); float[][] wide = (float[][]) last.get(null);
        Random r = new Random(4); int yes = 0, no = 0, lost = 0;
        for (int t = 0; t < 4000; t++) {
            float[][] p = new float[6][4]; double turn = r.nextDouble() * 0.03; double[] move = {r.nextGaussian() / 4, r.nextGaussian() / 4, r.nextGaussian() / 4};
            for (int i = 0; i < 6; i++) {
                double a = r.nextDouble() * 6.3, b = r.nextDouble() * 3 - 1.5, d = r.nextDouble() * 4 - 1; double[][] n = {{Math.cos(a) * Math.cos(b), Math.sin(b), Math.sin(a) * Math.cos(b)}, {Math.cos(a + turn) * Math.cos(b), Math.sin(b), Math.sin(a + turn) * Math.cos(b)}};
                for (int j = 0; j < 3; j++) { wide[i][j] = (float) n[0][j]; p[i][j] = (float) n[1][j]; } wide[i][3] = (float) d + 2; p[i][3] = (float) d;
            }
            for (int j = 0; j < 3; j++) { Field f = c.getDeclaredField(new String[] {"lastX", "lastY", "lastZ"}[j]); f.setAccessible(true); f.setDouble(null, 80 - move[j]); }
            if (!(Boolean) inside.invoke(null, p, 80.0, 80.0, 80.0, 120.0)) { no++; continue; }
            yes++;
            for (int q = 0; q < 200; q++) {
                double[] at = {r.nextInt(241) - 120, r.nextInt(257) - 80, r.nextInt(241) - 120};
                for (int i = 0; i < 6; i++) {
                    double here = p[i][3], there = wide[i][3]; for (int j = 0; j < 3; j++) { here += p[i][j] * at[j]; there += wide[i][j] * (at[j] + move[j]); }
                    if (here > 0 && there <= 0) lost++;
                }
            }
        }
        System.out.println("CHECK views: " + lost + " blocks lost, some inside " + (yes > 100) + ", some not " + (no > 100));
    }
    /** The client world's chunks around a crowd, some of it moving: the same set in the same order as the game's own loop makes. */
    static void crowd() throws Exception {
        net.minecraft.client.Minecraft mc = (net.minecraft.client.Minecraft) raw(net.minecraft.client.Minecraft.class);
        for (Field f : net.minecraft.client.Minecraft.class.getDeclaredFields()) if (f.getType() == net.minecraft.client.Minecraft.class) { f.setAccessible(true); f.set(null, mc); }
        mc.gameSettings = (net.minecraft.client.settings.GameSettings) raw(net.minecraft.client.settings.GameSettings.class); mc.gameSettings.renderDistanceChunks = 16;
        World w = (World) raw(net.minecraft.client.multiplayer.WorldClient.class); Set<Object> active = new HashSet<Object>(); List<Object> players = new ArrayList<Object>();
        for (Field g : World.class.getDeclaredFields()) if (g.getType() == List.class && !Modifier.isStatic(g.getModifiers())) U.putObject(w, U.objectFieldOffset(g), players);
        for (Field g : World.class.getDeclaredFields()) if (g.getType() == boolean.class && Modifier.isFinal(g.getModifiers())) U.putBoolean(w, U.objectFieldOffset(g), true);
        set(w, World.class, Set.class, 0, active); set(w, World.class, Random.class, 0, new Random(1)); set(w, World.class, net.minecraft.profiler.Profiler.class, 0, new net.minecraft.profiler.Profiler()); set(w, net.minecraft.client.multiplayer.WorldClient.class, net.minecraft.client.Minecraft.class, 0, mc);
        set(w, World.class, WorldProvider.class, 0, new WorldProviderSurface());
        set(w, World.class, IChunkProvider.class, 0, Proxy.newProxyInstance(Check.class.getClassLoader(), new Class<?>[] {IChunkProvider.class}, new InvocationHandler() {
            public Object invoke(Object p, Method m, Object[] x) { return m.getReturnType() == boolean.class ? (Object) false : null; }}));
        Random r = new Random(9); long hash = 0, took = 0; int most = 0;
        Method tick = null; for (Method m : World.class.getDeclaredMethods()) if (m.getName().equals("func_72903_x")) tick = m; tick.setAccessible(true);
        for (int t = 0; t < 400; t++) {
            int n = t < 200 ? 100 : r.nextInt(12); while (players.size() > n) players.remove(players.size() - 1);
            while (players.size() < n) { net.minecraft.entity.Entity e = (net.minecraft.entity.Entity) raw(net.minecraft.client.entity.EntityOtherPlayerMP.class); e.posX = r.nextInt(300) - 150; e.posZ = r.nextInt(300) - 150; players.add(e); }
            for (Object o : players) { net.minecraft.entity.Entity e = (net.minecraft.entity.Entity) o; e.posX += r.nextGaussian() / 4; e.posZ += r.nextGaussian() / 4; if (t > 300 && r.nextInt(40) == 0) e.posX += r.nextInt(3) == 0 ? 60000 : 900; }
            mc.gameSettings.renderDistanceChunks = t < 200 ? 16 : 2 + r.nextInt(31); long from = System.nanoTime(); tick.invoke(w); if (t >= 100 && t < 200) took += System.nanoTime() - from; for (Object o : active) hash = hash * 31 + o.toString().hashCode(); most = Math.max(most, active.size());
        }
        System.out.printf(Locale.ROOT, "CHECK crowd: %d chunks at most, in order %x, %.0f us a tick%n", most, hash, took / 1e5);
    }
    /** A beacon is left out only when no point of its beam is in view. */
    static void beam() throws Exception {
        net.minecraft.client.renderer.culling.ClippingHelper h = new net.minecraft.client.renderer.culling.ClippingHelper(); net.minecraft.client.renderer.culling.Frustum view = new net.minecraft.client.renderer.culling.Frustum(h);
        net.minecraft.tileentity.TileEntityBeacon beacon = new net.minecraft.tileentity.TileEntityBeacon(); Random r = new Random(6); int left = 0, lost = 0, shown = 0;
        for (int t = 0; t < 20000; t++) {
            double yaw = r.nextDouble() * 6.3, pitch = r.nextDouble() * 3 - 1.5, half = 0.4 + r.nextDouble() * 0.4; double[] f = {Math.cos(yaw) * Math.cos(pitch), Math.sin(pitch), Math.sin(yaw) * Math.cos(pitch)}, side = {-Math.sin(yaw), 0, Math.cos(yaw)}, up = {-Math.cos(yaw) * Math.sin(pitch), Math.cos(pitch), -Math.sin(yaw) * Math.sin(pitch)};
            for (int i = 0; i < 6; i++) { double a = i < 4 ? Math.sin(half) : i == 4 ? 1 : -1, b = i < 4 ? (i % 2 == 0 ? 1 : -1) * Math.cos(half) : 0; for (int j = 0; j < 3; j++) h.frustum[i][j] = (float) (f[j] * a + (i < 2 ? side : up)[j] * b); h.frustum[i][3] = i == 4 ? -0.05f : i == 5 ? 512 : 0; }
            double[] eye = {r.nextInt(300) - 150, r.nextInt(120), r.nextInt(300) - 150}; view.setPosition(eye[0], eye[1], eye[2]); BlockPos at = new BlockPos(r.nextInt(300) - 150, r.nextInt(120), r.nextInt(300) - 150); beacon.setPos(at);
            corvid.feature.Particles.camera(view); if (corvid.feature.OptiFineCalls.tileInPass(beacon, null, new Object[] {0})) { shown++; continue; }
            left++; for (int y = at.getY(); y <= 256; y++) for (int c = 0; c < 4; c++) { boolean in = true; double[] p = {at.getX() + c % 2 - eye[0], y - eye[1], at.getZ() + c / 2 - eye[2]}; for (float[] q : h.frustum) in &= q[0] * p[0] + q[1] * p[1] + q[2] * p[2] + q[3] > 0; if (in) lost++; }
        }
        System.out.println("CHECK beam: " + lost + " points in view lost, left out more than half " + (left > shown) + ", some drawn " + (shown > 100));
    }
    /** NameTags: a tag's letters are kept by the font picture they are on; one on no known picture leaves the tag to the game. */
    static void tags() throws Exception {
        Class<?> c = corvid.feature.NameTags.class; Field into = c.getDeclaredField("into"), spoiled = c.getDeclaredField("spoiled"); into.setAccessible(true); spoiled.setAccessible(true); List<Object> groups = new ArrayList<Object>(); into.set(null, groups);
        Method quad = c.getDeclaredMethod("vanillaQuad", float[].class, float[].class, float[].class, float[].class, int[].class, int.class, Object.class), line = c.getDeclaredMethod("line", float.class, float.class, float.class); quad.setAccessible(true); line.setAccessible(true);
        float[] at = new float[4]; int[] order = {0, 1, 3, 2}; for (int i = 0; i < 40; i++) { quad.invoke(null, at, at, at, at, order, -1, new ResourceLocation(i % 3 == 0 ? "unicode_page_27.png" : "ascii.png")); line.invoke(null, i * 6f, i * 6f + 6, 4f); }
        String sizes = ""; for (Object g : groups) { Field n = g.getClass().getDeclaredField("count"), t = g.getClass().getDeclaredField("texture"); n.setAccessible(true); t.setAccessible(true); sizes += t.get(g) + " " + n.get(g) + ", "; }
        boolean before = spoiled.getBoolean(null); quad.invoke(null, at, at, at, at, order, -1, null); System.out.println("CHECK tags: " + sizes + "left to the game " + before + " then " + spoiled.get(null)); spoiled.set(null, false); into.set(null, null);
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
