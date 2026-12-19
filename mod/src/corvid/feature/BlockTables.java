package corvid.feature;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.IBlockState;

/**
 * The neighbour lookup in BlockState$StateImplementation.buildPropertyValueTable. Vanilla copies the state's property
 * map and looks the copy up in the map of all states, for every other value of every property: thousands of map copies
 * and map hashes for fire or redstone. The states of a block are every combination of its values, so here each one has
 * a number and a neighbour is found by arithmetic. Same states, same table order; anything unexpected is looked up as
 * vanilla does.
 */
public final class BlockTables {
    private static Map<?, ?> indexed;
    private static IdentityHashMap<IProperty, Integer> position;
    private static List<HashMap<Object, Integer>> valueIndex;
    private static int[] stride;
    private static Object[] states;
    private static IBlockState lastSelf;
    private static int lastIndex;

    private BlockTables() {
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static synchronized Object neighbour(Map all, IBlockState self, IProperty property, Comparable value) {
        if (all != indexed) {
            index(all);
            lastSelf = null;
        }
        if (states != null) {
            if (self != lastSelf) {
                lastIndex = number(self.getProperties());
                lastSelf = self;
            }
            Integer at = position.get(property);
            Integer to = at == null ? null : valueIndex.get(at).get(value);
            Integer from = at == null ? null : valueIndex.get(at).get(self.getProperties().get(property));
            if (lastIndex >= 0 && to != null && from != null) {
                return states[lastIndex + (to - from) * stride[at]];
            }
        }
        Map<IProperty, Comparable> key = new HashMap<>(self.getProperties());
        key.put(property, value);
        return all.get(key);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void index(Map all) {
        indexed = all;
        states = null;
        if (all.isEmpty()) {
            return;
        }
        Map<IProperty, Comparable> first = (Map<IProperty, Comparable>) all.keySet().iterator().next();
        position = new IdentityHashMap<>();
        valueIndex = new ArrayList<>();
        stride = new int[first.size()];
        int count = 1;
        for (IProperty p : first.keySet()) {
            HashMap<Object, Integer> values = new HashMap<>();
            for (Object v : p.getAllowedValues()) {
                values.put(v, values.size());
            }
            stride[position.size()] = count;
            position.put(p, position.size());
            valueIndex.add(values);
            count *= values.size();
        }
        if (count != all.size()) {
            return;
        }
        Object[] built = new Object[count];
        for (Object o : all.entrySet()) {
            Map.Entry e = (Map.Entry) o;
            int n = number((Map<IProperty, Comparable>) e.getKey());
            if (n < 0 || built[n] != null) {
                return;
            }
            built[n] = e.getValue();
        }
        states = built;
    }

    @SuppressWarnings("rawtypes")
    private static int number(Map<IProperty, Comparable> properties) {
        if (properties.size() != stride.length) {
            return -1;
        }
        int n = 0;
        for (Map.Entry<IProperty, Comparable> e : properties.entrySet()) {
            Integer at = position.get(e.getKey());
            Integer v = at == null ? null : valueIndex.get(at).get(e.getValue());
            if (v == null) {
                return -1;
            }
            n += v * stride[at];
        }
        return n;
    }
}
