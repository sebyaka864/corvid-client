package org.lwjgl.opengl;

/** LWJGL 2 ContextAttribs (immutable, with* methods return copies). Display honours the debug bit. */
public final class ContextAttribs {
    public static final int CONTEXT_CORE_PROFILE_BIT_ARB = 1, CONTEXT_COMPATIBILITY_PROFILE_BIT_ARB = 2;
    public static final int CONTEXT_DEBUG_BIT_ARB = 1, CONTEXT_FORWARD_COMPATIBLE_BIT_ARB = 2;

    private final int majorVersion, minorVersion, profileMask, contextFlags;

    public ContextAttribs() {
        this(1, 0);
    }

    public ContextAttribs(int majorVersion, int minorVersion) {
        this(majorVersion, minorVersion, 0, 0);
    }

    public ContextAttribs(int majorVersion, int minorVersion, int profileMask) {
        this(majorVersion, minorVersion, profileMask, 0);
    }

    public ContextAttribs(int majorVersion, int minorVersion, int profileMask, int contextFlags) {
        this.majorVersion = majorVersion;
        this.minorVersion = minorVersion;
        this.profileMask = profileMask;
        this.contextFlags = contextFlags;
    }

    public int getMajorVersion() { return majorVersion; }
    public int getMinorVersion() { return minorVersion; }
    public int getProfileMask() { return profileMask; }
    public int getContextFlags() { return contextFlags; }
    public boolean isDebug() { return (contextFlags & CONTEXT_DEBUG_BIT_ARB) != 0; }
    public boolean isForwardCompatible() { return (contextFlags & CONTEXT_FORWARD_COMPATIBLE_BIT_ARB) != 0; }
    public boolean isProfileCore() { return profileMask == CONTEXT_CORE_PROFILE_BIT_ARB; }
    public boolean isProfileCompatibility() { return profileMask == CONTEXT_COMPATIBILITY_PROFILE_BIT_ARB; }

    public ContextAttribs withDebug(boolean v) { return withFlag(CONTEXT_DEBUG_BIT_ARB, v); }
    public ContextAttribs withForwardCompatible(boolean v) { return withFlag(CONTEXT_FORWARD_COMPATIBLE_BIT_ARB, v); }
    public ContextAttribs withProfileCore(boolean v) { return withProfile(v ? CONTEXT_CORE_PROFILE_BIT_ARB : 0); }
    public ContextAttribs withProfileCompatibility(boolean v) { return withProfile(v ? CONTEXT_COMPATIBILITY_PROFILE_BIT_ARB : 0); }

    private ContextAttribs withFlag(int flag, boolean v) {
        return new ContextAttribs(majorVersion, minorVersion, profileMask, v ? contextFlags | flag : contextFlags & ~flag);
    }

    private ContextAttribs withProfile(int mask) {
        return new ContextAttribs(majorVersion, minorVersion, mask, contextFlags);
    }
}
