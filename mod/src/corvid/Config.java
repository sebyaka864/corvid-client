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

import corvid.feature.Crosshair;
import corvid.feature.CrosshairPicture;

/** config/corvid.json: every module's switch, HUD place and scale, and options. */
public final class Config {
    private static File file, profiles;

    private Config() {
    }

    static void load(File configDir) {
        file = new File(configDir, "corvid.json");
        profiles = new File(configDir, "corvid-profiles");
        defaults = json();
        File first = new File(profiles, "Default.json");
        if (!first.isFile() && (profiles.isDirectory() || profiles.mkdirs())) {
            write(first, filtered(defaults));
        }
        File temp = new File(file.getPath() + ".tmp");
        if (!file.isFile() && temp.isFile()) {
            // Saved by a version that removed the old file before moving the new one in, and stopped in between.
            replace(temp, file);
        }
        if (!file.isFile()) {
            return;
        }
        try {
            apply(read(file));
        } catch (IOException | RuntimeException e) {
            File kept = new File(file.getPath() + ".broken");
            replace(file, kept);
            System.out.println("[corvid] " + file + " unreadable, defaults used, the file kept as " + kept + ": " + e);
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

    /** In every file saved since backgrounds start at 50%. */
    private static final String HALF = "halfBackgrounds";

    /** Before 0.11.230 backgrounds started at 40%, name tags' at 25%: one nobody changed follows to 50%. */
    static void halfBackgrounds(JsonObject root) {
        if (root.has(HALF)) {
            return;
        }
        for (Map.Entry<String, JsonElement> e : root.entrySet()) {
            JsonElement settings = e.getValue().isJsonObject() ? e.getValue().getAsJsonObject().get("settings") : null;
            for (String[] old : new String[][] {{"bgcolor", "66000000"}, {"background", "40000000"}}) {
                JsonElement v = settings != null && settings.isJsonObject() ? settings.getAsJsonObject().get(old[0]) : null;
                if (v != null && number(v) && v.getAsDouble() == Long.parseLong(old[1], 16)) {
                    settings.getAsJsonObject().addProperty(old[0], (double) 0x80000000L);
                }
            }
        }
    }

    private static void apply(JsonObject root) {
        halfBackgrounds(root);
        shareOldLook(root);
        for (Module module : Modules.all) {
            try {
                applyModule(module, root.get(module.id));
            } catch (RuntimeException ex) {
                System.out.println("[corvid] " + module.id + " settings unreadable, the rest still load: " + ex);
            }
        }
    }

    private static void applyModule(Module module, JsonElement e) {
        if (e == null || !e.isJsonObject()) {
            return;
        }
        JsonObject o = e.getAsJsonObject();
        if (o.has("enabled")) {
            module.setEnabled(o.get("enabled").getAsBoolean());
        }
        module.favourite = o.has("favourite") && o.get("favourite").getAsBoolean();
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

    public static void save() {
        if (file != null) {
            write(file, json());
        }
    }

    private static JsonObject json() {
        JsonObject root = new JsonObject();
        root.addProperty(HALF, true);
        for (Module module : Modules.all) {
            JsonObject o = new JsonObject();
            o.addProperty("enabled", module.enabled());
            if (module.favourite) {
                o.addProperty("favourite", true);
            }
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
        return replace(temp, to);
    }

    /** temp in place of to in one step, so there is never a moment with neither file whole. */
    public static boolean replace(File temp, File to) {
        try {
            java.nio.file.Files.move(temp.toPath(), to.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                    java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            return true;
        } catch (IOException | RuntimeException e) {
            try {
                java.nio.file.Files.move(temp.toPath(), to.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                return true;
            } catch (IOException | RuntimeException again) {
                System.out.println("[corvid] cannot replace " + to + ": " + again);
                return false;
            }
        }
    }

    /** Every module as it starts, before corvid.json: what the Default profile and shared profiles build on. */
    private static JsonObject defaults;
    /** The profile last loaded or saved, shown as in use. */
    public static String active;

    /**
     * Modules a shared profile never carries or changes: they hold who your friends are, what you say and where you
     * have been. Text settings are left out everywhere for the same reason (and a profile from someone else must not
     * type for you), but for the crosshair's picture, which is kept as text and only let through as a picture.
     */
    private static final java.util.Set<String> PRIVATE = new java.util.HashSet<String>(java.util.Arrays.asList("autogg",
            "autotext", "chatfilter", "corvidusers", "invites", "friends", "nickhider", "reconnect", "sharecoords",
            "waypoints"));

    /**
     * Only what a shared profile may hold, checked as it comes (it may come from anyone): known modules not in PRIVATE,
     * a boolean switch, a HUD place within the screen and a scale, and settings that are numbers, not text or keys.
     */
    public static JsonObject filtered(JsonObject root) {
        JsonObject out = new JsonObject();
        for (Module module : Modules.all) {
            JsonElement e = root.get(module.id);
            if (PRIVATE.contains(module.id) || e == null || !e.isJsonObject()) {
                continue;
            }
            JsonObject o = e.getAsJsonObject(), clean = new JsonObject();
            if (bool(o.get("enabled"))) {
                clean.addProperty("enabled", o.get("enabled").getAsBoolean());
            }
            if (module instanceof HudModule) {
                if (number(o.get("x")) && number(o.get("y"))) {
                    clean.addProperty("x", Math.max(0, Math.min(1, o.get("x").getAsFloat())));
                    clean.addProperty("y", Math.max(0, Math.min(1, o.get("y").getAsFloat())));
                }
                if (number(o.get("scale"))) {
                    clean.addProperty("scale", o.get("scale").getAsFloat());
                }
            }
            JsonElement settings = o.get("settings");
            if (settings != null && settings.isJsonObject()) {
                JsonObject s = new JsonObject(), from = new JsonParser().parse(settings.toString()).getAsJsonObject();
                try {
                    // A profile shared from an older Corvid has the old ids.
                    module.migrate(from);
                } catch (RuntimeException ex) {
                    System.out.println("[corvid] shared " + module.id + " settings not converted: " + ex);
                }
                for (Setting setting : module.settings) {
                    JsonElement v = from.get(setting.id);
                    if (setting.kind != Setting.Kind.TEXT && setting.kind != Setting.Kind.KEY && number(v)) {
                        s.addProperty(setting.id, v.getAsDouble());
                    }
                }
                for (String id : new String[] {"drawing", Crosshair.PRESET_PICTURE}) {
                    JsonElement v = module == Modules.crosshair ? from.get(id) : null;
                    CrosshairPicture p = v == null || !v.isJsonPrimitive() ? null : CrosshairPicture.shared(v.getAsString());
                    if (p != null) {
                        s.addProperty(id, p.text());
                    }
                }
                clean.add("settings", s);
            }
            out.add(module.id, clean);
        }
        return out;
    }

    private static boolean bool(JsonElement e) {
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isBoolean();
    }

    private static boolean number(JsonElement e) {
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber() && Double.isFinite(e.getAsDouble());
    }

    /** A saved profile as shared: only what differs from how Corvid starts, filtered; null if it cannot be read. */
    public static JsonObject shareable(String name) {
        try {
            return shareable(read(new File(profiles, profileName(name) + ".json")));
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    static JsonObject shareable(JsonObject root) {
        JsonObject now = filtered(root), base = filtered(defaults), out = new JsonObject(), crosshair = root.getAsJsonObject(Modules.crosshair.id);
        if (crosshair != null && crosshair.has("settings")) {
            // Only the picture in use: a message holds 4000 letters.
            String[] picture = Crosshair.picture(crosshair.getAsJsonObject("settings"));
            JsonObject s = now.getAsJsonObject(Modules.crosshair.id).getAsJsonObject("settings");
            s.remove("drawing");
            if (picture != null && CrosshairPicture.shared(picture[1]) != null) {
                s.addProperty(picture[0], picture[1]);
            }
        }
        for (Map.Entry<String, JsonElement> m : now.entrySet()) {
            JsonObject o = m.getValue().getAsJsonObject(), d = base.getAsJsonObject(m.getKey()), diff = new JsonObject();
            for (Map.Entry<String, JsonElement> f : o.entrySet()) {
                if (f.getKey().equals("settings")) {
                    JsonObject s = new JsonObject(), ds = d.getAsJsonObject("settings");
                    for (Map.Entry<String, JsonElement> v : f.getValue().getAsJsonObject().entrySet()) {
                        if (ds == null || !v.getValue().equals(ds.get(v.getKey()))) {
                            s.add(v.getKey(), v.getValue());
                        }
                    }
                    if (s.entrySet().size() > 0) {
                        diff.add("settings", s);
                    }
                } else if (!f.getValue().equals(d.get(f.getKey()))) {
                    diff.add(f.getKey(), f.getValue());
                }
            }
            if (diff.entrySet().size() > 0) {
                out.add(m.getKey(), diff);
            }
        }
        return out;
    }

    /**
     * A shared profile, from anyone: every module it may change goes back to how Corvid starts, then gets the profile's
     * values, all filtered first. Private modules, text and favourites stay yours. Saved under `name` and loaded.
     */
    public static boolean saveShared(String name, JsonObject shared) {
        String clean = profileName(name);
        if (clean == null || profiles == null || !(profiles.isDirectory() || profiles.mkdirs())) {
            return false;
        }
        JsonObject base = filtered(defaults), extra = filtered(shared);
        for (Map.Entry<String, JsonElement> m : extra.entrySet()) {
            JsonObject into = base.getAsJsonObject(m.getKey());
            for (Map.Entry<String, JsonElement> f : m.getValue().getAsJsonObject().entrySet()) {
                if (f.getKey().equals("settings") && into.has("settings")) {
                    for (Map.Entry<String, JsonElement> v : f.getValue().getAsJsonObject().entrySet()) {
                        into.getAsJsonObject("settings").add(v.getKey(), v.getValue());
                    }
                } else {
                    into.add(f.getKey(), f.getValue());
                }
            }
        }
        Modules.crosshair.receive(base.getAsJsonObject(Modules.crosshair.id).getAsJsonObject("settings"));
        for (Module module : Modules.all) {
            // A profile without them would clear yours when it loads.
            if (module.favourite && base.has(module.id)) {
                base.getAsJsonObject(module.id).addProperty("favourite", true);
            }
        }
        return write(new File(profiles, clean + ".json"), base) && loadProfile(clean);
    }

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
        boolean ok = clean != null && profiles != null && (profiles.isDirectory() || profiles.mkdirs())
                && write(new File(profiles, clean + ".json"), json());
        if (ok) {
            active = clean;
        }
        return ok;
    }

    public static boolean loadProfile(String name) {
        try {
            apply(read(new File(profiles, profileName(name) + ".json")));
            save();
            active = profileName(name);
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
