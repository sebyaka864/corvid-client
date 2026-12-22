package corvid.feature;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import corvid.Labels;
import corvid.Module;
import corvid.Modules;
import corvid.Setting;

/**
 * Marks places with a label you see through walls, with the distance. Kept per server (or singleplayer world) and
 * dimension in config/corvid-waypoints.json.
 */
public final class Waypoints extends Module {
    private final Setting distance = add(Setting.bool("distance", "Show the distance", true));
    private final Setting death = add(Setting.bool("death", "A waypoint where you last died", true));
    private final Setting range = add(Setting.number("range", "Visible up to (blocks)", 2000, 50, 10000, 50));
    private final JsonObject all = new JsonObject();
    private File file;
    private boolean dead;

    public Waypoints() {
        super("waypoints", "Waypoints", "Mark places (B), see them through walls with their distance", true);
        category = "Utility";
    }

    public void load(File configDir) {
        file = new File(configDir, "corvid-waypoints.json");
        if (!file.isFile()) {
            return;
        }
        try (Reader in = new InputStreamReader(new FileInputStream(file), "UTF-8")) {
            for (Map.Entry<String, JsonElement> e : new JsonParser().parse(in).getAsJsonObject().entrySet()) {
                all.add(e.getKey(), e.getValue());
            }
        } catch (Exception e) {
            System.out.println("[corvid] " + file + " unreadable, kept as .broken: " + e);
            try {
                java.nio.file.Files.copy(file.toPath(), new File(file.getPath() + ".broken").toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } catch (java.io.IOException copy) {
                System.out.println("[corvid] " + copy);
            }
        }
    }

    private void save() {
        if (file == null) {
            return;
        }
        File temp = new File(file.getPath() + ".tmp");
        try (Writer out = new OutputStreamWriter(new FileOutputStream(temp), "UTF-8")) {
            out.write(new GsonBuilder().setPrettyPrinting().create().toJson(all));
        } catch (Exception e) {
            System.out.println("[corvid] cannot write " + file + ": " + e);
            return;
        }
        corvid.Config.replace(temp, file);
    }

    private String place() {
        String world = mc.getCurrentServerData() != null ? "server " + mc.getCurrentServerData().serverIP
                : mc.getIntegratedServer() != null ? "world " + mc.getIntegratedServer().getFolderName() : "other";
        return world + " / " + mc.thePlayer.dimension;
    }

    private JsonArray here() {
        String key = place();
        if (!all.has(key)) {
            all.add(key, new JsonArray());
        }
        return all.getAsJsonArray(key);
    }

    /** Waypoints of this server or world and dimension: name, x, y, z. */
    public List<Object[]> list() {
        List<Object[]> list = new ArrayList<Object[]>();
        if (mc.thePlayer == null) {
            return list;
        }
        for (JsonElement e : here()) {
            JsonObject o = e.getAsJsonObject();
            list.add(new Object[] {o.get("name").getAsString(), o.get("x").getAsInt(), o.get("y").getAsInt(),
                o.get("z").getAsInt()});
        }
        return list;
    }

    public void addHere(String name) {
        if (mc.thePlayer == null) {
            return;
        }
        JsonObject o = new JsonObject();
        o.addProperty("name", name == null ? "Waypoint " + (here().size() + 1) : name);
        o.addProperty("x", (int) Math.floor(mc.thePlayer.posX));
        o.addProperty("y", (int) Math.floor(mc.thePlayer.posY));
        o.addProperty("z", (int) Math.floor(mc.thePlayer.posZ));
        here().add(o);
        save();
        tell("Added " + o.get("name").getAsString() + " at " + o.get("x") + ", " + o.get("y") + ", " + o.get("z"));
    }

    public void removeNearest() {
        if (mc.thePlayer == null || here().size() == 0) {
            return;
        }
        JsonArray list = here(), kept = new JsonArray();
        int nearest = 0;
        double best = Double.MAX_VALUE;
        for (int i = 0; i < list.size(); i++) {
            JsonObject o = list.get(i).getAsJsonObject();
            double d = mc.thePlayer.getDistanceSq(o.get("x").getAsInt(), o.get("y").getAsInt(), o.get("z").getAsInt());
            if (d < best) {
                best = d;
                nearest = i;
            }
        }
        for (int i = 0; i < list.size(); i++) {
            if (i != nearest) {
                kept.add(list.get(i));
            }
        }
        tell("Removed " + list.get(nearest).getAsJsonObject().get("name").getAsString());
        all.add(place(), kept);
        save();
    }

    private void tell(String text) {
        corvid.Toasts.show("Waypoints", text);
    }

    @Override
    public void tick() {
        boolean now = mc.thePlayer != null && mc.thePlayer.getHealth() <= 0;
        if (now && !dead && death.on()) {
            JsonArray kept = new JsonArray();
            for (JsonElement e : here()) {
                if (!e.getAsJsonObject().get("name").getAsString().equals("Death")) {
                    kept.add(e);
                }
            }
            all.add(place(), kept);
            addHere("Death");
        }
        dead = now;
    }

    public void render() {
        int color = Modules.theme.accent();
        for (Object[] w : list()) {
            double x = (Integer) w[1] + 0.5, y = (Integer) w[2] + 1.2, z = (Integer) w[3] + 0.5;
            double d = Math.sqrt(mc.thePlayer.getDistanceSq(x, y, z));
            if (d > range.get() || d < 2) {
                continue;
            }
            String text = distance.on() ? w[0] + " (" + Math.round(d) + "m)" : (String) w[0];
            Labels.draw(text, x, y, z, color, true, true);
        }
    }
}
