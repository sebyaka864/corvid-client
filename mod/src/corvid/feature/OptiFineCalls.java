package corvid.feature;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.nio.ByteBuffer;
import net.minecraft.block.Block;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.resources.model.IBakedModel;
import net.minecraft.client.renderer.vertex.VertexFormat;
import net.minecraft.client.renderer.vertex.VertexFormatElement;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.MovingObjectPosition;
import net.minecraftforge.client.ForgeHooksClient;
import net.minecraftforge.client.MinecraftForgeClient;
import net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraftforge.fml.common.eventhandler.EventBus;
import net.minecraftforge.fml.common.eventhandler.IEventListener;

/**
 * Direct calls for the Forge methods OptiFine reaches through its Reflector on every draw, entity and tile entity
 * (Method.invoke costs several times the call itself). Each stands in for the Reflector call the transformer found
 * next to that method's field and behaves as it does: a RuntimeException from the method passes on, anything else is
 * logged and the default returned. Arguments of an unexpected shape, or a method this Forge lacks, go to the
 * Reflector as before.
 */
public final class OptiFineCalls {
    private static final String R = "net.optifine.reflect.Reflector", RM = "net.optifine.reflect.ReflectorMethod";
    private static volatile boolean broken;
    /** Forge's own methods on Minecraft classes, which the compile classpath (vanilla Minecraft) does not have. */
    private static final MethodHandle PRE_DRAW = forge(VertexFormatElement.EnumUsage.class, "preDraw",
            MethodType.methodType(void.class, VertexFormat.class, int.class, int.class, ByteBuffer.class));
    private static final MethodHandle POST_DRAW = forge(VertexFormatElement.EnumUsage.class, "postDraw",
            MethodType.methodType(void.class, VertexFormat.class, int.class, int.class, ByteBuffer.class));
    private static final MethodHandle ENTITY_PASS = forge(Entity.class, "shouldRenderInPass", MethodType.methodType(boolean.class, int.class));
    private static final MethodHandle TILE_PASS = forge(TileEntity.class, "shouldRenderInPass", MethodType.methodType(boolean.class, int.class));
    private static final MethodHandle TILE_FAST = forge(TileEntity.class, "hasFastRenderer", MethodType.methodType(boolean.class));
    private static final MethodHandle TILE_BOX = forge(TileEntity.class, "getRenderBoundingBox",
            MethodType.methodType(net.minecraft.util.AxisAlignedBB.class));

    /** The method as (Object receiver, arguments...) with its own return type; null when this Forge lacks it. */
    private static MethodHandle forge(Class<?> owner, String name, MethodType type) {
        try {
            MethodHandle h = MethodHandles.publicLookup().findVirtual(owner, name, type);
            MethodType t = h.type().changeParameterType(0, Object.class);
            if (!t.returnType().isPrimitive()) {
                t = t.changeReturnType(Object.class);
            }
            return h.asType(t);
        } catch (Throwable e) {
            System.out.println("[corvid] no Forge " + owner.getSimpleName() + "." + name + ": " + e);
            return null;
        }
    }
    private static final MethodHandle BLOCK_LAYER = forge(Block.class, "canRenderInLayer",
            MethodType.methodType(boolean.class, net.minecraft.util.EnumWorldBlockLayer.class));
    private static final MethodHandle BLOCK_TILE = forge(Block.class, "hasTileEntity",
            MethodType.methodType(boolean.class, net.minecraft.block.state.IBlockState.class));
    private static MethodHandle voidObj, boolObj, objObj, boolStatic, intStatic, voidStatic;

    private OptiFineCalls() {
    }

    public static void preDraw(Object usage, Object m, Object[] a) {
        if (drawArgs(a)) {
            preDraw(usage, m, a[0], (int) (Integer) a[1], (int) (Integer) a[2], a[3]);
        } else {
            callVoid(usage, m, a);
        }
    }

    public static void preDraw(Object usage, Object m, Object format, int element, int stride, Object buffer) {
        if (!broken && usage instanceof VertexFormatElement.EnumUsage && PRE_DRAW != null) {
            try {
                PRE_DRAW.invokeExact(usage, (VertexFormat) format, element, stride, (ByteBuffer) buffer);
                return;
            } catch (LinkageError e) {
                broken(e);
            } catch (RuntimeException e) {
                throw e;
            } catch (Throwable e) {
                e.printStackTrace();
                return;
            }
        }
        callVoid(usage, m, new Object[] {format, element, stride, buffer});
    }

