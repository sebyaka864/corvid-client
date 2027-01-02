package org.lwjgl.openal;

/** LWJGL 2's questions about the effects the sound device has. */
public final class EFXUtil {
    private EFXUtil() {
    }

    public static boolean isEfxSupported() {
        if (AL10.alGetString(AL10.AL_VERSION) == null) {
            throw new OpenALException("OpenAL has not been created.");
        }
        return ALC10.alcIsExtensionPresent(ALC10.alcGetContextsDevice(ALC10.alcGetCurrentContext()), "ALC_EXT_EFX");
    }

    public static boolean isEffectSupported(int type) {
        if ((type < 0 || type > 12) && type != EXTEfx.AL_EFFECT_EAXREVERB) {
            throw new IllegalArgumentException("Unknown or invalid effect type: " + type);
        }
        if (!isEfxSupported()) {
            return false;
        }
        AL10.alGetError();
        int effect = EXTEfx.alGenEffects();
        if (AL10.alGetError() != AL10.AL_NO_ERROR) {
            return false;
        }
        EXTEfx.alEffecti(effect, EXTEfx.AL_EFFECT_TYPE, type);
        boolean known = AL10.alGetError() == AL10.AL_NO_ERROR;
        EXTEfx.alDeleteEffects(effect);
        return known;
    }

    public static boolean isFilterSupported(int type) {
        if (type < 0 || type > 3) {
            throw new IllegalArgumentException("Unknown or invalid filter type: " + type);
        }
        if (!isEfxSupported()) {
            return false;
        }
        AL10.alGetError();
        int filter = EXTEfx.alGenFilters();
        if (AL10.alGetError() != AL10.AL_NO_ERROR) {
            return false;
        }
        EXTEfx.alFilteri(filter, EXTEfx.AL_FILTER_TYPE, type);
        boolean known = AL10.alGetError() == AL10.AL_NO_ERROR;
        EXTEfx.alDeleteFilters(filter);
        return known;
    }
}
