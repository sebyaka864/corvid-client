package corvid.core;

import java.util.ArrayList;
import java.util.List;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Self-test only (-Dcorvid.glcount=true): before every OpenGL call in the game's classes, a counter for that call site
 * goes up (corvid.GlCount), to see which code sends the driver the most calls a frame.
 */
public class GlCountTransformer implements net.minecraft.launchwrapper.IClassTransformer {
    /** Call site names by counter index, shared with corvid.GlCount (another class loader) through the system properties. */
    @SuppressWarnings("unchecked")
    static final List<String> NAMES = (List<String>) System.getProperties().computeIfAbsent("corvid.glcount.names",
            k -> java.util.Collections.synchronizedList(new ArrayList<String>()));

    @Override
    public byte[] transform(String name, String transformedName, byte[] bytes) {
        if (bytes == null || transformedName.startsWith("corvid.core.") || transformedName.equals("corvid.GlCount")
                || !(transformedName.startsWith("net.minecraft.") || transformedName.startsWith("net.optifine.")
                || transformedName.startsWith("corvid.") || transformedName.indexOf('.') < 0)) {
            return bytes;
        }
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            int n = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                for (AbstractInsnNode insn : m.instructions.toArray()) {
                    if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).owner.startsWith("org/lwjgl/opengl/")) {
                        int id;
                        synchronized (NAMES) {
                            id = NAMES.size();
                            NAMES.add(transformedName + "." + m.name + " " + ((MethodInsnNode) insn).name);
                        }
                        if (id >= 65536) {
                            continue;
                        }
                        InsnList count = new InsnList();
                        count.add(new FieldInsnNode(Opcodes.GETSTATIC, "corvid/GlCount", "COUNTS", "[J"));
                        count.add(new LdcInsnNode(id));
                        count.add(new InsnNode(Opcodes.DUP2));
                        count.add(new InsnNode(Opcodes.LALOAD));
                        count.add(new InsnNode(Opcodes.LCONST_1));
                        count.add(new InsnNode(Opcodes.LADD));
                        count.add(new InsnNode(Opcodes.LASTORE));
                        m.instructions.insertBefore(insn, count);
                        n++;
                    }
                }
            }
            if (n == 0) {
                return bytes;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] GL calls not counted in " + transformedName + ": " + t);
            return bytes;
        }
    }
}
