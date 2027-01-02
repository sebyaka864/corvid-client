package org.lwjgl.openal;

/** LWJGL 2's sound device; LWJGL 3 has only its address. */
public final class ALCdevice {
    final long device;

    ALCdevice(long device) {
        this.device = device;
    }

    /** The address, 0 for none. */
    public static long address(ALCdevice device) {
        return device == null ? 0L : device.device;
    }

    public static ALCdevice of(long address) {
        return address == 0L ? null : new ALCdevice(address);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof ALCdevice && ((ALCdevice) other).device == device;
    }

    @Override
    public int hashCode() {
        return Long.hashCode(device);
    }
}
