import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraftforge.common.config.Config;
import net.minecraftforge.common.config.ConfigManager;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.relauncher.FMLInjectionData;
import net.minecraftforge.fml.relauncher.FMLRelaunchLog;
import net.minecraftforge.fml.relauncher.Side;

/** Run by build-forge.ps1 on the jar it built: {@link Config} classes, their file and their fields. */
public class ConfigCheck {
    public enum Color { RED, GREEN }

    @Config(modid = "check", name = "check/settings")
    public static class Settings {
        @Config.Comment("How many") @Config.RangeInt(min = 1, max = 10)
        public static int count = 5;
        @Config.RangeDouble(max = 2)
        public static double below = -3.5;
        public static boolean on = true;
        public static Color color = Color.GREEN;
        public static String[] names = {"a", "b"};
        public static char letter = 'x';
        public static final Inner inner = new Inner();
        public static Map<String, Color> colors = new LinkedHashMap<String, Color>();
        @Config.Ignore
        public static Object ignored = new Object();
        static { colors.put("first", Color.RED); }
    }

    public static class Inner {
        @Config.Name("Long name")
        public float size = 1.5f;
        public Integer[] list = {1, 2};
    }

    private static Method sync;

    private static Configuration sync(boolean loading) throws Exception {
        return (Configuration) sync.invoke(null, Settings.class, loading);
    }

    /** As a start of the game: everything forgotten but the file. */
    private static Configuration restart() throws Exception {
        Field configs = ConfigManager.class.getDeclaredField("CONFIGS");
        configs.setAccessible(true);
        ((Map<?, ?>) configs.get(null)).clear();
        return sync(true);
    }

    public static void main(String[] args) throws Exception {
        File dir = Files.createTempDirectory("config-check").toFile();
        set(FMLInjectionData.class, null, "minecraftHome", dir);
        set(FMLRelaunchLog.class, null, "side", Side.CLIENT);
        // Its constructor needs the game's class loader.
        Field unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafe.setAccessible(true);
        Object loader = ((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(Loader.class);
        set(Loader.class, loader, "canonicalConfigDir", dir);
        set(Loader.class, null, "instance", loader);
        sync = ConfigManager.class.getDeclaredMethod("sync", Class.class, boolean.class);
        sync.setAccessible(true);

        Configuration cfg = sync(true);
        cfg.save();
        File file = new File(dir, "check/settings.cfg");
        String text = new String(Files.readAllBytes(file.toPath()), "UTF-8");
        check(text.contains("I:count=5") && text.contains("# How many") && text.contains("# Max: 10"), text);
        check(text.contains("S:color=GREEN") && text.contains("S:first=RED") && text.contains("D:\"Long name\"=1.5"), text);
        check(Settings.below == -3.5, "no lower limit named, and still cut to " + Settings.below);

        text = text.replace("I:count=5", "I:count=99").replace("S:color=GREEN", "S:color=BLUE").replace("B:on=true", "B:on=maybe")
                .replace("S:first=RED", "S:first=green").replace("=1.5", "=2.25").replace("I:letter=120", "I:letter=121")
                .replace("S:first=", "S:second=RED\n            S:first=");
        Files.write(file.toPath(), text.getBytes("UTF-8"));
        cfg = restart();
        check(Settings.count == 10, "above the range: " + Settings.count);
        check(Settings.color == Color.GREEN && Settings.on, "values that are none keep the default");
        check(Settings.colors.get("first") == Color.GREEN && Settings.colors.get("second") == Color.RED, "map " + Settings.colors);
        check(Settings.inner.size == 2.25f && Settings.letter == 'y', "category and letter");
        check(Arrays.equals(Settings.names, new String[] {"a", "b"}) && Settings.inner.list[1] == 2, "lists");
        check(cfg.getCategory("general").getPropertyOrder().get(0).equals("count"), "order of the fields");
        cfg.save();

        // Changed on the screen: the fields follow. Changed by the mod: the file follows.
        reset(cfg);
        cfg.getCategory("general").get("count").set(3);
        cfg.getCategory("general.inner").get("Long name").set(4.0);
        Settings.on = false;
        Settings.names = new String[] {"c"};
        sync(false);
        check(Settings.count == 3 && Settings.inner.size == 4, "the screen's change is lost");
        check(!cfg.getCategory("general").get("on").getBoolean() && !Settings.on, "the mod's change is lost");
        check(cfg.getCategory("general").get("names").getStringList()[0].equals("c"), "the mod's list is lost");
        cfg.save();
        reset(cfg);
        sync(false);
        check(!cfg.hasChanged(), "written again with nothing changed");
        Settings.count = 7;
        cfg = restart();
        check(Settings.count == 3 && !Settings.on && Settings.names.length == 1, "after a restart");
        System.out.println("RESULT config PASS");
    }

    private static void reset(Configuration cfg) throws Exception {
        Method reset = Configuration.class.getDeclaredMethod("resetChangedState");
        reset.setAccessible(true);
        reset.invoke(cfg);
    }

    private static void set(Class<?> type, Object on, String name, Object value) throws Exception {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        field.set(on, value);
    }

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
    }
}
