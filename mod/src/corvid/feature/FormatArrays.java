package corvid.feature;

import java.util.List;

import net.minecraft.client.renderer.vertex.VertexFormatElement;

/**
 * A VertexFormat's elements and offsets as arrays. WorldRenderer asked its two lists for every position, colour and
 * texture place written, a twentieth of a frame with a menu open. Final fields: chunk threads read them too.
 */
public final class FormatArrays {
    public final VertexFormatElement[] elements;
    public final int[] offsets;
    /** The element written after each one: the next that is not padding, from the last back to the first. */
    public final int[] next;

    private FormatArrays(VertexFormatElement[] elements, int[] offsets, int[] next) {
        this.elements = elements;
        this.offsets = offsets;
        this.next = next;
    }

    /** VertexFormat.corvid$arrays, the first time and after the format has changed. */
    public static FormatArrays of(List<VertexFormatElement> elements, List<Integer> offsets) {
        int n = elements.size();
        int[] at = new int[n], next = new int[n];
        for (int i = 0; i < n; i++) {
            at[i] = offsets.get(i);
            int to = (i + 1) % n;
            for (int k = 0; k < n && elements.get(to).getUsage() == VertexFormatElement.EnumUsage.PADDING; k++) {
                to = (to + 1) % n;
            }
            next[i] = to;
        }
        return new FormatArrays(elements.toArray(new VertexFormatElement[n]), at, next);
    }
}
