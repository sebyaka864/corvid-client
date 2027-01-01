package org.lwjgl.opengl;

/** LWJGL 2 PixelFormat (immutable, with* methods return copies). Only the values GLFW can honour are used. */
public final class PixelFormat {
    private int bpp, alpha, depth = 8, stencil, samples, auxBuffers, accumBpp, accumAlpha;
    private boolean stereo, floatingPoint, sRGB;

    public PixelFormat() {}

    public PixelFormat(int alpha, int depth, int stencil) {
        this(alpha, depth, stencil, 0);
    }

    public PixelFormat(int alpha, int depth, int stencil, int samples) {
        this(0, alpha, depth, stencil, samples);
    }

    public PixelFormat(int bpp, int alpha, int depth, int stencil, int samples) {
        this.bpp = bpp;
        this.alpha = alpha;
        this.depth = depth;
        this.stencil = stencil;
        this.samples = samples;
    }

    private PixelFormat copy() {
        PixelFormat p = new PixelFormat(bpp, alpha, depth, stencil, samples);
        p.auxBuffers = auxBuffers;
        p.accumBpp = accumBpp;
        p.accumAlpha = accumAlpha;
        p.stereo = stereo;
        p.floatingPoint = floatingPoint;
        p.sRGB = sRGB;
        return p;
    }

    public int getBitsPerPixel() { return bpp; }
    public int getAlphaBits() { return alpha; }
    public int getDepthBits() { return depth; }
    public int getStencilBits() { return stencil; }
    public int getSamples() { return samples; }
    public int getAuxBuffers() { return auxBuffers; }
    public int getAccumulationBitsPerPixel() { return accumBpp; }
    public int getAccumulationAlpha() { return accumAlpha; }
    public boolean isStereo() { return stereo; }
    public boolean isFloatingPoint() { return floatingPoint; }
    public boolean isSRGB() { return sRGB; }

    public PixelFormat withBitsPerPixel(int v) { PixelFormat p = copy(); p.bpp = v; return p; }
    public PixelFormat withAlphaBits(int v) { PixelFormat p = copy(); p.alpha = v; return p; }
    public PixelFormat withDepthBits(int v) { PixelFormat p = copy(); p.depth = v; return p; }
    public PixelFormat withStencilBits(int v) { PixelFormat p = copy(); p.stencil = v; return p; }
    public PixelFormat withSamples(int v) { PixelFormat p = copy(); p.samples = v; return p; }
    public PixelFormat withAuxBuffers(int v) { PixelFormat p = copy(); p.auxBuffers = v; return p; }
    public PixelFormat withAccumulationBitsPerPixel(int v) { PixelFormat p = copy(); p.accumBpp = v; return p; }
    public PixelFormat withAccumulationAlpha(int v) { PixelFormat p = copy(); p.accumAlpha = v; return p; }
    public PixelFormat withStereo(boolean v) { PixelFormat p = copy(); p.stereo = v; return p; }
    public PixelFormat withFloatingPoint(boolean v) { PixelFormat p = copy(); p.floatingPoint = v; return p; }
    public PixelFormat withSRGB(boolean v) { PixelFormat p = copy(); p.sRGB = v; return p; }
}
