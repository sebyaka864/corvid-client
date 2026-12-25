package corvid.feature;

import java.util.Collections;
import java.util.List;

/**
 * Forge draws entities and tile entities in two passes, the second for see-through ones of mods (shouldRenderInPass).
 * Without a class that overrides it nothing is ever drawn there, yet everything in view was asked again every frame.
 */
public final class SecondPass {
    private SecondPass() {
    }

    /** RenderGlobal.renderEntities: the sections whose entities or tile entities are gone through in this pass. */
    @SuppressWarnings("rawtypes")
    public static List sections(List sections, int pass) {
        return pass == 1 && System.getProperty("corvid.secondPass") == null ? Collections.emptyList() : sections;
    }

    /** RenderGlobal.renderEntities: whether each entity is asked if it is drawn in this pass; without such a class all are, in the first. */
    public static boolean asks(boolean forge) {
        return forge && System.getProperty("corvid.secondPass") != null;
    }
}
