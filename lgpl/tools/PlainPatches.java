import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;

/**
 * Run by build-forge.ps1, on Java 8 (for Pack200): adds binpatches.client to the Forge jar, the client's patches of
 * binpatches.pack.lzma one after the other behind their number. Unpacking that file took half a second at every start.
 */
public class PlainPatches {
    public static void main(String[] args) throws Exception {
        try (FileSystem jar = FileSystems.newFileSystem(Paths.get(args[0]), (ClassLoader) null)) {
            ByteArrayOutputStream unpacked = new ByteArrayOutputStream();
            try (InputStream packed = new LZMA.LzmaInputStream(Files.newInputStream(jar.getPath("binpatches.pack.lzma")));
                    JarOutputStream out = new JarOutputStream(unpacked)) {
                Pack200.newUnpacker().unpack(packed, out);
            }
            List<byte[]> patches = new ArrayList<>();
            try (JarInputStream in = new JarInputStream(new ByteArrayInputStream(unpacked.toByteArray()))) {
                for (JarEntry entry; (entry = in.getNextJarEntry()) != null; ) {
                    if (!entry.getName().startsWith("binpatch/client/") || !entry.getName().endsWith(".binpatch")) {
                        continue;
                    }
                    ByteArrayOutputStream patch = new ByteArrayOutputStream();
                    byte[] buffer = new byte[8192];
                    for (int n; (n = in.read(buffer)) > 0; ) {
                        patch.write(buffer, 0, n);
                    }
                    patches.add(patch.toByteArray());
                }
            }
            if (patches.isEmpty()) {
                throw new IllegalStateException("no patches for the client");
            }
            try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(jar.getPath("binpatches.client"))))) {
                out.writeInt(patches.size());
                for (byte[] patch : patches) {
                    out.write(patch);
                }
            }
            System.out.println(patches.size() + " patches");
        }
    }
}
