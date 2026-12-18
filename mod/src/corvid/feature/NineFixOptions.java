package corvid.feature;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Properties;

import corvid.Module;
import corvid.Setting;
import net.minecraftforge.fml.common.Loader;

/**
 * NineFix's switches (config/ninefix.properties), shown in Corvid Options when NineFix is installed. NineFix reads the
 * file when the game starts, so changes apply after a restart. The file stays the one place they live: Corvid reads it
 * when it changes (NineFix's own screen wrote it) and writes it when a switch here changes.
 */
public final class NineFixOptions extends Module {
    private static final String[][] OPTIONS = {
        {"fastWorkbench", "Fast Workbench"}, {"fastFurnace", "Fast Furnace"}, {"enchantmentLevels", "Enchantment Levels"},
        {"keepSentMessages", "Keep Sent Messages"}, {"fastWorldLoading", "Fast World Loading"},
        {"entityNaN", "Entity NaN Guard"}, {"noPotionShift", "No Potion Shift"},
        {"noNightVisionFlash", "No Night Vision Flash"}, {"localeFix", "Turkish Locale Fix"},
        {"xpOrbClumping", "XP Orb Clumping"}, {"pingNumbers", "Ping Numbers"},
        {"fastLanguageSwitch", "Fast Language Switch"}, {"smoothScrolling", "Smooth Scrolling"},
        {"potionLevels", "Potion Levels"}, {"hideOwnPotionParticles", "Hide Own Potion Particles"},
        {"noPanoramaOverlay", "No Panorama Overlay"}};
    private final File file = new File("config", "ninefix.properties");
    private final Setting[] switches = new Setting[OPTIONS.length];
    private long read = -1;
    private String written;
    private Boolean available;

    public NineFixOptions() {
        super("ninefix", "NineFix", "NineFix's switches", true);
        listed = false;
        for (int i = 0; i < OPTIONS.length; i++) {
            switches[i] = add(Setting.bool(OPTIONS[i][0], OPTIONS[i][1], true));
        }
    }

    public boolean available() {
        if (available == null) {
            available = Loader.isModLoaded("ninefix");
        }
        return available;
    }

    private String state() {
        StringBuilder b = new StringBuilder();
        for (Setting s : switches) {
            b.append(s.on() ? '1' : '0');
        }
        return b.toString();
    }

    /** Runs from the menus and in game: picks up the file's changes, or writes the switches' changes. */
    public void sync() {
        if (!available()) {
            return;
        }
        try {
            if (file.isFile() && file.lastModified() != read) {
                Properties p = load();
                for (int i = 0; i < OPTIONS.length; i++) {
                    switches[i].set(Boolean.parseBoolean(p.getProperty(OPTIONS[i][0], "true").trim()) ? 1 : 0);
                }
                read = file.lastModified();
                written = state();
            } else if (written != null && !written.equals(state())) {
                Properties p = file.isFile() ? load() : new Properties();
                for (int i = 0; i < OPTIONS.length; i++) {
                    p.setProperty(OPTIONS[i][0], String.valueOf(switches[i].on()));
                }
                File temp = new File(file.getPath() + ".tmp");
                try (OutputStream out = new FileOutputStream(temp)) {
                    p.store(out, "NineFix options (changed from Corvid)");
                }
                corvid.Config.replace(temp, file);
                read = file.lastModified();
                written = state();
            }
        } catch (IOException | RuntimeException e) {
            System.out.println("[corvid] ninefix.properties: " + e);
            available = false;
        }
    }

    private Properties load() throws IOException {
        Properties p = new Properties();
        try (InputStream in = new FileInputStream(file)) {
            p.load(in);
        }
        return p;
    }
}
