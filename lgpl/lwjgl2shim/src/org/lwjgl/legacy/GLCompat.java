package org.lwjgl.legacy;

import java.nio.ByteBuffer;
import java.nio.DoubleBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.nio.ShortBuffer;
import java.nio.charset.StandardCharsets;

import org.lwjgl.BufferUtils;
import org.lwjgl.openal.ALCcontext;
import org.lwjgl.openal.ALCdevice;
import org.lwjgl.system.MemoryUtil;

/**
 * LWJGL 2 calls whose shape LWJGL 3 changed. The class nested here under the name of an LWJGL 3 class holds that one's:
 * the agent gives it each of these methods it does not have.
 */
public final class GLCompat {
    private GLCompat() {}

    private static String text(ByteBuffer source) {
        ByteBuffer b = source.duplicate();
        byte[] data = new byte[b.remaining()];
        b.get(data);
        return new String(data, StandardCharsets.UTF_8);
    }

    public static final class GL11 {
        public static void glVertexPointer(int size, int stride, ShortBuffer pointer) {
            org.lwjgl.opengl.GL11.nglVertexPointer(size, 5122, stride, MemoryUtil.memAddress(pointer));
        }

        public static void glVertexPointer(int size, int stride, IntBuffer pointer) {
            org.lwjgl.opengl.GL11.nglVertexPointer(size, 5124, stride, MemoryUtil.memAddress(pointer));
        }

        public static void glVertexPointer(int size, int stride, FloatBuffer pointer) {
            org.lwjgl.opengl.GL11.nglVertexPointer(size, 5126, stride, MemoryUtil.memAddress(pointer));
        }

        public static void glVertexPointer(int size, int stride, DoubleBuffer pointer) {
            org.lwjgl.opengl.GL11.nglVertexPointer(size, 5130, stride, MemoryUtil.memAddress(pointer));
        }

        public static void glTexCoordPointer(int size, int stride, ShortBuffer pointer) {
            org.lwjgl.opengl.GL11.nglTexCoordPointer(size, 5122, stride, MemoryUtil.memAddress(pointer));
        }

        public static void glTexCoordPointer(int size, int stride, IntBuffer pointer) {
            org.lwjgl.opengl.GL11.nglTexCoordPointer(size, 5124, stride, MemoryUtil.memAddress(pointer));
        }

        public static void glTexCoordPointer(int size, int stride, FloatBuffer pointer) {
            org.lwjgl.opengl.GL11.nglTexCoordPointer(size, 5126, stride, MemoryUtil.memAddress(pointer));
        }

        public static void glTexCoordPointer(int size, int stride, DoubleBuffer pointer) {
            org.lwjgl.opengl.GL11.nglTexCoordPointer(size, 5130, stride, MemoryUtil.memAddress(pointer));
        }

        public static void glColorPointer(int size, int stride, FloatBuffer pointer) {
            org.lwjgl.opengl.GL11.nglColorPointer(size, 5126, stride, MemoryUtil.memAddress(pointer));
        }

        public static void glColorPointer(int size, int stride, DoubleBuffer pointer) {
            org.lwjgl.opengl.GL11.nglColorPointer(size, 5130, stride, MemoryUtil.memAddress(pointer));
        }

        public static void glColorPointer(int size, boolean unsigned, int stride, ByteBuffer pointer) {
            org.lwjgl.opengl.GL11.nglColorPointer(size, unsigned ? 5121 : 5120, stride, MemoryUtil.memAddress(pointer));
        }

        public static void glNormalPointer(int stride, ByteBuffer pointer) {
            org.lwjgl.opengl.GL11.nglNormalPointer(5120, stride, MemoryUtil.memAddress(pointer));
        }

        public static void glNormalPointer(int stride, IntBuffer pointer) {
            org.lwjgl.opengl.GL11.nglNormalPointer(5124, stride, MemoryUtil.memAddress(pointer));
        }

