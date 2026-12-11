package corvid.core;

import java.nio.charset.StandardCharsets;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * Small hooks for the theme, each asking corvid.theme first and falling back to Minecraft's own drawing:
 * buttons, sliders and the language button (corvid.theme.ThemedButtons); the background of menus, the lists' dirt
 * texture, the main menu's panorama and logo (corvid.theme.Menus). Runs after FML's deobfuscation (sorting index 1001),
 * so names are SRG. A class that does not look as expected is left as it was.
 */
public class ScreenTransformer implements IClassTransformer, Opcodes {
    private static final String BUTTON = "net/minecraft/client/gui/GuiButton";
    private static final String SCREEN = "net/minecraft/client/gui/GuiScreen";
    private static final String MC = "net/minecraft/client/Minecraft";
    private static final String RL = "Lnet/minecraft/util/ResourceLocation;";
    private static final String MENUS = "corvid/theme/Menus";

    @Override
    public byte[] transform(String name, String transformedName, byte[] bytes) {
        if (bytes == null || transformedName == null) {
            return bytes;
        }
        if (transformedName.equals("net.minecraft.client.renderer.ItemRenderer")) {
            return itemRenderer(bytes);
        }
        if (!transformedName.startsWith("net.minecraft.client.gui.")) {
            return bytes;
        }
        try {
            boolean button = transformedName.equals("net.minecraft.client.gui.GuiButton")
                    || transformedName.equals("net.minecraft.client.gui.GuiButtonLanguage");
            boolean screen = transformedName.equals("net.minecraft.client.gui.GuiScreen");
            boolean menu = transformedName.equals("net.minecraft.client.gui.GuiMainMenu");
            boolean ingame = transformedName.equals("net.minecraft.client.gui.GuiIngame");
            boolean tiled = contains(bytes, "field_110325_k") || contains(bytes, "optionsBackground");
            if (!button && !screen && !menu && !tiled && !ingame) {
                return bytes;
            }
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, ClassReader.EXPAND_FRAMES);
            int changes = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                boolean readable = !m.name.startsWith("func_");
                if (button && (m.name.equals("func_146112_a") || m.name.equals("drawButton")) && m.desc.equals("(L" + MC + ";II)V")) {
                    m.instructions.insert(buttonHook(readable));
                    changes++;
                }
                if (screen && (m.name.equals("func_146278_c") || m.name.equals("drawBackground")) && m.desc.equals("(I)V")) {
                    m.instructions.insert(backgroundHook());
                    changes++;
                }
                if (ingame && (m.name.equals("func_180475_a") || m.name.equals("renderScoreboard"))
                        && m.desc.equals("(Lnet/minecraft/scoreboard/ScoreObjective;Lnet/minecraft/client/gui/ScaledResolution;)V")) {
                    changes += scoreboard(m);
                }
                if (tiled && !screen) {
                    changes += redirect(m, new String[] {"field_110325_k", "optionsBackground"}, RL, "tile");
                }
                if (menu) {
                    changes += redirect(m, new String[] {"field_73978_o", "titlePanoramaPaths"}, "[" + RL, "panorama");
                    changes += redirect(m, new String[] {"field_110352_y", "minecraftTitleTextures"}, RL, "logo");
                    for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                        if (insn instanceof LdcInsnNode && Integer.valueOf(0x80FFFFFF).equals(((LdcInsnNode) insn).cst)) {
                            m.instructions.insert(insn, new MethodInsnNode(INVOKESTATIC, MENUS, "wash", "(I)I", false));
                            changes++;
                        }
                    }
                }
            }
            if (changes == 0) {
                return bytes;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            System.out.println("[corvid] themed " + transformedName.substring(transformedName.lastIndexOf('.') + 1)
                    + " (" + changes + ")");
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] " + transformedName + " left as it was: " + t);
            return bytes;
        }
    }

    /**
     * Blocking draws the sword with transformFirstPersonItem(equip, 0): the 0 becomes OldAnimations.blockSwing(swing),
     * the player's swing progress, which renderItemInFirstPerson stored in a local after getSwingProgress.
     */
    private static byte[] itemRenderer(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, ClassReader.EXPAND_FRAMES);
            int changes = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (!(m.name.equals("func_78440_a") || m.name.equals("renderItemInFirstPerson")) || !m.desc.equals("(F)V")) {
                    continue;
                }
                int swing = -1;
                for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                    if (swing < 0 && insn instanceof MethodInsnNode
                            && (((MethodInsnNode) insn).name.equals("func_70678_g") || ((MethodInsnNode) insn).name.equals("getSwingProgress"))
                            && insn.getNext() != null && insn.getNext().getOpcode() == FSTORE) {
                        swing = ((VarInsnNode) insn.getNext()).var;
                    }
                    if (swing >= 0 && insn.getOpcode() == FCONST_0 && isCall(insn.getNext(), "func_178096_b", "transformFirstPersonItem")
                            && isCall(next(next(insn.getNext())), "func_178103_d", "doBlockTransformations")) {
                        InsnList load = new InsnList();
                        load.add(new VarInsnNode(FLOAD, swing));
                        load.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/OldAnimations", "blockSwing", "(F)F", false));
                        AbstractInsnNode zero = insn, last = load.getLast();
                        m.instructions.insert(zero, load);
                        m.instructions.remove(zero);
                        insn = last;
                        changes++;
                    }
                }
            }
            if (changes != 1) {
                System.out.println("[corvid] ItemRenderer left as it was: " + changes + " block sites");
                return bytes;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            System.out.println("[corvid] old animations in ItemRenderer");
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] ItemRenderer left as it was: " + t);
            return bytes;
        }
    }

    /** The next instruction that is code, skipping labels and line numbers. */
    private static AbstractInsnNode next(AbstractInsnNode insn) {
        AbstractInsnNode n = insn == null ? null : insn.getNext();
        while (n != null && n.getOpcode() < 0) {
            n = n.getNext();
        }
        return n;
    }

    private static boolean isCall(AbstractInsnNode insn, String srg, String name) {
        return insn instanceof MethodInsnNode && (((MethodInsnNode) insn).name.equals(srg) || ((MethodInsnNode) insn).name.equals(name));
    }

    private static boolean contains(byte[] bytes, String text) {
        byte[] t = text.getBytes(StandardCharsets.US_ASCII);
        outer:
        for (int i = 0; i + t.length <= bytes.length; i++) {
            for (int j = 0; j < t.length; j++) {
                if (bytes[i + j] != t[j]) {
                    continue outer;
                }
            }
            return true;
        }
        return false;
    }

    /** Every read of the static field `names` goes through Menus.`method`, which may hand back Corvid's art. */
    private static int redirect(MethodNode m, String[] names, String desc, String method) {
        int count = 0;
        for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() == GETSTATIC && ((FieldInsnNode) insn).desc.equals(desc)
                    && (((FieldInsnNode) insn).name.equals(names[0]) || ((FieldInsnNode) insn).name.equals(names[1]))) {
                m.instructions.insert(insn, new MethodInsnNode(INVOKESTATIC, MENUS, method, "(" + desc + ")" + desc, false));
                count++;
            }
        }
        return count;
    }

    /**
     * The sidebar: Scoreboard.begin may skip it or scale it (Scoreboard.end before every return undoes that); its
     * strings and backgrounds go through Scoreboard.text and Scoreboard.rect.
     */
    private static int scoreboard(MethodNode m) {
        String sb = "corvid/feature/Scoreboard";
        int count = 0;
        for (AbstractInsnNode insn = m.instructions.getFirst(), next; insn != null; insn = next) {
            next = insn.getNext();
            if (insn.getOpcode() == RETURN) {
                m.instructions.insertBefore(insn, new MethodInsnNode(INVOKESTATIC, sb, "end", "()V", false));
            } else if (insn instanceof MethodInsnNode) {
                MethodInsnNode call = (MethodInsnNode) insn;
                if (call.getOpcode() == INVOKEVIRTUAL && call.owner.equals("net/minecraft/client/gui/FontRenderer")
                        && (call.name.equals("func_78276_b") || call.name.equals("drawString"))
                        && call.desc.equals("(Ljava/lang/String;III)I")) {
                    m.instructions.set(call, new MethodInsnNode(INVOKESTATIC, sb, "text",
                            "(Lnet/minecraft/client/gui/FontRenderer;Ljava/lang/String;III)I", false));
                    count++;
                } else if (call.getOpcode() == INVOKESTATIC && (call.name.equals("func_73734_a") || call.name.equals("drawRect"))
                        && call.desc.equals("(IIIII)V")) {
                    m.instructions.set(call, new MethodInsnNode(INVOKESTATIC, sb, "rect", "(IIIII)V", false));
                    count++;
                }
            }
        }
        if (count == 0) {
            return 0;
        }
        InsnList head = new InsnList();
        LabelNode vanilla = new LabelNode();
        head.add(new VarInsnNode(ALOAD, 2));
        head.add(new MethodInsnNode(INVOKESTATIC, sb, "begin", "(Lnet/minecraft/client/gui/ScaledResolution;)Z", false));
        head.add(new JumpInsnNode(IFEQ, vanilla));
        head.add(new InsnNode(RETURN));
        head.add(vanilla);
        head.add(new FrameNode(F_NEW, 3, new Object[] {"net/minecraft/client/gui/GuiIngame",
                "net/minecraft/scoreboard/ScoreObjective", "net/minecraft/client/gui/ScaledResolution"}, 0, new Object[0]));
        m.instructions.insert(head);
        return count + 1;
    }

    private static InsnList buttonHook(boolean readable) {
        InsnList list = new InsnList();
        LabelNode vanilla = new LabelNode();
        list.add(new VarInsnNode(ALOAD, 0));
        list.add(new VarInsnNode(ILOAD, 2));
        list.add(new VarInsnNode(ILOAD, 3));
        list.add(new VarInsnNode(ALOAD, 0));
        list.add(new FieldInsnNode(GETFIELD, BUTTON, readable ? "width" : "field_146120_f", "I"));
        list.add(new VarInsnNode(ALOAD, 0));
        list.add(new FieldInsnNode(GETFIELD, BUTTON, readable ? "height" : "field_146121_g", "I"));
        list.add(new MethodInsnNode(INVOKESTATIC, "corvid/theme/ThemedButtons", "draw", "(L" + BUTTON + ";IIII)I", false));
        list.add(new InsnNode(DUP));
        list.add(new JumpInsnNode(IFEQ, vanilla));
        list.add(new VarInsnNode(ALOAD, 0));
        list.add(new InsnNode(SWAP));
        list.add(new InsnNode(ICONST_1));
        list.add(new InsnNode(ISUB));
        list.add(new FieldInsnNode(PUTFIELD, BUTTON, readable ? "hovered" : "field_146123_n", "Z"));
        list.add(new InsnNode(RETURN));
        list.add(vanilla);
        list.add(new FrameNode(F_NEW, 4, new Object[] {BUTTON, MC, INTEGER, INTEGER}, 1, new Object[] {INTEGER}));
        list.add(new InsnNode(POP));
        return list;
    }

    private static InsnList backgroundHook() {
        InsnList list = new InsnList();
        LabelNode vanilla = new LabelNode();
        list.add(new VarInsnNode(ALOAD, 0));
        list.add(new VarInsnNode(ILOAD, 1));
        list.add(new MethodInsnNode(INVOKESTATIC, MENUS, "background", "(L" + SCREEN + ";I)Z", false));
        list.add(new JumpInsnNode(IFEQ, vanilla));
        list.add(new InsnNode(RETURN));
        list.add(vanilla);
        list.add(new FrameNode(F_NEW, 2, new Object[] {SCREEN, INTEGER}, 0, new Object[0]));
        return list;
    }
}
