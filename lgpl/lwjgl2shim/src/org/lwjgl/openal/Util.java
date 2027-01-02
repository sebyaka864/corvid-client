package org.lwjgl.openal;

/** LWJGL 2's error checks. */
public final class Util {
    private Util() {
    }

    public static void checkALCError(ALCdevice device) {
        int error = ALC10.alcGetError(ALCdevice.address(device));
        if (error != ALC10.ALC_NO_ERROR) {
            throw new OpenALException(ALC10.alcGetString(ALCdevice.address(device), error));
        }
    }

    public static void checkALError() {
        int error = AL10.alGetError();
        if (error != AL10.AL_NO_ERROR) {
            throw new OpenALException(error);
        }
    }

    public static void checkALCValidDevice(ALCdevice device) {
        if (device == null) {
            throw new OpenALException("Invalid device: " + device);
        }
    }

    public static void checkALCValidContext(ALCcontext context) {
        if (context == null) {
            throw new OpenALException("Invalid context: " + context);
        }
    }
}
