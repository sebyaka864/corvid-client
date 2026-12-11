package corvid;

import java.util.HashSet;
import java.util.Set;

/**
 * A module that throws (another mod changed what it draws on, a server sent something unusual) is switched off and
 * logged once; the game goes on.
 */
public final class Failures {
    private static final Set<String> reported = new HashSet<String>();
    public static int count;

    private Failures() {
    }

    public static synchronized void report(Module module, Throwable e) {
        count++;
        if (reported.add(module.id)) {
            System.out.println("[corvid] " + module.name + " switched off: " + e);
            e.printStackTrace(System.out);
            Toasts.show(module.name + " switched off", "It failed; the log says why");
        }
        if (module.enabled()) {
            module.setEnabled(false);
        }
    }
}