    public static void postDraw(Object usage, Object m, Object[] a) {
        if (drawArgs(a)) {
            postDraw(usage, m, a[0], (int) (Integer) a[1], (int) (Integer) a[2], a[3]);
        } else {
            callVoid(usage, m, a);
        }
    }

    public static void postDraw(Object usage, Object m, Object format, int element, int stride, Object buffer) {
        if (!broken && usage instanceof VertexFormatElement.EnumUsage && POST_DRAW != null) {
            try {
                POST_DRAW.invokeExact(usage, (VertexFormat) format, element, stride, (ByteBuffer) buffer);
                return;
            } catch (LinkageError e) {
                broken(e);
            } catch (RuntimeException e) {
                throw e;
            } catch (Throwable e) {
                e.printStackTrace();
                return;
            }
        }
        callVoid(usage, m, new Object[] {format, element, stride, buffer});
    }

    private static boolean drawArgs(Object[] a) {
        return a != null && a.length == 4 && a[0] instanceof VertexFormat && a[1] instanceof Integer && a[2] instanceof Integer
                && a[3] instanceof ByteBuffer;
    }

    public static boolean entityInPass(Object entity, Object m, Object[] a) {
        if (!broken && ENTITY_PASS != null && entity instanceof Entity && a != null && a.length == 1 && a[0] instanceof Integer) {
            try {
                return (boolean) ENTITY_PASS.invokeExact(entity, (int) (Integer) a[0]);
            } catch (LinkageError e) {
                broken(e);
            } catch (RuntimeException e) {
                throw e;
            } catch (Throwable e) {
                e.printStackTrace();
                return false;
            }
        }
        return callBoolean(entity, m, a);
    }

    public static boolean tileFast(Object tile, Object m, Object[] a) {
        return a == null || a.length == 0 ? tileFast(tile, m) : callBoolean(tile, m, a);
    }

    public static boolean tileFast(Object tile, Object m) {
        if (!broken && TILE_FAST != null && tile instanceof TileEntity) {
            try {
                return (boolean) TILE_FAST.invokeExact(tile);
            } catch (LinkageError e) {
                broken(e);
            } catch (RuntimeException e) {
                throw e;
            } catch (Throwable e) {
                e.printStackTrace();
                return false;
            }
        }
        return callBoolean(tile, m, NONE);
    }

    public static boolean tileInPass(Object tile, Object m, Object[] a) {
        return a != null && a.length == 1 && a[0] instanceof Integer ? tileInPass(tile, m, (int) (Integer) a[0]) : callBoolean(tile, m, a);
    }

    public static boolean tileInPass(Object tile, Object m, int pass) {
        // RenderGlobal.renderEntities asks this for each tile entity right before drawing it; a mod's own beacon may be drawn wider.
        if (tile != null && tile.getClass() == net.minecraft.tileentity.TileEntityBeacon.class && Particles.beamHidden(((TileEntity) tile).getPos())) {
            return false;
        }
        if (!broken && TILE_PASS != null && tile instanceof TileEntity) {
            try {
                return (boolean) TILE_PASS.invokeExact(tile, pass);
            } catch (LinkageError e) {
                broken(e);
            } catch (RuntimeException e) {
                throw e;
            } catch (Throwable e) {
                e.printStackTrace();
                return false;
            }
        }
        return callBoolean(tile, m, new Object[] {pass});
    }

    private static final java.util.ArrayList<Kept> BOXED = new java.util.ArrayList<Kept>();
    private static int boxTicks;
    /** Self-test: false works every box out each time, as before. */
    public static boolean keepBoxes = true;

    /** Each second the kept boxes go, so a block changed under its tile entity is boxed again within a second. */
    public static void tickBoxes() {
        if (++boxTicks >= 20) {
            boxTicks = 0;
            for (Kept tile : BOXED) {
                tile.corvid$box(null);
            }
            BOXED.clear();
        }
    }

    /**
     * Forge's TileEntity.getRenderBoundingBox reads the block twice from the world (signs, skulls...) for each tile entity
     * on every frame; the box only changes with the block, so it is kept (boxes are immutable).
     */
    public static Object tileBox(Object tile, Object m, Object[] a) {
        return a == null || a.length == 0 ? tileBox(tile, m) : call(tile, m, a);
    }

