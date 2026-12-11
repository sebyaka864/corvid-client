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
        if (transformedName.equals("net.minecraft.client.renderer.entity.layers.LayerArmorBase")) {
            return armorLayer(bytes);
        }
        boolean forgeButton = transformedName.equals("net.minecraftforge.fml.client.config.GuiButtonExt");
        if (!transformedName.startsWith("net.minecraft.client.gui.") && !forgeButton) {
            return bytes;
        }
        try {
            boolean button = forgeButton || transformedName.equals("net.minecraft.client.gui.GuiButton")
                    || transformedName.equals("net.minecraft.client.gui.GuiButtonLanguage");
            boolean screen = transformedName.equals("net.minecraft.client.gui.GuiScreen");
            boolean menu = transformedName.equals("net.minecraft.client.gui.GuiMainMenu");
            boolean ingame = transformedName.equals("net.minecraft.client.gui.GuiIngame");
            boolean chat = transformedName.equals("net.minecraft.client.gui.GuiNewChat");
            boolean font = transformedName.equals("net.minecraft.client.gui.FontRenderer");
            boolean tab = transformedName.equals("net.minecraft.client.gui.GuiPlayerTabOverlay");
            boolean tiled = contains(bytes, "field_110325_k") || contains(bytes, "optionsBackground");
            if (!button && !screen && !menu && !tiled && !ingame && !chat && !font && !tab) {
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
                if (tab && (m.name.equals("func_175249_a") || m.name.equals("renderPlayerlist"))) {
                    for (AbstractInsnNode insn : m.instructions.toArray()) {
                        if (insn instanceof MethodInsnNode && isRect((MethodInsnNode) insn)) {
                            ((MethodInsnNode) insn).owner = "corvid/feature/TabList";
                            ((MethodInsnNode) insn).name = "rect";
                            changes++;
                        }
                    }
                }
                if (font && m.name.equals("func_78266_a") && m.desc.equals("(IZ)F")) {
                    m.instructions.insert(fontDrawHook());
                    changes++;
                }
                if (font && m.name.equals("func_180455_b") && m.desc.equals("(Ljava/lang/String;FFIZ)I")) {
                    for (AbstractInsnNode insn : m.instructions.toArray()) {
                        if (insn.getOpcode() == IRETURN) {
                            m.instructions.insertBefore(insn, new MethodInsnNode(INVOKESTATIC, "corvid/feature/HdFont", "end", "()V", false));
                        }
                    }
                    InsnList begin = new InsnList();
                    begin.add(new VarInsnNode(ALOAD, 0));
                    begin.add(new VarInsnNode(ILOAD, 4));
                    begin.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/HdFont", "begin", "(L" + FONT + ";I)I", false));
                    begin.add(new VarInsnNode(ISTORE, 4));
                    m.instructions.insert(begin);
                    changes++;
                }
                if (font && m.name.equals("func_78263_a") && m.desc.equals("(C)I")) {
                    m.instructions.insert(fontWidthHook());
                    changes++;
                }
                if (chat && (m.name.equals("func_146230_a") || m.name.equals("drawChat")) && m.desc.equals("(I)V")) {
                    changes += chat(m);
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
     * Blocking, eating, drinking and drawing a bow draw the item with transformFirstPersonItem(equip, 0): each 0 becomes
     * OldAnimations.swing(swing, kind), with the player's swing progress, which renderItemInFirstPerson stored in a local
     * after getSwingProgress; the call after it tells the kind (doBlockTransformations, doBowTransformations, else eating).
     */
    /** shouldCombineTextures: {@code if (OldAnimations.redArmor()) return true;} first. */
    private static byte[] armorLayer(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, ClassReader.EXPAND_FRAMES);
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if ((m.name.equals("func_177142_b") || m.name.equals("shouldCombineTextures")) && m.desc.equals("()Z")) {
                    InsnList list = new InsnList();
                    LabelNode vanilla = new LabelNode();
                    list.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/OldAnimations", "redArmor", "()Z", false));
                    list.add(new JumpInsnNode(IFEQ, vanilla));
                    list.add(new InsnNode(ICONST_1));
                    list.add(new InsnNode(IRETURN));
                    list.add(vanilla);
                    list.add(new FrameNode(F_NEW, 1, new Object[] {node.name}, 0, new Object[0]));
                    m.instructions.insert(list);
                    ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                    node.accept(writer);
                    System.out.println("[corvid] red armour in LayerArmorBase");
                    return writer.toByteArray();
                }
            }
            System.out.println("[corvid] LayerArmorBase left as it was: no shouldCombineTextures");
            return bytes;
        } catch (Throwable t) {
            System.out.println("[corvid] LayerArmorBase left as it was: " + t);
            return bytes;
        }
    }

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
                    if (swing >= 0 && insn.getOpcode() == FCONST_0 && isCall(insn.getNext(), "func_178096_b", "transformFirstPersonItem")) {
                        AbstractInsnNode after = insn.getNext().getNext();
                        while (after != null && !(after instanceof MethodInsnNode) && !(after instanceof JumpInsnNode)) {
                            after = after.getNext();
                        }
                        int kind = isCall(after, "func_178103_d", "doBlockTransformations") ? 0
                                : isCall(after, "func_178098_a", "doBowTransformations") ? 2 : 1;
                        InsnList load = new InsnList();
                        load.add(new VarInsnNode(FLOAD, swing));
                        load.add(new InsnNode(ICONST_0 + kind));
                        load.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/OldAnimations", "swing", "(FI)F", false));
                        AbstractInsnNode zero = insn, last = load.getLast();
                        m.instructions.insert(zero, load);
                        m.instructions.remove(zero);
                        insn = last;
                        changes++;
                    }
                }
            }
            if (changes < 1) {
                System.out.println("[corvid] ItemRenderer left as it was: no item-use sites");
                return bytes;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            System.out.println("[corvid] old animations in ItemRenderer (" + changes + " sites)");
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

    private static final String FONT = "net/minecraft/client/gui/FontRenderer";

    /** renderDefaultChar: {@code float w = HdFont.draw(this, posX, posY, ch, italic); if (w >= 0) return w;} */
    private static InsnList fontDrawHook() {
        InsnList list = new InsnList();
        LabelNode vanilla = new LabelNode();
        list.add(new VarInsnNode(ALOAD, 0));
        list.add(new VarInsnNode(ALOAD, 0));
        list.add(new FieldInsnNode(GETFIELD, FONT, "field_78295_j", "F"));
        list.add(new VarInsnNode(ALOAD, 0));
        list.add(new FieldInsnNode(GETFIELD, FONT, "field_78296_k", "F"));
        list.add(new VarInsnNode(ILOAD, 1));
        list.add(new VarInsnNode(ILOAD, 2));
        list.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/HdFont", "draw", "(L" + FONT + ";FFIZ)F", false));
        list.add(new InsnNode(DUP));
        list.add(new InsnNode(FCONST_0));
        list.add(new InsnNode(FCMPL));
        list.add(new JumpInsnNode(IFLT, vanilla));
        list.add(new InsnNode(FRETURN));
        list.add(vanilla);
        list.add(new FrameNode(F_NEW, 3, new Object[] {FONT, INTEGER, INTEGER}, 1, new Object[] {FLOAT}));
        list.add(new InsnNode(POP));
        return list;
    }

    /** getCharWidth: {@code int w = HdFont.width(this, c, unicodeFlag); if (w != MIN_VALUE) return w;} */
    private static InsnList fontWidthHook() {
        InsnList list = new InsnList();
        LabelNode vanilla = new LabelNode();
        list.add(new VarInsnNode(ALOAD, 0));
        list.add(new VarInsnNode(ILOAD, 1));
        list.add(new VarInsnNode(ALOAD, 0));
        list.add(new FieldInsnNode(GETFIELD, FONT, "field_78293_l", "Z"));
        list.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/HdFont", "width", "(L" + FONT + ";CZ)I", false));
        list.add(new InsnNode(DUP));
        list.add(new LdcInsnNode(Integer.MIN_VALUE));
        list.add(new JumpInsnNode(IF_ICMPEQ, vanilla));
        list.add(new InsnNode(IRETURN));
        list.add(vanilla);
        list.add(new FrameNode(F_NEW, 2, new Object[] {FONT, INTEGER}, 1, new Object[] {INTEGER}));
        list.add(new InsnNode(POP));
        return list;
    }

    private static boolean isRect(MethodInsnNode call) {
        return call.getOpcode() == INVOKESTATIC && (call.name.equals("func_73734_a") || call.name.equals("drawRect"))
                && call.desc.equals("(IIIII)V");
    }

    private static boolean isShadowText(MethodInsnNode call) {
        return call.getOpcode() == INVOKEVIRTUAL && (call.name.equals("func_175063_a") || call.name.equals("drawStringWithShadow"))
                && call.desc.equals("(Ljava/lang/String;FFI)I");
    }

    /**
     * Chat: its rectangles and text go through RoundedChat.rect and RoundedChat.text, and RoundedChat.flush draws them
     * before the method's last popMatrix. Without all three kinds of site the chat is left alone.
     */
    private static int chat(MethodNode m) {
        String rc = "corvid/feature/RoundedChat";
        int rects = 0, texts = 0;
        AbstractInsnNode pop = null;
        for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn instanceof MethodInsnNode) {
                MethodInsnNode call = (MethodInsnNode) insn;
                if (isRect(call)) {
                    rects++;
                } else if (isShadowText(call)) {
                    texts++;
                } else if (call.getOpcode() == INVOKESTATIC && (call.name.equals("func_179121_F") || call.name.equals("popMatrix"))) {
                    pop = call;
                }
            }
        }
        if (rects < 1 || texts < 1 || pop == null) {
            return 0;
        }
        for (AbstractInsnNode insn = m.instructions.getFirst(), next; insn != null; insn = next) {
            next = insn.getNext();
            if (insn instanceof MethodInsnNode && isRect((MethodInsnNode) insn)) {
                m.instructions.set(insn, new MethodInsnNode(INVOKESTATIC, rc, "rect", "(IIIII)V", false));
            } else if (insn instanceof MethodInsnNode && isShadowText((MethodInsnNode) insn)) {
                m.instructions.set(insn, new MethodInsnNode(INVOKESTATIC, rc, "text",
                        "(Lnet/minecraft/client/gui/FontRenderer;Ljava/lang/String;FFI)I", false));
            }
        }
        m.instructions.insertBefore(pop, new MethodInsnNode(INVOKESTATIC, rc, "flush", "()V", false));
        return rects + texts + 1;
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
