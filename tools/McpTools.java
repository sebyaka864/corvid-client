import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

import org.objectweb.asm.*;
import org.objectweb.asm.commons.*;

/**
 * What ForgeGradle does for a 1.8.9 mod, without Gradle (run with asm-all 5 on the classpath):
 *   mcpjar <jar> <srg> <mcp dir> <out.jar>              Minecraft (or Forge, which refers to Minecraft by its
 *                                                         obfuscated names) with readable (MCP) names, to compile against
 *   reobf <classes dir> <srg> <mcp dir> <out dir> <jar>... the compiled mod with the names the game has at runtime
 *                                                         (SRG); the jars give the class hierarchy
 * Build output only, never shipped.
 */
public class McpTools {
    public static void main(String[] args) throws IOException {
        Map<String, String> mcp = new HashMap<>();
        for (String kind : new String[] {"methods", "fields"}) {
            for (String line : Files.readAllLines(Paths.get(args[3], kind + ".csv"))) {
                String[] p = line.split(",", 3);
                if (p[0].startsWith("func_") || p[0].startsWith("field_")) {
                    mcp.put(p[0], p[1]);
                }
            }
        }
        List<String[]> srg = new ArrayList<>();
        for (String line : Files.readAllLines(Paths.get(args[2]))) {
            srg.add(line.split(" "));
        }
        if (args[0].equals("mcpjar")) {
            mcpJar(args[1], srg, mcp, args[4]);
        } else {
            reobf(Paths.get(args[1]), srg, mcp, Paths.get(args[4]), Arrays.copyOfRange(args, 5, args.length));
        }
    }

    private static String owner(String path) {
        return path.substring(0, path.lastIndexOf('/'));
    }

    private static String last(String path) {
        return path.substring(path.lastIndexOf('/') + 1);
    }

    private static void mcpJar(String jar, List<String[]> srg, Map<String, String> mcp, String out) throws IOException {
        Map<String, String> map = new HashMap<>();
        for (String[] p : srg) {
            switch (p[0]) {
                case "CL:" -> map.put(p[1], p[2]);
                case "FD:" -> map.put(owner(p[1]) + "." + last(p[1]), mcp.getOrDefault(last(p[2]), last(p[2])));
                case "MD:" -> map.put(owner(p[1]) + "." + last(p[1]) + p[2], mcp.getOrDefault(last(p[3]), last(p[3])));
                default -> { }
            }
        }
        Remapper remapper = new SimpleRemapper(map);
        try (ZipInputStream in = new ZipInputStream(new FileInputStream(jar));
             ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(out))) {
            for (ZipEntry entry; (entry = in.getNextEntry()) != null; ) {
                if (!entry.getName().endsWith(".class")) {
                    continue;
                }
                ClassReader reader = new ClassReader(in.readAllBytes());
                ClassWriter writer = new ClassWriter(0);
                reader.accept(new RemappingClassAdapter(writer, remapper) {
                    @Override
                    public void visitInnerClass(String name, String outerName, String innerName, int access) {
                        String mapped = remapper.mapType(name);
                        String simple = innerName == null || mapped.indexOf('$') < 0 ? innerName
                                : mapped.substring(mapped.lastIndexOf('$') + 1);
                        cv.visitInnerClass(mapped, outerName == null ? null : remapper.mapType(outerName), simple, access);
                    }
                }, ClassReader.SKIP_CODE);
                zip.putNextEntry(new ZipEntry(remapper.mapType(reader.getClassName()) + ".class"));
                zip.write(writer.toByteArray());
            }
        }
    }

    /** Super class and interfaces of every class in the jars and the mod. */
    private static final Map<String, List<String>> supers = new HashMap<>();

    private static void hierarchy(byte[] bytes) {
        ClassReader reader = new ClassReader(bytes);
        List<String> list = new ArrayList<>();
        if (reader.getSuperName() != null) {
            list.add(reader.getSuperName());
        }
        list.addAll(Arrays.asList(reader.getInterfaces()));
        supers.put(reader.getClassName(), list);
    }

    private static void reobf(Path classes, List<String[]> srg, Map<String, String> mcp, Path out, String[] jars)
            throws IOException {
        Map<String, String> methods = new HashMap<>(), fields = new HashMap<>();
        for (String[] p : srg) {
            if (p[0].equals("MD:")) {
                String name = last(p[3]);
                methods.put(owner(p[3]) + "." + mcp.getOrDefault(name, name) + p[4], name);
            } else if (p[0].equals("FD:")) {
                String name = last(p[2]);
                fields.put(owner(p[2]) + "." + mcp.getOrDefault(name, name), name);
            }
        }
        for (String jar : jars) {
            try (ZipInputStream in = new ZipInputStream(new FileInputStream(jar))) {
                for (ZipEntry entry; (entry = in.getNextEntry()) != null; ) {
                    if (entry.getName().endsWith(".class")) {
                        hierarchy(in.readAllBytes());
                    }
                }
            }
        }
        List<Path> files;
        try (var walk = Files.walk(classes)) {
            files = walk.filter(f -> f.toString().endsWith(".class")).toList();
        }
        for (Path f : files) {
            hierarchy(Files.readAllBytes(f));
        }
        Remapper remapper = new Remapper() {
            @Override
            public String mapMethodName(String owner, String name, String desc) {
                String found = find(owner, "." + name + desc, methods);
                return found != null ? found : name;
            }

            @Override
            public String mapFieldName(String owner, String name, String desc) {
                String found = find(owner, "." + name, fields);
                return found != null ? found : name;
            }
        };
        for (Path f : files) {
            ClassReader reader = new ClassReader(Files.readAllBytes(f));
            ClassWriter writer = new ClassWriter(0);
            reader.accept(new RemappingClassAdapter(writer, remapper), ClassReader.EXPAND_FRAMES);
            Path target = out.resolve(classes.relativize(f));
            Files.createDirectories(target.getParent());
            Files.write(target, writer.toByteArray());
        }
    }

    /** The member as the first class up the hierarchy that declares it names it. */
    private static String find(String owner, String member, Map<String, String> names) {
        Deque<String> queue = new ArrayDeque<>(List.of(owner));
        Set<String> seen = new HashSet<>();
        while (!queue.isEmpty()) {
            String cls = queue.poll();
            if (!seen.add(cls)) {
                continue;
            }
            String found = names.get(cls + member);
            if (found != null) {
                return found;
            }
            queue.addAll(supers.getOrDefault(cls, List.of()));
        }
        return null;
    }
}