    public static Object tileBox(Object tile, Object m) {
        if (!broken && TILE_BOX != null && tile instanceof TileEntity) {
            try {
                if (keepBoxes && tile instanceof Kept) {
                    Kept kept = (Kept) tile;
                    Object box = kept.corvid$box();
                    if (box == null) {
                        box = (Object) TILE_BOX.invokeExact(tile);
                        kept.corvid$box(box);
                        BOXED.add(kept);
                    }
                    return box;
                }
                return (Object) TILE_BOX.invokeExact(tile);
            } catch (LinkageError e) {
                broken(e);
            } catch (RuntimeException e) {
                throw e;
            } catch (Throwable e) {
                e.printStackTrace();
                return null;
            }
        }
        return call(tile, m, NONE);
    }

    public static boolean busPost(Object bus, Object m, Object[] a) {
        if (!broken && bus instanceof EventBus && a != null && a.length == 1 && a[0] instanceof Event) {
            try {
                return ((EventBus) bus).post((Event) a[0]);
            } catch (LinkageError e) {
                broken(e);
            } catch (RuntimeException e) {
                throw e;
            } catch (Throwable e) {
                e.printStackTrace();
                return false;
            }
        }
        return callBoolean(bus, m, a);
    }

    public static Object busPostObject(Object bus, Object m, Object[] a) {
        if (!broken && bus instanceof EventBus && a != null && a.length == 1 && a[0] instanceof Event) {
            try {
                return ((EventBus) bus).post((Event) a[0]);
            } catch (LinkageError e) {
                broken(e);
            } catch (RuntimeException e) {
                throw e;
            } catch (Throwable e) {
                e.printStackTrace();
                return null;
            }
        }
        return call(bus, m, a);
    }

    public static boolean blockHighlight(Object m, Object[] a) {
        if (!broken && a != null && a.length == 6 && a[0] instanceof RenderGlobal && a[1] instanceof EntityPlayer
                && a[2] instanceof MovingObjectPosition && a[3] instanceof Integer && (a[4] == null || a[4] instanceof ItemStack)
                && a[5] instanceof Float) {
            try {
                return ForgeHooksClient.onDrawBlockHighlight((RenderGlobal) a[0], (EntityPlayer) a[1], (MovingObjectPosition) a[2],
                        (Integer) a[3], (ItemStack) a[4], (Float) a[5]);
            } catch (LinkageError e) {
                broken(e);
            } catch (RuntimeException e) {
                throw e;
            } catch (Throwable e) {
                e.printStackTrace();
                return false;
            }
        }
        return callBooleanStatic(m, a);
    }

    public static Object cameraTransforms(Object m, Object[] a) {
        if (!broken && a != null && a.length == 2 && a[0] instanceof IBakedModel && a[1] instanceof ItemCameraTransforms.TransformType) {
            try {
                return ForgeHooksClient.handleCameraTransforms((IBakedModel) a[0], (ItemCameraTransforms.TransformType) a[1]);
            } catch (LinkageError e) {
                broken(e);
            } catch (RuntimeException e) {
                throw e;
            } catch (Throwable e) {
                e.printStackTrace();
                return null;
            }
        }
        return callStatic(m, a);
    }

    public static void fogRender(Object m, Object[] a) {
        if (!broken && a != null && a.length == 6 && a[0] instanceof EntityRenderer && a[1] instanceof Entity
                && (a[2] == null || a[2] instanceof Block) && a[3] instanceof Float && a[4] instanceof Integer && a[5] instanceof Float) {
            try {
                ForgeHooksClient.onFogRender((EntityRenderer) a[0], (Entity) a[1], (Block) a[2], (Float) a[3], (Integer) a[4], (Float) a[5]);
                return;
            } catch (LinkageError e) {
                broken(e);
            } catch (RuntimeException e) {
                throw e;
            } catch (Throwable e) {
                e.printStackTrace();
                return;
            }
        }
        callVoidStatic(m, a);
    }

    public static float fogDensity(Object m, Object[] a) {
        if (!broken && a != null && a.length == 5 && a[0] instanceof EntityRenderer && a[1] instanceof Entity
                && (a[2] == null || a[2] instanceof Block) && a[3] instanceof Float && a[4] instanceof Float) {
            try {
                return ForgeHooksClient.getFogDensity((EntityRenderer) a[0], (Entity) a[1], (Block) a[2], (Float) a[3], (Float) a[4]);
            } catch (LinkageError e) {
                broken(e);
            } catch (RuntimeException e) {
                throw e;
            } catch (Throwable e) {
                e.printStackTrace();
                return 0;
            }
        }
        return callFloatStatic(m, a);
    }

    /** Fast constructors for the events OptiFine creates every frame and for every entity; keyed by identity. */
    private static volatile Object[] constructors = new Object[64];
    private static final Object SLOW = new Object();