        public static void glNormalPointer(int stride, FloatBuffer pointer) {
            org.lwjgl.opengl.GL11.nglNormalPointer(5126, stride, MemoryUtil.memAddress(pointer));
        }

        public static void glNormalPointer(int stride, DoubleBuffer pointer) {
            org.lwjgl.opengl.GL11.nglNormalPointer(5130, stride, MemoryUtil.memAddress(pointer));
        }

        public static void glDrawElements(int mode, int count, int type, ByteBuffer indices) {
            org.lwjgl.opengl.GL11.nglDrawElements(mode, count, type, MemoryUtil.memAddress(indices));
        }
    }

    public static final class GL13 {
        public static void glCompressedTexImage2D(int target, int level, int format, int width, int height, int border, int size) {
            org.lwjgl.opengl.GL13.nglCompressedTexImage2D(target, level, format, width, height, border, size, 0);
        }
    }

    public static final class GL14 {
        public static void glFogCoordPointer(int stride, FloatBuffer pointer) {
            org.lwjgl.opengl.GL14.nglFogCoordPointer(5126, stride, MemoryUtil.memAddress(pointer));
        }

        public static void glFogCoordPointer(int stride, DoubleBuffer pointer) {
            org.lwjgl.opengl.GL14.nglFogCoordPointer(5130, stride, MemoryUtil.memAddress(pointer));
        }

        public static void glSecondaryColorPointer(int size, int stride, FloatBuffer pointer) {
            org.lwjgl.opengl.GL14.nglSecondaryColorPointer(size, 5126, stride, MemoryUtil.memAddress(pointer));
        }

        public static void glSecondaryColorPointer(int size, int stride, DoubleBuffer pointer) {
            org.lwjgl.opengl.GL14.nglSecondaryColorPointer(size, 5130, stride, MemoryUtil.memAddress(pointer));
        }

        public static void glSecondaryColorPointer(int size, boolean unsigned, int stride, ByteBuffer pointer) {
            org.lwjgl.opengl.GL14.nglSecondaryColorPointer(size, unsigned ? 5121 : 5120, stride, MemoryUtil.memAddress(pointer));
        }
    }

    public static final class GL20 {
        public static void glShaderSource(int shader, ByteBuffer source) {
            org.lwjgl.opengl.GL20.glShaderSource(shader, text(source));
        }

        public static String glGetActiveUniform(int program, int index, int maxLength, IntBuffer sizeType) {
            IntBuffer size = BufferUtils.createIntBuffer(1), type = BufferUtils.createIntBuffer(1);
            String name = org.lwjgl.opengl.GL20.glGetActiveUniform(program, index, maxLength, size, type);
            sizeType.put(sizeType.position(), size.get(0)).put(sizeType.position() + 1, type.get(0));
            return name;
        }

        public static String glGetActiveUniform(int program, int index, int maxLength) {
            return glGetActiveUniform(program, index, maxLength, BufferUtils.createIntBuffer(2));
        }

        public static int glGetActiveUniformSize(int program, int index) {
            IntBuffer sizeType = BufferUtils.createIntBuffer(2);
            glGetActiveUniform(program, index, 1, sizeType);
            return sizeType.get(0);
        }

        public static int glGetActiveUniformType(int program, int index) {
            IntBuffer sizeType = BufferUtils.createIntBuffer(2);
            glGetActiveUniform(program, index, 1, sizeType);
            return sizeType.get(1);
        }

        public static String glGetActiveAttrib(int program, int index, int maxLength, IntBuffer sizeType) {
            IntBuffer size = BufferUtils.createIntBuffer(1), type = BufferUtils.createIntBuffer(1);
            String name = org.lwjgl.opengl.GL20.glGetActiveAttrib(program, index, maxLength, size, type);
            sizeType.put(sizeType.position(), size.get(0)).put(sizeType.position() + 1, type.get(0));
            return name;
        }

        public static String glGetActiveAttrib(int program, int index, int maxLength) {
            return glGetActiveAttrib(program, index, maxLength, BufferUtils.createIntBuffer(2));
        }

