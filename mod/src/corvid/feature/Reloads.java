package corvid.feature;

import java.util.Comparator;
import java.util.List;

import com.google.common.base.CharMatcher;

import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * Resource reloads: the ones OptiFine's Quality page asks for on every click are made once, when the page is left; and
 * two of Forge's per-block costs in a reload are done once instead of each time.
 */
public final class Reloads {
    public static final Reloads EVENTS = new Reloads();
    private static final String QUALITY = "net.optifine.gui.GuiQualitySettingsOF";

    /** A reload asked for while the Quality page was open, not made yet. */
    public static boolean pending;
    public static int deferred;
    private static CharMatcher allowed;
    private static CharSequence allowedFrom;

    private Reloads() {
    }

    /** Called at the start of Minecraft.refreshResources: true to skip it for now. */
    public static boolean defer() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.currentScreen == null || !mc.currentScreen.getClass().getName().equals(QUALITY)) {
            return false;
        }
        pending = true;
        deferred++;
        return true;
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            ShaderFix.antialiasing();
        }
        if (event.phase == TickEvent.Phase.END && pending && !defer()) {
            pending = false;
            Minecraft.getMinecraft().refreshResources();
        }
    }

    /** CharMatcher.anyOf in FMLClientHandler.stripSpecialChars, built once: it is the same constant at every progress step. */
    public static CharMatcher anyOf(CharSequence chars) {
        if (allowedFrom != chars) {
            allowed = CharMatcher.anyOf(chars);
            allowedFrom = chars;
        }
        return allowed;
    }

    /** ModelLoader's sort of block models by name, with each name made once instead of at every comparison. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void sort(List list, Comparator comparator) {
        if (comparator == null || !comparator.getClass().getName().equals("net.minecraftforge.client.model.ModelLoader$2")) {
            java.util.Collections.sort(list, comparator);
            return;
        }
        Object[] items = list.toArray();
        String[] names = new String[items.length];
        Integer[] order = new Integer[items.length];
        for (int i = 0; i < items.length; i++) {
            names[i] = items[i].toString();
            order[i] = i;
        }
        java.util.Arrays.sort(order, (a, b) -> names[a].compareTo(names[b]));
        for (int i = 0; i < items.length; i++) {
            list.set(i, items[order[i]]);
        }
    }
}