    /** As Constructor.newInstance, through a method handle; anything unusual goes to Constructor.newInstance itself. */
    public static Object construct(java.lang.reflect.Constructor<?> c, Object[] a)
            throws InstantiationException, IllegalAccessException, java.lang.reflect.InvocationTargetException {
        Object h = handle(c);
        if (h instanceof Object[] && fits((Class<?>[]) ((Object[]) h)[1], (Class<?>[]) ((Object[]) h)[2], a)) {
            try {
                return (Object) ((MethodHandle) ((Object[]) h)[0]).invokeExact(a == null ? NONE : a);
            } catch (Throwable e) {
                throw new java.lang.reflect.InvocationTargetException(e);
            }
        }
        return c.newInstance(a);
    }

    private static final Object[] NONE = new Object[0];

    private static boolean fits(Class<?>[] types, Class<?>[] wrapped, Object[] a) {
        int n = a == null ? 0 : a.length;
        if (n != types.length) {
            return false;
        }
        for (int i = 0; i < n; i++) {
            Class<?> t = types[i];
            Object v = a[i];
            if (t.isPrimitive()) {
                if (v == null || v.getClass() != wrapped[i]) {
                    return false;
                }
            } else if (v != null && !t.isInstance(v)) {
                return false;
            }
        }
        return true;
    }

    private static Object handle(java.lang.reflect.Constructor<?> c) {
        Object[] t = constructors;
        int mask = (t.length >> 1) - 1;
        for (int i = System.identityHashCode(c) & mask;; i = (i + 1) & mask) {
            Object k = t[2 * i];
            if (k == c) {
                return t[2 * i + 1];
            }
            if (k == null) {
                break;
            }
        }
        return add(c);
    }

    private static synchronized Object add(java.lang.reflect.Constructor<?> c) {
        Object h;
        try {
            if (java.lang.reflect.Modifier.isAbstract(c.getDeclaringClass().getModifiers()) || c.getDeclaringClass().getName().startsWith("java.")) {
                h = SLOW;
            } else {
                Class<?>[] types = c.getParameterTypes();
                int n = types.length;
                Class<?>[] wrapped = new Class<?>[n];
                for (int i = 0; i < n; i++) {
                    wrapped[i] = types[i].isPrimitive() ? MethodType.methodType(types[i]).wrap().returnType() : types[i];
                }
                h = new Object[] {MethodHandles.publicLookup().unreflectConstructor(c).asType(MethodType.genericMethodType(n))
                        .asSpreader(Object[].class, n), types, wrapped};
            }
        } catch (Throwable e) {
            h = SLOW;
        }
        Object[] old = constructors;
        int count = 0;
        for (int i = 0; i < old.length; i += 2) {
            if (old[i] != null) {
                count++;
            }
        }
        if (count >= 512) {
            return h;
        }
        Object[] t = new Object[count * 4 >= old.length ? old.length * 2 : old.length];
        int mask = (t.length >> 1) - 1;
        for (int j = -2; j < old.length; j += 2) {
            Object k = j < 0 ? c : old[j];
            if (k == null) {
                continue;
            }
            Object v = j < 0 ? h : old[j + 1];
            int i = System.identityHashCode(k) & mask;
            while (t[2 * i] != null && t[2 * i] != k) {
                i = (i + 1) & mask;
            }
            if (t[2 * i] == null) {
                t[2 * i] = k;
                t[2 * i + 1] = v;
            }
        }
        constructors = t;
        return h;
    }

    /** Chunks that arrived from the server so far; a RenderChunk's blank chunk is good until this changes. */
    public static volatile int arrivals = 1;

    public static void chunkArrived() {
        arrivals++;
    }

    /** OptiFine's RenderChunk check for its kept chunk: loaded, or the blank one with no chunk arrived since. */
    public static boolean chunkUsable(net.minecraft.world.chunk.Chunk chunk, int arrivalsThen) {
        return chunk.isLoaded() || (chunk instanceof net.minecraft.world.chunk.EmptyChunk && arrivalsThen == arrivals);
    }

    /** Forge's event bus; OptiFine reads it through reflection for every event it posts. */
    private static final java.util.concurrent.ConcurrentHashMap<Object, Object> listenerLists = new java.util.concurrent.ConcurrentHashMap<Object, Object>();
    private static int busId = -1;
    public static int unheardEvents;

    private static final java.util.concurrent.ConcurrentHashMap<Object, Boolean> namePre = new java.util.concurrent.ConcurrentHashMap<Object, Boolean>();
    private static boolean nameTagsUnhooked;