        public static int glGetActiveAttribSize(int program, int index) {
            IntBuffer sizeType = BufferUtils.createIntBuffer(2);
            glGetActiveAttrib(program, index, 1, sizeType);
            return sizeType.get(0);
        }

        public static int glGetActiveAttribType(int program, int index) {
            IntBuffer sizeType = BufferUtils.createIntBuffer(2);
            glGetActiveAttrib(program, index, 1, sizeType);
            return sizeType.get(1);
        }

        public static void glVertexAttribPointer(int index, int size, boolean normalized, int stride, FloatBuffer pointer) {
            org.lwjgl.opengl.GL20.nglVertexAttribPointer(index, size, 5126, normalized, stride, MemoryUtil.memAddress(pointer));
        }

        public static void glVertexAttribPointer(int index, int size, boolean normalized, int stride, DoubleBuffer pointer) {
            org.lwjgl.opengl.GL20.nglVertexAttribPointer(index, size, 5130, normalized, stride, MemoryUtil.memAddress(pointer));
        }

        public static void glVertexAttribPointer(int index, int size, boolean unsigned, boolean normalized, int stride, ByteBuffer pointer) {
            org.lwjgl.opengl.GL20.nglVertexAttribPointer(index, size, unsigned ? 5121 : 5120, normalized, stride, MemoryUtil.memAddress(pointer));
        }

        public static void glVertexAttribPointer(int index, int size, boolean unsigned, boolean normalized, int stride, ShortBuffer pointer) {
            org.lwjgl.opengl.GL20.nglVertexAttribPointer(index, size, unsigned ? 5123 : 5122, normalized, stride, MemoryUtil.memAddress(pointer));
        }

        public static void glVertexAttribPointer(int index, int size, boolean unsigned, boolean normalized, int stride, IntBuffer pointer) {
            org.lwjgl.opengl.GL20.nglVertexAttribPointer(index, size, unsigned ? 5125 : 5124, normalized, stride, MemoryUtil.memAddress(pointer));
        }
    }

    /** Kept, or its native side would be freed while the driver still calls it. */
    private static org.lwjgl.system.Callback debug;

    public static final class GL43 {
        public static void glDebugMessageCallback(org.lwjgl.opengl.KHRDebugCallback callback) {
            org.lwjgl.opengl.GLDebugMessageCallback next = callback == null ? null : callback.forLwjgl3();
            org.lwjgl.opengl.GL43.glDebugMessageCallback(next, 0);
            keep(next);
        }
    }

    public static final class KHRDebug {
        public static void glDebugMessageCallback(org.lwjgl.opengl.KHRDebugCallback callback) {
            org.lwjgl.opengl.GLDebugMessageCallback next = callback == null ? null : callback.forLwjgl3();
            org.lwjgl.opengl.KHRDebug.glDebugMessageCallback(next, 0);
            keep(next);
        }
    }

    public static final class ARBDebugOutput {
        public static void glDebugMessageCallbackARB(org.lwjgl.opengl.ARBDebugOutputCallback callback) {
            org.lwjgl.opengl.GLDebugMessageARBCallback next = callback == null ? null : callback.forLwjgl3();
            org.lwjgl.opengl.ARBDebugOutput.glDebugMessageCallbackARB(next, 0);
            keep(next);
        }
    }

    private static void keep(org.lwjgl.system.Callback next) {
        if (debug != null) {
            debug.free();
        }
        debug = next;
    }

    public static final class ARBShaderObjects {
        public static void glShaderSourceARB(int shader, ByteBuffer source) {
            org.lwjgl.opengl.ARBShaderObjects.glShaderSourceARB(shader, text(source));
        }

        public static String glGetActiveUniformARB(int program, int index, int maxLength, IntBuffer sizeType) {
            IntBuffer size = BufferUtils.createIntBuffer(1), type = BufferUtils.createIntBuffer(1);
            String name = org.lwjgl.opengl.ARBShaderObjects.glGetActiveUniformARB(program, index, maxLength, size, type);
            sizeType.put(sizeType.position(), size.get(0)).put(sizeType.position() + 1, type.get(0));
            return name;
        }

