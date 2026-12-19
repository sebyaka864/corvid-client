package corvid.feature;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.lwjgl.opengl.ARBShaderObjects;

/**
 * Shader sources OptiFine hands to OpenGL. GLSL 1.20 has no flat qualifier (it came with 1.30), yet packs such as BSL 10
 * write "flat varying" in 1.20 shaders: NVIDIA lets it through, AMD refuses the program ("Invalid program
 * gbuffers_basic"), also with GL_EXT_gpu_shader4. In such sources the word goes: the value is then interpolated, which for
 * a value that is the same at every vertex (BSL's line colour) changes nothing.
 */
public final class ShaderFix {
    private static final Pattern VERSION = Pattern.compile("^[ \\t]*#version[ \\t]+(\\d+)[^\\n]*", Pattern.MULTILINE);
    private static final Pattern FLAT = Pattern.compile("(?m)^([ \\t]*)flat([ \\t]+varying\\b)");
    public static int fixed;
    private static final java.lang.invoke.MethodHandle NAME, USED_IN_LINE;
    private static final Class<?> SWITCH;
    private static final Pattern IFDEF;
    private static String[] namesOf;
    private static java.util.Set<String> names;
    /** Self-test: off to scan as OptiFine does. */
    public static volatile boolean optionSets = true;

    static {
        java.lang.invoke.MethodHandle name = null, used = null;
        Class<?> sw = null;
        Pattern ifdef = null;
        try {
            java.lang.invoke.MethodHandles.Lookup lookup = java.lang.invoke.MethodHandles.lookup();
            Class<?> option = Class.forName("net.optifine.shaders.config.ShaderOption");
            name = lookup.unreflect(option.getMethod("getName")).asType(java.lang.invoke.MethodType.methodType(String.class, Object.class));
            used = lookup.unreflect(option.getMethod("isUsedInLine", String.class))
                    .asType(java.lang.invoke.MethodType.methodType(boolean.class, Object.class, String.class));
            sw = Class.forName("net.optifine.shaders.config.ShaderOptionSwitch");
            java.lang.reflect.Field f = sw.getDeclaredField("PATTERN_IFDEF");
            f.setAccessible(true);
            ifdef = (Pattern) f.get(null);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            sw = null;
        }
        NAME = name;
        USED_IN_LINE = used;
        SWITCH = sw;
        IFDEF = ifdef;
    }

    private ShaderFix() {
    }

    public static void source(int shader, CharSequence text) {
        ARBShaderObjects.glShaderSourceARB(shader, fix(text.toString()));
    }

    /**
     * ShaderPackParser.isOptionUsed: OptiFine runs the #ifdef pattern over every line of a file once for each of its
     * switches (a third of loading BSL). The names the file's #ifdef lines test are gathered once per file instead.
     */
    public static boolean optionUsed(Object option, String[] lines) throws Throwable {
        if (SWITCH == null || option.getClass() != SWITCH || !optionSets) {
            for (String line : lines) {
                if (USED_IN_LINE == null ? false : (boolean) USED_IN_LINE.invokeExact(option, line)) {
                    return true;
                }
            }
            return false;
        }
        if (lines != namesOf) {
            java.util.Set<String> found = new java.util.HashSet<String>();
            for (String line : lines) {
                Matcher m = IFDEF.matcher(line);
                if (m.matches()) {
                    found.add(m.group(2));
                }
            }
            names = found;
            namesOf = lines;
        }
        return names.contains((String) NAME.invokeExact(option));
    }

    public static String fix(String text) {
        Matcher version = VERSION.matcher(text);
        if (!version.find() || Integer.parseInt(version.group(1)) >= 130 || !FLAT.matcher(text).find()) {
            return text;
        }
        fixed++;
        return FLAT.matcher(text).replaceAll("$1varying");
    }
}
