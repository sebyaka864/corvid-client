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

    private ShaderFix() {
    }

    public static void source(int shader, CharSequence text) {
        ARBShaderObjects.glShaderSourceARB(shader, fix(text.toString()));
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