    /**
     * Reflector.postForgeBusEvent, before it builds the event: 1 cancelled, 0 not, -1 build and post it. A name tag hidden by
     * Name Distance is cancelled here, so Corvid's own listener no longer makes OptiFine build one event per entity a frame.
     */
    public static int answer(Object constructor, Object[] a) {
        return answer(constructor, a != null && a.length > 0 ? a[0] : null);
    }

    private static MethodHandle postEvent;

    /** Reflector.postForgeBusEvent for the events of a living entity being drawn: built only when somebody listens. */
    public static boolean livingEvent(Object constructor, Object entity, Object renderer, double x, double y, double z) {
        int known = answer(constructor, entity);
        if (known >= 0) {
            return known == 1;
        }
        try {
            if (postEvent == null) {
                Class<?> r = Class.forName(R, false, OptiFineCalls.class.getClassLoader());
                postEvent = MethodHandles.publicLookup().findStatic(r, "postForgeBusEvent", MethodType.methodType(boolean.class,
                        Class.forName("net.optifine.reflect.ReflectorConstructor", false, r.getClassLoader()), Object[].class))
                        .asType(MethodType.methodType(boolean.class, Object.class, Object[].class));
            }
            return (boolean) postEvent.invokeExact(constructor, new Object[] {entity, renderer, x, y, z});
        } catch (Throwable e) {
            throw rethrow(e);
        }
    }

    private static int answer(Object constructor, Object first) {
        if (constructor != null && namePre(constructor)) {
            if (!nameTagsUnhooked) {
                nameTagsUnhooked = true;
                net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(corvid.Events.NAME_TAGS);
            }
            if (first instanceof Entity && corvid.feature.Visuals.nameHidden((Entity) first)) {
                return 1;
            }
        }
        IEventListener[] heard = listeners(constructor);
        if (heard != null && (heard.length == 0 || first instanceof Entity
                && !(first instanceof net.minecraft.entity.player.EntityPlayer) && playersOnly(heard))) {
            unheardEvents++;
            return 0;
        }
        return -1;
    }

    private static boolean namePre(Object constructor) {
        Boolean known = namePre.get(constructor);
        if (known == null) {
            try {
                Object c = constructor.getClass().getMethod("getTargetConstructor").invoke(constructor);
                known = c instanceof java.lang.reflect.Constructor
                        && ((java.lang.reflect.Constructor<?>) c).getDeclaringClass() == net.minecraftforge.client.event.RenderLivingEvent.Specials.Pre.class;
            } catch (Throwable t) {
                known = false;
            }
            namePre.put(constructor, known);
        }
        return known;
    }

    /** True when no listener would see the event OptiFine is about to build (RenderLivingEvent for every entity), so it is not built. */
    public static boolean unheard(Object constructor) {
        IEventListener[] heard = listeners(constructor);
        if (heard == null || heard.length > 0) {
            return false;
        }
        unheardEvents++;
        return true;
    }

    /** The listeners of the event this constructor makes (or of this event class), or null when that cannot be told. */
    private static IEventListener[] listeners(Object constructor) {
        if (broken || constructor == null) {
            return null;
        }
        try {
            Object list = listenerLists.get(constructor);
            if (list == null) {
                Class<?> event = constructor instanceof Class ? (Class<?>) constructor : null;
                if (event == null) {
                    java.lang.reflect.Constructor<?> c = (java.lang.reflect.Constructor<?>) constructor.getClass().getMethod("getTargetConstructor").invoke(constructor);
                    event = c == null ? Object.class : c.getDeclaringClass();
                }
                if (!Event.class.isAssignableFrom(event)) {
                    listenerLists.put(constructor, Boolean.FALSE);
                    return null;
                }
                java.lang.reflect.Field f = event.getDeclaredField("LISTENER_LIST");
                f.setAccessible(true);
                list = f.get(null);
                if (list == null) {
                    return null;
                }
                if (busId < 0) {
                    java.lang.reflect.Field id = EventBus.class.getDeclaredField("busID");
                    id.setAccessible(true);
                    busId = id.getInt(net.minecraftforge.common.MinecraftForge.EVENT_BUS);
                }
                listenerLists.put(constructor, list);
            }
            return list instanceof net.minecraftforge.fml.common.eventhandler.ListenerList
                    ? ((net.minecraftforge.fml.common.eventhandler.ListenerList) list).getListeners(busId) : null;
        } catch (Throwable t) {
            listenerLists.put(constructor, Boolean.FALSE);
            System.out.println("[corvid] OptiFine event kept: " + t);
            return null;
        }
    }