        public static String glGetActiveUniformARB(int program, int index, int maxLength) {
            return glGetActiveUniformARB(program, index, maxLength, BufferUtils.createIntBuffer(2));
        }

        public static int glGetActiveUniformSizeARB(int program, int index) {
            IntBuffer sizeType = BufferUtils.createIntBuffer(2);
            glGetActiveUniformARB(program, index, 1, sizeType);
            return sizeType.get(0);
        }

        public static int glGetActiveUniformTypeARB(int program, int index) {
            IntBuffer sizeType = BufferUtils.createIntBuffer(2);
            glGetActiveUniformARB(program, index, 1, sizeType);
            return sizeType.get(1);
        }
    }

    public static final class ARBVertexShader {
        public static String glGetActiveAttribARB(int program, int index, int maxLength, IntBuffer sizeType) {
            IntBuffer size = BufferUtils.createIntBuffer(1), type = BufferUtils.createIntBuffer(1);
            String name = org.lwjgl.opengl.ARBVertexShader.glGetActiveAttribARB(program, index, maxLength, size, type);
            sizeType.put(sizeType.position(), size.get(0)).put(sizeType.position() + 1, type.get(0));
            return name;
        }

        public static String glGetActiveAttribARB(int program, int index, int maxLength) {
            return glGetActiveAttribARB(program, index, maxLength, BufferUtils.createIntBuffer(2));
        }

        public static int glGetActiveAttribSizeARB(int program, int index) {
            IntBuffer sizeType = BufferUtils.createIntBuffer(2);
            glGetActiveAttribARB(program, index, 1, sizeType);
            return sizeType.get(0);
        }

        public static int glGetActiveAttribTypeARB(int program, int index) {
            IntBuffer sizeType = BufferUtils.createIntBuffer(2);
            glGetActiveAttribARB(program, index, 1, sizeType);
            return sizeType.get(1);
        }

        public static void glVertexAttribPointerARB(int index, int size, boolean normalized, int stride, FloatBuffer pointer) {
            org.lwjgl.opengl.ARBVertexShader.nglVertexAttribPointerARB(index, size, 5126, normalized, stride, MemoryUtil.memAddress(pointer));
        }

        public static void glVertexAttribPointerARB(int index, int size, boolean normalized, int stride, DoubleBuffer pointer) {
            org.lwjgl.opengl.ARBVertexShader.nglVertexAttribPointerARB(index, size, 5130, normalized, stride, MemoryUtil.memAddress(pointer));
        }

        public static void glVertexAttribPointerARB(int index, int size, boolean unsigned, boolean normalized, int stride, ByteBuffer pointer) {
            org.lwjgl.opengl.ARBVertexShader.nglVertexAttribPointerARB(index, size, unsigned ? 5121 : 5120, normalized, stride, MemoryUtil.memAddress(pointer));
        }

        public static void glVertexAttribPointerARB(int index, int size, boolean unsigned, boolean normalized, int stride, ShortBuffer pointer) {
            org.lwjgl.opengl.ARBVertexShader.nglVertexAttribPointerARB(index, size, unsigned ? 5123 : 5122, normalized, stride, MemoryUtil.memAddress(pointer));
        }

        public static void glVertexAttribPointerARB(int index, int size, boolean unsigned, boolean normalized, int stride, IntBuffer pointer) {
            org.lwjgl.opengl.ARBVertexShader.nglVertexAttribPointerARB(index, size, unsigned ? 5125 : 5124, normalized, stride, MemoryUtil.memAddress(pointer));
        }
    }

    public static final class AL10 {
        public static boolean alIsExtensionPresent(String name) {
            return org.lwjgl.openal.AL10.alIsExtensionPresent((CharSequence) name);
        }

        public static int alGetEnumValue(String name) {
            return org.lwjgl.openal.AL10.alGetEnumValue((CharSequence) name);
        }

