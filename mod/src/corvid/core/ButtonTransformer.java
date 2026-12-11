package corvid.core;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * GuiButton.drawButton asks corvid.theme.ThemedButtons first; when that drew the button, it sets `hovered` from the
 * answer and returns. Runs after FML's deobfuscation (sorting index 1001), so names are SRG. Anything unexpected
 * leaves the class as it was.
 */
public class ButtonTransformer implements IClassTransformer, Opcodes {
    private static final String BUTTON = "net/minecraft/client/gui/GuiButton";
    private static final String MC = "net/minecraft/client/Minecraft";

    @Override
    public byte[] transform(String name, String transformedName, byte[] bytes) {
        if (bytes == null || !"net.minecraft.client.gui.GuiButton".equals(transformedName)) {
            return bytes;
        }
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, ClassReader.EXPAND_FRAMES);
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if ((m.name.equals("func_146112_a") || m.name.equals("drawButton")) && m.desc.equals("(L" + MC + ";II)V")) {
                    m.instructions.insert(hook(m.name.equals("drawButton")));
                    ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                    node.accept(writer);
                    System.out.println("[corvid] themed buttons hooked into GuiButton");
                    return writer.toByteArray();
                }
            }
            System.out.println("[corvid] GuiButton.drawButton not found, buttons keep their look");
        } catch (Throwable t) {
            System.out.println("[corvid] cannot hook GuiButton, buttons keep their look: " + t);
        }
        return bytes;
    }

    private static InsnList hook(boolean readable) {
        String width = readable ? "width" : "field_146120_f";
        String height = readable ? "height" : "field_146121_g";
        String hovered = readable ? "hovered" : "field_146123_n";
        InsnList list = new InsnList();
        LabelNode vanilla = new LabelNode();
        list.add(new VarInsnNode(ALOAD, 0));
        list.add(new VarInsnNode(ILOAD, 2));
        list.add(new VarInsnNode(ILOAD, 3));
        list.add(new VarInsnNode(ALOAD, 0));
        list.add(new FieldInsnNode(GETFIELD, BUTTON, width, "I"));
        list.add(new VarInsnNode(ALOAD, 0));
        list.add(new FieldInsnNode(GETFIELD, BUTTON, height, "I"));
        list.add(new MethodInsnNode(INVOKESTATIC, "corvid/theme/ThemedButtons", "draw", "(L" + BUTTON + ";IIII)I", false));
        list.add(new InsnNode(DUP));
        list.add(new JumpInsnNode(IFEQ, vanilla));
        list.add(new VarInsnNode(ALOAD, 0));
        list.add(new InsnNode(SWAP));
        list.add(new InsnNode(ICONST_1));
        list.add(new InsnNode(ISUB));
        list.add(new FieldInsnNode(PUTFIELD, BUTTON, hovered, "Z"));
        list.add(new InsnNode(RETURN));
        list.add(vanilla);
        list.add(new FrameNode(F_NEW, 4, new Object[] {BUTTON, MC, INTEGER, INTEGER}, 1, new Object[] {INTEGER}));
        list.add(new InsnNode(POP));
        return list;
    }
}