    /** By a list of listeners (Forge makes a new array when they change): whether only 3D Skins is in it, which passes over all but players. */
    private static final java.util.IdentityHashMap<Object, Boolean> PLAYERS_ONLY = new java.util.IdentityHashMap<Object, Boolean>();

    private static boolean playersOnly(IEventListener[] heard) {
        Boolean only = PLAYERS_ONLY.get(heard);
        if (only == null) {
            only = true;
            for (IEventListener l : heard) {
                only &= l instanceof net.minecraftforge.fml.common.eventhandler.EventPriority || l.toString().startsWith("ASM: corvid.feature.SkinLayers$Listener@");
            }
            if (PLAYERS_ONLY.size() > 64) {
                PLAYERS_ONLY.clear();
            }
            PLAYERS_ONLY.put(heard, only);
        }
        return only;
    }

    /** No mod listens to RenderLivingEvent.Pre or Post for anything but players. */
    static boolean livingUnheard() {
        IEventListener[] pre = listeners(net.minecraftforge.client.event.RenderLivingEvent.Pre.class);
        IEventListener[] post = listeners(net.minecraftforge.client.event.RenderLivingEvent.Post.class);
        return pre != null && post != null && playersOnly(pre) && playersOnly(post);
    }

    public static Object eventBus(Object field) {
        return net.minecraftforge.common.MinecraftForge.EVENT_BUS;
    }

    private static final MethodHandle HAS_ENTITIES = chunkField(boolean.class, "field_76644_m", "hasEntities");
    private static final MethodHandle RAIN_MAP = chunkField(Object.class, "field_76638_b", "precipitationHeightMap");

    private static MethodHandle chunkField(Class<?> type, String... names) {
        for (String name : names) {
            try {
                java.lang.reflect.Field f = net.minecraft.world.chunk.Chunk.class.getDeclaredField(name);
                f.setAccessible(true);
                return MethodHandles.lookup().unreflectGetter(f).asType(MethodType.methodType(type, Object.class));
            } catch (Throwable e) {
                // tried under its other name next
            }
        }
        System.out.println("[corvid] no Chunk field " + names[1]);
        return null;
    }

    /** ChunkUtils.hasEntities: read for every chunk in view, every frame. */
    public static boolean chunkHasEntities(Object chunk, Object field, boolean fallback) {
        if (HAS_ENTITIES != null && chunk instanceof net.minecraft.world.chunk.Chunk) {
            try {
                return (boolean) HAS_ENTITIES.invokeExact(chunk);
            } catch (Throwable e) {
                throw rethrow(e);
            }
        }
        return reflectorBoolean(chunk, field, fallback);
    }

    private static MethodHandle maxChunkY, visibilityFinished;
    /** Off only to measure the difference (self-test): every call goes to OptiFine. */
    public static boolean maxCache = true;
    /** Quarter scans OptiFine made (self-test). */
    public static int maxScans;
    private static Object maxWorld, maxEntity;
    private static int maxDistance, maxX, maxZ;
    public static int maxValue;
    private static long maxAt;

    /**
     * RenderGlobal.setupTerrain in singleplayer: OptiFine's ChunkVisibility.getMaxChunkY, the highest section with
     * something in it around the player, which the search for visible sections does not go above. Each call scans a
     * quarter of the chunks around, and the answer is whole after four calls; setupTerrain asks on every frame the view
     * changes. Here the four calls are made at once, so the scan is finished (OptiFine redoes the search until it is),
     * and the answer stands for 50 ms while the world, the player's chunk and the render distance stay the same:
     * OptiFine's own answer is four frames old, which is 50 ms at 80 FPS.
     */
    public static int maxChunkY(Object world, Object entity, int distance) {
        long now = System.nanoTime();
        net.minecraft.entity.Entity e = (net.minecraft.entity.Entity) entity;
        int x = net.minecraft.util.MathHelper.floor_double(e.posX) >> 4, z = net.minecraft.util.MathHelper.floor_double(e.posZ) >> 4;
        if (maxCache && world == maxWorld && entity == maxEntity && distance == maxDistance && x == maxX && z == maxZ
                && now - maxAt < 50_000_000L) {
            return maxValue;
        }
        try {
            if (maxChunkY == null) {
                Class<?> visibility = Class.forName("net.optifine.render.ChunkVisibility", false, OptiFineCalls.class.getClassLoader());
                maxChunkY = MethodHandles.publicLookup().findStatic(visibility, "getMaxChunkY",
                        MethodType.methodType(int.class, net.minecraft.world.World.class, net.minecraft.entity.Entity.class, int.class))
                        .asType(MethodType.methodType(int.class, Object.class, Object.class, int.class));
                visibilityFinished = MethodHandles.publicLookup().findStatic(visibility, "isFinished", MethodType.methodType(boolean.class));
            }
            int value = (int) maxChunkY.invokeExact(world, entity, distance);
            maxScans++;
            if (!maxCache) {
                return value;
            }
            for (int i = 0; i < 3 && !(boolean) visibilityFinished.invokeExact(); i++) {
                value = (int) maxChunkY.invokeExact(world, entity, distance);
                maxScans++;
            }
            if (!(boolean) visibilityFinished.invokeExact()) {
                // Not the cycle expected: OptiFine's way, asked again next frame.
                return value;
            }
            maxValue = value;
        } catch (Throwable t) {
            throw rethrow(t);
        }
        maxWorld = world;
        maxEntity = entity;
        maxDistance = distance;
        maxX = x;
        maxZ = z;
        maxAt = now;
        return maxValue;
    }