        public static void alSourceRewind(IntBuffer sources) {
            org.lwjgl.openal.AL10.alSourceRewindv(sources);
        }
    }

    public static final class AL {
        public static ALCdevice getDevice() {
            return ALCdevice.of(ALExtensions.device);
        }

        public static ALCcontext getContext() {
            return ALCcontext.of(ALExtensions.context);
        }
    }

    public static final class ALC10 {
        public static String alcGetString(ALCdevice device, int name) {
            return org.lwjgl.openal.ALC10.alcGetString(ALCdevice.address(device), name);
        }

        public static void alcGetInteger(ALCdevice device, int name, IntBuffer out) {
            org.lwjgl.openal.ALC10.alcGetIntegerv(ALCdevice.address(device), name, out);
        }

        public static ALCdevice alcOpenDevice(String name) {
            return ALCdevice.of(org.lwjgl.openal.ALC10.alcOpenDevice((CharSequence) name));
        }

        public static boolean alcCloseDevice(ALCdevice device) {
            return org.lwjgl.openal.ALC10.alcCloseDevice(ALCdevice.address(device));
        }

        public static ALCcontext alcCreateContext(ALCdevice device, IntBuffer attributes) {
            return ALCcontext.of(org.lwjgl.openal.ALC10.alcCreateContext(ALCdevice.address(device), attributes));
        }

        public static int alcMakeContextCurrent(ALCcontext context) {
            return org.lwjgl.openal.ALC10.alcMakeContextCurrent(ALCcontext.address(context)) ? 1 : 0;
        }

        public static void alcProcessContext(ALCcontext context) {
            org.lwjgl.openal.ALC10.alcProcessContext(ALCcontext.address(context));
        }

        public static ALCcontext alcGetCurrentContext() {
            return ALCcontext.of(org.lwjgl.openal.ALC10.alcGetCurrentContext());
        }

        public static ALCdevice alcGetContextsDevice(ALCcontext context) {
            return ALCdevice.of(org.lwjgl.openal.ALC10.alcGetContextsDevice(ALCcontext.address(context)));
        }

        public static void alcSuspendContext(ALCcontext context) {
            org.lwjgl.openal.ALC10.alcSuspendContext(ALCcontext.address(context));
        }

        public static void alcDestroyContext(ALCcontext context) {
            org.lwjgl.openal.ALC10.alcDestroyContext(ALCcontext.address(context));
        }

        public static int alcGetError(ALCdevice device) {
            return org.lwjgl.openal.ALC10.alcGetError(ALCdevice.address(device));
        }

        public static boolean alcIsExtensionPresent(ALCdevice device, String name) {
            return org.lwjgl.openal.ALC10.alcIsExtensionPresent(ALCdevice.address(device), (CharSequence) name);
        }

        public static int alcGetEnumValue(ALCdevice device, String name) {
            return org.lwjgl.openal.ALC10.alcGetEnumValue(ALCdevice.address(device), (CharSequence) name);
        }
    }

    public static final class ALC11 {
        public static ALCdevice alcCaptureOpenDevice(String name, int frequency, int format, int samples) {
            return ALCdevice.of(org.lwjgl.openal.ALC11.alcCaptureOpenDevice((CharSequence) name, frequency, format, samples));
        }

        public static boolean alcCaptureCloseDevice(ALCdevice device) {
            return org.lwjgl.openal.ALC11.alcCaptureCloseDevice(ALCdevice.address(device));
        }

        public static void alcCaptureStart(ALCdevice device) {
            org.lwjgl.openal.ALC11.alcCaptureStart(ALCdevice.address(device));
        }

        public static void alcCaptureStop(ALCdevice device) {
            org.lwjgl.openal.ALC11.alcCaptureStop(ALCdevice.address(device));
        }

        public static void alcCaptureSamples(ALCdevice device, ByteBuffer out, int samples) {
            org.lwjgl.openal.ALC11.alcCaptureSamples(ALCdevice.address(device), out, samples);
        }
    }
}
