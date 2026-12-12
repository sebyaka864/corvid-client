package corvid.feature;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.nio.ByteBuffer;
import net.minecraft.client.renderer.RenderGlobal;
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
    private static MethodHandle voidObj, boolObj, objObj, boolStatic, intStatic, voidStatic;

    private OptiFineCalls() {
    }

    public static void preDraw(Object usage, Object m, Object[] a) {
        if (!broken && usage instanceof VertexFormatElement.EnumUsage && PRE_DRAW != null && drawArgs(a)) {
            try {
                PRE_DRAW.invokeExact(usage, (VertexFormat) a[0], (int) (Integer) a[1], (int) (Integer) a[2], (ByteBuffer) a[3]);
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
        callVoid(usage, m, a);
    }

    public static void postDraw(Object usage, Object m, Object[] a) {
        if (!broken && usage instanceof VertexFormatElement.EnumUsage && POST_DRAW != null && drawArgs(a)) {
            try {
                POST_DRAW.invokeExact(usage, (VertexFormat) a[0], (int) (Integer) a[1], (int) (Integer) a[2], (ByteBuffer) a[3]);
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
        callVoid(usage, m, a);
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

    public static boolean tileInPass(Object tile, Object m, Object[] a) {
        if (!broken && TILE_PASS != null && tile instanceof TileEntity && a != null && a.length == 1 && a[0] instanceof Integer) {
            try {
                return (boolean) TILE_PASS.invokeExact(tile, (int) (Integer) a[0]);
            } catch (LinkageError e) {
                broken(e);
            } catch (RuntimeException e) {
                throw e;
            } catch (Throwable e) {
                e.printStackTrace();
                return false;
            }
        }
        return callBoolean(tile, m, a);
    }

    public static Object tileBox(Object tile, Object m, Object[] a) {
        if (!broken && TILE_BOX != null && tile instanceof TileEntity && (a == null || a.length == 0)) {
            try {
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
        return call(tile, m, a);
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