    /** ChunkUtils.getPrecipitationHeight's map: read for every column of rain or snow drawn. */
    public static Object chunkRainMap(Object chunk, Object field) {
        if (RAIN_MAP != null && chunk instanceof net.minecraft.world.chunk.Chunk) {
            try {
                return (Object) RAIN_MAP.invokeExact(chunk);
            } catch (Throwable e) {
                throw rethrow(e);
            }
        }
        return reflectorField(chunk, field);
    }

    private static MethodHandle fieldBoolean, fieldObject;

    private static boolean reflectorBoolean(Object o, Object field, boolean fallback) {
        try {
            if (fieldBoolean == null) {
                ClassLoader loader = OptiFineCalls.class.getClassLoader();
                Class<?> rf = Class.forName("net.optifine.reflect.ReflectorField", false, loader);
                fieldBoolean = MethodHandles.publicLookup().findStatic(Class.forName(R, false, loader), "getFieldValueBoolean",
                        MethodType.methodType(boolean.class, Object.class, rf, boolean.class))
                        .asType(MethodType.methodType(boolean.class, Object.class, Object.class, boolean.class));
            }
            return (boolean) fieldBoolean.invokeExact(o, field, fallback);
        } catch (Throwable e) {
            throw rethrow(e);
        }
    }

    private static Object reflectorField(Object o, Object field) {
        try {
            if (fieldObject == null) {
                ClassLoader loader = OptiFineCalls.class.getClassLoader();
                Class<?> rf = Class.forName("net.optifine.reflect.ReflectorField", false, loader);
                fieldObject = MethodHandles.publicLookup().findStatic(Class.forName(R, false, loader), "getFieldValue",
                        MethodType.methodType(Object.class, Object.class, rf)).asType(MethodType.methodType(Object.class, Object.class, Object.class));
            }
            return (Object) fieldObject.invokeExact(o, field);
        } catch (Throwable e) {
            throw rethrow(e);
        }
    }

    public static int renderPass(Object m, Object[] a) {
        if (!broken && (a == null || a.length == 0)) {
            try {
                return MinecraftForgeClient.getRenderPass();
            } catch (LinkageError e) {
                broken(e);
            }
        }
        return callIntStatic(m, a);
    }

    /** Chunk building asks these for every block and layer. */
    public static boolean blockInLayer(Object block, Object m, Object[] a) {
        if (!broken && BLOCK_LAYER != null && block instanceof Block && a != null && a.length == 1
                && a[0] instanceof net.minecraft.util.EnumWorldBlockLayer) {
            try {
                return (boolean) BLOCK_LAYER.invokeExact(block, (net.minecraft.util.EnumWorldBlockLayer) a[0]);
            } catch (LinkageError e) {
                broken(e);
            } catch (RuntimeException e) {
                throw e;
            } catch (Throwable e) {
                e.printStackTrace();
                return false;
            }
        }
        return callBoolean(block, m, a);
    }

    public static boolean blockHasTile(Object block, Object m, Object[] a) {
        if (!broken && BLOCK_TILE != null && block instanceof Block && a != null && a.length == 1
                && a[0] instanceof net.minecraft.block.state.IBlockState) {
            try {
                return (boolean) BLOCK_TILE.invokeExact(block, (net.minecraft.block.state.IBlockState) a[0]);
            } catch (LinkageError e) {
                broken(e);
            } catch (RuntimeException e) {
                throw e;
            } catch (Throwable e) {
                e.printStackTrace();
                return false;
            }
        }
        return callBoolean(block, m, a);
    }

