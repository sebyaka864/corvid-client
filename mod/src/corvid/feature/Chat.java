package corvid.feature;

import java.util.ArrayList;
import java.util.List;

import corvid.Module;
import corvid.Setting;

/**
 * Every chat feature in one module: a switch for each (timestamps, compact, rounded panel, mentions, filter, toggle
 * key, copy) followed by its own options.
 */
public final class Chat extends Module {
    private final List<Module> parts = new ArrayList<Module>();
    private final List<Setting> switches = new ArrayList<Setting>();
    private final List<Boolean> last = new ArrayList<Boolean>();

    public Chat(Module... parts) {
        super("chat", "Chat", "Everything for chat: rounded panel, timestamps, stacking, mentions, filter, copy, toggle key", true);
        category = "Chat";
        for (Module part : parts) {
            Setting on = add(Setting.bool(part.id, part.name, part.enabledByDefault()));
            for (Setting s : part.settings) {
                s.prefix(part.id, part.name);
                add(s);
            }
            part.partOf(this, on);
            this.parts.add(part);
            switches.add(on);
            last.add(null);
        }
    }

    @Override
    public void tick() {
        for (int i = 0; i < parts.size(); i++) {
            Module part = parts.get(i);
            boolean on = part.enabled();
            Boolean before = last.get(i);
            if (before != null && before != on) {
                part.partChanged(on);
            }
            last.set(i, on);
            if (on) {
                try {
                    part.tick();
                } catch (RuntimeException e) {
                    corvid.Failures.report(part, e);
                }
            }
        }
    }

    @Override
    protected void onDisable() {
        for (int i = 0; i < parts.size(); i++) {
            if (switches.get(i).on()) {
                parts.get(i).partChanged(false);
            }
            last.set(i, false);
        }
    }
}
