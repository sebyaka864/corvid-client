package org.lwjgl.openal;

/** LWJGL 2's sound context; LWJGL 3 has only its address. */
public final class ALCcontext {
    final long context;

    ALCcontext(long context) {
        this.context = context;
    }

    /** The address, 0 for none. */
    public static long address(ALCcontext context) {
        return context == null ? 0L : context.context;
    }

    public static ALCcontext of(long address) {
        return address == 0L ? null : new ALCcontext(address);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof ALCcontext && ((ALCcontext) other).context == context;
    }

    @Override
    public int hashCode() {
        return Long.hashCode(context);
    }
}
