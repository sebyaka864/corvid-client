package corvid;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** config/corvid.json: every module's switch, HUD place and scale, and options. */
public final class Config {
    private static File file, profiles;

    private Config() {
    }

    static void load(File configDir) {
        file = new File(configDir, "corvid.json");
        profiles = new File(configDir, "corvid-profiles");
        if (!file.isFile()) {
            return;
        }
        try {
            apply(read(file));
        } catch (IOException | RuntimeException e) {
            System.out.println("[corvid] " + file + " unreadable, defaults used: " + e);
        }
    }

    private static JsonObject read(File from) throws IOException {
        try (Reader in = new InputStreamReader(new FileInputStream(from), "UTF-8")) {
            return new JsonParser().parse(in).getAsJsonObject();
        }
    }

    /** Before 0.6.0 every HUD module shared one look, kept under "hud": a module without its own starts from it. */
    private static final String[][] SHARED_LOOK = {{"color", "textcolor"}, {"shadow", "textshadow"},
        {"background", "background"}, {"opacity", "bgopacity"}, {"brackets", "brackets"}};

    private static void shareOldLook(JsonObject root) {
        JsonElement hud = root.get("hud");
        JsonElement old = hud != null && hud.isJsonObject() ? hud.getAsJsonObject().get("settings") : null;
        if (old == null || !old.isJsonObject() || !old.getAsJsonObject().has("color")) {
            return;
        }
        for (HudModule module : Modules.hud()) {
            JsonElement e = root.get(module.id);
            if (e == null || !e.isJsonObject()) {
                continue;
            }
            JsonObject o = e.getAsJsonObject();
            JsonObject settings = o.has("settings") && o.get("settings").isJsonObject() ? o.getAsJsonObject("settings") : new JsonObject();
            if (settings.has("background")) {
                continue;
            }
            for (String[] pair : SHARED_LOOK) {
                if (old.getAsJsonObject().has(pair[0])) {
                    settings.add(pair[1], old.getAsJsonObject().get(pair[0]));
                }
            }
            settings.addProperty("radius", 0);
            o.add("settings", settings);
        }
    }

    private static void apply(JsonObject root) {
        shareOldLook(root);
        for (Module module : Modules.all) {
            JsonElement e = root.get(module.id);
            if (e == null || !e.isJsonObject()) {
                continue;
            }
            JsonObject o = e.getAsJsonObject();
            if (o.has("enabled")) {
                module.setEnabled(o.get("enabled").getAsBoolean());
            }
            if (module instanceof HudModule) {
                HudModule hud = (HudModule) module;
                if (o.has("x")) {
                    hud.x = o.get("x").getAsFloat();
                    hud.y = o.get("y").getAsFloat();
                }
                if (o.has("scale")) {
                    hud.scale = Math.max(0.1f, Math.min(6f, o.get("scale").getAsFloat()));
                }
            }
            JsonElement settings = o.get("settings");
            if (settings != null && settings.isJsonObject()) {
                module.migrate(settings.getAsJsonObject());
            }
            if (settings != null && settings.isJsonObject()) {
                for (Map.Entry<String, JsonElement> s : settings.getAsJsonObject().entrySet()) {
                    for (Setting setting : module.settings) {
                        if (!setting.id.equals(s.getKey()) || setting.kind == Setting.Kind.KEY) {
                            continue;
                        }
                        if (setting.kind == Setting.Kind.TEXT) {
                            setting.setText(s.getValue().getAsString());
                        } else {
                            setting.set(s.getValue().getAsDouble());
                        }
                    }
                }
            }
        }
    }

    public static void save() {
        if (file != null) {
            write(file, json());
        }
    }

    private static JsonObject json() {
        JsonObject root = new JsonObject();
        for (Module module : Modules.all) {
            JsonObject o = new JsonObject();
            o.addProperty("enabled", module.enabled());
            if (module instanceof HudModule) {
                HudModule hud = (HudModule) module;
                o.addProperty("x", hud.x);
                o.addProperty("y", hud.y);
                o.addProperty("scale", hud.scale);
            }
            JsonObject settings = new JsonObject();
            for (Setting setting : module.settings) {
                // Keys are kept where Controls keeps them, in Minecraft's options.
                if (setting.kind == Setting.Kind.KEY) {
                    continue;
                }
                if (setting.kind == Setting.Kind.TEXT) {
                    settings.addProperty(setting.id, setting.text());
                } else {
                    settings.addProperty(setting.id, setting.get());
                }
            }
            o.add("settings", settings);
            root.add(module.id, o);
        }
        return root;
    }

    private static boolean write(File to, JsonObject root) {
        File temp = new File(to.getPath() + ".tmp");
        try (Writer out = new OutputStreamWriter(new FileOutputStream(temp), "UTF-8")) {
            out.write(new GsonBuilder().setPrettyPrinting().create().toJson(root));
        } catch (IOException e) {
            System.out.println("[corvid] cannot write " + to + ": " + e);
            return false;
        }
        if (!temp.renameTo(to)) {
            to.delete();
            return temp.renameTo(to);
        }
        return true;
    }

    /** Saved setups in config/corvid-profiles, by name. */
    public static List<String> profiles() {
        List<String> names = new ArrayList<String>();
        File[] files = profiles == null ? null : profiles.listFiles();
        if (files != null) {
            for (File f : files) {
                if (f.getName().endsWith(".json")) {
                    names.add(f.getName().substring(0, f.getName().length() - 5));
                }
            }
        }
        Collections.sort(names, String.CASE_INSENSITIVE_ORDER);
        return names;
    }

    /** A name safe as a file name, or null. */
    public static String profileName(String name) {
        String clean = name == null ? "" : name.trim().replaceAll("[^A-Za-z0-9 _.-]", "");
        return clean.isEmpty() || clean.startsWith(".") || clean.length() > 32 ? null : clean;
    }

    public static boolean saveProfile(String name) {
        String clean = profileName(name);
        return clean != null && profiles != null && (profiles.isDirectory() || profiles.mkdirs())
                && write(new File(profiles, clean + ".json"), json());
    }

    public static boolean loadProfile(String name) {
        try {
            apply(read(new File(profiles, profileName(name) + ".json")));
            save();
            return true;
        } catch (IOException | RuntimeException e) {
            System.out.println("[corvid] profile " + name + " unreadable: " + e);
            return false;
        }
    }

    public static File profilesFolder() {
        return profiles;
    }

    public static boolean copyProfile(String from, String to) {
        try {
            java.nio.file.Files.copy(new File(profiles, profileName(from) + ".json").toPath(),
                    new File(profiles, profileName(to) + ".json").toPath());
            return true;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    public static boolean deleteProfile(String name) {
        String clean = profileName(name);
        return clean != null && new File(profiles, clean + ".json").delete();
    }
}
