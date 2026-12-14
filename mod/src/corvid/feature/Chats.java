package corvid.feature;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;

/**
 * Conversations with friends ("f:name") and groups ("g:id"), kept in config/corvid-chats.txt (one line a message:
 * key, sender, time, text, tab separated; the last 200 of each are read back), with what is not read yet.
 */
public final class Chats {
    private static final int KEEP = 200;
    private static Map<String, List<String[]>> all;
    private static final Map<String, Integer> unread = new java.util.concurrent.ConcurrentHashMap<String, Integer>();

    private Chats() {
    }

    private static File file() {
        return new File(Minecraft.getMinecraft().mcDataDir, "config/corvid-chats.txt");
    }

    private static synchronized Map<String, List<String[]>> load() {
        if (all == null) {
            all = new LinkedHashMap<String, List<String[]>>();
            try (BufferedReader in = new BufferedReader(new InputStreamReader(new FileInputStream(file()), StandardCharsets.UTF_8))) {
                for (String line; (line = in.readLine()) != null;) {
                    String[] p = line.split("\t", 4);
                    if (p.length == 4) {
                        keep(p[0], new String[] {p[1], p[2], p[3]});
                    }
                }
            } catch (java.io.IOException e) {
                // No messages yet.
            }
        }
        return all;
    }

    private static void keep(String key, String[] message) {
        List<String[]> list = all.computeIfAbsent(key, k -> new ArrayList<String[]>());
        list.add(message);
        if (list.size() > KEEP) {
            list.remove(0);
        }
    }

    /** A message in a conversation, saved; `incoming` ones count as unread until the conversation is opened. */
    public static synchronized void add(String key, String from, String text, boolean incoming) {
        load();
        String clean = text.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ');
        String[] m = {from, String.valueOf(System.currentTimeMillis()), clean};
        keep(key, m);
        if (incoming) {
            unread.merge(key, 1, Integer::sum);
        }
        File f = file();
        f.getParentFile().mkdirs();
        try (Writer out = new OutputStreamWriter(new FileOutputStream(f, true), StandardCharsets.UTF_8)) {
            out.write(key + "\t" + from + "\t" + m[1] + "\t" + clean + "\n");
        } catch (java.io.IOException e) {
            System.out.println("[corvid] chat not saved: " + e);
        }
    }

    /** A conversation, oldest first: [from, time, text]. */
    public static synchronized List<String[]> history(String key) {
        List<String[]> list = load().get(key);
        return list == null ? new ArrayList<String[]>() : new ArrayList<String[]>(list);
    }

    public static int unread(String key) {
        return unread.getOrDefault(key, 0);
    }

    public static void read(String key) {
        unread.remove(key);
    }

    public static int unread() {
        int n = 0;
        for (int v : unread.values()) {
            n += v;
        }
        return n;
    }
}
