package corvid;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.util.Map;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** config/corvid.json: every module's switch, HUD place and scale, and options. */
public final class Config {
    private static File file;

    private Config() {
    }

    static void load(File configDir) {
        file = new File(configDir, "corvid.json");
        if (!file.isFile()) {
            return;
        }
        try (Reader in = new InputStreamReader(new FileInputStream(file), "UTF-8")) {
            JsonObject root = new JsonParser().parse(in).getAsJsonObject();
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
                        hud.scale = Math.max(0.5f, Math.min(3f, o.get("scale").getAsFloat()));
                    }
                }
                JsonElement settings = o.get("settings");
                if (settings != null && settings.isJsonObject()) {
                    for (Map.Entry<String, JsonElement> s : settings.getAsJsonObject().entrySet()) {
                        for (Setting setting : module.settings) {
                            if (!setting.id.equals(s.getKey())) {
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
        } catch (IOException | RuntimeException e) {
            System.out.println("[corvid] " + file + " unreadable, defaults used: " + e);
        }
    }

    public static void save() {
        if (file == null) {
            return;
        }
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
                if (setting.kind == Setting.Kind.TEXT) {
                    settings.addProperty(setting.id, setting.text());
                } else {
                    settings.addProperty(setting.id, setting.get());
                }
            }
            o.add("settings", settings);
            root.add(module.id, o);
        }
        File temp = new File(file.getPath() + ".tmp");
        try (Writer out = new OutputStreamWriter(new FileOutputStream(temp), "UTF-8")) {
            out.write(new GsonBuilder().setPrettyPrinting().create().toJson(root));
        } catch (IOException e) {
            System.out.println("[corvid] cannot write " + file + ": " + e);
            return;
        }
        if (!temp.renameTo(file)) {
            file.delete();
            temp.renameTo(file);
        }
    }
}
