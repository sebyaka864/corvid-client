package org.lwjgl.legacy;

import java.nio.IntBuffer;

import org.lwjgl.LWJGLException;
import org.lwjgl.openal.AL;
import org.lwjgl.openal.ALC;
import org.lwjgl.openal.ALC10;
import org.lwjgl.openal.ALCCapabilities;
import org.lwjgl.system.MemoryStack;

/**
 * LWJGL 2's static AL.create()/destroy()/isCreated(). The Java agent adds static methods with those
 * names to LWJGL 3's org.lwjgl.openal.AL that call into here (LWJGL 3's own AL.destroy() is renamed
 * to destroy$lwjgl3). After legacy-lwjgl3's ALExtensions.
 */
public final class ALExtensions {
    private ALExtensions() {}

    private static long context;
    private static long device;
    private static boolean created;

    public static boolean isCreated() {
        return created;
    }

    public static void create() throws LWJGLException {
        create(null, 44100, 60, false);
    }

    public static void create(String deviceArguments, int frequency, int refresh, boolean sync) throws LWJGLException {
        create(deviceArguments, frequency, refresh, sync, true);
    }

    public static void create(String deviceArguments, int frequency, int refresh, boolean sync, boolean openDevice)
            throws LWJGLException {
        if (created) {
            throw new IllegalStateException("Only one OpenAL context may be instantiated at any one time.");
        }
        if (openDevice) {
            device = ALC10.alcOpenDevice(deviceArguments);
            if (device == 0L) {
                throw new LWJGLException("Could not open ALC device");
            }
            ALCCapabilities deviceCaps = ALC.createCapabilities(device);
            if (frequency == -1) {
                context = ALC10.alcCreateContext(device, (IntBuffer) null);
            } else {
                try (MemoryStack stack = MemoryStack.stackPush()) {
                    IntBuffer attribs = stack.callocInt(7);
                    attribs.put(0, ALC10.ALC_FREQUENCY).put(1, frequency)
                            .put(2, ALC10.ALC_REFRESH).put(3, refresh)
                            .put(4, ALC10.ALC_SYNC).put(5, sync ? 1 : 0)
                            .put(6, 0);
                    context = ALC10.alcCreateContext(device, attribs);
                }
            }
            if (context == 0L) {
                destroy();
                throw new LWJGLException("Could not create ALC context");
            }
            ALC10.alcMakeContextCurrent(context);
            AL.createCapabilities(deviceCaps);
        }
        created = true;
    }

    public static void destroy() {
        if (context != 0L) {
            ALC10.alcMakeContextCurrent(0L);
            ALC10.alcDestroyContext(context);
            context = 0L;
        }
        if (device != 0L) {
            ALC10.alcCloseDevice(device);
            device = 0L;
        }
        created = false;
        try {
            AL.class.getMethod("destroy$lwjgl3").invoke(null);
        } catch (ReflectiveOperationException ignored) {
            // LWJGL 3 version without AL.destroy(); nothing else to release
        }
    }
}
