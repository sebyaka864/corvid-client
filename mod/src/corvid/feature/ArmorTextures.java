package corvid.feature;

import java.util.Arrays;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** Forge's LayerArmorBase.getArmorResource builds each armour piece's texture name with String.format on every frame. */
public final class ArmorTextures {
    private static final Map<String, Map<List<Object>, String>> names = new IdentityHashMap<String, Map<List<Object>, String>>();
    public static int reused;

    private ArmorTextures() {
    }

    public static synchronized String format(String pattern, Object[] args) {
        Map<List<Object>, String> byArgs = names.get(pattern);
        if (byArgs == null) {
            names.put(pattern, byArgs = new HashMap<List<Object>, String>());
        }
        String name = byArgs.get(Arrays.asList(args));
        if (name != null) {
            reused++;
            return name;
        }
        if (byArgs.size() > 512) {
            byArgs.clear();
        }
        name = String.format(pattern, args);
        byArgs.put(Arrays.asList(args.clone()), name);
        return name;
    }
}
