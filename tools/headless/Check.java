import java.lang.reflect.*; import java.util.*; import org.lwjgl.opengl.GL11;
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
        sky();
        lightRound();
        torches();
        text();
        near();
        again();
        stands();
        touched();
        kept();
        slide();
        vertices();
        boxes();
        System.out.println("CHECK " + panels); System.out.println("CHECK " + walk); typed();
    }
    /** Name tags about to be walked through are left out, and only those; so is a player around the camera. */
    static void near() throws Exception {
        StringBuilder out = new StringBuilder(); Random r = new Random(4); int wrong = 0;
        for (int i = 0; i < 2000; i++) {
            float yaw = r.nextFloat() * 720 - 360, pitch = r.nextFloat() * 180 - 90; double d = r.nextDouble() * 4 - 1, up = r.nextDouble() * 2 - 1, a = Math.toRadians(yaw), b = Math.toRadians(pitch);
            double x = -Math.sin(a) * Math.cos(b) * d - Math.sin(a) * Math.sin(b) * up, y = -Math.sin(b) * d + Math.cos(b) * up, z = Math.cos(a) * Math.cos(b) * d + Math.cos(a) * Math.sin(b) * up;
            if (corvid.feature.NameTags.near(x, y, z, yaw, pitch) != (d > 0 && d < 0.8)) wrong++;
        }
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft(); mc.gameSettings.thirdPersonView = 0; net.minecraft.client.renderer.entity.RenderManager rm = (net.minecraft.client.renderer.entity.RenderManager) raw(net.minecraft.client.renderer.entity.RenderManager.class); set(mc, net.minecraft.client.Minecraft.class, net.minecraft.client.renderer.entity.RenderManager.class, 0, rm);
        net.minecraft.client.entity.EntityPlayerSP me = (net.minecraft.client.entity.EntityPlayerSP) raw(net.minecraft.client.entity.EntityPlayerSP.class); set(mc, net.minecraft.client.Minecraft.class, net.minecraft.entity.Entity.class, 0, me); rm.viewerPosX = 10; rm.viewerPosY = 64; rm.viewerPosZ = 10;
        for (double off : new double[] {0, 0.3, 0.6, 2}) { net.minecraft.client.entity.EntityOtherPlayerMP o = (net.minecraft.client.entity.EntityOtherPlayerMP) raw(net.minecraft.client.entity.EntityOtherPlayerMP.class); o.posX = o.lastTickPosX = 10 + off; o.posY = o.lastTickPosY = 64; o.posZ = o.lastTickPosZ = 10; o.setEntityBoundingBox(new AxisAlignedBB(9.7 + off, 64, 9.7, 10.3 + off, 65.8, 10.3)); out.append(corvid.feature.Culling.around(o)).append(' '); }
        // Players on the move, against the box the game's own classes give.
        net.minecraft.client.entity.EntityOtherPlayerMP o = (net.minecraft.client.entity.EntityOtherPlayerMP) raw(net.minecraft.client.entity.EntityOtherPlayerMP.class); Random q = new Random(6); int inside = 0;
        for (int i = 0; i < 20000; i++) {
            o.posX = 9 + q.nextInt(9) * 0.25; o.posY = 63 + q.nextInt(9) * 0.25; o.posZ = 9 + q.nextInt(9) * 0.25; o.lastTickPosX = o.posX + q.nextInt(5) * 0.25 - 0.5; o.lastTickPosY = o.posY + q.nextInt(5) * 0.25 - 0.5; o.lastTickPosZ = o.posZ + q.nextInt(5) * 0.25 - 0.5; o.setEntityBoundingBox(new AxisAlignedBB(o.posX - 0.3, o.posY, o.posZ - 0.3, o.posX + 0.3, o.posY + 1.8, o.posZ + 0.3));
            boolean want = o.getEntityBoundingBox().addCoord(o.lastTickPosX - o.posX, o.lastTickPosY - o.posY, o.lastTickPosZ - o.posZ).expand(0.1, 0.1, 0.1).isVecInside(new Vec3(rm.viewerPosX, rm.viewerPosY + me.getEyeHeight(), rm.viewerPosZ)); if (want) inside++; if (corvid.feature.Culling.around(o) != want) wrong++;
        }
        if (inside < 1000 || inside > 19000) wrong++;
        // The camera at a known place around a turned and moved arm: its cubes are left out only within 2.5 pixels.
        int[] arm = {48, 48, -1, -2, -2, 4, 12, 4}; int bad = 0, close = 0; java.nio.FloatBuffer at = java.nio.FloatBuffer.allocate(16);
        for (int i = 0; i < 2000; i++) {
            double a = r.nextDouble() * 7, b = r.nextDouble() * 7, s = 0.9375, ca = Math.cos(a), sa = Math.sin(a), cb = Math.cos(b), sb = Math.sin(b); boolean in = true; double[] p = new double[3];
            for (int k = 0; k < 3; k++) { p[k] = r.nextDouble() * 24 - 8; in &= p[k] > arm[2 + k] - 2.5 && p[k] < arm[2 + k] + arm[5 + k] + 2.5; }
            double[][] c = {{-s * cb, -s * sa * sb, s * ca * sb}, {0, -s * ca, -s * sa}, {-s * sb, s * sa * cb, -s * ca * cb}};
            for (int row = 0; row < 3; row++) { double t = 0; for (int k = 0; k < 3; k++) { at.put(k * 4 + row, (float) c[k][row]); t -= c[k][row] * p[k] / 16; } at.put(12 + row, (float) t); }
            if (corvid.feature.SkinLayers.touching(at, arm) != in) bad++; if (in) close++;
        }
        // renderName on empty objects: left out it returns at once, and otherwise it runs into something missing.
        Method name = null; for (Method m : net.minecraft.client.renderer.entity.RendererLivingEntity.class.getDeclaredMethods()) if (m.getName().equals("func_177067_a") && m.getParameterTypes()[0] == net.minecraft.entity.EntityLivingBase.class) name = m;
        Sneaker s = (Sneaker) raw(Sneaker.class); s.height = 1.8f; Object render = raw(net.minecraft.client.renderer.entity.RenderPlayer.class); boolean[] left = new boolean[2]; Viewer eyes = (Viewer) raw(Viewer.class); rm.livingPlayer = eyes;
        for (int i = 0; i < 2; i++) try { name.invoke(render, s, 0.0, -0.68, i == 0 ? 0.4 : 3.0); left[i] = true; } catch (InvocationTargetException e) { if (!(e.getCause() instanceof NullPointerException)) throw e; }
        mc.gameSettings.thirdPersonView = 1; System.out.println("CHECK near: " + wrong + " tags wrong, players around the camera " + out + "itself " + corvid.feature.Culling.around(me) + ", sneaking name left out near " + left[0] + " far " + left[1] + ", skin cubes " + bad + " wrong of some " + (close > 50));
    }
    static class Stand extends net.minecraft.entity.item.EntityArmorStand { boolean on; Stand(World w) { super(w); on = true; } public void onDataWatcherUpdate(int id) { if (on) for (int i : new int[] {0, 3, 4, 10}) getDataWatcher().getWatchableObjectByte(i); } }
    static final class Me extends net.minecraft.client.entity.EntityPlayerSP { boolean ghost; Me() { super(null, null, null, null); } public boolean isSpectator() { return ghost; } }
    static final class Extra implements net.minecraft.client.renderer.entity.layers.LayerRenderer<net.minecraft.entity.EntityLivingBase> { public void doRenderLayer(net.minecraft.entity.EntityLivingBase e, float a, float b, float c, float d, float f, float g, float h) { } public boolean shouldCombineTextures() { return false; } }
    static String panels, walk;
    /** ScreenTransformer.typed: a call that fills an array becomes one that takes the values, only when they are what it takes; and both answer the same. */
    static void typed() throws Exception {
        Method typed = corvid.core.ScreenTransformer.class.getDeclaredMethod("typed", org.objectweb.asm.tree.MethodNode.class, org.objectweb.asm.tree.MethodInsnNode.class); typed.setAccessible(true); String answers = "";
        for (int kind = 0; kind < 4; kind++) {
            // A pass as an int; the same boxed already; a place in the array left out; a branch among the values.
            org.objectweb.asm.tree.MethodNode m = new org.objectweb.asm.tree.MethodNode(9, "t", "(Ljava/lang/Object;Ljava/lang/Object;ILjava/lang/Object;)Z", null, null); org.objectweb.asm.Label l = new org.objectweb.asm.Label();
            m.visitVarInsn(25, 0); m.visitVarInsn(25, 1); m.visitInsn(4); m.visitTypeInsn(189, "java/lang/Object"); m.visitInsn(89); m.visitInsn(kind == 2 ? 4 : 3);
            if (kind == 1) m.visitVarInsn(25, 3); else { m.visitVarInsn(21, 2); if (kind == 3) { m.visitJumpInsn(167, l); m.visitLabel(l); m.visitFrame(-1, 0, new Object[0], 0, new Object[0]); } m.visitMethodInsn(184, "java/lang/Integer", "valueOf", "(I)Ljava/lang/Integer;", false); }
            m.visitInsn(83); m.visitMethodInsn(184, "corvid/feature/OptiFineCalls", "tileInPass", "(Ljava/lang/Object;Ljava/lang/Object;[Ljava/lang/Object;)Z", false); m.visitInsn(172);
            int before = m.instructions.size(); boolean done = (Boolean) typed.invoke(null, m, m.instructions.getLast().getPrevious()); answers += (done ? "typed" : "left") + (before - m.instructions.size()) + " ";
            if (done) { m.maxStack = 8; m.maxLocals = 4; org.objectweb.asm.tree.ClassNode c = new org.objectweb.asm.tree.ClassNode(); c.version = 50; c.access = 1; c.name = "TypedCall"; c.superName = "java/lang/Object"; c.methods.add(m); org.objectweb.asm.ClassWriter w = new org.objectweb.asm.ClassWriter(0); c.accept(w); final byte[] b = w.toByteArray();
                Method made = new ClassLoader(Check.class.getClassLoader()) { Class<?> make() { return defineClass("TypedCall", b, 0, b.length); } }.make().getMethods()[0]; Object chest = new net.minecraft.tileentity.TileEntityChest(); for (int pass = 0; pass < 3; pass++) answers += made.invoke(null, chest, null, pass, null).equals(corvid.feature.OptiFineCalls.tileInPass(chest, null, new Object[] {pass})) + " "; }
        }
        System.out.println("CHECK typed: " + answers.trim());
    }
    /** ChunkSearch.walk over the game's own grid of sections as the camera crosses them: the sections, and their order, of a walk from one position to the next. */
    static String walk() throws Exception {
        Class<?> c = corvid.feature.ChunkSearch.class; Method walk = null; for (Method m : c.getDeclaredMethods()) if (m.getName().equals("walk")) walk = m; walk.setAccessible(true); final Random r = new Random(5); net.minecraft.util.EnumFacing[] F = net.minecraft.util.EnumFacing.values(); Field vis = null, comp = null;
        for (Field g : net.minecraft.client.renderer.chunk.CompiledChunk.class.getDeclaredFields()) if (g.getType() == net.minecraft.client.renderer.chunk.SetVisibility.class) vis = g; for (Field g : net.minecraft.client.renderer.chunk.RenderChunk.class.getDeclaredFields()) if (g.getType() == net.minecraft.client.renderer.chunk.CompiledChunk.class) comp = g;
        net.minecraft.client.multiplayer.WorldClient w = (net.minecraft.client.multiplayer.WorldClient) raw(net.minecraft.client.multiplayer.WorldClient.class); net.minecraft.client.renderer.ViewFrustum vf = new net.minecraft.client.renderer.ViewFrustum(w, 4, null, new net.minecraft.client.renderer.chunk.ListChunkFactory()); long found = 0; int wrong = 0; double x = 8, z = 8;
        for (int round = 0; round < 80; round++) {
            x += r.nextInt(3) * 16 - 16; z += r.nextInt(3) * 16 - 16; int y = r.nextInt(16); vf.updateChunkPositions(x, z); Map<BlockPos, net.minecraft.client.renderer.chunk.RenderChunk> at = new HashMap<BlockPos, net.minecraft.client.renderer.chunk.RenderChunk>();
            for (net.minecraft.client.renderer.chunk.RenderChunk s : vf.renderChunks) { at.put(s.getPosition(), s); if (s.compiledChunk != net.minecraft.client.renderer.chunk.CompiledChunk.DUMMY && r.nextInt(9) > 0) continue; net.minecraft.client.renderer.chunk.CompiledChunk made = new net.minecraft.client.renderer.chunk.CompiledChunk(); net.minecraft.client.renderer.chunk.SetVisibility v = new net.minecraft.client.renderer.chunk.SetVisibility(); for (net.minecraft.util.EnumFacing a : F) for (net.minecraft.util.EnumFacing b : F) v.setVisible(a, b, r.nextInt(3) > 0); U.putObject(made, U.objectFieldOffset(vis), v); U.putObject(s, U.objectFieldOffset(comp), made); }
            BlockPos from = new BlockPos((int) Math.floor(x) >> 4 << 4, y * 16, (int) Math.floor(z) >> 4 << 4); boolean occlusion = round % 5 > 0; int maxY = round % 3 == 0 ? 160 : 256, far = 64; double reach = far + 12;
            List<Object> want = new ArrayList<Object>(); Set<Object> been = new HashSet<Object>(); Deque<Object[]> todo = new ArrayDeque<Object[]>(); todo.add(new Object[] {from, null}); want.add(at.get(from));
            while (!todo.isEmpty()) { Object[] now = todo.poll(); BlockPos p = (BlockPos) now[0]; for (net.minecraft.util.EnumFacing s : F) { if (occlusion && now[1] != null && !at.get(p).compiledChunk.isVisible(((net.minecraft.util.EnumFacing) now[1]).getOpposite(), s)) continue; BlockPos q = p.offset(s, 16); if (occlusion && q.distanceSq(from) < p.distanceSq(from)) continue; double dx = from.getX() + 8 - q.getX(), dz = from.getZ() + 8 - q.getZ(); if (!at.containsKey(q) || q.getY() > maxY || dx * dx + dz * dz > reach * reach || !been.add(q.toString() + s)) continue; if (!want.contains(at.get(q))) want.add(at.get(q)); todo.add(new Object[] {q, s}); } }
            walk.invoke(null, vf, at.get(from), from.getX() >> 4, from.getZ() >> 4, far * far, occlusion, true, maxY); int n = hidden(c, "count").getInt(null); Object[] got = (Object[]) hidden(c, "chunks").get(null); found += n; if (n != want.size()) wrong++; else for (int k = 0; k < n; k++) if (got[k] != want.get(k) || ((int[]) hidden(c, "posX").get(null))[k] != ((net.minecraft.client.renderer.chunk.RenderChunk) got[k]).getPosition().getX()) wrong++;
        }
        // Frames in which the camera's section changed (x) or not (.): left to OptiFine (o) until it stands still, then served (s), a change on its own at once.
        Method settling = c.getDeclaredMethod("settling", boolean.class, boolean.class); settling.setAccessible(true); hidden(c, "stable").setInt(null, 0); hidden(c, "cacheValid").setBoolean(null, false); String served = "";
        for (char f : "x....x...xx.x....".toCharArray()) { boolean leave = (Boolean) settling.invoke(null, f == '.', true); if (!leave) hidden(c, "cacheValid").setBoolean(null, true); served += leave ? 'o' : 's'; }
        return "walk: " + wrong + " wrong, enough found " + (found > 20000) + ", " + served;
    }
    /** The vertices of rounded boxes, their edges and the blurred panes: the same bytes as when each was written by itself (the sum is from then). */
    static String panels() throws Exception {
        Method rim = null; for (Method m : corvid.Render.class.getDeclaredMethods()) if (m.getName().equals("rim")) rim = m; rim.setAccessible(true); Field ready = corvid.theme.Frost.class.getDeclaredField("ready"); ready.setAccessible(true); ready.setBoolean(null, true); for (String n : new String[] {"width", "height"}) { Field f = corvid.theme.Frost.class.getDeclaredField(n); f.setAccessible(true); f.setInt(null, 700); }
        GL11.glMatrixMode(5889); GL11.glLoadIdentity(); GL11.glOrtho(0, 512, 384, 0, -100, 100); GL11.glMatrixMode(5888); GL11.glLoadIdentity(); Random r = new Random(8); long sum = 0; java.nio.ByteBuffer b = net.minecraft.client.renderer.Tessellator.getInstance().getWorldRenderer().getByteBuffer();
        for (int i = 0; i < 400; i++) {
            float x = r.nextInt(300) + (i % 2) * r.nextFloat(), y = r.nextInt(200), x2 = x + r.nextInt(200), y2 = y + r.nextInt(90), left = r.nextInt(12), right = i % 3 == 0 ? left : r.nextInt(12); int c = r.nextInt(); corvid.Render.fade = i % 5 == 0 ? r.nextFloat() : 1;
            if (i % 4 == 0) { corvid.Render.softEdge(x, y, x2, y2, left, right, 1 + r.nextInt(9), c); } else if (i % 4 == 1) { corvid.Render.roundRect(x, y, x2, y2, left, right, c); } else if (i % 4 == 2) { rim.invoke(null, x, y, x2, y2, left, right, new float[] {0, 0.5f, 1, 1.5f}, new float[] {0, 1, 1, 0}, c); } else { boolean inside = r.nextBoolean(); int edge = r.nextInt(3) * 4; corvid.theme.Frost.blur(x, y, x2, y2, left, right, edge, 6, inside); }
            b = net.minecraft.client.renderer.Tessellator.getInstance().getWorldRenderer().getByteBuffer(); for (int k = 0; k < b.limit(); k++) sum = sum * 31 + b.get(k);
        }
        corvid.Render.fade = 1; ready.setBoolean(null, false); return "panels: " + Long.toHexString(sum) + ", GL error " + GL11.glGetError();
    }
    /** InView.box against all eight corners worked out as OptiFine does, also for boxes that touch a plane, endless ones and planes along an axis. */
    static void boxes() {
        Random r = new Random(9); float[][] p = new float[6][4]; int wrong = 0, in = 0, out = 0; float[] odd = {0, -0f, 1, -1, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, 1e30f, Float.NaN};
        for (int i = 0; i < 400000; i++) {
            if (i % 8 == 0) for (float[] q : p) for (int k = 0; k < 4; k++) q[k] = r.nextInt(12) == 0 ? odd[r.nextInt(4)] : k == 3 ? r.nextFloat() * 40 - 4 : r.nextFloat() * 2 - 1;
            double[] b = new double[6]; for (int k = 0; k < 3; k++) { b[k] = r.nextInt(3) == 0 ? r.nextInt(9) - 4 : r.nextDouble() * 60 - 30; b[k + 3] = b[k] + (r.nextInt(9) == 0 ? 0 : r.nextDouble() * 3); } if (r.nextInt(30) == 0) b[r.nextInt(6)] = odd[r.nextInt(odd.length)]; if (r.nextInt(50) == 0) b = new double[] {-1 / 0.0, -1 / 0.0, -1 / 0.0, 1 / 0.0, 1 / 0.0, 1 / 0.0};
            boolean seen = true; for (float[] q : p) { boolean all = true; for (int c = 0; c < 8; c++) all &= q[0] * (float) b[(c & 1) * 3] + q[1] * (float) b[1 + (c >> 1 & 1) * 3] + q[2] * (float) b[2 + (c >> 2) * 3] + q[3] <= 0; seen &= !all; }
            if (corvid.feature.InView.box(p, false, b[0], b[1], b[2], b[3], b[4], b[5]) != seen) wrong++; if (seen) in++; else out++;
        }
        System.out.println("CHECK boxes: " + wrong + " wrong, some in view " + (in > 9999) + ", some not " + (out > 9999));
    }
    /** Every kind of vertex the game writes one value at a time, also in a format with padding that grows: the same bytes with and without Corvid. */
    static void vertices() throws Exception {
        net.minecraft.client.renderer.vertex.VertexFormat own = new net.minecraft.client.renderer.vertex.VertexFormat(); own.addElement(net.minecraft.client.renderer.vertex.DefaultVertexFormats.POSITION_3F); own.addElement(net.minecraft.client.renderer.vertex.DefaultVertexFormats.PADDING_1B); long sum = own.getOffset(1) + own.getNextOffset(); own.addElement(net.minecraft.client.renderer.vertex.DefaultVertexFormats.COLOR_4UB); own.addElement(net.minecraft.client.renderer.vertex.DefaultVertexFormats.TEX_2F); own.addElement(net.minecraft.client.renderer.vertex.DefaultVertexFormats.PADDING_1B); own.addElement(net.minecraft.client.renderer.vertex.DefaultVertexFormats.PADDING_1B);
        List<net.minecraft.client.renderer.vertex.VertexFormat> all = new ArrayList<net.minecraft.client.renderer.vertex.VertexFormat>(); for (Field f : net.minecraft.client.renderer.vertex.DefaultVertexFormats.class.getDeclaredFields()) if (f.getType() == net.minecraft.client.renderer.vertex.VertexFormat.class) all.add((net.minecraft.client.renderer.vertex.VertexFormat) f.get(null)); all.add(own);
        net.minecraft.client.renderer.WorldRenderer w = new net.minecraft.client.renderer.WorldRenderer(4096); Random r = new Random(6); int written = 0;
        for (net.minecraft.client.renderer.vertex.VertexFormat f : all) {
            w.begin(7, f); w.setTranslation(r.nextDouble(), 2, 3);
            for (int v = 0; v < 400; v++) { int uv = 0; for (int i = 0; i < f.getElementCount(); i++) { net.minecraft.client.renderer.vertex.VertexFormatElement e = f.getElement(i); sum = sum * 31 + f.getOffset(i); switch (e.getUsage()) { case POSITION: w.pos(r.nextDouble() * 9, r.nextDouble(), r.nextDouble()); break; case COLOR: w.color(r.nextInt(256), r.nextInt(256), r.nextInt(256), 255); break; case NORMAL: w.normal(r.nextFloat(), r.nextFloat(), 1); break; case UV: if (uv++ == 0) w.tex(r.nextDouble(), r.nextDouble()); else w.lightmap(r.nextInt(240), r.nextInt(240)); break; default: } } w.endVertex(); written++; }
            w.finishDrawing(); java.nio.ByteBuffer b = w.getByteBuffer(); for (int i = 0; i < b.limit(); i++) sum = sum * 31 + b.get(i); w.reset(); w.setTranslation(0, 0, 0);
        }
        boolean arrays = false; for (Method m : own.getClass().getDeclaredMethods()) arrays |= m.getName().equals("corvid$arrays"); System.out.println("CHECK vertices: " + written + " in " + all.size() + " formats, checksum " + Long.toHexString(sum) + ", from arrays " + arrays);
    }
    /** The tab list comes down and goes back up without a jump, also when the key is let go or held again on the way. */
    static void slide() {
        long at = 5_000_000_000L; float was = 0, most = 0; boolean ends = true; int frames = 0; corvid.feature.Animations.tabList(false, at);
        for (int round = 0; round < 40; round++) for (int way = 0; way < 2; way++) {
            int ms = round < 4 ? 400 : 5 + round * 7 % 150; if (way == 0 && was == 0) at += 3_000_000_000L;
            for (int i = 0; i < ms; i += 5) { at += 5_000_000L; float now = corvid.feature.Animations.tabList(way == 0, at); frames++; if (way == 0 ? now < was : now > was) ends = false; most = Math.max(most, Math.abs(now - was)); was = now; }
            if (round < 4) ends &= was == 1 - way;
        }
        System.out.println("CHECK slide: right way " + ends + ", no jump " + (most < 0.11f && frames > 999) + ", players from inside " + System.getProperty("corvid.insideHooked"));
    }
    /** Culling's answer and the tile entity's box kept in the object: always what the map holds, also after it forgets some or all. */
    static void kept() throws Exception {
        Class<?> c = corvid.feature.Culling.class; Method now = c.getDeclaredMethod("hiddenNow", Object.class, boolean.class), state = c.getDeclaredMethod("state", Object.class); now.setAccessible(true); state.setAccessible(true); Map<?, ?> states = (Map<?, ?>) hidden(c, "states").get(null);
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft(); mc.gameSettings.thirdPersonView = 0; Random r = new Random(4); Object[] all = new Object[120]; int wrong = 0, held = 0, forgotten = 0; Object before = mc.theWorld;
        for (int i = 0; i < all.length; i++) if (i % 2 == 0) { net.minecraft.entity.Entity e = (net.minecraft.entity.Entity) raw(net.minecraft.entity.item.EntityItem.class); e.setEntityBoundingBox(new AxisAlignedBB(900 + i, 64, 900, 901 + i, 65, 901)); all[i] = e; } else { net.minecraft.tileentity.TileEntity e = new net.minecraft.tileentity.TileEntityChest(); e.setPos(new BlockPos(900 + i, 64, 900)); for (Field f : net.minecraft.tileentity.TileEntity.class.getDeclaredFields()) if (f.getType() == Block.class) U.putObject(e, U.objectFieldOffset(f), Blocks.chest); all[i] = e; }
        corvid.feature.Culling.faceGrid = 0; for (int i = 0; i < 4000; i++) {
            if (i % 900 == 0) mc.theWorld = (net.minecraft.client.multiplayer.WorldClient) raw(net.minecraft.client.multiplayer.WorldClient.class);
            if (r.nextInt(40) == 0) { for (Object s : states.values()) if (r.nextBoolean()) hidden(s.getClass(), "at").setLong(s, System.nanoTime() - 2_000_000_000L); hidden(c, "purgedAt").setLong(null, System.nanoTime() - 2_000_000_000L); corvid.feature.Culling.ticks++; }
            now.invoke(null, all[r.nextInt(all.length)], false); if (i % 10 == 0) for (Object o : all) { Object s = states.get(o); if (state.invoke(null, o) != s) wrong++; if (s != null) held++; else forgotten++; }
        }
        corvid.feature.Culling.faceGrid = 4; int boxes = 0; for (int second = 0; second < 3; second++) { for (int i = 1; i < all.length; i += 2) { corvid.feature.OptiFineCalls.keepBoxes = false; Object fresh = corvid.feature.OptiFineCalls.tileBox(all[i], null, null); corvid.feature.OptiFineCalls.keepBoxes = true; Object a = corvid.feature.OptiFineCalls.tileBox(all[i], null, null), b = corvid.feature.OptiFineCalls.tileBox(all[i], null, null); if (fresh != null && fresh.toString().equals(a.toString()) && (a == b) == (all[i] instanceof corvid.feature.Kept)) boxes++; } for (int i = 0; i < 20; i++) corvid.feature.OptiFineCalls.tickBoxes(); for (int i = 1; i < all.length; i += 2) if (all[i] instanceof corvid.feature.Kept && ((corvid.feature.Kept) all[i]).corvid$box() != null) boxes--; }
        mc.theWorld = (net.minecraft.client.multiplayer.WorldClient) before; System.out.println("CHECK kept: in the object " + (all[0] instanceof corvid.feature.Kept && all[1] instanceof corvid.feature.Kept) + ", " + wrong + " wrong, held and forgotten " + (held > 9999 && forgotten > 999) + ", " + boxes + " of 180 boxes");
    }
    /** ChunkSearch.refresh reading the columns of the sections marked or rebuilt again: the same as reading every section. */
    static void touched() throws Exception {
        Class<?> c = corvid.feature.ChunkSearch.class; int side = 5, n = side * side * 16; Random r = new Random(8);
        net.minecraft.client.renderer.chunk.RenderChunk[] cs = new net.minecraft.client.renderer.chunk.RenderChunk[n]; int[][] at = new int[4][n];
        net.minecraft.client.renderer.chunk.CompiledChunk[] built = new net.minecraft.client.renderer.chunk.CompiledChunk[6];
        for (int i = 0; i < built.length; i++) { built[i] = new net.minecraft.client.renderer.chunk.CompiledChunk(); if (i % 2 == 0) for (Field f : built[i].getClass().getDeclaredFields()) if (f.getName().equals("field_178498_d") || f.getName().equals("empty")) U.putBoolean(built[i], U.objectFieldOffset(f), false); }
        for (int k = 0; k < n; k++) { cs[k] = (net.minecraft.client.renderer.chunk.RenderChunk) raw(net.minecraft.client.renderer.chunk.RenderChunk.class); int x = k / 16 % side - 2, z = k / 16 / side - 2, y = k % 16; at[0][k] = x * 16; at[1][k] = y * 16; at[2][k] = z * 16; at[3][k] = Math.floorMod(x, side) + Math.floorMod(z, side) * side;
            for (Field f : cs[k].getClass().getDeclaredFields()) { if (f.getType() == net.minecraft.util.BlockPos.class) U.putObject(cs[k], U.objectFieldOffset(f), new net.minecraft.util.BlockPos(x * 16, y * 16, z * 16)); if (f.getType() == java.util.concurrent.locks.ReentrantLock.class && (f.getModifiers() & 8) == 0) U.putObject(cs[k], U.objectFieldOffset(f), new java.util.concurrent.locks.ReentrantLock()); if (f.getType() == built[1].getClass()) U.putObject(cs[k], U.objectFieldOffset(f), built[1]); } }
        Object[][] st = {{"chunks", cs}, {"posX", at[0]}, {"posY", at[1]}, {"posZ", at[2]}, {"colOf", at[3]}, {"count", n}, {"countX", side}, {"countZ", side}, {"countY", 16}, {"chunkOf", new net.minecraft.world.chunk.Chunk[side * side]}, {"infoOf", new Object[n]}, {"compiledNow", new net.minecraft.client.renderer.chunk.CompiledChunk[n]}, {"filled", new long[n + 63 >> 6]}, {"marked", new long[n + 63 >> 6]}, {"wantKs", new int[n]}, {"regionOf", new int[n]}, {"sides", new long[n]}, {"sidesFor", new Object[n]}, {"snapshotStale", false}, {"compiledStale", true}, {"byColumn", false}};
        for (Object[] s : st) hidden(c, (String) s[0]).set(null, s[1]);
        Method sort = c.getDeclaredMethod("sortByColumn"), refresh = c.getDeclaredMethod("refresh"); sort.setAccessible(true); refresh.setAccessible(true); sort.invoke(null); refresh.invoke(null);
        int differ = 0, changed = 0; String last = kept(c);
        for (int i = 0; i < 3000; i++) {
            for (int j = i % 100 == 99 ? 900 : r.nextInt(4); j >= 0; j--) { net.minecraft.client.renderer.chunk.RenderChunk s = cs[r.nextInt(n)]; if (r.nextBoolean()) s.setNeedsUpdate(r.nextBoolean()); else s.setCompiledChunk(built[r.nextInt(built.length)]); }
            hidden(c, "byColumn").set(null, true); refresh.invoke(null); String fast = kept(c); if (!fast.equals(last)) changed++;
            // Marks taken away alone wait for the next change, in both: read all again only when something asked for it.
            hidden(c, "byColumn").set(null, false); hidden(c, "compiledStale").set(null, true); boolean waits = !((java.util.Collection<?>) hidden(c, "TOUCHED").get(null)).isEmpty(); refresh.invoke(null); last = kept(c); if (!waits && !fast.equals(last)) differ++;
        }
        hidden(c, "byColumn").set(null, true);
        System.out.println("CHECK touched: hooked " + Boolean.getBoolean("corvid.marksHooked") + ", some changed " + (changed > 2000) + ", " + differ + " differ");
    }
    static Field hidden(Class<?> c, String name) throws Exception { Field f = c.getDeclaredField(name); f.setAccessible(true); return f; }
    static String kept(Class<?> c) throws Exception {
        int[] want = (int[]) hidden(c, "wantKs").get(null), end = (int[]) hidden(c, "wantEnd").get(null), start = (int[]) hidden(c, "colStart").get(null); StringBuilder b = new StringBuilder().append(hidden(c, "top").get(null));
        for (int i = 0; i < end.length; i++) b.append(java.util.Arrays.toString(java.util.Arrays.copyOfRange(want, start[i], end[i])));
        for (String s : new String[] {"filled", "marked"}) b.append(java.util.Arrays.toString((long[]) hidden(c, s).get(null)));
        for (String s : new String[] {"colLow", "colHigh"}) b.append(java.util.Arrays.toString((int[]) hidden(c, s).get(null)));
        return b.toString();
    }
    /** An entity's flags read as they were last set, also while a packet is being applied; and which armour stands are drawn as their name alone. */
    static void stands() throws Exception {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft(); set(mc, net.minecraft.client.Minecraft.class, Thread.class, 0, Thread.currentThread()); World w = client(null); Stand s = new Stand(w); Random r = new Random(7); int wrong = 0; int[] ids = {0, 3, 4, 10};
        for (int i = 0; i < 20000; i++) {
            net.minecraft.entity.DataWatcher d = s.getDataWatcher();
            if (r.nextBoolean()) d.updateObject(ids[r.nextInt(4)], (byte) r.nextInt(256)); else { List<net.minecraft.entity.DataWatcher.WatchableObject> l = new ArrayList<net.minecraft.entity.DataWatcher.WatchableObject>(); for (int id : ids) if (r.nextBoolean()) l.add(new net.minecraft.entity.DataWatcher.WatchableObject(0, id, (byte) r.nextInt(256))); d.updateWatchedObjectsFromList(l); }
            for (net.minecraft.entity.DataWatcher.WatchableObject o : d.getAllWatched()) if (o.getObject() instanceof Byte && (d.getWatchableObjectByte(o.getDataValueId()) != (Byte) o.getObject() || d.getWatchableObjectByte(o.getDataValueId()) != (Byte) o.getObject())) wrong++;
        }
        Me me = (Me) raw(Me.class); mc.thePlayer = me; mc.theWorld = (net.minecraft.client.multiplayer.WorldClient) w; net.minecraft.client.renderer.entity.RenderManager rm = mc.getRenderManager(); Map<Object, Object> renders = new HashMap<Object, Object>(); set(rm, net.minecraft.client.renderer.entity.RenderManager.class, Map.class, 0, renders);
        net.minecraft.client.renderer.entity.ArmorStandRenderer render = new net.minecraft.client.renderer.entity.ArmorStandRenderer(rm); renders.put(net.minecraft.entity.item.EntityArmorStand.class, render); Method only = corvid.feature.HologramTicks.class.getDeclaredMethod("onlyName", net.minecraft.entity.Entity.class); only.setAccessible(true);
        net.minecraft.entity.item.EntityArmorStand e = new net.minecraft.entity.item.EntityArmorStand(w); net.minecraftforge.client.event.RenderLivingEvent.Pre.class.newInstance(); net.minecraftforge.client.event.RenderLivingEvent.Post.class.newInstance(); StringBuilder out = new StringBuilder(); out.append("visible ").append(only.invoke(null, e)); e.setInvisible(true); out.append(", invisible ").append(only.invoke(null, e));
        e.setCurrentItemOrArmor(4, new net.minecraft.item.ItemStack(Items.golden_helmet)); out.append(", helmet ").append(only.invoke(null, e)); e.setCurrentItemOrArmor(4, null); e.getDataWatcher().updateObject(0, (byte) 0x21); out.append(", burning ").append(only.invoke(null, e)); e.getDataWatcher().updateObject(0, (byte) 0x20);
        me.ghost = true; out.append(", spectator ").append(only.invoke(null, e)); me.ghost = false; Field bus = net.minecraftforge.fml.common.eventhandler.EventBus.class.getDeclaredField("busID"), list = net.minecraftforge.client.event.RenderLivingEvent.Pre.class.getDeclaredField("LISTENER_LIST"); bus.setAccessible(true); list.setAccessible(true);
        net.minecraftforge.fml.common.eventhandler.ListenerList heard = (net.minecraftforge.fml.common.eventhandler.ListenerList) list.get(null); int id = bus.getInt(net.minecraftforge.common.MinecraftForge.EVENT_BUS);
        for (final String from : new String[] {"corvid.feature.SkinLayers$Listener", "some.Mod"}) { heard.register(id, net.minecraftforge.fml.common.eventhandler.EventPriority.LOWEST, new net.minecraftforge.fml.common.eventhandler.IEventListener() { public void invoke(net.minecraftforge.fml.common.eventhandler.Event v) { } public String toString() { return "ASM: " + from + "@1 pre"; } }); out.append(", heard by ").append(from).append(' ').append(only.invoke(null, e)); if (from.startsWith("some")) heard.toString(); }
        for (Field g : net.minecraft.client.renderer.entity.RendererLivingEntity.class.getDeclaredFields()) if (g.getType() == List.class) { g.setAccessible(true); ((List<Object>) g.get(render)).add(new Extra()); } mc.theWorld = client(null); out.append(", a mod's layer ").append(only.invoke(null, e));
        boolean flat = false; for (Field g : net.minecraft.entity.DataWatcher.class.getDeclaredFields()) flat |= g.getName().equals("corvid$has"); System.out.println("CHECK stands: " + wrong + " flags wrong, kept in place " + flat + "; " + out);
    }
    static final class Sneaker extends net.minecraft.client.entity.EntityOtherPlayerMP { Sneaker() { super(null, null); } public boolean isSneaking() { return true; } }
    static final class Viewer extends net.minecraft.client.entity.EntityOtherPlayerMP { Viewer() { super(null, null); } public float getEyeHeight() { return 1.62f; } }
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
    /** The sky's colour blended from the biomes around, walking and jumping across them: ten frames later the same as Forge's own loop makes. */
    static void sky() throws Exception {
        net.minecraft.client.Minecraft.getMinecraft().gameSettings.fancyGraphics = true;
        World w = (World) raw(net.minecraft.client.multiplayer.WorldClient.class); Random r = new Random(8);
        WorldProvider surface = new WorldProviderSurface(); set(surface, WorldProvider.class, World.class, 0, w); set(w, World.class, WorldProvider.class, 0, surface); set(w, World.class, net.minecraft.profiler.Profiler.class, 0, new net.minecraft.profiler.Profiler());
        int[] ids = {0, 1, 2, 4, 5, 6, 9, 12, 21, 35, 37, 129};
        net.minecraft.client.multiplayer.ChunkProviderClient chunks = (net.minecraft.client.multiplayer.ChunkProviderClient) raw(net.minecraft.client.multiplayer.ChunkProviderClient.class); LongHashMap<Chunk> map = new LongHashMap<Chunk>();
        set(chunks, net.minecraft.client.multiplayer.ChunkProviderClient.class, LongHashMap.class, 0, map); set(w, World.class, IChunkProvider.class, 0, chunks);
        long hash = 0, took = 0; int last = 0, odd = 0, x = 100, y = 70, z = 100; BlockPos at = null;
        for (int t = 0; t < 6000; t++) {
            if (t % 1000 == 999) { x = r.nextInt(4000) - 2000; z = r.nextInt(4000) - 2000; } else if (r.nextBoolean()) x += r.nextInt(9) == 0 ? -1 : 1; else z += r.nextInt(9) == 0 ? 1 : -1;
            if (r.nextInt(3) == 0) y = Math.max(50, Math.min(140, y + r.nextInt(5) - 2)); net.minecraft.client.Minecraft.getMinecraft().gameSettings.renderDistanceChunks = t < 5000 ? 16 : t % 40;
            for (int cx = x - 36 >> 4; cx <= x + 36 >> 4; cx++) for (int cz = z - 36 >> 4; cz <= z + 36 >> 4; cz++) {
                long key = ChunkCoordIntPair.chunkXZ2Int(cx, cz); if (map.getValueByKey(key) != null) continue; Chunk c = new Chunk(w, cx, cz); map.add(key, c); byte[] b = new byte[256];
                for (int i = 0; i < 256; i++) b[i] = (byte) ids[Math.floorMod((cx * 16 + (i & 15)) / 23 * 7 + (cz * 16 + (i >> 4)) / 31 * 5, ids.length)]; c.setBiomeArray(b);
            }
            at = new BlockPos(x, y, z); long most = 0; int shown = last, switched = 0;
            for (int call = 0; call < 20; call++) {
                long from = System.nanoTime(); int c = net.minecraftforge.client.ForgeHooksClient.getSkyBlendColour(w, at); most = Math.max(most, System.nanoTime() - from); if (c != shown) { shown = c; switched++; }
            }
            if (t >= 3000 && t < 5000 && t % 1000 != 999) took += most; hash = hash * 31 + shown; last = shown; if (switched > 1) odd++;
        }
        System.out.printf(Locale.ROOT, "CHECK sky: colours %x, %d in between, %.1f us at most in a frame%n", hash, odd, took / 2e6);
    }
    static net.minecraft.client.multiplayer.WorldClient client(IChunkProvider chunks) throws Exception {
        net.minecraft.client.multiplayer.WorldClient w = (net.minecraft.client.multiplayer.WorldClient) raw(net.minecraft.client.multiplayer.WorldClient.class);
        for (Field g : World.class.getDeclaredFields()) if (Modifier.isFinal(g.getModifiers()) && !Modifier.isStatic(g.getModifiers())) {
            if (g.getType() == List.class) U.putObject(w, U.objectFieldOffset(g), new ArrayList<Object>()); if (g.getType() == boolean.class) U.putBoolean(w, U.objectFieldOffset(g), true);
        }
        for (Field g : World.class.getDeclaredFields()) if (g.getType() == List.class && !Modifier.isStatic(g.getModifiers())) U.putObject(w, U.objectFieldOffset(g), new ArrayList<Object>());
        // Large from the start: one that grows keeps some neighbours the other way round until it is filled again.
        set(w, World.class, Set.class, 0, new HashSet<Object>(16384)); set(w, World.class, Random.class, 0, new Random(1)); set(w, World.class, WorldInfo.class, 0, new WorldInfo(new net.minecraft.nbt.NBTTagCompound())); set(w, World.class, net.minecraft.profiler.Profiler.class, 0, new net.minecraft.profiler.Profiler());
        set(w, World.class, WorldProvider.class, 0, new WorldProviderSurface()); set(w, World.class, IChunkProvider.class, 0, chunks);
        for (Field g : net.minecraft.client.multiplayer.WorldClient.class.getDeclaredFields()) if (g.getType() == Set.class) U.putObject(w, U.objectFieldOffset(g), new HashSet<Object>());
        set(w, net.minecraft.client.multiplayer.WorldClient.class, net.minecraft.client.Minecraft.class, 0, net.minecraft.client.Minecraft.getMinecraft()); return w;
    }
    /** The ten chunks a tick whose light is checked: the same ones in the same order, players standing, walking and leaving. */
    static void lightRound() throws Exception {
        final long[] hash = {0, 0}; final Chunk any = new Chunk(null, 0, 0); Random r = new Random(12);
        net.minecraft.client.multiplayer.WorldClient w = client((IChunkProvider) Proxy.newProxyInstance(Check.class.getClassLoader(), new Class<?>[] {IChunkProvider.class}, new InvocationHandler() {
            public Object invoke(Object p, Method m, Object[] x) {
                if (m.getReturnType() != Chunk.class) return m.getReturnType() == boolean.class ? (Object) false : null; hash[0] = hash[0] * 31 + (Integer) x[0] * 1009 + (Integer) x[1]; hash[1]++; return any; }}));
        net.minecraft.client.Minecraft.getMinecraft().gameSettings.renderDistanceChunks = 16; Method tick = null; long took = 0;
        for (Method m : net.minecraft.client.multiplayer.WorldClient.class.getDeclaredMethods()) if (m.getName().equals("func_147456_g")) tick = m; tick.setAccessible(true);
        for (int t = 0; t < 4000; t++) {
            if (t % 700 == 0) { net.minecraft.entity.player.EntityPlayer e = (net.minecraft.entity.player.EntityPlayer) raw(net.minecraft.client.entity.EntityOtherPlayerMP.class); e.posX = r.nextInt(300); w.playerEntities.add(e); }
            if (t == 3300) w.playerEntities.remove(0); if (t > 1500 && r.nextInt(40) == 0) w.playerEntities.get(0).posX += 16; long from = System.nanoTime(); tick.invoke(w); if (t >= 1000) took += System.nanoTime() - from;
        }
        System.out.printf(Locale.ROOT, "CHECK light round: %d chunks, in order %x, %.0f us a tick%n", hash[1], hash[0], took / 3e6);
    }
    /** A thousand random blocks a tick show their particles: as many, as far away, whichever way they are picked. */
    static void torches() throws Exception {
        final net.minecraft.client.multiplayer.ChunkProviderClient chunks = (net.minecraft.client.multiplayer.ChunkProviderClient) raw(net.minecraft.client.multiplayer.ChunkProviderClient.class); LongHashMap<Chunk> map = new LongHashMap<Chunk>();
        set(chunks, net.minecraft.client.multiplayer.ChunkProviderClient.class, LongHashMap.class, 0, map); set(chunks, net.minecraft.client.multiplayer.ChunkProviderClient.class, Chunk.class, 0, new EmptyChunk(null, 0, 0));
        net.minecraft.client.multiplayer.WorldClient w = client(chunks); net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft(); mc.thePlayer = (net.minecraft.client.entity.EntityPlayerSP) raw(net.minecraft.client.entity.EntityPlayerSP.class);
        mc.thePlayer.inventory = new net.minecraft.entity.player.InventoryPlayer(mc.thePlayer); mc.playerController = (net.minecraft.client.multiplayer.PlayerControllerMP) raw(net.minecraft.client.multiplayer.PlayerControllerMP.class);
        for (int cx = -2; cx < 2; cx++) for (int cz = -2; cz < 1; cz++) {
            Chunk c = new Chunk(w, cx, cz); map.add(ChunkCoordIntPair.chunkXZ2Int(cx, cz), c);
            for (int s = 3; s < 5; s++) { ExtendedBlockStorage b = c.getBlockStorageArray()[s] = new ExtendedBlockStorage(s << 4, true); for (int i = 0; i < 4096; i++) b.set(i & 15, i >> 8, i >> 4 & 15, i % 7 == 0 ? Blocks.torch.getDefaultState() : Blocks.stone.getDefaultState()); }
        }
        final double[] sum = new double[7]; Arrays.fill(sum, 1, 7, -1e9);
        w.addWorldAccess((IWorldAccess) Proxy.newProxyInstance(Check.class.getClassLoader(), new Class<?>[] {IWorldAccess.class}, new InvocationHandler() {
            public Object invoke(Object p, Method m, Object[] x) { if (x.length == 9) { sum[0]++; for (int i = 0; i < 3; i++) { double at = Math.floor((Double) x[i + 2]); sum[1 + i] = Math.max(sum[1 + i], at); sum[4 + i] = Math.max(sum[4 + i], -at); } } return null; }}));
        long took = 0; for (int t = 0; t < 4000; t++) { long from = System.nanoTime(); w.doVoidFogParticles(3, 64, -5); if (t >= 2000) took += System.nanoTime() - from; }
        long still = 0; for (int t = 0; t < 4000; t++) { long from = System.nanoTime(); w.doVoidFogParticles(3, 200, -5); if (t >= 2000) still += System.nanoTime() - from; }
        System.out.printf(Locale.ROOT, "CHECK torches: %d a tick, reaching %s, %.0f us a tick, %.0f in the air%n", Math.round(sum[0] / 4000 / 8) * 8, Arrays.toString(Arrays.copyOfRange(sum, 1, 7)), took / 2e6, still / 2e6);
    }
    /** Strings in the Smooth Font, laid out each time and kept, in a window nobody sees: the same pixels, result and OpenGL state. */
    static void text() throws Exception {
        org.lwjgl.glfw.GLFW.glfwInit(); org.lwjgl.glfw.GLFW.glfwWindowHint(org.lwjgl.glfw.GLFW.GLFW_VISIBLE, 0); long win = org.lwjgl.glfw.GLFW.glfwCreateWindow(1024, 768, "check", 0, 0);
        org.lwjgl.glfw.GLFW.glfwMakeContextCurrent(win); org.lwjgl.opengl.GL.createCapabilities(); net.minecraft.client.renderer.OpenGlHelper.initializeTextures(); net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
        for (Field g : net.minecraft.client.Minecraft.class.getDeclaredFields()) { if (g.getType() == Thread.class) U.putObject(mc, U.objectFieldOffset(g), Thread.currentThread()); if (g.getType() == java.io.File.class) U.putObject(mc, U.objectFieldOffset(g), new java.io.File(System.getProperty("head.home"))); }
        net.minecraft.client.resources.data.IMetadataSerializer meta = new net.minecraft.client.resources.data.IMetadataSerializer(); meta.registerMetadataSectionType(new net.minecraft.client.resources.data.TextureMetadataSectionSerializer(), net.minecraft.client.resources.data.TextureMetadataSection.class); meta.registerMetadataSectionType(new net.minecraft.client.resources.data.FontMetadataSectionSerializer(), net.minecraft.client.resources.data.FontMetadataSection.class);
        net.minecraft.client.resources.SimpleReloadableResourceManager res = new net.minecraft.client.resources.SimpleReloadableResourceManager(meta); res.reloadResourcePack(new net.minecraft.client.resources.DefaultResourcePack(new HashMap<String, java.io.File>())); set(mc, net.minecraft.client.Minecraft.class, net.minecraft.client.resources.IReloadableResourceManager.class, 0, res);
        net.minecraft.client.renderer.texture.TextureManager tm = new net.minecraft.client.renderer.texture.TextureManager(res); set(mc, net.minecraft.client.Minecraft.class, net.minecraft.client.renderer.texture.TextureManager.class, 0, tm);
        net.minecraft.client.gui.FontRenderer fr = mc.fontRendererObj = new net.minecraft.client.gui.FontRenderer(mc.gameSettings, new ResourceLocation("textures/font/ascii.png"), tm, false); fr.onResourceManagerReload(res); corvid.theme.Menus.ready = true;
        String[] texts = {"Player_123", "\u00a7a[VIP] \u00a7lSomeone\u00a7r: hello", "\u00a77\u00a7m-----", "\u00a7b\u00a7l\u00a7nCLICK", "\u00a76[\u272a500] \u00a7fName", "\u00a7oslanted \u00a7eand", "\u2588 bar \u2591", "", "  ", "\u00a7", "caf\u00e9 \u0219i \u00c0", "Kills: \u00a7a12"};
        corvid.Setting bold = null; for (Field g : corvid.feature.HdFont.class.getDeclaredFields()) if (g.getName().equals("bold")) { g.setAccessible(true); bold = (corvid.Setting) g.get(corvid.Modules.hdFont); }
        Random r = new Random(3); long differ = 0, lit = 0, kept = corvid.feature.FontBatch.replays; int states = 0; java.nio.IntBuffer px = org.lwjgl.BufferUtils.createIntBuffer(1024 * 700);
        for (int t = 0; t < 120; t++) {
            if (t % 30 == 29) { bold.set(bold.on() ? 0 : 1); Thread.sleep(260); }
            String s = texts[t % texts.length] + (t % 5 == 4 ? (char) (0x2700 + t) : ""); float x = r.nextInt(250) + (t % 2 == 0 ? 0 : r.nextFloat()), y = 30 + r.nextInt(190); int c = new int[] {-1, 0x20FFFFFF, 0xFF5555, 0x80FFAA00, 0x03FFFFFF}[r.nextInt(5)]; boolean shadow = r.nextBoolean(), blend = r.nextInt(3) > 0, alpha = r.nextInt(4) > 0, own = r.nextInt(8) == 0;
            int[][] seen = new int[3][1024 * 700]; String[] after = new String[3];
            for (int way = 0; way < 3; way++) {
                corvid.feature.FontBatch.replay = way > 0; net.minecraft.client.renderer.GlStateManager.clearColor(0.2f, 0.5f, 0.3f, 1); net.minecraft.client.renderer.GlStateManager.clear(16640); GL11.glMatrixMode(5889); GL11.glLoadIdentity(); GL11.glOrtho(0, 341.3, 256, 0, -100, 100); GL11.glMatrixMode(5888); GL11.glLoadIdentity(); GL11.glDisable(2929); net.minecraft.client.renderer.GlStateManager.enableTexture2D();
                if (blend) net.minecraft.client.renderer.GlStateManager.enableBlend(); else net.minecraft.client.renderer.GlStateManager.disableBlend(); if (alpha) net.minecraft.client.renderer.GlStateManager.enableAlpha(); else net.minecraft.client.renderer.GlStateManager.disableAlpha();
                net.minecraft.client.renderer.GlStateManager.alphaFunc(516, 0.1f); net.minecraft.client.renderer.GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0); net.minecraft.client.renderer.GlStateManager.color(1, 0.5f, 1, 1); fr.setUnicodeFlag(own);
                after[way] = fr.drawString(s, x, y, c, shadow) + " " + GL11.glIsEnabled(3042) + GL11.glIsEnabled(3008) + GL11.glGetInteger(0x80C9) + " " + GL11.glGetInteger(0x80C8) + " " + GL11.glGetFloat(GL11.GL_ALPHA_TEST_REF) + " " + corvid.GlCache.color(); GL11.glReadPixels(0, 0, 1024, 700, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, px); px.get(seen[way]); px.clear();
            }
            for (int way = 1; way < 3; way++) { if (!after[way].equals(after[0])) states++; for (int i = 0; i < seen[0].length; i++) { if (seen[0][i] != seen[0][0]) lit++; if (seen[way][i] != seen[0][i]) differ++; } }
        }
        System.out.println("CHECK text: some drawn " + (lit > 100000) + ", " + differ + " pixels differ, " + states + " other results or states, some kept " + (corvid.feature.FontBatch.replays - kept > 60) + ", odd names collected " + names(mc) + ", GL error " + GL11.glGetError());
        arrays(); models(); lists(mc, fr, meta, res); market(mc); closing(mc); GL11.glGetError(); panels = panels(); walk = walk(); org.lwjgl.glfw.GLFW.glfwDestroyWindow(win);
    }
    /** ModelBatch: parts kept while they do not move give the same vertices, to the bit, as parts turned every time. */
    static void models() throws Exception {
        net.minecraft.client.model.ModelPlayer p = new net.minecraft.client.model.ModelPlayer(0, false); net.minecraft.client.model.ModelBiped armor = new net.minecraft.client.model.ModelBiped(1); net.minecraft.client.model.ModelRenderer child = new net.minecraft.client.model.ModelRenderer(p, 0, 0); child.addBox(0, 0, 0, 2, 3, 4); p.bipedHead.addChild(child);
        net.minecraft.client.model.ModelRenderer[] parts = {p.bipedHead, p.bipedBody, p.bipedLeftLeg, p.bipedRightLeg, p.bipedLeftArm, p.bipedBodyWear, armor.bipedBody, armor.bipedLeftLeg}; Random r = new Random(2); long differ = 0, vertices = 0; float[] still = new float[parts.length * 7];
        for (int f = 0; f < 400; f++) {
            for (int i = 0; i < still.length; i++) if (r.nextInt(8) == 0) still[i] = r.nextInt(3) == 0 ? (r.nextBoolean() ? 0f : -0f) : r.nextFloat() * 4 - 2;
            List<List<float[]>> ways = new ArrayList<List<float[]>>();
            for (int way = 0; way < 2; way++) {
                corvid.feature.ModelBatch.keep = way == 1; ways.add(corvid.feature.ModelBatch.captured = new ArrayList<float[]>()); corvid.feature.ModelBatch.enter();
                for (int i = 0; i < parts.length; i++) { net.minecraft.client.model.ModelRenderer m = parts[i]; int o = i * 7; m.rotateAngleX = still[o]; m.rotateAngleY = still[o + 1]; m.rotateAngleZ = still[o + 2]; m.rotationPointX = still[o + 3]; m.rotationPointY = still[o + 4]; m.offsetZ = still[o + 5]; if (m == p.bipedHead) child.rotateAngleX = still[o + 6]; m.render(f % 50 < 25 ? 0.0625f : 0.05f); }
                corvid.feature.ModelBatch.exit();
            }
            if (ways.get(0).size() != ways.get(1).size()) differ++;
            for (int i = 0; i < Math.min(ways.get(0).size(), ways.get(1).size()); i++) { vertices += ways.get(0).get(i).length / 8; if (!Arrays.equals(ways.get(0).get(i), ways.get(1).get(i))) differ++; }
        }
        corvid.feature.ModelBatch.captured = null; corvid.feature.ModelBatch.keep = true;
        System.out.println("CHECK models: " + vertices + " vertices, " + differ + " batches differ, GL error " + GL11.glGetError());
    }
    /** RegionArrays: a buffer's array is set up once and again when the buffer is another one, and nothing stays bound after a layer. */
    static void arrays() throws Exception {
        Class<?> c = corvid.feature.RegionArrays.class; Method start = c.getDeclaredMethod("start"), stop = c.getDeclaredMethod("stop"); start.setAccessible(true); stop.setAccessible(true);
        StringBuilder b = new StringBuilder(); int off = corvid.feature.RegionArrays.bind(0); b.append(off == 0 && !corvid.feature.RegionArrays.ready());
        start.invoke(null); int name = corvid.feature.RegionArrays.bind(0); b.append(" ").append(name > 0 && !corvid.feature.RegionArrays.ready() && GL11.glIsEnabled(32884) && GL11.glIsEnabled(32886));
        b.append(" ").append(corvid.feature.RegionArrays.bind(name) == name && corvid.feature.RegionArrays.ready() && GL11.glGetInteger(0x85B5) == name);
        int moved = corvid.feature.RegionArrays.moved(corvid.feature.RegionArrays.moved(name)); b.append(" ").append(corvid.feature.RegionArrays.bind(moved) == name && !corvid.feature.RegionArrays.ready());
        stop.invoke(null); b.append(" ").append(GL11.glGetInteger(0x85B5) == 0 && !GL11.glIsEnabled(32884) && corvid.feature.RegionArrays.deleted(name) == 0 && !org.lwjgl.opengl.GL30.glIsVertexArray(name));
        System.out.println("CHECK arrays: " + b + ", GL error " + GL11.glGetError());
    }
    /** Name tags with lines, scrambled letters and signs the Smooth Font lacks: nothing is drawn while they are laid out, and all of them in the batch. */
    static boolean names(net.minecraft.client.Minecraft mc) throws Exception {
        net.minecraft.client.renderer.entity.RenderManager rm = (net.minecraft.client.renderer.entity.RenderManager) raw(net.minecraft.client.renderer.entity.RenderManager.class); set(mc, net.minecraft.client.Minecraft.class, net.minecraft.client.renderer.entity.RenderManager.class, 0, rm); net.minecraft.entity.Entity e = (net.minecraft.entity.Entity) raw(net.minecraft.entity.item.EntityArmorStand.class); rm.livingPlayer = e; mc.fontRendererObj.setUnicodeFlag(false);
        net.minecraft.client.renderer.GlStateManager.clear(16640); GL11.glMatrixMode(5889); GL11.glLoadIdentity(); GL11.glFrustum(-0.05, 0.05, -0.05, 0.05, 0.05, 100); GL11.glMatrixMode(5888); GL11.glLoadIdentity(); java.nio.IntBuffer px = org.lwjgl.BufferUtils.createIntBuffer(1024 * 700); int[] lit = new int[2]; boolean all = corvid.feature.HdFont.covers("Name");
        for (int i = 0; i < 40; i++) for (String s : new String[] {"\u00a7mold", "\u00a7a\u00a7kName", "\u30c4 sign", "Plain"}) all &= corvid.feature.NameTags.label(e, s, 0, -1, -4, 64);
        for (int k = 0; k < 2; k++) { GL11.glReadPixels(0, 0, 1024, 700, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, px); for (int i = 0; i < px.capacity(); i++) if (px.get(i) != px.get(0)) lit[k]++; if (k == 0) corvid.feature.NameTags.flush(); }
        return all && lit[0] == 0 && lit[1] > 100 && corvid.feature.NameTags.lastTags == 160;
    }
    /** A character the game's font has no picture of, and both kinds of lists moved 40 down, then watched frame by frame. */
    static void lists(net.minecraft.client.Minecraft mc, net.minecraft.client.gui.FontRenderer fr, net.minecraft.client.resources.data.IMetadataSerializer meta, net.minecraft.client.resources.IResourceManager res) throws Exception {
        net.minecraft.client.resources.LanguageManager lang = new net.minecraft.client.resources.LanguageManager(meta, "en_US"); set(mc, net.minecraft.client.Minecraft.class, net.minecraft.client.resources.LanguageManager.class, 0, lang); mc.displayWidth = 1024; mc.displayHeight = 768;
        net.minecraft.client.gui.GuiSlot slot = new net.minecraft.client.gui.GuiSlot(mc, 300, 200, 10, 110, 20) { protected int getSize() { return 30; } protected void elementClicked(int i, boolean twice, int x, int y) { } protected boolean isSelected(int i) { return false; } protected void drawBackground() { } protected void drawSlot(int i, int x, int y, int h, int mx, int my) { } };
        net.minecraftforge.fml.client.GuiScrollingList forge = new net.minecraftforge.fml.client.GuiScrollingList(mc, 100, 100, 10, 110, 10, 20, 512, 384) { protected int getSize() { return 30; } protected void elementClicked(int i, boolean twice) { } protected boolean isSelected(int i) { return false; } protected void drawBackground() { } protected void drawSlot(int i, int right, int top, int buffer, net.minecraft.client.renderer.Tessellator t) { } };
        Field a = null, b = net.minecraftforge.fml.client.GuiScrollingList.class.getDeclaredField("scrollDistance"); for (Field g : net.minecraft.client.gui.GuiSlot.class.getDeclaredFields()) if (g.getName().equals("field_148169_q")) a = g; a.setAccessible(true); b.setAccessible(true);
        // One notch of the wheel: Forge's list takes it from the mouse itself, and Minecraft's then sees the same event.
        java.nio.ByteBuffer notch = java.nio.ByteBuffer.allocate(22); notch.put((byte) -1).put((byte) 0).putInt(50).putInt(50).putInt(-1).putLong(0).flip();
        for (Field g : org.lwjgl.input.Mouse.class.getDeclaredFields()) { g.setAccessible(true); if (g.getName().equals("created")) g.setBoolean(null, true); if (g.getName().equals("readBuffer")) g.set(null, java.nio.ByteBuffer.allocate(0)); if (g.getName().equals("clipMouseCoordinatesToWindow")) g.setBoolean(null, false); }
        slot.drawScreen(50, 50, 0); forge.drawScreen(50, 50, 0); for (Field g : org.lwjgl.input.Mouse.class.getDeclaredFields()) if (g.getName().equals("readBuffer")) { g.setAccessible(true); g.set(null, notch); } forge.drawScreen(50, 50, 0); slot.handleMouseInput(); boolean[] between = new boolean[2];
        for (int i = 0; i < 80; i++) { Thread.sleep(10); slot.drawScreen(50, 50, 0); forge.drawScreen(50, 50, 0); between[0] |= a.getFloat(slot) > 0 && a.getFloat(slot) < 60; between[1] |= b.getFloat(forge) > 0 && b.getFloat(forge) < 60; }
        System.out.println("CHECK lists: hidden character " + (fr.getStringWidth("7\u26bd1") - fr.getStringWidth("71")) + " wide, smooth " + between[0] + " " + between[1] + ", at " + a.getFloat(slot) + " " + b.getFloat(forge) + ", GL error " + GL11.glGetError());
    }
    static corvid.feature.CrosshairPicture drawn(int size, int seed) { corvid.feature.CrosshairPicture p = new corvid.feature.CrosshairPicture(size); Random r = new Random(seed); for (int i = 0; i < 30; i++) p.paint(r.nextInt(size), r.nextInt(size), 0xFF000000 | r.nextInt(3) * 0x7F, 3); return p; }
    /** The profile as shared, through the message the marketplace holds, and got back; `then` changes the crosshair in between. */
    static String around(corvid.feature.Crosshair c, Runnable then) {
        corvid.Config.saveProfile("Mine"); com.google.gson.JsonObject m = new com.google.gson.JsonObject(); m.addProperty("event", "message"); m.addProperty("id", "Check1"); m.addProperty("time", 1); String body = corvid.feature.ProfileMarket.body("Mine", corvid.Config.shareable("Mine")); m.addProperty("message", body); then.run();
        return corvid.Config.saveShared("Got", corvid.feature.ProfileMarket.fromMessage(m.toString()).profile) ? body : "not saved";
    }
    /** A shared profile brings the crosshair drawn or saved by its maker, keeps the drawing you had, and lets nothing else through as text. */
    static void market(net.minecraft.client.Minecraft mc) throws Exception {
        set(mc, net.minecraft.client.Minecraft.class, net.minecraft.util.Session.class, 0, new net.minecraft.util.Session("Tester", "0", "0", "legacy")); java.io.File config = new java.io.File(System.getProperty("head.home"), "config"); config.mkdirs();
        Method load = corvid.Config.class.getDeclaredMethod("load", java.io.File.class); load.setAccessible(true); load.invoke(null, config); corvid.feature.Crosshair c = corvid.Modules.crosshair; corvid.feature.CrosshairPicture mine = drawn(32, 1), own = drawn(16, 2), saved = drawn(15, 3);
        for (corvid.Setting s : corvid.Modules.get("customtext").settings) if (s.id.equals("text")) s.setText("SECRET words");
        c.mode.set(2); c.canvasSize.set(1); c.canvas(mine); String body = around(c, () -> { c.mode.set(0); c.canvasSize.set(0); c.canvas(own); });
        boolean canvas = c.mode.index() == 2 && Arrays.equals(c.canvas().argb, mine.argb), kept = false; for (corvid.feature.CrosshairPicture.Saved s : corvid.feature.CrosshairPicture.saved()) kept |= Arrays.equals(s.picture.argb, own.argb);
        c.mode.set(1); c.presetFile.setText(corvid.feature.CrosshairPicture.keep(saved)); String second = around(c, () -> { for (corvid.feature.CrosshairPicture.Saved s : new ArrayList<corvid.feature.CrosshairPicture.Saved>(corvid.feature.CrosshairPicture.saved())) corvid.feature.CrosshairPicture.delete(s); c.presetFile.setText("gone.png"); });
        boolean preset = c.mode.index() == 1 && Arrays.equals(c.presetPicture().argb, saved.argb); c.presetFile.setText(""); c.preset.set(4); around(c, () -> c.presetFile.setText(corvid.feature.CrosshairPicture.saved().get(0).file.getName())); boolean builtIn = c.presetPicture() == corvid.feature.CrosshairPicture.OWN.get(4);
        String big = drawn(64, 4).text(); byte[] wide = Base64.getDecoder().decode(big); wide[18] = 1; int bad = 0; for (String t : new String[] {"SECRET words", "", "iVBORw0KGgo=", Base64.getEncoder().encodeToString(wide)}) if (corvid.feature.CrosshairPicture.shared(t) != null) bad++;
        System.out.println("CHECK market: drawing " + canvas + ", own drawing kept " + kept + ", saved preset " + preset + ", built in " + builtIn + ", bad pictures let in " + bad + ", texts " + (body + second).contains("SECRET") + ", fits " + (body.length() < 4000));
    }
    static int pixel(int x, int y) { java.nio.ByteBuffer b = org.lwjgl.BufferUtils.createByteBuffer(4); GL11.glReadPixels(x, y, 1, 1, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, b); return (b.get(0) & 255) << 16 | (b.get(1) & 255) << 8 | b.get(2) & 255; }
    static final boolean[] DEPTH = new boolean[1];
    static final class Overlay extends net.minecraft.client.gui.GuiIngame { Overlay() { super(null); } public void renderGameOverlay(float t) { DEPTH[0] = GL11.glIsEnabled(GL11.GL_DEPTH_TEST); } }
    /** A screen closed to the game fades away to exactly the game; the HUD is drawn with the depth test on after a blur left it off; no words stay from parts of the crosshair page out of view. */
    static int loads; static Object group;
    public static void load(ResourceLocation r) throws Exception { loads++; shader(group); }
    static void shader(Object g) { set(net.minecraft.client.Minecraft.getMinecraft().entityRenderer, net.minecraft.client.renderer.EntityRenderer.class, net.minecraft.client.shader.ShaderGroup.class, 0, g); }
    /** Motion Blur comes back after F5 but a shader that will not load is tried once; an inventory the server sends is no pickup; a lifted chat's links are where it is drawn. */
    static void again() throws Exception {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft(); mc.currentScreen = null; StringBuilder tried = new StringBuilder(); net.minecraft.client.renderer.OpenGlHelper.shadersSupported = true;
        Field load = corvid.feature.Shaders.class.getDeclaredField("load"); load.setAccessible(true); load.set(null, Check.class.getDeclaredMethod("load", ResourceLocation.class));
        group = raw(net.minecraft.client.shader.ShaderGroup.class); set(group, net.minecraft.client.shader.ShaderGroup.class, List.class, 0, new ArrayList<Object>()); shader(null); corvid.Modules.motionBlur.setEnabled(true);
        for (int i = 0; i < 3; i++) { if (i == 2) group = null; if (i > 0) shader(null); for (int k = 0; k < 3; k++) corvid.feature.Shaders.update(); tried.append(loads).append(' '); }
        corvid.Modules.motionBlur.setEnabled(false);
        mc.playerController = (net.minecraft.client.multiplayer.PlayerControllerMP) raw(net.minecraft.client.multiplayer.PlayerControllerMP.class); set(mc.playerController, net.minecraft.client.multiplayer.PlayerControllerMP.class, WorldSettings.GameType.class, 0, WorldSettings.GameType.SURVIVAL);
        mc.thePlayer.inventory = new net.minecraft.entity.player.InventoryPlayer(mc.thePlayer); corvid.hud.PickupHud hud = new corvid.hud.PickupHud(); int seen = corvid.hud.PickupHud.seen; StringBuilder picked = new StringBuilder();
        for (int count : new int[] {0, 5, 8}) { if (count > 0) mc.thePlayer.inventory.mainInventory[3] = new net.minecraft.item.ItemStack(Items.iron_ingot, count); for (int k = 0; k < (count == 5 ? 30 : 3); k++) hud.tick(); picked.append(corvid.hud.PickupHud.seen - seen).append(' '); }
        net.minecraft.client.gui.GuiNewChat chat = new net.minecraft.client.gui.GuiNewChat(mc) { public boolean getChatOpen() { return true; } }; List<Object> drawn = new ArrayList<>(); drawn.add(new net.minecraft.client.gui.ChatLine(0, new ChatComponentText("a link"), 0)); set(chat, net.minecraft.client.gui.GuiNewChat.class, List.class, 2, drawn);
        mc.gameSettings.chatScale = mc.gameSettings.chatWidth = mc.gameSettings.chatHeightFocused = 1; int f = new net.minecraft.client.gui.ScaledResolution(mc).getScaleFactor(); StringBuilder link = new StringBuilder(); for (int up : new int[] {0, 40}) { corvid.feature.Chat.lifted = up; link.append(chat.getChatComponent(6 * f, 31 * f) != null).append(' ').append(chat.getChatComponent(6 * f, 71 * f) != null).append(' '); }
        // The loading screen's art: one white column in four becomes a quarter white everywhere, none of them skipped.
        java.awt.image.BufferedImage art = new java.awt.image.BufferedImage(16, 4, 2), small; for (int i = 0; i < 64; i++) art.setRGB(i % 16, i / 16, i % 4 == 1 ? 0xFFFFFFFF : 0);
        small = corvid.theme.LoadingScreen.scaled(art, 4, 1); boolean even = small.getWidth() == 4 && small.getHeight() == 1; for (int i = 0; i < 4 && even; i++) even = Math.abs((small.getRGB(i, 0) >>> 24) - 64) < 2 && (small.getRGB(i, 0) & 0xFF) > 250;
        corvid.feature.Chat.lifted = 0; System.out.println("CHECK again: shader loads " + tried + "pickups " + picked + "links " + link + "loading art " + even + " end");
    }
    static void closing(net.minecraft.client.Minecraft mc) throws Exception {
        mc.gameSettings.guiScale = 2; mc.theWorld = (net.minecraft.client.multiplayer.WorldClient) raw(net.minecraft.client.multiplayer.WorldClient.class); mc.thePlayer = (net.minecraft.client.entity.EntityPlayerSP) raw(net.minecraft.client.entity.EntityPlayerSP.class);
        mc.entityRenderer = (net.minecraft.client.renderer.EntityRenderer) raw(net.minecraft.client.renderer.EntityRenderer.class); set(mc.entityRenderer, net.minecraft.client.renderer.EntityRenderer.class, net.minecraft.client.Minecraft.class, 0, mc);
        net.minecraft.client.gui.GuiScreen screen = new net.minecraft.client.gui.GuiScreen() { public void drawScreen(int x, int y, float t) { drawDefaultBackground(); drawRect(200, 150, 300, 250, 0xFFFF0000); } }; screen.setWorldAndResolution(mc, 512, 384); GL11.glViewport(0, 0, 1024, 768); GL11.glDisable(GL11.GL_SCISSOR_TEST); GL11.glGetError(); net.minecraft.client.renderer.GlStateManager.depthFunc(515);
        GL11.glClearColor(0, 0, 1, 1); GL11.glClear(16640); corvid.theme.Closing.screen(screen, null); boolean apart = pixel(500, 384) == 0xFF && pixel(5, 5) == 0xFF; int first = 0, corner = 0, back = 0, was = -1, steps = 0;
        for (int i = 0; i < 60; i++) { GL11.glClearColor(0, 1, 0, 1); GL11.glClear(16640); corvid.theme.Closing.draw(); int now = pixel(500, 384), green = now >> 8 & 255; if (i == 0) { first = now; corner = pixel(5, 5); } if (green < was) back++; if (green > was) steps++; was = green; Thread.sleep(5); }
        boolean gone = pixel(500, 384) == 0xFF00 && pixel(5, 5) == 0xFF00; corvid.theme.Closing.screen(screen, null); corvid.theme.Closing.screen(null, screen); corvid.theme.Closing.draw(); boolean dropped = pixel(500, 384) == 0xFF00;
        net.minecraft.client.renderer.GlStateManager.disableDepth(); corvid.feature.Visuals.overlay((net.minecraft.client.gui.GuiIngame) raw(Overlay.class), 0);
        corvid.gui.SettingsScreen page = new corvid.gui.SettingsScreen(null, corvid.Modules.crosshair); net.minecraft.client.gui.GuiScreen shown = page; shown.setWorldAndResolution(mc, 512, 384); Field part = corvid.gui.SettingsScreen.class.getDeclaredField("crosshair"), scroll = corvid.gui.SettingsScreen.class.getDeclaredField("scroll"); part.setAccessible(true); scroll.setAccessible(true); Object p = part.get(page); Field tip = p.getClass().getDeclaredField("tip"); tip.setAccessible(true);
        corvid.Modules.crosshair.mode.set(1); shown.drawScreen(0, 0, 0); scroll.setInt(page, 10000); for (int i = 0; i < 60; i++) { shown.drawScreen(0, 0, 0); Thread.sleep(5); } tip.set(p, "Delete"); shown.drawScreen(0, 0, 0);
        System.out.println("CHECK closing: starts as the screen " + ((first >> 16) > 200) + ", the game darkened " + ((corner >> 8 & 255) < 120) + ", over the game only when drawn " + apart + ", goes back " + back + ", in steps " + (steps > 5) + ", ends as the game " + gone + ", dropped for another screen " + dropped + ", depth test " + DEPTH[0] + ", words left " + tip.get(p));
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