    public static void setRenderLayer(Object m, Object[] a) {
        if (!broken && a != null && a.length == 1 && (a[0] == null || a[0] instanceof net.minecraft.util.EnumWorldBlockLayer)) {
            try {
                ForgeHooksClient.setRenderLayer((net.minecraft.util.EnumWorldBlockLayer) a[0]);
                return;
            } catch (LinkageError e) {
                broken(e);
            }
        }
        callVoidStatic(m, a);
    }

    public static void setRenderPass(Object m, Object[] a) {
        if (!broken && a != null && a.length == 1 && a[0] instanceof Integer) {
            try {
                ForgeHooksClient.setRenderPass((Integer) a[0]);
                return;
            } catch (LinkageError e) {
                broken(e);
            }
        }
        callVoidStatic(m, a);
    }

    private static void broken(LinkageError e) {
        broken = true;
        System.out.println("[corvid] OptiFine direct calls off: " + e);
    }

    private static MethodHandle reflector(String name, Class<?> ret, boolean instance) throws Exception {
        ClassLoader loader = OptiFineCalls.class.getClassLoader();
        Class<?> r = Class.forName(R, false, loader), rm = Class.forName(RM, false, loader);
        MethodType t = instance ? MethodType.methodType(ret, Object.class, rm, Object[].class) : MethodType.methodType(ret, rm, Object[].class);
        MethodHandle h = MethodHandles.publicLookup().findStatic(r, name, t);
        return h.asType(instance ? MethodType.methodType(ret, Object.class, Object.class, Object[].class)
                : MethodType.methodType(ret, Object.class, Object[].class));
    }

    private static RuntimeException rethrow(Throwable e) {
        if (e instanceof RuntimeException) {
            return (RuntimeException) e;
        }
        if (e instanceof Error) {
            throw (Error) e;
        }
        return new RuntimeException(e);
    }

    private static void callVoid(Object o, Object m, Object[] a) {
        try {
            if (voidObj == null) {
                voidObj = reflector("callVoid", void.class, true);
            }
            voidObj.invokeExact(o, m, a);
        } catch (Throwable e) {
            throw rethrow(e);
        }
    }

    private static boolean callBoolean(Object o, Object m, Object[] a) {
        try {
            if (boolObj == null) {
                boolObj = reflector("callBoolean", boolean.class, true);
            }
            return (boolean) boolObj.invokeExact(o, m, a);
        } catch (Throwable e) {
            throw rethrow(e);
        }
    }

    private static Object call(Object o, Object m, Object[] a) {
        try {
            if (objObj == null) {
                objObj = reflector("call", Object.class, true);
            }
            return (Object) objObj.invokeExact(o, m, a);
        } catch (Throwable e) {
            throw rethrow(e);
        }
    }

    private static boolean callBooleanStatic(Object m, Object[] a) {
        try {
            if (boolStatic == null) {
                boolStatic = reflector("callBoolean", boolean.class, false);
            }
            return (boolean) boolStatic.invokeExact(m, a);
        } catch (Throwable e) {
            throw rethrow(e);
        }
    }

    private static int callIntStatic(Object m, Object[] a) {
        try {
            if (intStatic == null) {
                intStatic = reflector("callInt", int.class, false);
            }
            return (int) intStatic.invokeExact(m, a);
        } catch (Throwable e) {
            throw rethrow(e);
        }
    }

    private static MethodHandle objStatic, floatStatic;

    private static Object callStatic(Object m, Object[] a) {
        try {
            if (objStatic == null) {
                objStatic = reflector("call", Object.class, false);
            }
            return (Object) objStatic.invokeExact(m, a);
        } catch (Throwable e) {
            throw rethrow(e);
        }
    }

    private static float callFloatStatic(Object m, Object[] a) {
        try {
            if (floatStatic == null) {
                floatStatic = reflector("callFloat", float.class, false);
            }
            return (float) floatStatic.invokeExact(m, a);
        } catch (Throwable e) {
            throw rethrow(e);
        }
    }

    private static void callVoidStatic(Object m, Object[] a) {
        try {
            if (voidStatic == null) {
                voidStatic = reflector("callVoid", void.class, false);
            }
            voidStatic.invokeExact(m, a);
        } catch (Throwable e) {
            throw rethrow(e);
        }
    }
}
