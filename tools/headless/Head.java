import net.minecraft.launchwrapper.*;
import java.net.*; import java.io.*; import java.util.*;
/** Loads the game's classes as FML does (binary patches, SRG names, Corvid) without starting it. */
public class Head {
    public static void main(String[] a) throws Exception {
        List<URL> urls = new ArrayList<>();
        for (String p : System.getProperty("head.cp").split(";")) urls.add(new File(p).toURI().toURL());
        LaunchClassLoader l = new LaunchClassLoader(urls.toArray(new URL[0]));
        Launch.classLoader = l; Launch.blackboard = new HashMap<>(); Launch.minecraftHome = new File(System.getProperty("head.home"));
        Launch.blackboard.put("fml.deobfuscatedEnvironment", false); Launch.blackboard.put("launchArgs", new HashMap<String, String>());
        Thread.currentThread().setContextClassLoader(l);
        for (String x : new String[] {"net.minecraftforge.fml.relauncher.", "net.minecraftforge.classloading.", "org.apache.", "com.google.common.", "org.objectweb.asm.", "sun.", "java."}) l.addClassLoaderExclusion(x);
        for (String x : new String[] {"net.minecraftforge.fml.common.asm.transformers.", "net.minecraftforge.fml.common.patcher.", "net.minecraftforge.fml.repackage."}) l.addTransformerExclusion(x);
        java.lang.reflect.Field ls = net.minecraftforge.fml.relauncher.FMLRelaunchLog.class.getDeclaredField("side"); ls.setAccessible(true); ls.set(null, net.minecraftforge.fml.relauncher.Side.CLIENT);
        java.lang.reflect.Field side = net.minecraftforge.fml.relauncher.FMLLaunchHandler.class.getDeclaredField("side"); side.setAccessible(true); side.set(null, net.minecraftforge.fml.relauncher.Side.CLIENT);
        Class<?> cpm = l.loadClass("net.minecraftforge.fml.common.patcher.ClassPatchManager");
        cpm.getMethod("setup", net.minecraftforge.fml.relauncher.Side.class).invoke(cpm.getField("INSTANCE").get(null), net.minecraftforge.fml.relauncher.Side.CLIENT);
        Class<?> re = l.loadClass("net.minecraftforge.fml.common.asm.transformers.deobf.FMLDeobfuscatingRemapper");
        re.getMethod("setup", File.class, LaunchClassLoader.class, String.class).invoke(re.getField("INSTANCE").get(null), Launch.minecraftHome, l, "/deobfuscation_data-1.8.9.lzma");
        java.lang.reflect.Method b = Class.forName("net.minecraftforge.fml.relauncher.FMLInjectionData").getDeclaredMethod("build", File.class, LaunchClassLoader.class); b.setAccessible(true); b.invoke(null, Launch.minecraftHome, l);
        java.lang.reflect.Method d = Class.forName("net.minecraftforge.fml.relauncher.FMLInjectionData").getDeclaredMethod("data"); d.setAccessible(true);
        l.registerTransformer("net.minecraftforge.fml.common.asm.transformers.PatchingTransformer");
        l.registerTransformer("net.minecraftforge.fml.common.asm.transformers.DeobfuscationTransformer");
        l.registerTransformer("net.minecraftforge.fml.common.asm.transformers.AccessTransformer");
        l.registerTransformer("net.minecraftforge.fml.common.asm.transformers.EventSubscriptionTransformer");
        l.addTransformerExclusion("corvid.core.");
        if (!Boolean.getBoolean("head.plain")) { l.registerTransformer("corvid.core.ScreenTransformer"); l.addTransformerExclusion("ninefix."); l.registerTransformer("ninefix.NineFixTransformer"); }
        l.loadClass("net.minecraftforge.fml.common.Loader").getMethod("injectData", Object[].class).invoke(null, (Object) d.invoke(null));
        Class.forName("Check", true, l).getMethod("main", String[].class).invoke(null, (Object) a);
        System.exit(0);
    }
}
