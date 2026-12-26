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
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.IntInsnNode;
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
        String dump = System.getProperty("corvid.dump");
        if (dump != null && java.util.Arrays.asList(dump.split(",")).contains(transformedName)) {
            try {
                java.nio.file.Files.write(java.nio.file.Paths.get(System.getProperty("java.io.tmpdir"), transformedName + ".class"), bytes);
            } catch (java.io.IOException e) {
                System.out.println("[corvid] dump " + transformedName + ": " + e);
            }
        }
        if (WORLD_LOAD.contains(transformedName)) {
            bytes = worldLoad(transformedName, bytes);
        }
        if (transformedName.equals("net.minecraft.client.entity.EntityPlayerSP")) {
            bytes = playerWaits(bytes);
        }
        if (transformedName.equals("net.optifine.shaders.Shaders")) {
            bytes = shaderSources(bytes);
        }
        if (contains(bytes, "shouldRenderInPass")) {
            secondPass(transformedName, bytes);
        }
        if (transformedName.equals("net.minecraft.client.renderer.chunk.RenderChunk")) {
            bytes = sectionMatrix(bytes);
            bytes = faceOrder(bytes, "func_178584_a", INVOKEVIRTUAL, "func_178977_d", "built", "corvid.facesBuilt", 5, 1,
                    "(Lnet/minecraft/client/renderer/WorldRenderer;Lnet/minecraft/util/EnumWorldBlockLayer;)V");
        }
        if (transformedName.equals("net.minecraft.client.renderer.chunk.ChunkRenderDispatcher")) {
            bytes = faceOrder(bytes, "func_178506_a", RETURN, null, "uploaded", "corvid.facesUploaded", 1, 2,
                    "(Lnet/minecraft/client/renderer/WorldRenderer;Lnet/minecraft/client/renderer/vertex/VertexBuffer;)V");
        }
        if (transformedName.equals("net.minecraft.client.gui.GuiGameOver")) {
            bytes = titleTwice(bytes);
        }
        if (transformedName.equals("net.minecraft.client.renderer.vertex.VertexBuffer")) {
            bytes = bufferId(bytes);
        }
        if (transformedName.equals("net.optifine.CustomSkyLayer")) {
            bytes = skyBox(bytes);
        }
        if (transformedName.equals("net.optifine.render.VboRange")) {
            bytes = ranges(bytes);
        }
        if (transformedName.equals("net.minecraft.client.renderer.VboRenderList")) {
            bytes = drawLayer(bytes);
        }
        if (transformedName.equals("net.optifine.shaders.config.ShaderPackParser")) {
            bytes = optionScan(bytes);
        }
        if (transformedName.equals("net.minecraft.block.state.BlockState$StateImplementation")) {
            bytes = blockTables(bytes);
        }
        if (transformedName.equals("net.minecraft.client.Minecraft") || transformedName.equals("net.minecraftforge.fml.client.FMLClientHandler")
                || transformedName.equals("net.minecraftforge.client.model.ModelLoader")) {
            bytes = reloads(transformedName, bytes);
        }
        if (transformedName.equals("net.minecraft.client.gui.ServerListEntryNormal")) {
            bytes = serverIcons(bytes, "func_180790_a", "entry");
        }
        if (transformedName.equals("net.minecraft.client.gui.inventory.GuiContainer")) {
            bytes = slotIcons(bytes);
        }
        if (transformedName.equals("net.minecraftforge.fml.client.FMLClientHandler")) {
            bytes = serverIcons(bytes, "enhanceServerListEntry", "forge");
        }
        if (transformedName.equals("net.minecraft.client.renderer.chunk.RenderChunk")
                || transformedName.equals("net.minecraft.client.multiplayer.ChunkProviderClient")) {
            bytes = emptyChunks(transformedName, bytes);
        }
        if (transformedName.equals("net.minecraft.client.multiplayer.GuiConnecting")) {
            bytes = connecting(bytes);
        }
        if (transformedName.equals("net.minecraft.client.renderer.chunk.RenderChunk")) {
            bytes = compiledHook(bytes);
        }
        if (transformedName.equals("net.minecraft.scoreboard.Scoreboard")) {
            bytes = missingScores(bytes);
        }
        if (transformedName.equals("net.optifine.render.VboRegion")) {
            bytes = regionArrays(bytes);
        }
        if (transformedName.equals("net.optifine.override.ChunkCacheOF")) {
            bytes = chunkCacheSize(bytes);
        }
        if (transformedName.equals("net.minecraft.client.renderer.RegionRenderCache")) {
            bytes = regionEdge(bytes);
        }
        if (transformedName.equals("net.minecraft.world.World")) {
            bytes = activeChunks(bytes);
            bytes = flowCache(bytes);
        }
        if (transformedName.equals("net.minecraft.client.entity.AbstractClientPlayer")
                || transformedName.equals("net.minecraft.client.network.NetHandlerPlayClient")) {
            bytes = playerInfos(transformedName, bytes);
        }
        if (transformedName.equals("net.minecraft.client.renderer.tileentity.TileEntitySkullRenderer")) {
            bytes = skullSkins(bytes);
        }
        if (transformedName.equals("net.minecraft.client.renderer.chunk.ChunkRenderDispatcher")) {
            bytes = lazyUploads(bytes);
        }
        if (transformedName.equals("net.minecraft.entity.boss.BossStatus")) {
            bytes = bossName(bytes);
        }
        if (transformedName.equals("net.minecraft.network.play.server.S0CPacketSpawnPlayer")) {
            bytes = spawnWithoutMetadata(bytes);
        }
        if (transformedName.equals("net.minecraft.client.network.NetHandlerPlayClient")) {
            bytes = positionSet(bytes);
        }
        if (transformedName.equals("net.minecraft.entity.Entity")) {
            bytes = lightCache(bytes, "func_70070_b", "(F)I");
            bytes = lightCache(bytes, "func_70013_c", "(F)F");
        }
        if (transformedName.equals("net.minecraft.entity.Entity") || transformedName.equals("net.minecraft.tileentity.TileEntity")) {
            bytes = kept(bytes);
        }
        if (transformedName.equals("net.minecraft.client.renderer.culling.ClippingHelper")) {
            bytes = boxInView(bytes);
        }
        if (transformedName.equals("net.minecraft.client.renderer.vertex.VertexFormat")) {
            bytes = formatArrays(bytes);
        }
        if (transformedName.equals("net.minecraft.client.renderer.WorldRenderer")) {
            bytes = nextElement(bytes);
        }
        if (transformedName.equals("net.minecraft.client.renderer.WorldVertexBufferUploader")) {
            bytes = colourAfterDraw(bytes);
        }
        if (transformedName.equals("net.minecraft.client.renderer.entity.RenderItem")) {
            bytes = shinyPots(bytes);
        }
        if (transformedName.equals("net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher")) {
            bytes = lightCache(bytes, "func_180546_a", "(Lnet/minecraft/tileentity/TileEntity;FI)V");
            bytes = tileLight(bytes);
        }
        if (transformedName.equals("net.minecraft.client.renderer.tileentity.RenderItemFrame")) {
            bytes = frameItems(bytes);
        }
        if (transformedName.equals("net.minecraft.client.renderer.ViewFrustum")) {
            bytes = frustumPositions(bytes);
            bytes = sectionBuffers(bytes);
        }
        if (transformedName.equals("net.minecraft.client.renderer.entity.layers.LayerArmorBase")) {
            bytes = armorTextures(bytes);
        }
        if (transformedName.equals("net.minecraft.client.renderer.RenderHelper")) {
            bytes = lightingChanges(bytes);
        }
        if (REFLECTED.contains(transformedName)) {
            bytes = directCalls(transformedName, bytes);
        }
        if (transformedName.equals("net.optifine.reflect.Reflector")) {
            bytes = unheardEvents(bytes);
        }
        if (transformedName.equals("net.optifine.shaders.gui.GuiShaders")) {
            bytes = shaderGlLine(bytes);
        }
        if (transformedName.equals("net.optifine.CustomItems")) {
            bytes = customItems(bytes);
        }
        if (transformedName.equals("net.minecraft.client.renderer.entity.RenderManager")) {
            bytes = replaceField(bytes, "func_147939_a", "field_85095_o", "corvid/feature/Hitboxes", "vanillaBoxes",
                    "(Lnet/minecraft/client/renderer/entity/RenderManager;)Z");
        }
        if (transformedName.equals("net.minecraft.entity.Entity")) {
            bytes = perspectiveTurn(bytes);
            bytes = hologramTicks(bytes, "func_70072_I", "handleWaterMovement", "water");
            bytes = hologramTicks(bytes, "func_180799_ab", "isInLava", "lava");
        }
        if (transformedName.equals("net.minecraft.entity.EntityLivingBase")) {
            bytes = hologramTicks(bytes, "func_70094_T", "isEntityInsideOpaqueBlock", "inWall");
        }
        if (transformedName.equals("net.minecraft.client.renderer.EntityRenderer")) {
            String p = "corvid/feature/Perspective", d = "(Lnet/minecraft/entity/Entity;)F";
            bytes = replaceField(bytes, "func_78467_g", "field_70177_z", p, "yaw", d);
            bytes = replaceField(bytes, "func_78467_g", "field_70126_B", p, "prevYaw", d);
            bytes = replaceField(bytes, "func_78467_g", "field_70125_A", p, "pitch", d);
            bytes = replaceField(bytes, "func_78467_g", "field_70127_C", p, "prevPitch", d);
        }
        if (transformedName.equals("net.minecraft.client.renderer.entity.RenderManager")) {
            // Name tags, dropped items and other billboards face the camera, not where the player looks.
            String p = "corvid/feature/Perspective", d = "(Lnet/minecraft/entity/Entity;)F";
            bytes = replaceField(bytes, "func_180597_a", "field_70177_z", p, "yaw", d);
            bytes = replaceField(bytes, "func_180597_a", "field_70126_B", p, "prevYaw", d);
            bytes = replaceField(bytes, "func_180597_a", "field_70125_A", p, "pitch", d);
            bytes = replaceField(bytes, "func_180597_a", "field_70127_C", p, "prevPitch", d);
        }
        if (transformedName.equals("net.minecraft.client.renderer.entity.RenderEntityItem")) {
            bytes = itemPhysics(bytes);
        }
        if (transformedName.equals("net.minecraft.server.integrated.IntegratedServer")) {
            bytes = serverStop(bytes);
        }
        if (transformedName.equals("net.minecraftforge.fml.common.ProgressManager")
                || transformedName.equals("net.minecraftforge.fml.common.ProgressManager$ProgressBar")) {
            bytes = loadingSteps(bytes);
        }
        if (transformedName.equals("net.minecraft.client.entity.AbstractClientPlayer")) {
            bytes = playerInfoTick(bytes);
        }
        if (transformedName.equals("net.minecraft.client.renderer.OpenGlHelper")) {
            bytes = clientTexture(bytes);
        }
        if (transformedName.equals("net.minecraft.client.renderer.RenderGlobal")) {
            bytes = borderQuads(bytes);
        }
        if (MODEL_BATCH.contains(transformedName)) {
            bytes = modelBatch(transformedName, bytes);
        }
        if (transformedName.equals("net.minecraft.client.gui.GuiScreenResourcePacks")) {
            bytes = noFolderInfo(bytes);
            bytes = roomy(bytes, "func_73866_w_", 2, 48, 29);
        }
        if (transformedName.equals("net.minecraft.client.gui.GuiVideoSettings")) {
            bytes = noVersionLines(bytes);
        }
        if (transformedName.equals("net.minecraft.client.resources.ResourcePackListEntry")) {
            bytes = packArrows(bytes);
        }
        if (transformedName.equals("net.minecraft.client.gui.GuiSlot")) {
            bytes = slotSky(bytes);
            bytes = lists(bytes, "func_148128_a", "func_148121_k", "field_148169_q");
        }
        if (transformedName.equals("net.minecraftforge.fml.client.GuiScrollingList")) {
            bytes = lists(bytes, "drawScreen", "applyScrollLimits", "scrollDistance");
        }
        if (transformedName.equals("net.minecraft.client.gui.GuiKeyBindingList")) {
            // Its buttons of 20 pixels stood in rows of 20, against the sliders above and Done below.
            bytes = roomy(bytes, "<init>", 3, 63, 70, 32, 40, 20, 24);
        }
        // Resource Packs: its lists ended 3 pixels over the buttons, with 28 empty ones under them, where the hint was.
        if (transformedName.equals("net.minecraft.client.gui.GuiResourcePackList")) {
            bytes = roomy(bytes, "<init>", 1, 55, 44);
        }
        if (transformedName.startsWith("net.minecraft.client.gui.")) {
            bytes = containerLabels(bytes);
        }
        if (transformedName.equals("net.minecraft.client.renderer.entity.layers.LayerArmorBase") || transformedName.equals("net.minecraft.client.model.ModelBiped")
                || transformedName.equals("net.minecraft.client.model.ModelPlayer")) {
            bytes = wornModels(bytes);
        }
        if (transformedName.equals("net.minecraftforge.fml.client.config.GuiUtils") || transformedName.equals("net.optifine.gui.TooltipManager")) {
            bytes = tooltips(bytes);
        }
        if (transformedName.equals("net.minecraft.client.gui.inventory.GuiInventory")) {
            bytes = playerOnScreen(bytes);
        }
        if (CHAT_LIMITS.contains(transformedName)) {
            bytes = chatLimits(transformedName, bytes);
        }
        if (transformedName.startsWith("xaero.") && transformedName.endsWith(".ImprovedFramebuffer")) {
            return xaeroFramebuffer(transformedName, bytes);
        }
        if (transformedName.equals("net.minecraft.client.renderer.ItemRenderer")) {
            return itemRenderer(bytes);
        }
        if (transformedName.equals("net.minecraft.entity.DataWatcher")) {
            return dataWatcher(bytes);
        }
        if (transformedName.equals("net.minecraft.client.renderer.entity.RendererLivingEntity")) {
            return culledNames(displayNames(corpseNames(hitColor(bytes))));
        }
        if (transformedName.equals("net.minecraft.client.renderer.entity.Render")) {
            bytes = culledShadows(bytes);
        }
        if (transformedName.equals("net.minecraft.world.WorldServer") || transformedName.equals("net.minecraft.world.gen.ChunkProviderServer")) {
            return saveTicks(transformedName, bytes);
        }
        if (transformedName.startsWith("net.minecraft.client.renderer.texture.")) {
            bytes = fastPixels(transformedName, bytes);
        }
        if (transformedName.equals("net.minecraft.client.renderer.tileentity.TileEntitySignRenderer")) {
            return signText(bytes);
        }
        if (transformedName.equals("net.minecraft.client.renderer.RenderGlobal")) {
            bytes = layerLists(chunkQueue(bytes));
        }
        if (transformedName.equals("net.minecraft.client.renderer.entity.layers.LayerArmorBase")) {
            return visuals(armorLayer(bytes));
        }
        if (VISUALS.contains(transformedName)) {
            bytes = visuals(bytes);
        }
        if (OLD.contains(transformedName)) {
            return oldAnimations(transformedName, bytes);
        }
        if (VISUALS.contains(transformedName)) {
            return bytes;
        }
        boolean forgeButton = transformedName.equals("net.minecraftforge.fml.client.config.GuiButtonExt")
                || transformedName.equals("net.minecraftforge.fml.client.config.GuiUnicodeGlyphButton");
        if (transformedName.equals("net.minecraft.client.LoadingScreenRenderer")) {
            return loadingScreen(bytes);
        }
        boolean forgeList = transformedName.startsWith("net.minecraftforge.fml.client.Gui");
        if (!transformedName.startsWith("net.minecraft.client.gui.") && !forgeButton && !forgeList) {
            return bytes;
        }
        try {
            boolean button = forgeButton || transformedName.equals("net.minecraft.client.gui.GuiButton")
                    || transformedName.equals("net.minecraft.client.gui.GuiButtonLanguage")
                    || transformedName.equals("net.minecraft.client.gui.GuiLockIconButton");
            boolean screen = transformedName.equals("net.minecraft.client.gui.GuiScreen");
            boolean menu = transformedName.equals("net.minecraft.client.gui.GuiMainMenu");
            boolean pause = transformedName.equals("net.minecraft.client.gui.GuiIngameMenu");
            boolean ingame = transformedName.equals("net.minecraft.client.gui.GuiIngame");
            boolean chat = transformedName.equals("net.minecraft.client.gui.GuiNewChat");
            boolean font = transformedName.equals("net.minecraft.client.gui.FontRenderer");
            boolean tab = transformedName.equals("net.minecraft.client.gui.GuiPlayerTabOverlay");
            boolean lan = transformedName.equals("net.minecraft.client.gui.ServerListEntryLanScan");
            boolean servers = transformedName.equals("net.minecraft.client.gui.ServerSelectionList");
            boolean tiled = contains(bytes, "field_110325_k") || contains(bytes, "optionsBackground");
            if (!button && !screen && !menu && !pause && !tiled && !ingame && !chat && !font && !tab && !lan && !servers) {
                return bytes;
            }
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, ClassReader.EXPAND_FRAMES);
            int changes = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                boolean readable = !m.name.startsWith("func_");
                if (button && (m.name.equals("func_146112_a") || m.name.equals("drawButton")) && m.desc.equals("(L" + MC + ";II)V")) {
                    m.instructions.insert(buttonHook(node.name, readable));
                    changes++;
                }
                if (screen && (m.name.equals("func_146270_b") || m.name.equals("drawWorldBackground")) && m.desc.equals("(I)V")) {
                    InsnList test = new InsnList();
                    test.add(new VarInsnNode(ALOAD, 0));
                    test.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/Animations", "worldBackground",
                            "(Lnet/minecraft/client/gui/GuiScreen;)Z", false));
                    returnIf(m, test, "net/minecraft/client/gui/GuiScreen", INTEGER);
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
                    InsnList test = new InsnList();
                    test.add(new VarInsnNode(ALOAD, 0));
                    test.add(new VarInsnNode(ILOAD, 1));
                    test.add(new VarInsnNode(ALOAD, 2));
                    test.add(new VarInsnNode(ALOAD, 3));
                    test.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/TabList", "render",
                            "(Lnet/minecraft/client/gui/GuiPlayerTabOverlay;ILnet/minecraft/scoreboard/Scoreboard;Lnet/minecraft/scoreboard/ScoreObjective;)Z", false));
                    returnIf(m, test, "net/minecraft/client/gui/GuiPlayerTabOverlay", INTEGER, "net/minecraft/scoreboard/Scoreboard",
                            "net/minecraft/scoreboard/ScoreObjective");
                    changes++;
                }
                if (servers && m.desc.equals("()I") && (m.name.equals("func_148139_c") || m.name.equals("getListWidth")
                        || m.name.equals("func_148137_d") || m.name.equals("getScrollBarX"))) {
                    boolean width = m.name.equals("func_148139_c") || m.name.equals("getListWidth");
                    for (AbstractInsnNode insn : m.instructions.toArray()) {
                        if (insn.getOpcode() == IRETURN) {
                            m.instructions.insertBefore(insn, new MethodInsnNode(INVOKESTATIC, "corvid/theme/ServerSearch",
                                    width ? "listWidth" : "scrollBar", "(I)I", false));
                            changes++;
                        }
                    }
                }
                if (lan && (m.name.equals("func_180790_a") || m.name.equals("drawEntry")) && m.desc.equals("(IIIIIIIZ)V")) {
                    InsnList test = new InsnList();
                    test.add(new MethodInsnNode(INVOKESTATIC, MENUS, "art", "()Z", false));
                    returnIf(m, test, "net/minecraft/client/gui/ServerListEntryLanScan", INTEGER, INTEGER, INTEGER, INTEGER,
                            INTEGER, INTEGER, INTEGER, INTEGER);
                    changes++;
                }
                if (font && m.name.equals("func_78266_a") && m.desc.equals("(IZ)F")) {
                    m.instructions.insert(fontDrawHook("draw", "I"));
                    changes++;
                }
                if (font && m.name.equals("func_78277_a") && m.desc.equals("(CZ)F")) {
                    m.instructions.insert(fontDrawHook("drawChar", "C"));
                    changes++;
                }
                if (font && m.name.equals("func_180455_b") && m.desc.equals("(Ljava/lang/String;FFIZ)I")) {
                    for (AbstractInsnNode insn : m.instructions.toArray()) {
                        if (insn.getOpcode() == IRETURN) {
                            m.instructions.insertBefore(insn, new InsnNode(DUP));
                            m.instructions.insertBefore(insn, new MethodInsnNode(INVOKESTATIC, FONT_BATCH, "store", "(I)V", false));
                            m.instructions.insertBefore(insn, new MethodInsnNode(INVOKESTATIC, FONT_BATCH, "exit", "()V", false));
                            m.instructions.insertBefore(insn, new MethodInsnNode(INVOKESTATIC, "corvid/feature/HdFont", "end", "()V", false));
                        }
                    }
                    InsnList begin = new InsnList();
                    begin.add(new MethodInsnNode(INVOKESTATIC, FONT_BATCH, "enter", "()V", false));
                    begin.add(new VarInsnNode(ALOAD, 0));
                    begin.add(new VarInsnNode(ILOAD, 4));
                    begin.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/HdFont", "begin", "(L" + FONT + ";I)I", false));
                    begin.add(new VarInsnNode(ISTORE, 4));
                    m.instructions.insert(begin);
                    // Before the hooks above: a string laid out before is drawn from FontBatch's copy and returns here.
                    InsnList replay = new InsnList();
                    LabelNode layOut = new LabelNode();
                    replay.add(new VarInsnNode(ALOAD, 0));
                    replay.add(new VarInsnNode(ALOAD, 1));
                    replay.add(new VarInsnNode(FLOAD, 2));
                    replay.add(new VarInsnNode(FLOAD, 3));
                    replay.add(new VarInsnNode(ILOAD, 4));
                    replay.add(new VarInsnNode(ILOAD, 5));
                    replay.add(new MethodInsnNode(INVOKESTATIC, FONT_BATCH, "cached", "(L" + FONT + ";Ljava/lang/String;FFIZ)I", false));
                    replay.add(new InsnNode(DUP));
                    replay.add(new LdcInsnNode(Integer.MIN_VALUE));
                    replay.add(new JumpInsnNode(IF_ICMPEQ, layOut));
                    replay.add(new InsnNode(IRETURN));
                    replay.add(layOut);
                    replay.add(new FrameNode(F_NEW, 6, new Object[] {FONT, "java/lang/String", FLOAT, FLOAT, INTEGER, INTEGER}, 1,
                            new Object[] {INTEGER}));
                    replay.add(new InsnNode(POP));
                    m.instructions.insert(replay);
                    changes++;
                }
                // loadGlyphTexture binds the unicode page renderUnicodeChar draws from: FontBatch must see that bind too.
                if (font && (m.name.equals("func_78266_a") && m.desc.equals("(IZ)F") || m.name.equals("func_78277_a") && m.desc.equals("(CZ)F")
                        || m.name.equals("func_78257_a") && m.desc.equals("(I)V"))) {
                    changes += fontBatch(m);
                }
                if (font && (m.name.equals("func_78255_a") && m.desc.equals("(Ljava/lang/String;Z)V") || m.name.equals("doDraw") && m.desc.equals("(F)V"))) {
                    changes += fontFlushes(m);
                    if (m.name.equals("doDraw")) {
                        m.instructions.insert(tagLines());
                    }
                }
                if (font && m.name.equals("getCharWidthFloat") && m.desc.equals("(C)F")) {
                    // OptiFine measures text with its own float widths; without this, text drawn in Corvid's font is
                    // centred by Minecraft's widths and sits off to one side.
                    InsnList hook = fontWidthHook();
                    for (AbstractInsnNode insn : hook.toArray()) {
                        if (insn instanceof MethodInsnNode) {
                            hook.set(insn, new MethodInsnNode(INVOKESTATIC, "corvid/feature/HdFont", "widthFloat", "(L" + FONT + ";CZ)F", false));
                        } else if (insn instanceof LdcInsnNode) {
                            hook.set(insn, new LdcInsnNode((float) Integer.MIN_VALUE));
                        } else if (insn.getOpcode() == IF_ICMPEQ) {
                            hook.insertBefore(insn, new InsnNode(FCMPL));
                            hook.set(insn, new JumpInsnNode(IFEQ, ((JumpInsnNode) insn).label));
                        } else if (insn.getOpcode() == IRETURN) {
                            hook.set(insn, new InsnNode(FRETURN));
                        } else if (insn instanceof FrameNode) {
                            hook.set(insn, new FrameNode(F_NEW, 2, new Object[] {FONT, INTEGER}, 1, new Object[] {FLOAT}));
                        }
                    }
                    m.instructions.insert(hook);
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
                if (pause && (m.name.equals("func_73863_a") || m.name.equals("drawScreen"))) {
                    for (AbstractInsnNode insn : m.instructions.toArray()) {
                        if (insn instanceof MethodInsnNode && insn.getOpcode() == INVOKEVIRTUAL
                                && (((MethodInsnNode) insn).name.equals("func_73732_a") || ((MethodInsnNode) insn).name.equals("drawCenteredString"))
                                && ((MethodInsnNode) insn).desc.equals("(L" + FONT + ";Ljava/lang/String;III)V")) {
                            m.instructions.set(insn, new MethodInsnNode(INVOKESTATIC, "corvid/theme/TitleScreen", "pauseTitle",
                                    "(Lnet/minecraft/client/gui/GuiIngameMenu;L" + FONT + ";Ljava/lang/String;III)V", false));
                            changes++;
                        }
                    }
                }
                if (menu) {
                    changes += redirect(m, new String[] {"field_73978_o", "titlePanoramaPaths"}, "[" + RL, "panorama");
                    changes += redirect(m, new String[] {"field_110352_y", "minecraftTitleTextures"}, RL, "logo");
                    if (m.name.equals("func_73863_a") || m.name.equals("drawScreen")) {
                        for (AbstractInsnNode insn : m.instructions.toArray()) {
                            if (insn.getOpcode() == INVOKESPECIAL && (((MethodInsnNode) insn).name.equals("func_73971_c")
                                    || ((MethodInsnNode) insn).name.equals("renderSkybox")) && ((MethodInsnNode) insn).desc.equals("(IIF)V")) {
                                m.instructions.set(insn, new MethodInsnNode(INVOKESTATIC, MENUS, "titleSky",
                                        "(Lnet/minecraft/client/gui/GuiMainMenu;IIF)V", false));
                                changes++;
                                continue;
                            }
                            if (insn instanceof MethodInsnNode && insn.getOpcode() == INVOKEVIRTUAL
                                    && (((MethodInsnNode) insn).name.equals("func_73731_b") || ((MethodInsnNode) insn).name.equals("drawString"))
                                    && ((MethodInsnNode) insn).desc.equals("(L" + FONT + ";Ljava/lang/String;III)V")) {
                                m.instructions.set(insn, new MethodInsnNode(INVOKESTATIC, "corvid/theme/TitleScreen", "text",
                                        "(Lnet/minecraft/client/gui/GuiMainMenu;L" + FONT + ";Ljava/lang/String;III)V", false));
                                changes++;
                            }
                        }
                    }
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
            int formats = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (!m.name.equals("getArmorResource")) {
                    continue;
                }
                for (java.util.ListIterator<?> it = m.instructions.iterator(); it.hasNext();) {
                    Object insn = it.next();
                    if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).owner.equals("java/lang/String")
                            && ((MethodInsnNode) insn).name.equals("format")
                            && ((MethodInsnNode) insn).desc.equals("(Ljava/lang/String;[Ljava/lang/Object;)Ljava/lang/String;")) {
                        ((MethodInsnNode) insn).owner = "corvid/feature/ArmorTextures";
                        formats++;
                    }
                }
            }
            System.out.println("[corvid] armour texture names cached at " + formats + " sites");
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
            System.out.println("[corvid] no shouldCombineTextures in LayerArmorBase: no red armour");
            if (formats == 0) {
                return bytes;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] LayerArmorBase left as it was: " + t);
            return bytes;
        }
    }

    private static final String OA = "corvid/feature/OldAnimations";

    /** Classes where OptiFine calls Forge through its Reflector on every draw, entity, tile entity or event. */
    private static final java.util.Set<String> REFLECTED = new java.util.HashSet<String>(java.util.Arrays.asList(
            "net.minecraft.client.renderer.WorldVertexBufferUploader", "net.minecraft.client.renderer.RenderGlobal",
            "net.minecraft.client.renderer.EntityRenderer", "net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher",
            "net.minecraft.client.renderer.entity.RenderItem", "net.optifine.util.ChunkUtils",
            "net.optifine.reflect.Reflector", "net.minecraft.client.renderer.chunk.RenderChunk", "net.optifine.reflect.ReflectorForge",
            "net.minecraft.client.renderer.entity.RendererLivingEntity"));

    /** Reflector field → the OptiFineCalls method that calls its Forge method directly, and the Reflector call it replaces. */
    private static final String[][] DIRECT = {
            {"ForgeVertexFormatElementEnumUseage_preDraw", "preDraw", "callVoid", "(Ljava/lang/Object;Lnet/optifine/reflect/ReflectorMethod;[Ljava/lang/Object;)V"},
            {"ForgeVertexFormatElementEnumUseage_postDraw", "postDraw", "callVoid", "(Ljava/lang/Object;Lnet/optifine/reflect/ReflectorMethod;[Ljava/lang/Object;)V"},
            {"ForgeEntity_shouldRenderInPass", "entityInPass", "callBoolean", "(Ljava/lang/Object;Lnet/optifine/reflect/ReflectorMethod;[Ljava/lang/Object;)Z"},
            {"ForgeTileEntity_hasFastRenderer", "tileFast", "callBoolean", "(Ljava/lang/Object;Lnet/optifine/reflect/ReflectorMethod;[Ljava/lang/Object;)Z"},
            {"ForgeTileEntity_shouldRenderInPass", "tileInPass", "callBoolean", "(Ljava/lang/Object;Lnet/optifine/reflect/ReflectorMethod;[Ljava/lang/Object;)Z"},
            {"ForgeTileEntity_getRenderBoundingBox", "tileBox", "call", "(Ljava/lang/Object;Lnet/optifine/reflect/ReflectorMethod;[Ljava/lang/Object;)Ljava/lang/Object;"},
            {"EventBus_post", "busPost", "callBoolean", "(Ljava/lang/Object;Lnet/optifine/reflect/ReflectorMethod;[Ljava/lang/Object;)Z"},
            {"EventBus_post", "busPostObject", "call", "(Ljava/lang/Object;Lnet/optifine/reflect/ReflectorMethod;[Ljava/lang/Object;)Ljava/lang/Object;"},
            {"ForgeHooksClient_onDrawBlockHighlight", "blockHighlight", "callBoolean", "(Lnet/optifine/reflect/ReflectorMethod;[Ljava/lang/Object;)Z"},
            {"MinecraftForgeClient_getRenderPass", "renderPass", "callInt", "(Lnet/optifine/reflect/ReflectorMethod;[Ljava/lang/Object;)I"},
            {"ForgeHooksClient_setRenderPass", "setRenderPass", "callVoid", "(Lnet/optifine/reflect/ReflectorMethod;[Ljava/lang/Object;)V"},
            {"ForgeHooksClient_handleCameraTransforms", "cameraTransforms", "call", "(Lnet/optifine/reflect/ReflectorMethod;[Ljava/lang/Object;)Ljava/lang/Object;"},
            {"ForgeHooksClient_onFogRender", "fogRender", "callVoid", "(Lnet/optifine/reflect/ReflectorMethod;[Ljava/lang/Object;)V"},
            {"ForgeHooksClient_getFogDensity", "fogDensity", "callFloat", "(Lnet/optifine/reflect/ReflectorMethod;[Ljava/lang/Object;)F"},
            {"ForgeBlock_canRenderInLayer", "blockInLayer", "callBoolean", "(Ljava/lang/Object;Lnet/optifine/reflect/ReflectorMethod;[Ljava/lang/Object;)Z"},
            {"ForgeBlock_hasTileEntity", "blockHasTile", "callBoolean", "(Ljava/lang/Object;Lnet/optifine/reflect/ReflectorMethod;[Ljava/lang/Object;)Z"},
            {"ForgeHooksClient_setRenderLayer", "setRenderLayer", "callVoid", "(Lnet/optifine/reflect/ReflectorMethod;[Ljava/lang/Object;)V"},
    };

    /**
     * For each call OptiFine makes an array and boxes the numbers in it: half of what the client thread threw away. These
     * take the values themselves, by the name of the call they replace.
     */
    private static final String[][] TYPED = {
            {"tileBox", "tileBox", "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"},
            {"tileFast", "tileFast", "(Ljava/lang/Object;Ljava/lang/Object;)Z"},
            {"tileInPass", "tileInPass", "(Ljava/lang/Object;Ljava/lang/Object;I)Z"},
            {"preDraw", "preDraw", "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;IILjava/lang/Object;)V"},
            {"postDraw", "postDraw", "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;IILjava/lang/Object;)V"},
            {"postForgeBusEvent", "livingEvent", "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;DDD)Z"},
    };

    /** Makes the call one of TYPED when its array is filled right before it, in order and without a branch, with the types that one takes. */
    private static boolean typed(MethodNode m, MethodInsnNode call) {
        AbstractInsnNode array = call.getPrevious();
        while (array != null && !(array instanceof JumpInsnNode) && !(array instanceof FrameNode) && array.getOpcode() != ANEWARRAY) {
            array = array.getPrevious();
        }
        int brackets = call.desc.indexOf("[Ljava/lang/Object;)");
        if (array == null || array.getOpcode() != ANEWARRAY || brackets < 0) {
            return false;
        }
        java.util.List<AbstractInsnNode> gone = new java.util.ArrayList<AbstractInsnNode>(java.util.Arrays.asList(real(array, true), array));
        StringBuilder types = new StringBuilder();
        int n = 0;
        AbstractInsnNode at = real(array, false);
        for (; at != call; at = real(at, false), n++) {
            AbstractInsnNode index = real(at, false);
            if (at.getOpcode() != DUP || index.getOpcode() != ICONST_0 + n || n > 5) {
                return false;
            }
            gone.add(at);
            gone.add(index);
            for (at = index; at != call && at.getOpcode() != AASTORE;) {
                at = real(at, false);
            }
            if (at == call) {
                return false;
            }
            gone.add(at);
            AbstractInsnNode box = real(at, true);
            if (box.getOpcode() == INVOKESTATIC && ((MethodInsnNode) box).name.equals("valueOf") && ((MethodInsnNode) box).owner.startsWith("java/lang/")) {
                gone.add(box);
                types.append(((MethodInsnNode) box).desc, 1, 2);
            } else {
                types.append("Ljava/lang/Object;");
            }
        }
        if (gone.get(0).getOpcode() != ICONST_0 + n) {
            return false;
        }
        String desc = call.desc.substring(0, brackets).replaceAll("L[^;]+;", "Ljava/lang/Object;") + types + call.desc.substring(call.desc.indexOf(')'));
        for (String[] t : TYPED) {
            if (t[0].equals(call.name) && t[2].equals(desc)) {
                for (AbstractInsnNode insn : gone) {
                    m.instructions.remove(insn);
                }
                m.instructions.set(call, new MethodInsnNode(INVOKESTATIC, "corvid/feature/OptiFineCalls", t[1], desc, false));
                return true;
            }
        }
        return false;
    }

    /**
     * Each Reflector.callX whose method field (the nearest Reflector field read before it) is one of DIRECT becomes the
     * matching OptiFineCalls method: same arguments, with ReflectorMethod passed as Object.
     */
    /**
     * OptiFine's RenderChunk keeps its Chunk only while it is loaded, so for the sections past what the server sent
     * (the blank chunk) it searched the world's chunk map again on every frame. The blank one now stays too, until the
     * next chunk arrives: ChunkProviderClient.loadChunk counts arrivals, and each RenderChunk notes the count before
     * it looks.
     */
    private static byte[] emptyChunks(String className, byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            String calls = "corvid/feature/OptiFineCalls";
            int changes = 0;
            if (className.endsWith("ChunkProviderClient")) {
                for (Object o : node.methods) {
                    MethodNode m = (MethodNode) o;
                    if (is(m, "func_73158_c", "loadChunk", "(II)Lnet/minecraft/world/chunk/Chunk;")) {
                        for (AbstractInsnNode insn : m.instructions.toArray()) {
                            if (insn.getOpcode() == ARETURN) {
                                m.instructions.insertBefore(insn, new MethodInsnNode(INVOKESTATIC, calls, "chunkArrived", "()V", false));
                                changes++;
                            }
                        }
                    }
                }
            } else {
                MethodNode get = null;
                for (Object o : node.methods) {
                    MethodNode m = (MethodNode) o;
                    if (m.name.equals("getChunk") && m.desc.equals("(Lnet/minecraft/util/BlockPos;)Lnet/minecraft/world/chunk/Chunk;")) {
                        get = m;
                    }
                }
                AbstractInsnNode loaded = null, world = null;
                if (get != null) {
                    for (AbstractInsnNode insn : get.instructions.toArray()) {
                        if (insn.getOpcode() == INVOKEVIRTUAL && ((MethodInsnNode) insn).name.equals("func_177410_o")) {
                            loaded = insn;
                        } else if (insn.getOpcode() == GETFIELD && ((FieldInsnNode) insn).desc.equals("Lnet/minecraft/world/World;")
                                && insn.getPrevious() != null && insn.getPrevious().getOpcode() == ALOAD && world == null) {
                            world = insn.getPrevious();
                        }
                    }
                }
                if (loaded == null || world == null) {
                    System.out.println("[corvid] RenderChunk.getChunk not as expected; blank chunks not kept");
                    return bytes;
                }
                node.fields.add(new org.objectweb.asm.tree.FieldNode(ACC_PUBLIC, "corvidArrivals", "I", null, null));
                InsnList stamp = new InsnList();
                stamp.add(new VarInsnNode(ALOAD, 0));
                stamp.add(new FieldInsnNode(GETSTATIC, calls, "arrivals", "I"));
                stamp.add(new FieldInsnNode(PUTFIELD, node.name, "corvidArrivals", "I"));
                get.instructions.insertBefore(world, stamp);
                InsnList check = new InsnList();
                check.add(new VarInsnNode(ALOAD, 0));
                check.add(new FieldInsnNode(GETFIELD, node.name, "corvidArrivals", "I"));
                check.add(new MethodInsnNode(INVOKESTATIC, calls, "chunkUsable", "(Lnet/minecraft/world/chunk/Chunk;I)Z", false));
                get.instructions.insertBefore(loaded, check);
                get.instructions.remove(loaded);
                changes = 2;
            }
            if (changes == 0) {
                return bytes;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            System.out.println("[corvid] blank chunks kept in " + className + " (" + changes + ")");
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] blank chunks not kept in " + className + ": " + t);
            return bytes;
        }
    }

    private static byte[] directCalls(String className, byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            int changes = 0, typed = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                for (AbstractInsnNode insn : m.instructions.toArray()) {
                    if (insn.getOpcode() == INVOKEVIRTUAL && className.equals("net.optifine.reflect.Reflector") && m.name.equals("newInstance")
                            && ((MethodInsnNode) insn).owner.equals("java/lang/reflect/Constructor") && ((MethodInsnNode) insn).name.equals("newInstance")) {
                        m.instructions.set(insn, new MethodInsnNode(INVOKESTATIC, "corvid/feature/OptiFineCalls", "construct",
                                "(Ljava/lang/reflect/Constructor;[Ljava/lang/Object;)Ljava/lang/Object;", false));
                        changes++;
                        continue;
                    }
                    if (insn.getOpcode() == INVOKESTATIC && ((MethodInsnNode) insn).owner.equals("net/optifine/render/ChunkVisibility")
                            && ((MethodInsnNode) insn).name.equals("getMaxChunkY")
                            && ((MethodInsnNode) insn).desc.equals("(Lnet/minecraft/world/World;Lnet/minecraft/entity/Entity;I)I")) {
                        m.instructions.set(insn, new MethodInsnNode(INVOKESTATIC, "corvid/feature/OptiFineCalls", "maxChunkY",
                                "(Ljava/lang/Object;Ljava/lang/Object;I)I", false));
                        changes++;
                        continue;
                    }
                    if (insn.getOpcode() != INVOKESTATIC || !((MethodInsnNode) insn).owner.equals("net/optifine/reflect/Reflector")) {
                        continue;
                    }
                    MethodInsnNode call = (MethodInsnNode) insn;
                    if (className.equals("net.optifine.util.ChunkUtils")) {
                        if (m.name.equals("hasEntities") && call.name.equals("getFieldValueBoolean")
                                && call.desc.equals("(Ljava/lang/Object;Lnet/optifine/reflect/ReflectorField;Z)Z")) {
                            m.instructions.set(insn, new MethodInsnNode(INVOKESTATIC, "corvid/feature/OptiFineCalls", "chunkHasEntities",
                                    "(Ljava/lang/Object;Ljava/lang/Object;Z)Z", false));
                            changes++;
                        } else if (m.name.equals("getPrecipitationHeight") && call.name.equals("getFieldValue")
                                && call.desc.equals("(Ljava/lang/Object;Lnet/optifine/reflect/ReflectorField;)Ljava/lang/Object;")) {
                            m.instructions.set(insn, new MethodInsnNode(INVOKESTATIC, "corvid/feature/OptiFineCalls", "chunkRainMap",
                                    "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", false));
                            changes++;
                        }
                        continue;
                    }
                    if (m.name.equals("postForgeBusEvent") && call.name.equals("getFieldValue")
                            && call.desc.equals("(Lnet/optifine/reflect/ReflectorField;)Ljava/lang/Object;")
                            && insn.getPrevious() instanceof FieldInsnNode && ((FieldInsnNode) insn.getPrevious()).name.equals("MinecraftForge_EVENT_BUS")) {
                        m.instructions.set(insn, new MethodInsnNode(INVOKESTATIC, "corvid/feature/OptiFineCalls", "eventBus",
                                "(Ljava/lang/Object;)Ljava/lang/Object;", false));
                        changes++;
                        continue;
                    }
                    String field = null;
                    AbstractInsnNode back = insn.getPrevious();
                    for (int i = 0; back != null && i < 40; i++, back = back.getPrevious()) {
                        if (back instanceof MethodInsnNode && ((MethodInsnNode) back).owner.equals("net/optifine/reflect/Reflector")) {
                            break;
                        }
                        if (back.getOpcode() == GETSTATIC && ((FieldInsnNode) back).owner.equals("net/optifine/reflect/Reflector")
                                && ((FieldInsnNode) back).desc.equals("Lnet/optifine/reflect/ReflectorMethod;")) {
                            field = ((FieldInsnNode) back).name;
                            break;
                        }
                    }
                    for (String[] d : DIRECT) {
                        if (d[0].equals(field) && d[2].equals(call.name) && d[3].equals(call.desc)) {
                            String desc = d[3].replace("Lnet/optifine/reflect/ReflectorMethod;", "Ljava/lang/Object;");
                            m.instructions.set(insn, new MethodInsnNode(INVOKESTATIC, "corvid/feature/OptiFineCalls", d[1], desc, false));
                            changes++;
                        }
                    }
                }
                for (AbstractInsnNode insn : m.instructions.toArray()) {
                    if (insn.getOpcode() == INVOKESTATIC && (((MethodInsnNode) insn).owner.equals("corvid/feature/OptiFineCalls")
                            || ((MethodInsnNode) insn).owner.equals("net/optifine/reflect/Reflector")) && typed(m, (MethodInsnNode) insn)) {
                        typed++;
                    }
                }
            }
            if (changes + typed == 0) {
                return bytes;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            System.out.println("[corvid] direct Forge calls in " + className + " (" + changes + ", " + typed + " without an array)");
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] direct Forge calls skipped in " + className + ": " + t);
            return bytes;
        }
    }
    private static final java.util.Set<String> OLD = new java.util.HashSet<String>(java.util.Arrays.asList(
            "net.minecraft.client.renderer.EntityRenderer", "net.minecraft.client.renderer.entity.RenderManager",
            "net.minecraft.client.renderer.InventoryEffectRenderer", "net.minecraftforge.client.GuiIngameForge",
            "net.minecraft.client.renderer.entity.RenderItem", "net.minecraft.client.renderer.entity.RenderSnowball",
            "net.minecraft.client.model.ModelBiped", "net.minecraft.client.entity.AbstractClientPlayer"));

    /** Xaero's mods bind framebuffers through GL30/ARB/EXT directly; their binds go through HudCache.bindTarget too. */
    private static byte[] unheardEvents(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, ClassReader.EXPAND_FRAMES);
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (m.name.equals("postForgeBusEvent") && m.desc.equals("(Lnet/optifine/reflect/ReflectorConstructor;[Ljava/lang/Object;)Z")) {
                    InsnList list = new InsnList();
                    LabelNode build = new LabelNode();
                    list.add(new VarInsnNode(ALOAD, 0));
                    list.add(new VarInsnNode(ALOAD, 1));
                    list.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/OptiFineCalls", "answer", "(Ljava/lang/Object;[Ljava/lang/Object;)I", false));
                    list.add(new InsnNode(DUP));
                    list.add(new JumpInsnNode(IFLT, build));
                    list.add(new InsnNode(IRETURN));
                    list.add(build);
                    list.add(new FrameNode(F_NEW, 2, new Object[] {"net/optifine/reflect/ReflectorConstructor", "[Ljava/lang/Object;"}, 1, new Object[] {INTEGER}));
                    list.add(new InsnNode(POP));
                    m.instructions.insert(list);
                    ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                    node.accept(writer);
                    System.out.println("[corvid] OptiFine skips Forge events nobody listens to");
                    return writer.toByteArray();
                }
            }
            System.out.println("[corvid] no postForgeBusEvent in OptiFine's Reflector: its events are all built");
            return bytes;
        } catch (Throwable t) {
            System.out.println("[corvid] OptiFine's Reflector events left as they were: " + t);
            return bytes;
        }
    }

    private static byte[] chunkQueue(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            int changes = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (!m.name.equals("func_174970_a")) {
                    continue;
                }
                for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                    if (insn.getOpcode() != INVOKEINTERFACE || !((MethodInsnNode) insn).name.equals("addAll")
                            || insn.getNext().getOpcode() != POP) {
                        continue;
                    }
                    AbstractInsnNode old = insn.getPrevious(), field = old.getPrevious(), self = field.getPrevious();
                    if (old.getOpcode() != ALOAD || field.getOpcode() != GETFIELD || !((FieldInsnNode) field).name.equals("field_175009_l")
                            || self.getOpcode() != ALOAD || ((VarInsnNode) self).var != 0) {
                        continue;
                    }
                    m.instructions.insertBefore(self, new VarInsnNode(ALOAD, 0));
                    m.instructions.remove(insn.getNext());
                    MethodInsnNode call = new MethodInsnNode(INVOKESTATIC, "corvid/feature/ChunkQueue", "merge",
                            "(Ljava/util/Set;Ljava/util/Set;)Ljava/util/Set;", false);
                    m.instructions.set(insn, call);
                    m.instructions.insert(call, new FieldInsnNode(PUTFIELD, node.name, "field_175009_l", "Ljava/util/Set;"));
                    changes++;
                    break;
                }
                changes += searchWhenBuilt(node, m);
                changes += chunkSearch(node, m);
                changes += waiting(node, m);
            }
            if (changes == 0) {
                System.out.println("[corvid] RenderGlobal not as expected; the chunk update queue is copied every frame");
                return bytes;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            System.out.println("[corvid] chunk update queue kept between frames");
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] RenderGlobal chunk queue left as it was: " + t);
            return bytes;
        }
    }

    private static AbstractInsnNode real(AbstractInsnNode insn, boolean back) {
        do {
            insn = back ? insn.getPrevious() : insn.getNext();
        } while (insn != null && insn.getOpcode() < 0);
        return insn;
    }

    /**
     * setupTerrain with OptiFine: corvid.feature.ChunkSearch is called where OptiFine's loop over the queue of sections
     * starts, with the locals that loop uses (read off its own calls), so when it finds the sections the loop runs zero
     * times. Without OptiFine, or anything unexpected, nothing is changed.
     */
    private static int chunkSearch(ClassNode node, MethodNode m) {
        MethodInsnNode offset = null, notOpposite = null, fogOn = null, frustum = null;
        for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (!(insn instanceof MethodInsnNode)) {
                continue;
            }
            MethodInsnNode call = (MethodInsnNode) insn;
            if (call.name.equals("getRenderChunkOffset") && offset == null) {
                offset = call;
            } else if (call.name.equals("getFacingsNotOpposite") && call.owner.equals("net/optifine/render/ChunkVisibility")) {
                notOpposite = call;
            } else if (call.name.equals("isFogOn") && call.owner.equals("Config") && call.desc.equals("()Z")) {
                fogOn = call;
            } else if (call.name.equals("isBoundingBoxInFrustum") && offset != null && frustum == null) {
                frustum = call;
            }
        }
        if (offset == null || notOpposite == null || fogOn == null || frustum == null
                || !offset.desc.equals("(Lnet/minecraft/util/BlockPos;Lnet/minecraft/client/renderer/chunk/RenderChunk;Lnet/minecraft/util/EnumFacing;ZI)Lnet/minecraft/client/renderer/chunk/RenderChunk;")) {
            System.out.println("[corvid] no OptiFine section search in RenderGlobal; left as it is");
            return 0;
        }
        AbstractInsnNode maxY = real(offset, true), fog = real(maxY, true), facing = real(fog, true), base = real(facing, true),
                player = real(base, true);
        AbstractInsnNode store = real(fogOn, false);
        AbstractInsnNode infoField = real(notOpposite, true), info = real(infoField, true), jump = real(info, true), flag = real(jump, true);
        AbstractInsnNode frame = real(frustum, true), camera = real(frame, true);
        if (camera != null && camera.getOpcode() == CHECKCAST) {
            camera = real(camera, true);
        }
        AbstractInsnNode queue = real(store, false);
        if (maxY.getOpcode() != ILOAD || fog.getOpcode() != ILOAD || player.getOpcode() != ALOAD || store.getOpcode() != ISTORE
                || ((VarInsnNode) store).var != ((VarInsnNode) fog).var || infoField.getOpcode() != GETFIELD || jump.getOpcode() != IFEQ
                || flag.getOpcode() != ILOAD || frame.getOpcode() != ILOAD || camera == null || camera.getOpcode() != ALOAD
                || queue == null || queue.getOpcode() != ALOAD || real(queue, false).getOpcode() != INVOKEINTERFACE
                || !((MethodInsnNode) real(queue, false)).name.equals("isEmpty")) {
            System.out.println("[corvid] OptiFine's section search not as expected; left as it is");
            return 0;
        }
        String[][] fields = {{"field_72755_R", "Ljava/util/List;"}, {"renderInfosEntities", "Ljava/util/List;"},
                {"renderInfosTileEntities", "Ljava/util/List;"}, {"field_175008_n", "Lnet/minecraft/client/renderer/ViewFrustum;"},
                {"renderDistanceSq", "I"}};
        InsnList list = new InsnList();
        for (String[] f : fields) {
            boolean found = false;
            for (Object o : node.fields) {
                org.objectweb.asm.tree.FieldNode fn = (org.objectweb.asm.tree.FieldNode) o;
                found |= fn.name.equals(f[0]) && fn.desc.equals(f[1]) && (fn.access & ACC_STATIC) == 0;
            }
            if (!found) {
                System.out.println("[corvid] RenderGlobal has no " + f[0] + "; section search left to OptiFine");
                return 0;
            }
            list.add(new VarInsnNode(ALOAD, 0));
            list.add(new FieldInsnNode(GETFIELD, node.name, f[0], f[1]));
        }
        list.add(new VarInsnNode(ALOAD, ((VarInsnNode) queue).var));
        list.add(new VarInsnNode(ALOAD, ((VarInsnNode) player).var));
        list.add(new VarInsnNode(ALOAD, ((VarInsnNode) camera).var));
        list.add(new VarInsnNode(ILOAD, ((VarInsnNode) frame).var));
        list.add(new VarInsnNode(ILOAD, ((VarInsnNode) flag).var));
        list.add(new VarInsnNode(ILOAD, ((VarInsnNode) fog).var));
        list.add(new VarInsnNode(ILOAD, ((VarInsnNode) maxY).var));
        list.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/ChunkSearch", "search",
                "(Ljava/util/List;Ljava/util/List;Ljava/util/List;Lnet/minecraft/client/renderer/ViewFrustum;ILjava/util/Deque;"
                + "Lnet/minecraft/util/BlockPos;Lnet/minecraft/client/renderer/culling/ICamera;IZZI)V", false));
        m.instructions.insert(store, list);
        System.out.println("[corvid] sections found once per camera section, kept by view each frame");
        return 1;
    }

    /**
     * setupTerrain's last loop, over the frame's sections for those waiting for a rebuild, with the ones waiting from
     * before in a local: the list becomes ChunkSearch.waiting(renderInfos, before).
     */
    private static int waiting(ClassNode node, MethodNode m) {
        VarInsnNode before = null;
        FieldInsnNode infos = null;
        for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() == GETFIELD && ((FieldInsnNode) insn).name.equals("field_175009_l") && insn.getNext().getOpcode() == ASTORE) {
                before = (VarInsnNode) insn.getNext();
                infos = null;
            } else if (before != null && infos == null && insn.getOpcode() == GETFIELD && ((FieldInsnNode) insn).name.equals("field_72755_R")
                    && insn.getNext() instanceof MethodInsnNode && ((MethodInsnNode) insn.getNext()).name.equals("iterator")) {
                infos = (FieldInsnNode) insn;
            }
        }
        if (infos == null) {
            System.out.println("[corvid] setupTerrain's rebuild loop not as expected; it goes over every section");
            return 0;
        }
        InsnList call = new InsnList();
        call.add(new VarInsnNode(ALOAD, before.var));
        call.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/ChunkSearch", "waiting", "(Ljava/util/List;Ljava/util/Set;)Ljava/util/List;", false));
        m.instructions.insert(infos, call);
        System.out.println("[corvid] only sections marked for a rebuild looked at for one");
        return 1;
    }

    /**
     * GuiGameOver.confirmClicked: a second click on "Title screen" in the same tick arrives after the first one left the
     * world, and Minecraft crashed on the world that is gone.
     */
    private static byte[] titleTwice(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, ClassReader.EXPAND_FRAMES);
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (!m.name.equals("func_73878_a") || !m.desc.equals("(ZI)V")) {
                    continue;
                }
                LabelNode go = new LabelNode();
                InsnList list = new InsnList();
                list.add(new VarInsnNode(ALOAD, 0));
                list.add(new FieldInsnNode(GETFIELD, node.name, "field_146297_k", "Lnet/minecraft/client/Minecraft;"));
                list.add(new FieldInsnNode(GETFIELD, "net/minecraft/client/Minecraft", "field_71441_e", "Lnet/minecraft/client/multiplayer/WorldClient;"));
                list.add(new JumpInsnNode(IFNONNULL, go));
                list.add(new InsnNode(RETURN));
                list.add(go);
                list.add(new FrameNode(F_NEW, 3, new Object[] {node.name, INTEGER, INTEGER}, 0, new Object[0]));
                m.instructions.insert(list);
                ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                node.accept(writer);
                return writer.toByteArray();
            }
            System.out.println("[corvid] GuiGameOver.confirmClicked not found");
        } catch (Throwable t) {
            System.out.println("[corvid] GuiGameOver left as it was: " + t);
        }
        return bytes;
    }

    /** VertexBuffer.<init>: the buffer's id comes from SectionBuffers. */
    private static byte[] bufferId(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            boolean region = false;
            int ids = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                region |= m.name.equals("setVboRegion");
                if (m.name.equals("<init>")) {
                    ids += redirect(m, INVOKESTATIC, "net/minecraft/client/renderer/OpenGlHelper", "func_176073_e", "glGenBuffers", "corvid/feature/SectionBuffers", "id", "()I");
                }
            }
            if (!region || ids != 1) {
                System.out.println("[corvid] VertexBuffer not as expected; each section makes its own buffers first");
                return bytes;
            }
            node.fields.add(new org.objectweb.asm.tree.FieldNode(ACC_PUBLIC, "corvidFaces", "Ljava/lang/Object;", null, null));
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] VertexBuffer left as it was: " + t);
            return bytes;
        }
    }

    /** RenderGlobal.renderEntities with OptiFine: `pass` is the first int stored, both lists go through SecondPass.sections. */
    private static void secondPassLists(MethodNode m) {
        int pass = -1, lists = 0, asks = 0;
        for (AbstractInsnNode insn : m.instructions.toArray()) {
            if (pass < 0 && insn.getOpcode() == ISTORE) {
                pass = ((VarInsnNode) insn).var;
            } else if (insn.getOpcode() == GETFIELD && (((FieldInsnNode) insn).name.equals("renderInfosEntities")
                    || ((FieldInsnNode) insn).name.equals("renderInfosTileEntities")) && pass >= 0) {
                InsnList list = new InsnList();
                list.add(new VarInsnNode(ILOAD, pass));
                list.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/SecondPass", "sections", "(Ljava/util/List;I)Ljava/util/List;", false));
                m.instructions.insert(insn, list);
                lists++;
            } else if (insn.getOpcode() == GETSTATIC && ((FieldInsnNode) insn).name.equals("ForgeEntity_shouldRenderInPass")
                    && insn.getNext() instanceof MethodInsnNode && ((MethodInsnNode) insn.getNext()).name.equals("exists")) {
                m.instructions.insert(insn.getNext(), new MethodInsnNode(INVOKESTATIC, "corvid/feature/SecondPass", "asks", "(Z)Z", false));
                asks++;
            }
        }
        System.out.println("[corvid] second entity pass: " + lists + " of 2 lists, " + asks + " of 1 question");
    }

    /** An entity or tile entity of a mod that answers shouldRenderInPass itself: SecondPass leaves Forge's second pass alone. */
    private static void secondPass(String name, byte[] bytes) {
        if (name.equals("net.minecraft.entity.Entity") || name.equals("net.minecraft.tileentity.TileEntity")) {
            return;
        }
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, ClassReader.SKIP_CODE);
            for (Object o : node.methods) {
                if (((MethodNode) o).name.equals("shouldRenderInPass")) {
                    System.setProperty("corvid.secondPass", name);
                }
            }
        } catch (RuntimeException e) {
            System.setProperty("corvid.secondPass", name); // cannot be read: assume it draws there
        }
    }

    /** FaceOrder.to(two of the method's arguments) after its one call of `after`, or before its one return. */
    private static byte[] faceOrder(byte[] bytes, String method, int opcode, String after, String to, String hooked, int a, int b, String desc) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            AbstractInsnNode at = null;
            MethodNode in = null;
            int found = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (!m.name.equals(method)) {
                    continue;
                }
                for (AbstractInsnNode insn : m.instructions.toArray()) {
                    if (insn.getOpcode() == opcode && (after == null ? desc.equals(m.desc) : ((MethodInsnNode) insn).name.equals(after))) {
                        at = insn;
                        in = m;
                        found++;
                    }
                }
            }
            if (found == 1) {
                InsnList call = new InsnList();
                call.add(new VarInsnNode(ALOAD, a));
                call.add(new VarInsnNode(ALOAD, b));
                call.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/FaceOrder", to, desc, false));
                if (after == null) {
                    in.instructions.insertBefore(at, call);
                } else {
                    in.instructions.insert(at, call);
                }
                ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                node.accept(writer);
                bytes = writer.toByteArray();
                System.setProperty(hooked, "true");
            } else {
                System.out.println("[corvid] " + node.name + "." + method + " not as expected; every side of the terrain drawn");
            }
        } catch (Throwable t) {
            System.out.println("[corvid] every side of the terrain drawn: " + t);
        }
        return bytes;
    }

    /** RenderChunk.initModelviewMatrix: only the first section asks OpenGL. */
    private static byte[] sectionMatrix(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, ClassReader.EXPAND_FRAMES);
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (!m.name.equals("func_178567_n") || !m.desc.equals("()V")) {
                    continue;
                }
                FieldInsnNode buffer = null;
                java.util.List<AbstractInsnNode> returns = new java.util.ArrayList<AbstractInsnNode>();
                int calls = 0;
                for (AbstractInsnNode insn : m.instructions.toArray()) {
                    if (insn.getOpcode() == GETFIELD) {
                        buffer = (FieldInsnNode) insn;
                    } else if (insn.getOpcode() == RETURN) {
                        returns.add(insn);
                    } else if (insn instanceof MethodInsnNode) {
                        calls++;
                    }
                }
                // Pushed, identity, moved, scaled, moved back, read, popped: anything else is not the constant matrix.
                if (calls != 7 || returns.size() != 1 || buffer == null || !buffer.desc.equals("Ljava/nio/FloatBuffer;")) {
                    break;
                }
                LabelNode go = new LabelNode();
                InsnList list = new InsnList();
                list.add(new VarInsnNode(ALOAD, 0));
                list.add(new FieldInsnNode(GETFIELD, buffer.owner, buffer.name, buffer.desc));
                list.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/SectionBuffers", "matrix", "(Ljava/nio/FloatBuffer;)Z", false));
                list.add(new JumpInsnNode(IFEQ, go));
                list.add(new InsnNode(RETURN));
                list.add(go);
                list.add(new FrameNode(F_NEW, 1, new Object[] {node.name}, 0, new Object[0]));
                InsnList keep = new InsnList();
                keep.add(new VarInsnNode(ALOAD, 0));
                keep.add(new FieldInsnNode(GETFIELD, buffer.owner, buffer.name, buffer.desc));
                keep.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/SectionBuffers", "keep", "(Ljava/nio/FloatBuffer;)V", false));
                m.instructions.insertBefore(returns.get(0), keep);
                m.instructions.insert(list);
                ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                node.accept(writer);
                System.out.println("[corvid] sections share one matrix");
                return writer.toByteArray();
            }
            System.out.println("[corvid] RenderChunk.initModelviewMatrix not as expected; each section asks OpenGL");
        } catch (Throwable t) {
            System.out.println("[corvid] RenderChunk's matrix left as it was: " + t);
        }
        return bytes;
    }

    /**
     * ViewFrustum.createRenderChunks with OptiFine: around the one call that makes a section, SectionBuffers.making. The
     * answer to "are regions on" is the one it asks for right after, to move the section into its region's buffers.
     */
    private static byte[] sectionBuffers(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                MethodInsnNode make = null, vbo = null, regions = null, move = null;
                int makes = 0;
                for (AbstractInsnNode insn : m.instructions.toArray()) {
                    if (!(insn instanceof MethodInsnNode)) {
                        continue;
                    }
                    MethodInsnNode call = (MethodInsnNode) insn;
                    if (call.owner.equals("net/minecraft/client/renderer/chunk/IRenderChunkFactory")) {
                        make = call;
                        makes++;
                    } else if (call.owner.equals("Config") && call.name.equals("isVbo")) {
                        vbo = call;
                    } else if (call.owner.equals("Config") && call.name.equals("isRenderRegions")) {
                        regions = call;
                    } else if (call.name.equals("updateVboRegion")) {
                        move = call;
                    }
                }
                if (makes != 1 || vbo == null || regions == null || move == null) {
                    continue;
                }
                InsnList before = new InsnList();
                before.add(new MethodInsnNode(INVOKESTATIC, vbo.owner, vbo.name, vbo.desc, false));
                before.add(new MethodInsnNode(INVOKESTATIC, regions.owner, regions.name, regions.desc, false));
                before.add(new InsnNode(IAND));
                before.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/SectionBuffers", "making", "(Z)V", false));
                m.instructions.insertBefore(make, before);
                InsnList after = new InsnList();
                after.add(new InsnNode(ICONST_0));
                after.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/SectionBuffers", "making", "(Z)V", false));
                m.instructions.insert(make, after);
                ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                node.accept(writer);
                System.out.println("[corvid] sections start without buffers of their own");
                return writer.toByteArray();
            }
            System.out.println("[corvid] ViewFrustum not as expected; each section makes its own buffers first");
        } catch (Throwable t) {
            System.out.println("[corvid] ViewFrustum's buffers left as they were: " + t);
        }
        return bytes;
    }

    /** VboRange.setPosition and setSize tell ChunkSearch that a section's place in its buffer changed. */
    private static byte[] ranges(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            int writes = 0, told = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                for (AbstractInsnNode insn : m.instructions.toArray()) {
                    if (insn.getOpcode() == PUTFIELD && ((FieldInsnNode) insn).desc.equals("I") && !m.name.equals("<init>")) {
                        writes++;
                        if (m.name.equals("setPosition") || m.name.equals("setSize")) {
                            InsnList tell = new InsnList();
                            tell.add(new VarInsnNode(ALOAD, 0));
                            tell.add(new FieldInsnNode(GETFIELD, node.name, "corvidRow", "I"));
                            tell.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/ChunkSearch", "ranged", "(I)V", false));
                            m.instructions.insert(insn, tell);
                            told++;
                        }
                    }
                }
            }
            if (writes != 2 || told != 2) {
                System.out.println("[corvid] VboRange not as expected; terrain drawn by OptiFine's list");
                return bytes;
            }
            node.fields.add(new org.objectweb.asm.tree.FieldNode(ACC_PUBLIC, "corvidRow", "I", null, null));
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            byte[] done = writer.toByteArray();
            System.setProperty("corvid.rangesHooked", "true");
            return done;
        } catch (Throwable t) {
            System.out.println("[corvid] VboRange left as it was: " + t);
            return bytes;
        }
    }

    /** ClippingHelper.isBoxInFrustum by InView.box. Only OptiFine's, known by its `disabled`: the game's own sums are in doubles. */
    private static byte[] boxInView(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        boolean optifine = false;
        for (Object o : node.fields) {
            optifine |= ((org.objectweb.asm.tree.FieldNode) o).name.equals("disabled");
        }
        if (!optifine) {
            return bytes;
        }
        for (Object o : node.methods) {
            MethodNode m = (MethodNode) o;
            if (m.name.equals("func_78553_b") && m.desc.equals("(DDDDDD)Z")) {
                m.instructions.clear();
                m.tryCatchBlocks.clear();
                m.localVariables = null;
                m.visitVarInsn(ALOAD, 0);
                m.visitFieldInsn(GETFIELD, node.name, "field_78557_a", "[[F");
                m.visitVarInsn(ALOAD, 0);
                m.visitFieldInsn(GETFIELD, node.name, "disabled", "Z");
                for (int i = 1; i <= 11; i += 2) {
                    m.visitVarInsn(DLOAD, i);
                }
                m.visitMethodInsn(INVOKESTATIC, "corvid/feature/InView", "box", "([[FZDDDDDD)Z", false);
                m.visitInsn(IRETURN);
            }
        }
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    private static final String FORMAT = "net/minecraft/client/renderer/vertex/VertexFormat", FORMAT_ELEMENT = FORMAT + "Element",
            ARRAYS = "corvid/feature/FormatArrays";

    /** VertexFormat: getElement and getOffset read corvid.feature.FormatArrays, made on first use and dropped by addElement and clear. */
    private static byte[] formatArrays(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        String field = "corvid$arrays", type = "L" + ARRAYS + ";";
        node.fields.add(new org.objectweb.asm.tree.FieldNode(ACC_PRIVATE | ACC_TRANSIENT | ACC_SYNTHETIC, field, type, null, null));
        for (Object o : node.methods) {
            MethodNode m = (MethodNode) o;
            boolean element = m.name.equals("func_177348_c");
            if (element || m.name.equals("func_181720_d")) {
                m.instructions.clear();
                m.tryCatchBlocks.clear();
                m.localVariables = null;
                m.visitVarInsn(ALOAD, 0);
                m.visitMethodInsn(INVOKEVIRTUAL, FORMAT, field, "()" + type, false);
                m.visitFieldInsn(GETFIELD, ARRAYS, element ? "elements" : "offsets", element ? "[L" + FORMAT_ELEMENT + ";" : "[I");
                m.visitVarInsn(ILOAD, 1);
                m.visitInsn(element ? AALOAD : IALOAD);
                m.visitInsn(element ? ARETURN : IRETURN);
            } else if (m.name.equals("func_181721_a") || m.name.equals("func_177339_a")) {
                for (AbstractInsnNode insn : m.instructions.toArray()) {
                    if (insn.getOpcode() == ARETURN || insn.getOpcode() == RETURN) {
                        InsnList drop = new InsnList();
                        drop.add(new VarInsnNode(ALOAD, 0));
                        drop.add(new InsnNode(ACONST_NULL));
                        drop.add(new FieldInsnNode(PUTFIELD, FORMAT, field, type));
                        m.instructions.insertBefore(insn, drop);
                    }
                }
            }
        }
        MethodNode get = new MethodNode(ACC_PUBLIC | ACC_SYNTHETIC, field, "()" + type, null, null);
        org.objectweb.asm.Label made = new org.objectweb.asm.Label();
        get.visitVarInsn(ALOAD, 0);
        get.visitFieldInsn(GETFIELD, FORMAT, field, type);
        get.visitVarInsn(ASTORE, 1);
        get.visitVarInsn(ALOAD, 1);
        get.visitJumpInsn(IFNONNULL, made);
        get.visitVarInsn(ALOAD, 0);
        get.visitFieldInsn(GETFIELD, FORMAT, "field_177355_b", "Ljava/util/List;");
        get.visitVarInsn(ALOAD, 0);
        get.visitFieldInsn(GETFIELD, FORMAT, "field_177356_c", "Ljava/util/List;");
        get.visitMethodInsn(INVOKESTATIC, ARRAYS, "of", "(Ljava/util/List;Ljava/util/List;)" + type, false);
        get.visitVarInsn(ASTORE, 1);
        get.visitVarInsn(ALOAD, 0);
        get.visitVarInsn(ALOAD, 1);
        get.visitFieldInsn(PUTFIELD, FORMAT, field, type);
        get.visitLabel(made);
        get.visitFrame(F_APPEND, 1, new Object[] {ARRAYS}, 0, null);
        get.visitVarInsn(ALOAD, 1);
        get.visitInsn(ARETURN);
        node.methods.add(get);
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    /** WorldRenderer.nextVertexFormatIndex: the place and the element after this one from FormatArrays, padding already skipped. */
    private static byte[] nextElement(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        String element = "L" + FORMAT_ELEMENT + ";", format = "L" + FORMAT + ";";
        for (Object o : node.methods) {
            MethodNode m = (MethodNode) o;
            if (!m.name.equals("func_181667_k") || !m.desc.equals("()V")) {
                continue;
            }
            m.instructions.clear();
            m.tryCatchBlocks.clear();
            m.localVariables = null;
            m.visitVarInsn(ALOAD, 0);
            m.visitFieldInsn(GETFIELD, node.name, "field_179011_q", format);
            m.visitMethodInsn(INVOKEVIRTUAL, FORMAT, "corvid$arrays", "()L" + ARRAYS + ";", false);
            m.visitVarInsn(ASTORE, 1);
            m.visitVarInsn(ALOAD, 1);
            m.visitFieldInsn(GETFIELD, ARRAYS, "next", "[I");
            m.visitVarInsn(ALOAD, 0);
            m.visitFieldInsn(GETFIELD, node.name, "field_181678_g", "I");
            m.visitInsn(IALOAD);
            m.visitVarInsn(ISTORE, 2);
            m.visitVarInsn(ALOAD, 0);
            m.visitVarInsn(ILOAD, 2);
            m.visitFieldInsn(PUTFIELD, node.name, "field_181678_g", "I");
            m.visitVarInsn(ALOAD, 0);
            m.visitVarInsn(ALOAD, 1);
            m.visitFieldInsn(GETFIELD, ARRAYS, "elements", "[" + element);
            m.visitVarInsn(ILOAD, 2);
            m.visitInsn(AALOAD);
            m.visitFieldInsn(PUTFIELD, node.name, "field_181677_f", element);
            m.visitInsn(RETURN);
        }
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    /** corvid.feature.Kept: two fields, last so mods that count the class's fields find theirs, and a getter and setter for each. */
    private static byte[] kept(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            String object = "Ljava/lang/Object;";
            for (String name : new String[] {"corvid$state", "corvid$box"}) {
                node.fields.add(new org.objectweb.asm.tree.FieldNode(ACC_PRIVATE | ACC_TRANSIENT | ACC_SYNTHETIC, name, object, null, null));
                MethodNode get = new MethodNode(ACC_PUBLIC | ACC_SYNTHETIC, name, "()" + object, null, null);
                get.visitVarInsn(ALOAD, 0);
                get.visitFieldInsn(GETFIELD, node.name, name, object);
                get.visitInsn(ARETURN);
                node.methods.add(get);
                MethodNode set = new MethodNode(ACC_PUBLIC | ACC_SYNTHETIC, name, "(" + object + ")V", null, null);
                set.visitVarInsn(ALOAD, 0);
                set.visitVarInsn(ALOAD, 1);
                set.visitFieldInsn(PUTFIELD, node.name, name, object);
                set.visitInsn(RETURN);
                node.methods.add(set);
            }
            node.interfaces.add("corvid/feature/Kept");
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            return writer.toByteArray();
        } catch (RuntimeException e) {
            System.out.println("[corvid] nothing kept in entities: " + e);
            return bytes;
        }
    }

    /** VboRegion keeps a vertex array (RegionArrays): finishDraw binds it, and it is told whenever the region's buffer is another. */
    private static byte[] regionArrays(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            String arrays = "corvid/feature/RegionArrays", field = "corvid$array";
            int moves = 0, binds = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (m.name.equals("finishDraw") && m.desc.equals("(Lnet/minecraft/client/renderer/VboRenderList;)V")) {
                    AbstractInsnNode buffer = null, pointers = null;
                    for (AbstractInsnNode insn : m.instructions.toArray()) {
                        if (insn.getOpcode() == INVOKEVIRTUAL && ((MethodInsnNode) insn).name.equals("bindBuffer")) {
                            buffer = insn;
                        } else if (insn.getOpcode() == INVOKEVIRTUAL && ((MethodInsnNode) insn).owner.equals("net/minecraft/client/renderer/VboRenderList")) {
                            pointers = pointers == null ? insn : null;
                        }
                    }
                    if (buffer == null || pointers == null || real(real(buffer, true), true) != null) {
                        break;
                    }
                    LabelNode after = new LabelNode();
                    InsnList bind = new InsnList();
                    bind.add(new VarInsnNode(ALOAD, 0));
                    bind.add(new VarInsnNode(ALOAD, 0));
                    bind.add(new FieldInsnNode(GETFIELD, node.name, field, "I"));
                    bind.add(new MethodInsnNode(INVOKESTATIC, arrays, "bind", "(I)I", false));
                    bind.add(new FieldInsnNode(PUTFIELD, node.name, field, "I"));
                    bind.add(new MethodInsnNode(INVOKESTATIC, arrays, "ready", "()Z", false));
                    bind.add(new JumpInsnNode(IFNE, after));
                    m.instructions.insert(bind);
                    InsnList end = new InsnList();
                    end.add(after);
                    end.add(new FrameNode(F_SAME, 0, null, 0, null));
                    m.instructions.insert(pointers, end);
                    binds++;
                } else if (!m.name.equals("<init>")) {
                    for (AbstractInsnNode insn : m.instructions.toArray()) {
                        if (insn.getOpcode() == PUTFIELD && ((FieldInsnNode) insn).name.equals("glBufferId")) {
                            InsnList told = new InsnList();
                            told.add(new VarInsnNode(ALOAD, 0));
                            told.add(new VarInsnNode(ALOAD, 0));
                            told.add(new FieldInsnNode(GETFIELD, node.name, field, "I"));
                            told.add(new MethodInsnNode(INVOKESTATIC, arrays, m.name.equals("deleteGlBuffers") ? "deleted" : "moved", "(I)I", false));
                            told.add(new FieldInsnNode(PUTFIELD, node.name, field, "I"));
                            m.instructions.insert(insn, told);
                            moves++;
                        }
                    }
                }
            }
            if (binds != 1 || moves != 2) {
                System.out.println("[corvid] VboRegion not as expected (" + binds + ", " + moves + "); its layout is set for every draw");
                return bytes;
            }
            node.fields.add(new org.objectweb.asm.tree.FieldNode(ACC_PUBLIC, field, "I", null, null));
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            byte[] done = writer.toByteArray();
            System.out.println("[corvid] terrain buffers keep their layout");
            return done;
        } catch (Throwable t) {
            System.out.println("[corvid] VboRegion left as it was: " + t);
            return bytes;
        }
    }

    /** VboRenderList.renderChunkLayer with OptiFine's render regions: ChunkSearch.drawLayer first, and the loop only when it says no. */
    private static byte[] drawLayer(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (!m.name.equals("func_178001_a") || !m.desc.equals("(Lnet/minecraft/util/EnumWorldBlockLayer;)V")) {
                    continue;
                }
                AbstractInsnNode regions = null, unbind = null;
                for (AbstractInsnNode insn : m.instructions.toArray()) {
                    if (insn.getOpcode() == INVOKESTATIC && ((MethodInsnNode) insn).name.equals("isRenderRegions")) {
                        regions = real(insn, false);
                    } else if (insn.getOpcode() == GETSTATIC && ((FieldInsnNode) insn).owner.equals("net/minecraft/client/renderer/OpenGlHelper")) {
                        unbind = insn;
                    }
                }
                if (regions == null || regions.getOpcode() != IFEQ || unbind == null) {
                    break;
                }
                AbstractInsnNode end = unbind;
                while (end != null && !(end instanceof LabelNode)) {
                    end = end.getPrevious();
                }
                InsnList call = new InsnList();
                call.add(new VarInsnNode(ALOAD, 0));
                call.add(new VarInsnNode(ALOAD, 1));
                call.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/ChunkSearch", "drawLayer",
                        "(Lnet/minecraft/client/renderer/VboRenderList;Lnet/minecraft/util/EnumWorldBlockLayer;)Z", false));
                call.add(new JumpInsnNode(IFNE, (LabelNode) end));
                m.instructions.insert(regions, call);
                ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                node.accept(writer);
                byte[] done = writer.toByteArray();
                System.setProperty("corvid.layerHooked", "true");
                System.out.println("[corvid] terrain draws from kept buffer ranges");
                return done;
            }
            System.out.println("[corvid] VboRenderList not as expected; terrain drawn by OptiFine's list");
        } catch (Throwable t) {
            System.out.println("[corvid] VboRenderList left as it was: " + t);
        }
        return bytes;
    }

    /** CustomSkyLayer.render: from its first renderSide to its last, the matrix turns included, becomes SkyBox.draw(tessellator). */
    private static byte[] skyBox(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                java.util.List<AbstractInsnNode> sides = new java.util.ArrayList<AbstractInsnNode>();
                StringBuilder order = new StringBuilder();
                for (AbstractInsnNode insn : m.instructions.toArray()) {
                    if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).name.equals("renderSide")) {
                        sides.add(insn);
                        order.append(real(insn, true).getOpcode() - ICONST_0);
                    }
                }
                if (!m.name.equals("render") || !order.toString().equals("410523")) {
                    continue;
                }
                AbstractInsnNode tessellator = real(real(sides.get(0), true), true), self = real(tessellator, true), last = sides.get(5);
                if (tessellator.getOpcode() != ALOAD || self.getOpcode() != ALOAD) {
                    break;
                }
                InsnList call = new InsnList();
                call.add(new VarInsnNode(ALOAD, ((VarInsnNode) tessellator).var));
                call.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/SkyBox", "draw", "(Lnet/minecraft/client/renderer/Tessellator;)V", false));
                m.instructions.insertBefore(self, call);
                for (AbstractInsnNode insn = self, next; ; insn = next) {
                    next = insn.getNext();
                    if (insn.getOpcode() >= 0) {
                        m.instructions.remove(insn);
                    }
                    if (insn == last) {
                        break;
                    }
                }
                ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                node.accept(writer);
                System.out.println("[corvid] custom sky drawn in one go");
                return writer.toByteArray();
            }
            System.out.println("[corvid] CustomSkyLayer not as expected; left as it was");
        } catch (Throwable t) {
            System.out.println("[corvid] CustomSkyLayer left as it was: " + t);
        }
        return bytes;
    }

    /**
     * setupTerrain: the search is due when a chunk was built (ChunkQueue.settled) instead of whenever chunks wait, and
     * the loop over the seen chunks no longer marks it due for each one waiting (ChunkQueue.unhooked).
     */
    private static int searchWhenBuilt(ClassNode node, MethodNode m) {
        AbstractInsnNode empty = null, due = null;
        for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (empty == null && insn.getOpcode() == INVOKEINTERFACE && ((MethodInsnNode) insn).name.equals("isEmpty")
                    && insn.getPrevious().getOpcode() == GETFIELD && ((FieldInsnNode) insn.getPrevious()).name.equals("field_175009_l")) {
                empty = insn;
            }
            if (insn.getOpcode() == PUTFIELD && ((FieldInsnNode) insn).name.equals("field_147595_R")
                    && insn.getPrevious().getOpcode() == ICONST_1 && insn.getPrevious().getPrevious().getOpcode() == ALOAD) {
                due = insn;
            }
        }
        if (empty == null || due == null) {
            System.out.println("[corvid] setupTerrain not as expected; the chunk search runs while chunks wait");
            return 0;
        }
        m.instructions.set(empty, new MethodInsnNode(INVOKESTATIC, "corvid/feature/ChunkQueue", "settled", "(Ljava/util/Set;)Z", false));
        InsnList keep = new InsnList();
        keep.add(new VarInsnNode(ALOAD, 0));
        keep.add(new FieldInsnNode(GETFIELD, node.name, "field_147595_R", "Z"));
        keep.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/ChunkQueue", "unhooked", "()Z", false));
        keep.add(new InsnNode(IOR));
        AbstractInsnNode one = due.getPrevious();
        m.instructions.insertBefore(one, keep);
        m.instructions.remove(one);
        System.out.println("[corvid] chunk search runs when chunks are built");
        return 1;
    }

    /** ChunkRenderDispatcher.runChunkUploads starts with `finish = ChunkQueue.uploadDeadline(finish);`. */
    /**
     * WorldVertexBufferUploader.draw: OpenGL's colour is undefined after a draw with vertex colours, and NVIDIA leaves
     * the last vertex's (an enchantment glint's purple) while GlStateManager still remembers the colour before, so
     * hearts and the XP bar, which draw without setting one, came out purple. corvid.GlCache gives OpenGL the
     * remembered colour back after each such draw.
     */
    /** Shiny Pots: corvid.feature.ShinyPots.after(stack, x, y) before each return of RenderItem.renderItemAndEffectIntoGUI. */
    private static byte[] shinyPots(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            int changed = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (!is(m, "func_180450_b", "renderItemAndEffectIntoGUI", "(Lnet/minecraft/item/ItemStack;II)V")) {
                    continue;
                }
                for (AbstractInsnNode insn : m.instructions.toArray()) {
                    if (insn.getOpcode() == RETURN) {
                        InsnList call = new InsnList();
                        call.add(new VarInsnNode(ALOAD, 1));
                        call.add(new VarInsnNode(ILOAD, 2));
                        call.add(new VarInsnNode(ILOAD, 3));
                        call.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/ShinyPots", "after", "(Lnet/minecraft/item/ItemStack;II)V", false));
                        m.instructions.insertBefore(insn, call);
                        changed++;
                    }
                }
            }
            if (changed == 0) {
                System.out.println("[corvid] RenderItem.renderItemAndEffectIntoGUI not found; no Shiny Pots");
                return bytes;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            System.out.println("[corvid] Shiny Pots after items drawn in slots (" + changed + ")");
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] RenderItem left as it was for Shiny Pots: " + t);
            return bytes;
        }
    }

    private static byte[] colourAfterDraw(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            int changed = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (!m.name.equals("func_181679_a") || !m.desc.equals("(Lnet/minecraft/client/renderer/WorldRenderer;)V")) {
                    continue;
                }
                for (AbstractInsnNode insn : m.instructions.toArray()) {
                    if (insn.getOpcode() == RETURN) {
                        m.instructions.insertBefore(insn, new MethodInsnNode(INVOKESTATIC, "corvid/GlCache", "afterDraw", "()V", false));
                        changed++;
                    }
                }
                InsnList start = new InsnList();
                start.add(new VarInsnNode(ALOAD, 1));
                start.add(new MethodInsnNode(INVOKESTATIC, "corvid/GlCache", "beforeDraw", "(Lnet/minecraft/client/renderer/WorldRenderer;)V", false));
                m.instructions.insert(start);
            }
            if (changed == 0) {
                System.out.println("[corvid] WorldVertexBufferUploader.draw not found; colour memory kept");
                return bytes;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            System.out.println("[corvid] colour given back to OpenGL after draws with vertex colours (" + changed + ")");
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] WorldVertexBufferUploader colour left as it was: " + t);
            return bytes;
        }
    }

    /**
     * OptiFine's CustomItems: every getCustomItemProperties call goes through a bridge added to the class, which asks
     * corvid.feature.CustomItemCache first; update() (resources reloaded) empties that cache.
     */
    private static byte[] customItems(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            String desc = null;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (m.name.equals("getCustomItemProperties") && m.desc.startsWith("(Lnet/minecraft/item/ItemStack;I)")
                        && (m.access & ACC_STATIC) != 0) {
                    desc = m.desc;
                }
            }
            if (desc == null) {
                System.out.println("[corvid] OptiFine's CustomItems not as expected; custom items looked up every frame");
                return bytes;
            }
            String type = Type.getReturnType(desc).getInternalName(), cache = "corvid/feature/CustomItemCache", bridge = "corvid$properties";
            int changed = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (m.name.equals("update") && m.desc.equals("()V")) {
                    m.instructions.insert(new MethodInsnNode(INVOKESTATIC, cache, "clear", "()V", false));
                }
                if (m.name.equals("getCustomItemProperties")) {
                    continue;
                }
                for (AbstractInsnNode insn : m.instructions.toArray()) {
                    if (insn.getOpcode() == INVOKESTATIC && ((MethodInsnNode) insn).owner.equals(node.name)
                            && ((MethodInsnNode) insn).name.equals("getCustomItemProperties") && ((MethodInsnNode) insn).desc.equals(desc)) {
                        ((MethodInsnNode) insn).name = bridge;
                        changed++;
                    }
                }
            }
            // corvid$properties(stack, type): the rule CustomItemCache kept this tick, else OptiFine's lookup, kept.
            MethodNode b = new MethodNode(ACC_PRIVATE | ACC_STATIC | ACC_SYNTHETIC, bridge, desc, null, null);
            LabelNode miss = new LabelNode();
            InsnList code = b.instructions;
            code.add(new VarInsnNode(ALOAD, 0));
            code.add(new VarInsnNode(ILOAD, 1));
            code.add(new MethodInsnNode(INVOKESTATIC, cache, "get", "(Lnet/minecraft/item/ItemStack;I)Ljava/lang/Object;", false));
            code.add(new VarInsnNode(ASTORE, 2));
            code.add(new VarInsnNode(ALOAD, 2));
            code.add(new FieldInsnNode(GETSTATIC, cache, "MISS", "Ljava/lang/Object;"));
            code.add(new JumpInsnNode(IF_ACMPEQ, miss));
            code.add(new VarInsnNode(ALOAD, 2));
            code.add(new TypeInsnNode(CHECKCAST, type));
            code.add(new InsnNode(ARETURN));
            code.add(miss);
            if ((node.version & 0xFFFF) >= V1_6) {
                code.add(new FrameNode(F_NEW, 3, new Object[] {"net/minecraft/item/ItemStack", INTEGER, "java/lang/Object"}, 0, new Object[0]));
            }
            code.add(new VarInsnNode(ALOAD, 0));
            code.add(new VarInsnNode(ILOAD, 1));
            code.add(new MethodInsnNode(INVOKESTATIC, node.name, "getCustomItemProperties", desc, false));
            code.add(new VarInsnNode(ASTORE, 3));
            code.add(new VarInsnNode(ALOAD, 0));
            code.add(new VarInsnNode(ILOAD, 1));
            code.add(new VarInsnNode(ALOAD, 3));
            code.add(new MethodInsnNode(INVOKESTATIC, cache, "put", "(Lnet/minecraft/item/ItemStack;ILjava/lang/Object;)V", false));
            code.add(new VarInsnNode(ALOAD, 3));
            code.add(new InsnNode(ARETURN));
            b.maxLocals = 4;
            b.maxStack = 3;
            node.methods.add(b);
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            System.out.println("[corvid] custom items matched once per item per tick (" + changed + ")");
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] OptiFine's CustomItems left as it was: " + t);
            return bytes;
        }
    }

    /** The method's World.getCombinedLight call goes through corvid.feature.LightCache. */
    /** BossStatus.setBossStatus: {@code displayData.getDisplayName().getFormattedText()} becomes BossName.text(displayData). */
    private static byte[] bossName(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            int changed = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (!m.desc.equals("(Lnet/minecraft/entity/boss/IBossDisplayData;Z)V")) {
                    continue;
                }
                for (AbstractInsnNode insn : m.instructions.toArray()) {
                    AbstractInsnNode next = real(insn, false);
                    if (insn.getOpcode() == INVOKEINTERFACE && ((MethodInsnNode) insn).owner.equals("net/minecraft/entity/boss/IBossDisplayData")
                            && ((MethodInsnNode) insn).desc.equals("()Lnet/minecraft/util/IChatComponent;") && next != null
                            && next.getOpcode() == INVOKEINTERFACE && ((MethodInsnNode) next).desc.equals("()Ljava/lang/String;")) {
                        m.instructions.remove(next);
                        m.instructions.set(insn, new MethodInsnNode(INVOKESTATIC, "corvid/feature/BossName", "text",
                                "(Lnet/minecraft/entity/boss/IBossDisplayData;)Ljava/lang/String;", false));
                        changed++;
                    }
                }
            }
            if (changed != 1) {
                System.out.println("[corvid] BossStatus.setBossStatus not as expected (" + changed + "); left as it is");
                return bytes;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            System.out.println("[corvid] boss names built once a tick");
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] BossStatus left as it was: " + t);
            return bytes;
        }
    }

    /** S0CPacketSpawnPlayer.func_148944_c: its watcher.getAllWatched() becomes Watchers.allWatched(watcher). */
    private static byte[] spawnWithoutMetadata(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            int changed = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (!m.name.equals("func_148944_c") || !m.desc.equals("()Ljava/util/List;")) {
                    continue;
                }
                for (AbstractInsnNode insn : m.instructions.toArray()) {
                    if (insn.getOpcode() == INVOKEVIRTUAL && ((MethodInsnNode) insn).owner.equals("net/minecraft/entity/DataWatcher")
                            && ((MethodInsnNode) insn).desc.equals("()Ljava/util/List;")) {
                        m.instructions.set(insn, new MethodInsnNode(INVOKESTATIC, "corvid/feature/Watchers", "allWatched",
                                "(Lnet/minecraft/entity/DataWatcher;)Ljava/util/List;", false));
                        changed++;
                    }
                }
            }
            if (changed != 1) {
                System.out.println("[corvid] S0CPacketSpawnPlayer's metadata getter not as expected (" + changed + "); left as it is");
                return bytes;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            System.out.println("[corvid] players spawned without metadata");
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] S0CPacketSpawnPlayer left as it was: " + t);
            return bytes;
        }
    }

    /** NetHandlerPlayClient.handlePlayerPosLook starts with {@code Lagback.posLook(packet);}. */
    private static byte[] positionSet(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (m.desc.equals("(Lnet/minecraft/network/play/server/S08PacketPlayerPosLook;)V") && (m.access & ACC_STATIC) == 0) {
                    InsnList list = new InsnList();
                    list.add(new VarInsnNode(ALOAD, 1));
                    list.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/Lagback", "posLook",
                            "(Lnet/minecraft/network/play/server/S08PacketPlayerPosLook;)V", false));
                    m.instructions.insert(list);
                    ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                    node.accept(writer);
                    System.out.println("[corvid] position sets by the server logged");
                    return writer.toByteArray();
                }
            }
            System.out.println("[corvid] no handlePlayerPosLook in NetHandlerPlayClient");
            return bytes;
        } catch (Throwable t) {
            System.out.println("[corvid] NetHandlerPlayClient's position handler left as it was: " + t);
            return bytes;
        }
    }

    private static byte[] lightCache(byte[] bytes, String name, String desc) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            int changed = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (!m.name.equals(name) || !m.desc.equals(desc)) {
                    continue;
                }
                for (AbstractInsnNode insn : m.instructions.toArray()) {
                    if (insn.getOpcode() == INVOKEVIRTUAL && ((MethodInsnNode) insn).name.equals("func_175626_b")
                            && ((MethodInsnNode) insn).desc.equals("(Lnet/minecraft/util/BlockPos;I)I")
                            && (((MethodInsnNode) insn).owner.equals("net/minecraft/world/World")
                                    || ((MethodInsnNode) insn).owner.equals("net/minecraft/client/multiplayer/WorldClient"))) {
                        m.instructions.set(insn, new MethodInsnNode(INVOKESTATIC, "corvid/feature/LightCache", "combinedLight",
                                "(Lnet/minecraft/world/World;Lnet/minecraft/util/BlockPos;I)I", false));
                        changed++;
                    } else if (insn.getOpcode() == INVOKEVIRTUAL && ((MethodInsnNode) insn).name.equals("func_175724_o")
                            && ((MethodInsnNode) insn).desc.equals("(Lnet/minecraft/util/BlockPos;)F")
                            && (((MethodInsnNode) insn).owner.equals("net/minecraft/world/World")
                                    || ((MethodInsnNode) insn).owner.equals("net/minecraft/client/multiplayer/WorldClient"))) {
                        m.instructions.set(insn, new MethodInsnNode(INVOKESTATIC, "corvid/feature/LightCache", "brightness",
                                "(Lnet/minecraft/world/World;Lnet/minecraft/util/BlockPos;)F", false));
                        changed++;
                    }
                }
            }
            if (changed == 0) {
                System.out.println("[corvid] no light lookup in " + node.name + "." + name);
                return bytes;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            System.out.println("[corvid] light cached in " + node.name + "." + name + " (" + changed + ")");
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] " + name + " light left as it was: " + t);
            return bytes;
        }
    }

    /** TileEntitySkullRenderer.renderSkull's SkinManager.loadSkin(texture, type) becomes SkullSkins.loadSkin. */
    /** GuiConnecting's constructors start with {@code Menus.leaveWorld();}. */
    /**
     * EntityPlayerSP.onUpdate skips the tick while the player's chunk is not loaded, but asks World.isBlockLoaded, which
     * on the client is always true: the player fell through chunks not sent yet (with worlds that open before their
     * terrain, into the void). It asks WorldLoad.clientLoaded instead.
     */
    private static byte[] playerWaits(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        int changes = 0;
        for (Object o : node.methods) {
            MethodNode m = (MethodNode) o;
            if (!is(m, "func_70071_h_", "onUpdate", "()V")) {
                continue;
            }
            for (AbstractInsnNode insn : m.instructions.toArray()) {
                if (insn.getOpcode() == INVOKEVIRTUAL && ((MethodInsnNode) insn).desc.equals("(Lnet/minecraft/util/BlockPos;)Z")
                        && (((MethodInsnNode) insn).name.equals("func_175667_e") || ((MethodInsnNode) insn).name.equals("isBlockLoaded"))) {
                    m.instructions.set(insn, new MethodInsnNode(INVOKESTATIC, "corvid/feature/WorldLoad", "clientLoaded",
                            "(Lnet/minecraft/world/World;Lnet/minecraft/util/BlockPos;)Z", false));
                    changes++;
                    break;
                }
            }
        }
        if (changes == 0) {
            return bytes;
        }
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        System.out.println("[corvid] the player waits for its chunk (" + changes + ")");
        return writer.toByteArray();
    }

    private static byte[] connecting(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        int changes = 0;
        for (Object o : node.methods) {
            MethodNode m = (MethodNode) o;
            if (m.name.equals("<init>")) {
                m.instructions.insert(new MethodInsnNode(INVOKESTATIC, MENUS, "leaveWorld", "()V", false));
                changes++;
            }
        }
        if (changes == 0) {
            return bytes;
        }
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        System.out.println("[corvid] GuiConnecting leaves the world first (" + changes + ")");
        return writer.toByteArray();
    }

    private static byte[] skullSkins(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            int changed = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (!m.name.equals("func_180543_a")) {
                    continue;
                }
                for (AbstractInsnNode insn : m.instructions.toArray()) {
                    if (insn.getOpcode() == INVOKEVIRTUAL && ((MethodInsnNode) insn).name.equals("func_152792_a")
                            && ((MethodInsnNode) insn).owner.equals("net/minecraft/client/resources/SkinManager")
                            && ((MethodInsnNode) insn).desc.equals("(Lcom/mojang/authlib/minecraft/MinecraftProfileTexture;"
                                    + "Lcom/mojang/authlib/minecraft/MinecraftProfileTexture$Type;)Lnet/minecraft/util/ResourceLocation;")) {
                        m.instructions.set(insn, new MethodInsnNode(INVOKESTATIC, "corvid/feature/SkullSkins", "loadSkin",
                                "(Lnet/minecraft/client/resources/SkinManager;Ljava/lang/Object;Ljava/lang/Object;)Lnet/minecraft/util/ResourceLocation;", false));
                        changed++;
                    }
                }
            }
            if (changed == 0) {
                System.out.println("[corvid] no skin lookup in TileEntitySkullRenderer.renderSkull");
                return bytes;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            System.out.println("[corvid] head skin names kept in TileEntitySkullRenderer.renderSkull (" + changed + ")");
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] head skins left as they were: " + t);
            return bytes;
        }
    }

    /**
     * Scoreboard.removeTeam and removeObjective with a team or objective the client never had (Hypixel removes them twice):
     * a NullPointerException and a stack trace in the log for each packet. Nothing to remove, so they return.
     */
    private static byte[] missingScores(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, ClassReader.EXPAND_FRAMES);
            int changed = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                String arg = m.name.equals("func_96511_d") && m.desc.equals("(Lnet/minecraft/scoreboard/ScorePlayerTeam;)V") ? "net/minecraft/scoreboard/ScorePlayerTeam"
                        : m.name.equals("func_96519_k") && m.desc.equals("(Lnet/minecraft/scoreboard/ScoreObjective;)V") ? "net/minecraft/scoreboard/ScoreObjective" : null;
                if (arg == null) {
                    continue;
                }
                InsnList list = new InsnList();
                LabelNode go = new LabelNode();
                list.add(new VarInsnNode(ALOAD, 1));
                list.add(new JumpInsnNode(IFNONNULL, go));
                list.add(new InsnNode(RETURN));
                list.add(go);
                list.add(new FrameNode(F_NEW, 2, new Object[] {node.name, arg}, 0, new Object[0]));
                m.instructions.insert(list);
                changed++;
            }
            if (changed != 2) {
                System.out.println("[corvid] Scoreboard removals left as they were (" + changed + " of 2 found)");
                return bytes;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            System.out.println("[corvid] Scoreboard ignores removing a team or objective it does not have");
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] Scoreboard removals left as they were: " + t);
            return bytes;
        }
    }

    /** RegionRenderCache.getBlockState has no bounds check: connected textures on a pane next to stairs can ask 3 blocks past the section, so those go to ChunkCache.getBlockState. */
    private static byte[] regionEdge(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, ClassReader.EXPAND_FRAMES);
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (!m.name.equals("func_180495_p") || !m.desc.equals("(Lnet/minecraft/util/BlockPos;)Lnet/minecraft/block/state/IBlockState;")) {
                    continue;
                }
                LabelNode start = new LabelNode(), end = new LabelNode(), handler = new LabelNode();
                m.instructions.insert(start);
                m.instructions.add(end);
                m.instructions.add(handler);
                m.instructions.add(new FrameNode(F_NEW, 2, new Object[] {node.name, "net/minecraft/util/BlockPos"}, 1, new Object[] {"java/lang/ArrayIndexOutOfBoundsException"}));
                m.instructions.add(new InsnNode(POP));
                m.instructions.add(new VarInsnNode(ALOAD, 0));
                m.instructions.add(new VarInsnNode(ALOAD, 1));
                m.instructions.add(new MethodInsnNode(INVOKESPECIAL, node.superName, "func_180495_p", m.desc, false));
                m.instructions.add(new InsnNode(ARETURN));
                m.tryCatchBlocks.add(new org.objectweb.asm.tree.TryCatchBlockNode(start, end, handler, "java/lang/ArrayIndexOutOfBoundsException"));
                ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                node.accept(writer);
                System.out.println("[corvid] block lookups past the edge of a RegionRenderCache go to ChunkCache");
                return writer.toByteArray();
            }
            System.out.println("[corvid] no RegionRenderCache.getBlockState");
            return bytes;
        } catch (Throwable t) {
            System.out.println("[corvid] RegionRenderCache left as it was: " + t);
            return bytes;
        }
    }

    /** AbstractClientPlayer.isSpectator's tab list lookup goes through PlayerInfos; handlePlayerListItem tells it first. */
    private static byte[] playerInfos(String name, byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            int changed = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (name.endsWith("AbstractClientPlayer") && m.name.equals("func_175149_v") && m.desc.equals("()Z")) {
                    for (AbstractInsnNode insn : m.instructions.toArray()) {
                        if (insn.getOpcode() == INVOKEVIRTUAL && ((MethodInsnNode) insn).name.equals("func_175102_a")
                                && ((MethodInsnNode) insn).owner.equals("net/minecraft/client/network/NetHandlerPlayClient")) {
                            m.instructions.set(insn, new MethodInsnNode(INVOKESTATIC, "corvid/feature/PlayerInfos", "get",
                                    "(Lnet/minecraft/client/network/NetHandlerPlayClient;Ljava/util/UUID;)Lnet/minecraft/client/network/NetworkPlayerInfo;", false));
                            changed++;
                        }
                    }
                }
                if (name.endsWith("NetHandlerPlayClient") && m.name.equals("func_147256_a")) {
                    m.instructions.insert(new MethodInsnNode(INVOKESTATIC, "corvid/feature/PlayerInfos", "changed", "()V", false));
                    changed++;
                }
            }
            if (changed == 0) {
                System.out.println("[corvid] no tab list lookup in " + name);
                return bytes;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            System.out.println("[corvid] tab list lookups kept in " + name + " (" + changed + ")");
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] " + name + " tab list left as it was: " + t);
            return bytes;
        }
    }

    /** World.handleMaterialAcceleration's Block.modifyAcceleration becomes FlowCache.accelerate. */
    private static byte[] flowCache(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            int changed = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (!m.name.equals("func_72918_a")) {
                    continue;
                }
                for (AbstractInsnNode insn : m.instructions.toArray()) {
                    if (insn.getOpcode() == INVOKEVIRTUAL && ((MethodInsnNode) insn).name.equals("func_176197_a")
                            && ((MethodInsnNode) insn).owner.equals("net/minecraft/block/Block")) {
                        m.instructions.set(insn, new MethodInsnNode(INVOKESTATIC, "corvid/feature/FlowCache", "accelerate",
                                "(Lnet/minecraft/block/Block;Lnet/minecraft/world/World;Lnet/minecraft/util/BlockPos;"
                                        + "Lnet/minecraft/entity/Entity;Lnet/minecraft/util/Vec3;)Lnet/minecraft/util/Vec3;", false));
                        changed++;
                    }
                }
            }
            if (changed == 0) {
                System.out.println("[corvid] no liquid push in World.handleMaterialAcceleration");
                return bytes;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            System.out.println("[corvid] liquid flow cached in World.handleMaterialAcceleration (" + changed + ")");
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] liquid push left as it was: " + t);
            return bytes;
        }
    }

    /** TileEntityRendererDispatcher.renderTileEntity's RenderHelper.enableStandardItemLighting becomes TileLight.enable. */
    private static byte[] tileLight(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            int changed = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (m.name.equals("func_180546_a") && m.desc.equals("(Lnet/minecraft/tileentity/TileEntity;FI)V")) {
                    changed += redirect(m, INVOKESTATIC, "net/minecraft/client/renderer/RenderHelper", "func_74519_b",
                            "enableStandardItemLighting", "corvid/feature/TileLight", "enable", "()V");
                    changed += redirect(m, INVOKEVIRTUAL, "net/minecraft/world/World", "func_175668_a", "isBlockLoaded",
                            "corvid/feature/TileLight", "loaded", "(Lnet/minecraft/world/World;Lnet/minecraft/util/BlockPos;Z)Z");
                }
            }
            if (changed == 0) {
                System.out.println("[corvid] no item lighting in " + node.name + ".func_180546_a");
                return bytes;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            System.out.println("[corvid] tile entity lighting kept between tile entities (" + changed + ")");
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] tile entity lighting left as it was: " + t);
            return bytes;
        }
    }

    /** RenderItemFrame reads its frame's item once per drawing (FrameItems). */
    private static byte[] frameItems(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            int changed = 0, starts = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                changed += redirect(m, INVOKEVIRTUAL, "net/minecraft/entity/item/EntityItemFrame", "func_82335_i", "getDisplayedItem",
                        "corvid/feature/FrameItems", "item", "(Lnet/minecraft/entity/item/EntityItemFrame;)Lnet/minecraft/item/ItemStack;");
                if (m.name.equals("func_76986_a") && m.desc.startsWith("(Lnet/minecraft/entity/item/EntityItemFrame;")) {
                    m.instructions.insert(new MethodInsnNode(INVOKESTATIC, "corvid/feature/FrameItems", "begin", "()V", false));
                    starts++;
                }
            }
            if (changed == 0 || starts == 0) {
                System.out.println("[corvid] item frames read as they were (" + changed + ", " + starts + ")");
                return bytes;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            System.out.println("[corvid] item frame items read once per drawing (" + changed + ")");
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] item frames left as they were: " + t);
            return bytes;
        }
    }

    /** The OpenGL line under the shader packs goes through Visuals.glLine before OptiFine measures and draws it. */
    private static byte[] shaderGlLine(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            int changed = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                boolean seen = false;
                for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                    if (insn instanceof LdcInsnNode && "OpenGL: ".equals(((LdcInsnNode) insn).cst)) {
                        seen = true;
                    } else if (seen && insn.getOpcode() == ASTORE) {
                        m.instructions.insertBefore(insn, new MethodInsnNode(INVOKESTATIC, "corvid/feature/Visuals", "glLine",
                                "(Ljava/lang/String;)Ljava/lang/String;", false));
                        changed++;
                        seen = false;
                    }
                }
            }
            if (changed != 1) {
                System.out.println("[corvid] shader screen OpenGL line left as it was (" + changed + ")");
                return bytes;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] shader screen OpenGL line left as it was: " + t);
            return bytes;
        }
    }

    /** Every RenderHelper method that sets lighting up or down first tells TileLight its set-up may be gone. */
    private static byte[] lightingChanges(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            int changed = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (!m.name.equals("<clinit>") && m.desc.equals("()V") && (m.access & ACC_STATIC) != 0) {
                    m.instructions.insert(new MethodInsnNode(INVOKESTATIC, "corvid/feature/TileLight", "changed", "()V", false));
                    changed++;
                }
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            System.out.println("[corvid] RenderHelper reports lighting changes (" + changed + ")");
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] RenderHelper left as it was: " + t);
            return bytes;
        }
    }

    private static byte[] lazyUploads(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (!m.name.equals("func_178516_a") || !m.desc.equals("(J)Z")) {
                    continue;
                }
                InsnList list = new InsnList();
                list.add(new VarInsnNode(LLOAD, 1));
                list.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/ChunkQueue", "uploadDeadline", "(J)J", false));
                list.add(new VarInsnNode(LSTORE, 1));
                m.instructions.insert(list);
                ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                node.accept(writer);
                System.out.println("[corvid] lazy chunk uploads hooked");
                return writer.toByteArray();
            }
            System.out.println("[corvid] ChunkRenderDispatcher.runChunkUploads not found; no lazy chunk loading");
            return bytes;
        } catch (Throwable t) {
            System.out.println("[corvid] ChunkRenderDispatcher left as it was: " + t);
            return bytes;
        }
    }

    /**
     * OptiFine's block and light cache for a section being built covers the 3x3x3 sections around it: 110,592 places emptied
     * for every build, most of them never asked for and too many for the processor's cache. It covers the blocks asked for
     * now (its constructor's box and margin); others are read past it, as they were beyond the 27 sections.
     */
    private static byte[] chunkCacheSize(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            String pos = "net/minecraft/util/BlockPos";
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (!m.name.equals("<init>") || !m.desc.equals("(Lnet/minecraft/world/ChunkCache;L" + pos + ";L" + pos + ";I)V")) {
                    continue;
                }
                InsnList list = new InsnList();
                String[] axes = {"X", "Y", "Z"}, getters = {"func_177958_n", "func_177956_o", "func_177952_p"};
                for (int i = 0; i < 3; i++) {
                    list.add(new VarInsnNode(ALOAD, 0));
                    list.add(new VarInsnNode(ALOAD, 2));
                    list.add(new MethodInsnNode(INVOKEVIRTUAL, pos, getters[i], "()I", false));
                    list.add(new VarInsnNode(ILOAD, 4));
                    list.add(new InsnNode(ISUB));
                    list.add(new FieldInsnNode(PUTFIELD, node.name, "pos" + axes[i], "I"));
                    list.add(new VarInsnNode(ALOAD, 0));
                    list.add(new VarInsnNode(ALOAD, 3));
                    list.add(new MethodInsnNode(INVOKEVIRTUAL, pos, getters[i], "()I", false));
                    list.add(new VarInsnNode(ILOAD, 4));
                    list.add(new InsnNode(IADD));
                    list.add(new InsnNode(ICONST_1));
                    list.add(new InsnNode(IADD));
                    list.add(new VarInsnNode(ALOAD, 0));
                    list.add(new FieldInsnNode(GETFIELD, node.name, "pos" + axes[i], "I"));
                    list.add(new InsnNode(ISUB));
                    list.add(new FieldInsnNode(PUTFIELD, node.name, "size" + axes[i], "I"));
                }
                String[][] products = {{"sizeXY", "sizeX", "sizeY"}, {"arraySize", "sizeXY", "sizeZ"}};
                for (String[] p : products) {
                    list.add(new VarInsnNode(ALOAD, 0));
                    list.add(new VarInsnNode(ALOAD, 0));
                    list.add(new FieldInsnNode(GETFIELD, node.name, p[1], "I"));
                    list.add(new VarInsnNode(ALOAD, 0));
                    list.add(new FieldInsnNode(GETFIELD, node.name, p[2], "I"));
                    list.add(new InsnNode(IMUL));
                    list.add(new FieldInsnNode(PUTFIELD, node.name, p[0], "I"));
                }
                AbstractInsnNode end = m.instructions.getLast();
                while (end.getOpcode() != RETURN) {
                    end = end.getPrevious();
                }
                m.instructions.insertBefore(end, list);
                ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                node.accept(writer);
                System.out.println("[corvid] chunk building cache as small as the section");
                return writer.toByteArray();
            }
            System.out.println("[corvid] ChunkCacheOF not as expected");
        } catch (Throwable t) {
            System.out.println("[corvid] ChunkCacheOF left as it was: " + t);
        }
        return bytes;
    }

    /** RenderChunk: the constructor reports the hook, setCompiledChunk that a chunk was built. */
    private static byte[] compiledHook(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            MethodNode set = null;
            boolean marked = false;
            java.util.List<MethodNode> inits = new java.util.ArrayList<MethodNode>();
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (m.name.equals("func_178580_a") && m.desc.equals("(Lnet/minecraft/client/renderer/chunk/CompiledChunk;)V")) {
                    set = m;
                } else if (m.name.equals("func_178576_a") && m.desc.equals("(Lnet/minecraft/util/BlockPos;)V")) {
                    // setPosition: the section moved, so the sections found from the camera have to be looked for again.
                    m.instructions.insert(new MethodInsnNode(INVOKESTATIC, "corvid/feature/ChunkSearch", "changed", "()V", false));
                } else if (m.name.equals("func_178575_a") && m.desc.equals("(Z)V")) {
                    for (AbstractInsnNode insn : m.instructions.toArray()) {
                        if (insn.getOpcode() == RETURN) {
                            m.instructions.insertBefore(insn, new VarInsnNode(ALOAD, 0));
                            m.instructions.insertBefore(insn, new VarInsnNode(ILOAD, 1));
                            m.instructions.insertBefore(insn, new MethodInsnNode(INVOKESTATIC, "corvid/feature/ChunkSearch", "marked",
                                    "(Lnet/minecraft/client/renderer/chunk/RenderChunk;Z)V", false));
                            marked = true;
                        }
                    }
                } else if (m.name.equals("<init>")) {
                    inits.add(m);
                }
            }
            if (set == null || inits.isEmpty()) {
                System.out.println("[corvid] RenderChunk not as expected; the chunk search runs while chunks wait");
                return bytes;
            }
            set.instructions.insert(new MethodInsnNode(INVOKESTATIC, "corvid/feature/ChunkQueue", "compiled", "()V", false));
            InsnList visibility = new InsnList();
            visibility.add(new VarInsnNode(ALOAD, 0));
            visibility.add(new VarInsnNode(ALOAD, 1));
            visibility.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/ChunkSearch", "compiled",
                    "(Lnet/minecraft/client/renderer/chunk/RenderChunk;Lnet/minecraft/client/renderer/chunk/CompiledChunk;)V", false));
            set.instructions.insert(visibility);
            for (AbstractInsnNode insn : set.instructions.toArray()) {
                if (insn.getOpcode() == RETURN) {
                    set.instructions.insertBefore(insn, new VarInsnNode(ALOAD, 0));
                    set.instructions.insertBefore(insn, new MethodInsnNode(INVOKESTATIC, "corvid/feature/ChunkSearch", "built",
                            "(Lnet/minecraft/client/renderer/chunk/RenderChunk;)V", false));
                }
            }
            for (MethodNode init : inits) {
                for (AbstractInsnNode insn : init.instructions.toArray()) {
                    if (insn.getOpcode() == RETURN) {
                        init.instructions.insertBefore(insn, new MethodInsnNode(INVOKESTATIC, "corvid/feature/ChunkQueue", "hooked", "()V", false));
                    }
                }
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            byte[] done = writer.toByteArray();
            System.setProperty("corvid.marksHooked", String.valueOf(marked));
            System.out.println("[corvid] chunk builds reported");
            return done;
        } catch (Throwable t) {
            System.out.println("[corvid] RenderChunk builds not reported: " + t);
            return bytes;
        }
    }

    /**
     * World.setActivePlayerChunksAndCheckLight: `if (ActiveChunks.done(this, activeChunkSet))` skips clearing and refilling the
     * chunk set and its profiler section, straight to the light check after it.
     */
    private static byte[] activeChunks(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, ClassReader.EXPAND_FRAMES);
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (!m.name.equals("func_72903_x") || !m.desc.equals("()V")) {
                    continue;
                }
                AbstractInsnNode first = m.instructions.getFirst();
                while (first != null && first.getOpcode() < 0) {
                    first = first.getNext();
                }
                AbstractInsnNode field = first == null ? null : first.getNext();
                AbstractInsnNode clear = field == null ? null : field.getNext();
                AbstractInsnNode end = null;
                for (AbstractInsnNode insn = clear; insn != null; insn = insn.getNext()) {
                    if (insn.getOpcode() == INVOKEVIRTUAL && ((MethodInsnNode) insn).name.equals("func_76319_b")) {
                        end = insn;
                        break;
                    }
                }
                if (first.getOpcode() != ALOAD || field.getOpcode() != GETFIELD || !((FieldInsnNode) field).name.equals("field_72993_I")
                        || clear.getOpcode() != INVOKEINTERFACE || !((MethodInsnNode) clear).name.equals("clear") || end == null) {
                    break;
                }
                LabelNode skip = new LabelNode();
                m.instructions.insert(end, skip);
                m.instructions.insert(skip, new FrameNode(F_NEW, 1, new Object[] {node.name}, 0, new Object[0]));
                InsnList test = new InsnList();
                test.add(new VarInsnNode(ALOAD, 0));
                test.add(new VarInsnNode(ALOAD, 0));
                test.add(field.clone(null));
                test.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/ActiveChunks", "done", "(Lnet/minecraft/world/World;Ljava/util/Set;)Z", false));
                test.add(new JumpInsnNode(IFNE, skip));
                m.instructions.insert(test);
                ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                node.accept(writer);
                System.out.println("[corvid] active chunks kept while players stay in their chunk");
                return writer.toByteArray();
            }
            System.out.println("[corvid] World not as expected; active chunks rebuilt every tick");
            return bytes;
        } catch (Throwable t) {
            System.out.println("[corvid] World active chunks left as they were: " + t);
            return bytes;
        }
    }

    /** Entity.setAngles starts with `if (Perspective.turn(this, yaw, pitch)) return;`. */
    /** Entity.onEntityUpdate (and EntityLivingBase's): a ()Z check of the entity goes through HologramTicks. */
    private static byte[] hologramTicks(byte[] bytes, String srg, String name, String to) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            int changed = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (m.name.equals("func_70030_z") && m.desc.equals("()V")) {
                    for (String owner : new String[] {"net/minecraft/entity/Entity", "net/minecraft/entity/EntityLivingBase"}) {
                        changed += redirect(m, INVOKEVIRTUAL, owner, srg, name, "corvid/feature/HologramTicks", to, "(Lnet/minecraft/entity/Entity;)Z");
                    }
                }
            }
            if (changed == 0) {
                System.out.println("[corvid] " + name + " not in " + node.name + ".onEntityUpdate; left as it was");
                return bytes;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            System.out.println("[corvid] " + name + " left out for invisible armour stands (" + changed + ")");
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] " + name + " left as it was: " + t);
            return bytes;
        }
    }

    /** ViewFrustum.updateChunkPositions goes through corvid.feature.FrustumPositions first. */
    private static byte[] frustumPositions(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, ClassReader.EXPAND_FRAMES);
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (!m.name.equals("func_178163_a") || !m.desc.equals("(DD)V")) {
                    continue;
                }
                InsnList list = new InsnList();
                LabelNode go = new LabelNode();
                list.add(new VarInsnNode(ALOAD, 0));
                list.add(new VarInsnNode(DLOAD, 1));
                list.add(new VarInsnNode(DLOAD, 3));
                list.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/FrustumPositions", "update",
                        "(Lnet/minecraft/client/renderer/ViewFrustum;DD)Z", false));
                list.add(new JumpInsnNode(IFEQ, go));
                list.add(new InsnNode(RETURN));
                list.add(go);
                list.add(new FrameNode(F_NEW, 3, new Object[] {node.name, DOUBLE, DOUBLE}, 0, new Object[0]));
                m.instructions.insert(list);
                ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                node.accept(writer);
                System.out.println("[corvid] section positions: only the columns that moved");
                return writer.toByteArray();
            }
            System.out.println("[corvid] ViewFrustum.updateChunkPositions not found; every section looked at");
            return bytes;
        } catch (Throwable t) {
            System.out.println("[corvid] ViewFrustum left as it was: " + t);
            return bytes;
        }
    }

    /** LayerArmorBase.getArmorResource answers from corvid.feature.ArmorTextures when it can; left alone if OptiFine changed it. */
    private static byte[] armorTextures(byte[] bytes) {
        String desc = "(Lnet/minecraft/entity/Entity;Lnet/minecraft/item/ItemStack;ILjava/lang/String;)Lnet/minecraft/util/ResourceLocation;";
        String call = "(Lnet/minecraft/item/ItemStack;ILjava/lang/String;)Lnet/minecraft/util/ResourceLocation;";
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, ClassReader.EXPAND_FRAMES);
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (!m.name.equals("getArmorResource") || !m.desc.equals(desc)) {
                    continue;
                }
                for (AbstractInsnNode insn : m.instructions.toArray()) {
                    // OptiFine sends Forge's getArmorTexture hook through Reflector.callString: the same call.
                    if (insn instanceof MethodInsnNode && !((MethodInsnNode) insn).owner.startsWith("net/minecraft")
                            && !((MethodInsnNode) insn).owner.startsWith("java/") && !(((MethodInsnNode) insn).owner.equals("net/optifine/reflect/Reflector")
                            && ((MethodInsnNode) insn).name.equals("callString"))) {
                        System.out.println("[corvid] armor textures worked out each frame: getArmorResource calls " + ((MethodInsnNode) insn).owner);
                        return bytes;
                    }
                }
                for (AbstractInsnNode insn : m.instructions.toArray()) {
                    if (insn.getOpcode() == ARETURN) {
                        InsnList store = new InsnList();
                        store.add(new InsnNode(DUP));
                        store.add(new VarInsnNode(ALOAD, 2));
                        store.add(new VarInsnNode(ILOAD, 3));
                        store.add(new VarInsnNode(ALOAD, 4));
                        store.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/ArmorTextures", "store",
                                "(Lnet/minecraft/util/ResourceLocation;Lnet/minecraft/item/ItemStack;ILjava/lang/String;)V", false));
                        m.instructions.insertBefore(insn, store);
                    }
                }
                InsnList list = new InsnList();
                LabelNode go = new LabelNode();
                list.add(new VarInsnNode(ALOAD, 2));
                list.add(new VarInsnNode(ILOAD, 3));
                list.add(new VarInsnNode(ALOAD, 4));
                list.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/ArmorTextures", "cached", call, false));
                list.add(new InsnNode(DUP));
                list.add(new JumpInsnNode(IFNULL, go));
                list.add(new InsnNode(ARETURN));
                list.add(go);
                list.add(new FrameNode(F_NEW, 5, new Object[] {node.name, "net/minecraft/entity/Entity", "net/minecraft/item/ItemStack", INTEGER,
                        "java/lang/String"}, 1, new Object[] {"net/minecraft/util/ResourceLocation"}));
                list.add(new InsnNode(POP));
                m.instructions.insert(list);
                ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                node.accept(writer);
                System.out.println("[corvid] armor textures: kept per material");
                return writer.toByteArray();
            }
            System.out.println("[corvid] LayerArmorBase.getArmorResource not found; armor textures worked out each frame");
            return bytes;
        } catch (Throwable t) {
            System.out.println("[corvid] LayerArmorBase left as it was: " + t);
            return bytes;
        }
    }

    private static byte[] perspectiveTurn(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, ClassReader.EXPAND_FRAMES);
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (!m.name.equals("func_70082_c") || !m.desc.equals("(FF)V")) {
                    continue;
                }
                InsnList list = new InsnList();
                LabelNode go = new LabelNode();
                list.add(new VarInsnNode(ALOAD, 0));
                list.add(new VarInsnNode(FLOAD, 1));
                list.add(new VarInsnNode(FLOAD, 2));
                list.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/Perspective", "turn", "(Lnet/minecraft/entity/Entity;FF)Z", false));
                list.add(new JumpInsnNode(IFEQ, go));
                list.add(new InsnNode(RETURN));
                list.add(go);
                list.add(new FrameNode(F_NEW, 3, new Object[] {node.name, FLOAT, FLOAT}, 0, new Object[0]));
                m.instructions.insert(list);
                ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                node.accept(writer);
                System.out.println("[corvid] perspective turns the camera");
                return writer.toByteArray();
            }
            System.out.println("[corvid] Entity.setAngles not found; no perspective");
            return bytes;
        } catch (Throwable t) {
            System.out.println("[corvid] Entity left as it was: " + t);
            return bytes;
        }
    }

    /**
     * AbstractClientPlayer.getPlayerInfo: while the player has no tab list entry, it returns null without a lookup until
     * the player's ticksExisted has moved on since the last one (corvid.feature.PlayerInfoTick).
     */
    private static byte[] playerInfoTick(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, ClassReader.EXPAND_FRAMES);
            String self = node.name, info = "Lnet/minecraft/client/network/NetworkPlayerInfo;", flag = "corvid/feature/PlayerInfoTick";
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (!is(m, "func_175155_b", "getPlayerInfo", "()" + info)) {
                    continue;
                }
                node.fields.add(new org.objectweb.asm.tree.FieldNode(ACC_PRIVATE, "corvid$infoTick", "I", null, null));
                InsnList list = new InsnList();
                LabelNode lookup = new LabelNode(), vanilla = new LabelNode();
                list.add(new FieldInsnNode(GETSTATIC, flag, "enabled", "Z"));
                list.add(new JumpInsnNode(IFEQ, vanilla));
                list.add(new VarInsnNode(ALOAD, 0));
                list.add(new FieldInsnNode(GETFIELD, self, "field_175157_a", info));
                list.add(new JumpInsnNode(IFNONNULL, vanilla));
                list.add(new VarInsnNode(ALOAD, 0));
                list.add(new FieldInsnNode(GETFIELD, self, "corvid$infoTick", "I"));
                list.add(new VarInsnNode(ALOAD, 0));
                list.add(new FieldInsnNode(GETFIELD, self, "field_70173_aa", "I"));
                list.add(new InsnNode(ICONST_1));
                list.add(new InsnNode(IADD));
                list.add(new JumpInsnNode(IF_ICMPNE, lookup));
                list.add(new FieldInsnNode(GETSTATIC, flag, "skipped", "J"));
                list.add(new InsnNode(LCONST_1));
                list.add(new InsnNode(LADD));
                list.add(new FieldInsnNode(PUTSTATIC, flag, "skipped", "J"));
                list.add(new InsnNode(ACONST_NULL));
                list.add(new InsnNode(ARETURN));
                list.add(lookup);
                list.add(new FrameNode(F_NEW, 1, new Object[] {self}, 0, new Object[0]));
                list.add(new VarInsnNode(ALOAD, 0));
                list.add(new VarInsnNode(ALOAD, 0));
                list.add(new FieldInsnNode(GETFIELD, self, "field_70173_aa", "I"));
                list.add(new InsnNode(ICONST_1));
                list.add(new InsnNode(IADD));
                list.add(new FieldInsnNode(PUTFIELD, self, "corvid$infoTick", "I"));
                list.add(vanilla);
                list.add(new FrameNode(F_NEW, 1, new Object[] {self}, 0, new Object[0]));
                m.instructions.insert(list);
                ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                node.accept(writer);
                System.out.println("[corvid] players without a tab entry looked up once a tick");
                return writer.toByteArray();
            }
            System.out.println("[corvid] AbstractClientPlayer not as expected; players looked up every call");
            return bytes;
        } catch (Throwable t) {
            System.out.println("[corvid] AbstractClientPlayer left as it was: " + t);
            return bytes;
        }
    }

    /** OpenGlHelper.setClientActiveTexture: the only caller of glClientActiveTexture; a call for the unit already chosen returns. */
    private static byte[] clientTexture(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, ClassReader.EXPAND_FRAMES);
            String cache = "corvid/GlCache";
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (!is(m, "func_77472_b", "setClientActiveTexture", "(I)V")) {
                    continue;
                }
                InsnList list = new InsnList();
                LabelNode set = new LabelNode();
                list.add(new VarInsnNode(ILOAD, 0));
                list.add(new FieldInsnNode(GETSTATIC, cache, "clientTexture", "I"));
                list.add(new JumpInsnNode(IF_ICMPNE, set));
                list.add(new FieldInsnNode(GETSTATIC, cache, "clientTextureSkipped", "J"));
                list.add(new InsnNode(LCONST_1));
                list.add(new InsnNode(LADD));
                list.add(new FieldInsnNode(PUTSTATIC, cache, "clientTextureSkipped", "J"));
                list.add(new InsnNode(RETURN));
                list.add(set);
                list.add(new FrameNode(F_NEW, 1, new Object[] {INTEGER}, 0, new Object[0]));
                list.add(new VarInsnNode(ILOAD, 0));
                list.add(new FieldInsnNode(PUTSTATIC, cache, "clientTexture", "I"));
                m.instructions.insert(list);
                ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                node.accept(writer);
                System.out.println("[corvid] client texture unit remembered");
                return writer.toByteArray();
            }
            System.out.println("[corvid] OpenGlHelper.setClientActiveTexture not found; unit set every call");
            return bytes;
        } catch (Throwable t) {
            System.out.println("[corvid] OpenGlHelper client texture left as it was: " + t);
            return bytes;
        }
    }

    /**
     * RenderGlobal.renderWorldBorder: in each wall's loop, the 1.0 in Math.min(1.0, end - z) and in z += 1.0 become
     * corvid.feature.BorderQuads.step, so a wall is one quad instead of one a block. Only when all eight are found.
     */
    private static byte[] borderQuads(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (!is(m, "func_180449_a", "renderWorldBorder", "(Lnet/minecraft/entity/Entity;F)V")) {
                    continue;
                }
                java.util.List<AbstractInsnNode> ones = new java.util.ArrayList<AbstractInsnNode>();
                int widths = 0, steps = 0;
                for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                    if (insn.getOpcode() != DCONST_1) {
                        continue;
                    }
                    AbstractInsnNode a = insn.getNext(), b = a == null ? null : a.getNext(), c = b == null ? null : b.getNext(),
                            d = c == null ? null : c.getNext();
                    AbstractInsnNode before = insn.getPrevious();
                    if (a != null && b != null && c != null && d != null && a.getOpcode() == DLOAD && b.getOpcode() == DLOAD
                            && c.getOpcode() == DSUB && d instanceof MethodInsnNode && ((MethodInsnNode) d).owner.equals("java/lang/Math")
                            && ((MethodInsnNode) d).name.equals("min")) {
                        ones.add(insn);
                        widths++;
                    } else if (before != null && before.getOpcode() == DLOAD && a != null && a.getOpcode() == DADD && b != null
                            && b.getOpcode() == DSTORE && ((VarInsnNode) before).var == ((VarInsnNode) b).var) {
                        ones.add(insn);
                        steps++;
                    }
                }
                if (widths != 4 || steps != 4) {
                    System.out.println("[corvid] world border not as expected (" + widths + " widths, " + steps + " steps); drawn block by block");
                    return bytes;
                }
                for (AbstractInsnNode insn : ones) {
                    m.instructions.set(insn, new FieldInsnNode(GETSTATIC, "corvid/feature/BorderQuads", "step", "D"));
                }
                ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                node.accept(writer);
                System.out.println("[corvid] world border walls drawn as one quad each");
                return writer.toByteArray();
            }
            return bytes;
        } catch (Throwable t) {
            System.out.println("[corvid] world border left as it was: " + t);
            return bytes;
        }
    }

    private static final java.util.List<String> MODEL_BATCH = java.util.Arrays.asList("net.minecraft.client.renderer.GlStateManager",
            "net.minecraft.client.renderer.OpenGlHelper", "net.minecraft.client.renderer.Tessellator",
            "net.minecraft.client.renderer.WorldVertexBufferUploader", "net.minecraft.client.model.ModelRenderer",
            "net.minecraft.client.renderer.entity.RenderManager", "net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher");
    private static int modelBatchHooks;

    /**
     * corvid.feature.ModelBatch: ModelRenderer.render hands the part to the batch, RenderManager.doRenderEntity marks
     * where it may, and every way to OpenGL that matters (GlStateManager, OpenGlHelper, Tessellator, the uploader) draws
     * the batch first. The batch is switched on only once all six hooks are in.
     */
    private static byte[] modelBatch(String className, byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, ClassReader.EXPAND_FRAMES);
            String self = node.name, batch = "corvid/feature/ModelBatch";
            int at = MODEL_BATCH.indexOf(className), changes = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (m.name.startsWith("<")) {
                    continue;
                }
                if (at <= 1 || at == 2 && is(m, "func_78381_a", "draw", "()V")
                        || at == 3 && is(m, "func_181679_a", "draw", "(Lnet/minecraft/client/renderer/WorldRenderer;)V")) {
                    m.instructions.insert(new MethodInsnNode(INVOKESTATIC, batch, "flush", "()V", false));
                    changes++;
                } else if (at == 4 && is(m, "func_78785_a", "render", "(F)V")) {
                    InsnList test = new InsnList();
                    test.add(new VarInsnNode(ALOAD, 0));
                    test.add(new VarInsnNode(FLOAD, 1));
                    test.add(new MethodInsnNode(INVOKESTATIC, batch, "take", "(Lnet/minecraft/client/model/ModelRenderer;F)Z", false));
                    returnIf(m, test, self, FLOAT);
                    changes++;
                } else if (at == 5 && is(m, "func_147939_a", "doRenderEntity", "(Lnet/minecraft/entity/Entity;DDDFFZ)Z")) {
                    for (AbstractInsnNode insn : m.instructions.toArray()) {
                        if (insn.getOpcode() == IRETURN) {
                            m.instructions.insertBefore(insn, new MethodInsnNode(INVOKESTATIC, batch, "exit", "()V", false));
                        }
                    }
                    m.instructions.insert(new MethodInsnNode(INVOKESTATIC, batch, "enter", "()V", false));
                    changes++;
                } else if (at == 6 && is(m, "func_178469_a", "renderTileEntityAt", "(Lnet/minecraft/tileentity/TileEntity;DDDFI)V")) {
                    for (AbstractInsnNode insn : m.instructions.toArray()) {
                        if (insn.getOpcode() == RETURN) {
                            m.instructions.insertBefore(insn, new MethodInsnNode(INVOKESTATIC, batch, "exitTile", "()V", false));
                        }
                    }
                    m.instructions.insert(new MethodInsnNode(INVOKESTATIC, batch, "enterTile", "()V", false));
                    changes++;
                }
            }
            if (changes == 0) {
                System.out.println("[corvid] " + className + " not as expected; entity models drawn part by part");
                return bytes;
            }
            modelBatchHooks |= 1 << at;
            if ((modelBatchHooks & 63) == 63) {
                System.setProperty("corvid.modelBatchHooked", "true");
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            System.out.println("[corvid] entity model batch hooked in " + className + " (" + changes + ")");
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] " + className + " left as it was; entity models drawn part by part: " + t);
            return bytes;
        }
    }

    /** Armour glints and biped models through ModelBatch's armor, glint, push and pop. */
    private static byte[] wornModels(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, ClassReader.EXPAND_FRAMES);
            String to = "corvid/feature/ModelBatch", gl = "net/minecraft/client/renderer/GlStateManager", model = "net/minecraft/client/model/ModelBase",
                    args = "Lnet/minecraft/entity/Entity;FFFFFF)V";
            boolean waits = false;
            int changes = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                boolean layer = m.name.equals("func_177182_a") || m.name.equals("renderLayer"), glint = m.name.equals("func_177183_a") || m.name.equals("renderGlint");
                if (node.name.endsWith("LayerArmorBase") && (layer || glint)) {
                    changes += redirect(m, INVOKEVIRTUAL, model, "func_78088_a", "render", to, layer ? "armor" : "glint", "(L" + model + ";" + args);
                    if (layer) {
                        String living = "net/minecraft/client/renderer/entity/RendererLivingEntity", texture = "Lnet/minecraft/util/ResourceLocation;)V";
                        changes += redirect(m, INVOKEVIRTUAL, living, "func_110776_a", "bindTexture", to, "armorTexture", "(L" + living + ";" + texture);
                        changes += redirect(m, INVOKESTATIC, gl, "func_179131_c", "color", to, "armorColor", "(FFFF)V");
                    }
                    if (glint) {
                        String living = "net/minecraft/entity/EntityLivingBase";
                        InsnList test = new InsnList();
                        test.add(new VarInsnNode(ALOAD, 2));
                        test.add(new MethodInsnNode(INVOKESTATIC, to, "glintLater", "(L" + model + ";)Z", false));
                        returnIf(m, test, node.name, living, model, FLOAT, FLOAT, FLOAT, FLOAT, FLOAT, FLOAT, FLOAT);
                        waits = true;
                    }
                } else if (is(m, "func_78088_a", "render", "(" + args)) {
                    changes += redirect(m, INVOKESTATIC, gl, "func_179121_F", "popMatrix", to, "pop", "()V");
                    for (AbstractInsnNode insn : m.instructions.toArray()) {
                        if (insn.getOpcode() == INVOKESTATIC && ((MethodInsnNode) insn).owner.equals(gl)
                                && (((MethodInsnNode) insn).name.equals("func_179094_E") || ((MethodInsnNode) insn).name.equals("pushMatrix"))) {
                            m.instructions.insertBefore(insn, new VarInsnNode(ALOAD, 0));
                            m.instructions.insertBefore(insn, new VarInsnNode(ALOAD, 1));
                            m.instructions.set(insn, new MethodInsnNode(INVOKESTATIC, to, "push", "(L" + model + ";Lnet/minecraft/entity/Entity;)V", false));
                            changes++;
                        }
                    }
                }
            }
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (!waits || !is(m, "func_177141_a", "doRenderLayer", "(Lnet/minecraft/entity/EntityLivingBase;FFFFFFF)V")) {
                    continue;
                }
                for (AbstractInsnNode insn : m.instructions.toArray()) {
                    if (insn.getOpcode() >= ICONST_1 && insn.getOpcode() <= ICONST_4 && insn.getNext() instanceof MethodInsnNode) {
                        m.instructions.insert(insn, new MethodInsnNode(INVOKESTATIC, to, "slot", "(I)I", false));
                        changes++;
                    }
                }
                m.instructions.insert(new MethodInsnNode(INVOKESTATIC, to, "armorStart", "()V", false));
                for (AbstractInsnNode insn : m.instructions.toArray()) {
                    if (insn.getOpcode() == RETURN) {
                        InsnList list = new InsnList();
                        list.add(new VarInsnNode(ALOAD, 1));
                        list.add(new VarInsnNode(FLOAD, 4));
                        list.add(new MethodInsnNode(INVOKESTATIC, to, "glints", "(Lnet/minecraft/entity/EntityLivingBase;F)V", false));
                        m.instructions.insertBefore(insn, list);
                        changes++;
                    }
                }
            }
            System.out.println("[corvid] " + node.name + " worn model hooks: " + changes);
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] worn models left as they were: " + t);
            return bytes;
        }
    }

    /** GuiScreenResourcePacks.drawScreen: the "(Place resource pack files here)" line under the buttons draws an empty string. */
    private static byte[] noFolderInfo(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        int n = 0;
        for (Object o : node.methods) {
            for (AbstractInsnNode insn : ((MethodNode) o).instructions.toArray()) {
                if (insn instanceof LdcInsnNode && "resourcePack.folderInfo".equals(((LdcInsnNode) insn).cst)) {
                    ((LdcInsnNode) insn).cst = "";
                    n++;
                }
            }
        }
        System.out.println("[corvid] resource pack folder hint removed (" + n + ")");
        if (n == 0) {
            return bytes;
        }
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    /** RenderEntityItem.func_177077_a starts by asking ItemPhysics.place, and returns its answer unless it is -1. */
    private static byte[] itemPhysics(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, ClassReader.EXPAND_FRAMES);
            String desc = "(Lnet/minecraft/entity/item/EntityItem;DDDFLnet/minecraft/client/resources/model/IBakedModel;)I";
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (m.name.equals("func_177078_a") && m.desc.equals("(Lnet/minecraft/item/ItemStack;)I")) {
                    // How many copies of a stack to draw: Visuals' Unstacked Items has the last word.
                    for (AbstractInsnNode insn : m.instructions.toArray()) {
                        if (insn.getOpcode() == IRETURN) {
                            m.instructions.insertBefore(insn, new MethodInsnNode(INVOKESTATIC, "corvid/feature/Visuals", "itemCopies", "(I)I", false));
                        }
                    }
                    System.out.println("[corvid] dropped stack copies hooked");
                }
            }
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (!m.name.equals("func_177077_a") || !m.desc.equals(desc)) {
                    continue;
                }
                int local = m.maxLocals;
                InsnList list = new InsnList();
                LabelNode vanilla = new LabelNode();
                list.add(new VarInsnNode(ALOAD, 1));
                list.add(new VarInsnNode(DLOAD, 2));
                list.add(new VarInsnNode(DLOAD, 4));
                list.add(new VarInsnNode(DLOAD, 6));
                list.add(new VarInsnNode(FLOAD, 8));
                list.add(new VarInsnNode(ALOAD, 9));
                list.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/ItemPhysics", "place", desc, false));
                list.add(new VarInsnNode(ISTORE, local));
                list.add(new VarInsnNode(ILOAD, local));
                list.add(new JumpInsnNode(IFLT, vanilla));
                list.add(new VarInsnNode(ILOAD, local));
                list.add(new InsnNode(IRETURN));
                list.add(vanilla);
                list.add(new FrameNode(F_NEW, 7, new Object[] {node.name, "net/minecraft/entity/item/EntityItem", DOUBLE, DOUBLE, DOUBLE, FLOAT,
                    "net/minecraft/client/resources/model/IBakedModel"}, 0, new Object[0]));
                m.instructions.insert(list);
                ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                node.accept(writer);
                System.out.println("[corvid] item physics hooked");
                return writer.toByteArray();
            }
            System.out.println("[corvid] RenderEntityItem not as expected; no item physics");
            return bytes;
        } catch (Throwable t) {
            System.out.println("[corvid] RenderEntityItem left as it was: " + t);
            return bytes;
        }
    }

    /** In method `method`, every read of field `field` becomes a call to owner.name(the object) with descriptor desc. */
    private static byte[] replaceField(byte[] bytes, String method, String field, String owner, String name, String desc) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            int changes = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (!m.name.equals(method)) {
                    continue;
                }
                for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                    if (insn.getOpcode() == GETFIELD && ((FieldInsnNode) insn).name.equals(field)) {
                        MethodInsnNode call = new MethodInsnNode(INVOKESTATIC, owner, name, desc, false);
                        m.instructions.set(insn, call);
                        insn = call;
                        changes++;
                    }
                }
            }
            if (changes == 0) {
                System.out.println("[corvid] " + node.name + "." + method + " has no " + field + "; " + name + " not hooked");
                return bytes;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            System.out.println("[corvid] " + name + " in " + node.name + " (" + changes + ")");
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] " + name + " not hooked: " + t);
            return bytes;
        }
    }

    private static final java.util.Set<String> CHAT_LIMITS = new java.util.HashSet<String>(java.util.Arrays.asList(
            "net.minecraft.client.gui.GuiNewChat", "net.minecraft.client.gui.GuiChat",
            "net.minecraft.network.play.client.C01PacketChatMessage", "net.minecraft.client.entity.EntityPlayerSP"));

    /**
     * Chat's limits through corvid.feature.Chat: the 100 lines of history (GuiNewChat.setChatLine), the 100 letters of
     * a message (GuiChat's input, C01PacketChatMessage), the vanilla font while chat is drawn, and a server closing chat
     * (EntityPlayerSP.closeScreenAndDropStack).
     */
    private static byte[] chatLimits(String transformedName, byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, ClassReader.EXPAND_FRAMES);
            int changes = 0;
            String chat = "corvid/feature/Chat";
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                String limit = null;
                if (transformedName.endsWith("GuiNewChat") && m.name.equals("func_146237_a")) {
                    limit = "history";
                } else if (transformedName.endsWith("GuiChat") && m.name.equals("func_73866_w_")
                        || transformedName.endsWith("C01PacketChatMessage") && (m.name.equals("<init>") || m.name.equals("func_148837_a"))) {
                    limit = "maxLength";
                }
                if (limit != null) {
                    for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                        if (insn.getOpcode() == BIPUSH && ((IntInsnNode) insn).operand == 100) {
                            MethodInsnNode call = new MethodInsnNode(INVOKESTATIC, chat, limit, "()I", false);
                            m.instructions.set(insn, call);
                            insn = call;
                            changes++;
                        }
                    }
                }
                if (transformedName.endsWith("GuiNewChat") && (m.name.equals("func_146230_a") || m.name.equals("func_146237_a"))) {
                    for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                        if (insn.getOpcode() == RETURN) {
                            m.instructions.insertBefore(insn, new InsnNode(ICONST_0));
                            m.instructions.insertBefore(insn, new MethodInsnNode(INVOKESTATIC, chat, "drawing", "(Z)V", false));
                        }
                    }
                    InsnList start = new InsnList();
                    start.add(new InsnNode(ICONST_1));
                    start.add(new MethodInsnNode(INVOKESTATIC, chat, "drawing", "(Z)V", false));
                    m.instructions.insert(start);
                    changes++;
                }
                if (transformedName.endsWith("GuiNewChat") && m.name.equals("func_146236_a")) {
                    InsnList list = new InsnList();
                    list.add(new VarInsnNode(ILOAD, 2));
                    list.add(new MethodInsnNode(INVOKESTATIC, chat, "mouse", "(I)I", false));
                    list.add(new VarInsnNode(ISTORE, 2));
                    m.instructions.insert(list);
                    changes++;
                }
                if (transformedName.endsWith("EntityPlayerSP") && m.name.equals("func_175159_q") && m.desc.equals("()V")) {
                    InsnList list = new InsnList();
                    LabelNode go = new LabelNode();
                    list.add(new MethodInsnNode(INVOKESTATIC, chat, "keepOpen", "()Z", false));
                    list.add(new JumpInsnNode(IFEQ, go));
                    list.add(new InsnNode(RETURN));
                    list.add(go);
                    list.add(new FrameNode(F_NEW, 1, new Object[] {node.name}, 0, new Object[0]));
                    m.instructions.insert(list);
                    changes++;
                }
            }
            if (changes == 0) {
                System.out.println("[corvid] " + transformedName + " not as expected; chat keeps its vanilla limits");
                return bytes;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            System.out.println("[corvid] chat limits in " + transformedName + " (" + changes + ")");
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] " + transformedName + " chat limits left as they were: " + t);
            return bytes;
        }
    }

    /**
     * RendererLivingEntity.setBrightness: the hurt colour's four constants (1, 0, 0, 0.3), put in the brightness
     * buffer and, with OptiFine's shaders, given to Shaders.setEntityColor, come from HitColor.
     */
    private static byte[] hitColor(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            int changes = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (!m.name.equals("func_177092_a")) {
                    continue;
                }
                java.util.List<AbstractInsnNode> consts = new java.util.ArrayList<AbstractInsnNode>();
                for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                    if (insn.getOpcode() == FCONST_0 || insn.getOpcode() == FCONST_1
                            || insn.getOpcode() == LDC && Float.valueOf(0.3f).equals(((LdcInsnNode) insn).cst)) {
                        consts.add(insn);
                    } else if (insn instanceof MethodInsnNode || insn instanceof FieldInsnNode || insn.getOpcode() == POP || insn.getOpcode() < 0
                            || insn.getOpcode() == ALOAD) {
                        continue;
                    } else {
                        consts.clear();
                    }
                    int n = consts.size();
                    if (n >= 4 && consts.get(n - 4).getOpcode() == FCONST_1 && consts.get(n - 3).getOpcode() == FCONST_0
                            && consts.get(n - 2).getOpcode() == FCONST_0 && consts.get(n - 1).getOpcode() == LDC) {
                        for (int c = 0; c < 4; c++) {
                            AbstractInsnNode old = consts.get(n - 4 + c);
                            m.instructions.insertBefore(old, new InsnNode(ICONST_0 + c));
                            m.instructions.set(old, new MethodInsnNode(INVOKESTATIC, "corvid/feature/HitColor", "channel", "(I)F", false));
                        }
                        consts.clear();
                        insn = m.instructions.getFirst();
                        changes++;
                    }
                }
            }
            if (changes == 0) {
                System.out.println("[corvid] RendererLivingEntity hurt colour not found; hits flash vanilla red");
                return bytes;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            System.out.println("[corvid] hit colour at " + changes + " sites");
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] RendererLivingEntity hit colour left as it was: " + t);
            return bytes;
        }
    }

    /** The grey labels of every vanilla container go through Menus.label, which lights them on a resource pack's dark containers. */
    private static byte[] containerLabels(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            int changes = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (!is(m, "func_146979_b", "drawGuiContainerForegroundLayer", "(II)V")) {
                    continue;
                }
                for (AbstractInsnNode insn : m.instructions.toArray()) {
                    if (insn instanceof LdcInsnNode && Integer.valueOf(4210752).equals(((LdcInsnNode) insn).cst)) {
                        m.instructions.insert(insn, new MethodInsnNode(INVOKESTATIC, "corvid/theme/Menus", "label", "(I)I", false));
                        changes++;
                    }
                }
            }
            if (changes == 0) {
                return bytes;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] container labels left out: " + t);
            return bytes;
        }
    }

    /** The rectangles behind tooltips go through theme/Tooltips. */
    private static byte[] tooltips(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            String to = "corvid/theme/Tooltips";
            int changes = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                int lines = -1;
                for (AbstractInsnNode insn : m.instructions.toArray()) {
                    if (!(insn instanceof MethodInsnNode)) {
                        continue;
                    }
                    MethodInsnNode call = (MethodInsnNode) insn;
                    if (call.name.equals("getTooltipLines") && call.getNext().getOpcode() == ASTORE) {
                        lines = ((VarInsnNode) call.getNext()).var;
                    } else if (m.name.equals("drawHoveringText") && call.name.equals("drawGradientRect") && call.desc.equals("(IIIIIII)V")) {
                        m.instructions.set(insn, new MethodInsnNode(INVOKESTATIC, to, "rect", "(IIIIIII)V", false));
                        changes++;
                    } else if (call.getOpcode() == INVOKESTATIC && call.desc.equals("(IIIII)V")) {
                        if (m.name.equals("drawTooltips") && lines >= 0) {
                            m.instructions.insertBefore(insn, new VarInsnNode(ALOAD, lines));
                            m.instructions.set(insn, new MethodInsnNode(INVOKESTATIC, to, "optifine", "(IIIII[Ljava/lang/String;)V", false));
                            changes++;
                        } else if (m.name.equals("drawRectBorder")) {
                            m.instructions.set(insn, new MethodInsnNode(INVOKESTATIC, to, "optifineEdge", "(IIIII)V", false));
                            changes++;
                        }
                    }
                }
            }
            System.out.println("[corvid] " + node.name + " tooltip hooks: " + changes);
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] tooltips left as they were: " + t);
            return bytes;
        }
    }

    /** GuiInventory.drawEntityOnScreen (inventories, the horse's too): SkinLayers.onScreen(true) first, onScreen(false) before it returns. */
    private static byte[] playerOnScreen(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            int changes = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (!is(m, "func_147046_a", "drawEntityOnScreen", "(IIIFFLnet/minecraft/entity/EntityLivingBase;)V")) {
                    continue;
                }
                for (AbstractInsnNode insn : m.instructions.toArray()) {
                    if (insn.getOpcode() == RETURN) {
                        m.instructions.insertBefore(insn, new InsnNode(ICONST_0));
                        m.instructions.insertBefore(insn, new MethodInsnNode(INVOKESTATIC, "corvid/feature/SkinLayers", "onScreen", "(Z)V", false));
                    }
                }
                InsnList start = new InsnList();
                start.add(new InsnNode(ICONST_1));
                start.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/SkinLayers", "onScreen", "(Z)V", false));
                m.instructions.insert(start);
                changes++;
            }
            System.out.println("[corvid] inventory player hooks: " + changes);
            if (changes == 0) {
                return bytes;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] inventory player left as it was: " + t);
            return bytes;
        }
    }

    /** GuiSlot's dirt bands and list background: the menus' sky instead (theme/Menus.slotBand, slotBack). */
    private static byte[] slotSky(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            int changes = 0;
            String self = "net/minecraft/client/gui/GuiSlot";
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (is(m, "func_148136_c", "overlayBackground", "(IIII)V")) {
                    InsnList test = new InsnList();
                    test.add(new VarInsnNode(ILOAD, 1));
                    test.add(new VarInsnNode(ILOAD, 2));
                    test.add(new MethodInsnNode(INVOKESTATIC, "corvid/theme/Menus", "slotBand", "(II)Z", false));
                    returnIf(m, test, self, INTEGER, INTEGER, INTEGER, INTEGER);
                    changes++;
                } else if (m.name.equals("drawContainerBackground") && m.desc.equals("(Lnet/minecraft/client/renderer/Tessellator;)V")) {
                    InsnList test = new InsnList();
                    test.add(new VarInsnNode(ALOAD, 0));
                    test.add(new MethodInsnNode(INVOKESTATIC, "corvid/theme/Menus", "slotBack", "(Ljava/lang/Object;)Z", false));
                    returnIf(m, test, self, "net/minecraft/client/renderer/Tessellator");
                    changes++;
                }
            }
            System.out.println("[corvid] list sky hooks: " + changes);
            if (changes == 0) {
                return bytes;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] list sky left out: " + t);
            return bytes;
        }
    }

    /** The picture of an empty slot goes through SlotIcons.draw. */
    private static byte[] slotIcons(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        int changes = 0;
        for (Object o : node.methods) {
            if (is((MethodNode) o, "func_146977_a", "drawSlot", "(Lnet/minecraft/inventory/Slot;)V")) {
                changes += redirect((MethodNode) o, INVOKEVIRTUAL, node.name, "func_175175_a", "drawTexturedModalRect", "corvid/theme/SlotIcons", "draw",
                        "(Lnet/minecraft/client/gui/Gui;IILnet/minecraft/client/renderer/texture/TextureAtlasSprite;II)V");
            }
        }
        System.out.println("[corvid] pictures of empty slots: " + changes);
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    /** The pictures `method` draws go through ServerIcons.`to`, which draws Corvid's for some. */
    private static byte[] serverIcons(byte[] bytes, String method, String to) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        int changes = 0;
        for (Object o : node.methods) {
            if (((MethodNode) o).name.equals(method)) {
                changes += redirect((MethodNode) o, INVOKESTATIC, "net/minecraft/client/gui/Gui", "func_146110_a", "drawModalRectWithCustomSizedTexture",
                        "corvid/theme/ServerIcons", to, "(IIFFIIFF)V");
                changes += redirect((MethodNode) o, INVOKESTATIC, "net/minecraft/client/gui/Gui", "func_73734_a", "drawRect",
                        "corvid/theme/ServerIcons", "dim", "(IIIII)V");
            }
        }
        System.out.println("[corvid] server list icons in " + node.name + ": " + changes);
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    /** More room on a page of Minecraft's: in `method`, each first number of a pair becomes the second, `expected` times in all. */
    private static byte[] roomy(byte[] bytes, String method, int expected, int... pairs) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        int changes = 0;
        for (Object o : node.methods) {
            MethodNode m = (MethodNode) o;
            for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null && m.name.equals(method); insn = insn.getNext()) {
                for (int i = 0; insn.getOpcode() == BIPUSH && i < pairs.length; i += 2) {
                    if (((IntInsnNode) insn).operand == pairs[i]) {
                        ((IntInsnNode) insn).operand = pairs[i + 1];
                        changes++;
                        break;
                    }
                }
            }
        }
        System.out.println("[corvid] more room in " + node.name + ": " + changes);
        if (changes != expected) {
            return bytes;
        }
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    /**
     * GuiSlot and Forge's GuiScrollingList (theme/Lists): in `draw`, after the scroll is limited, {@code amount =
     * Lists.scroll(this, amount, max)}; in GuiSlot also the rows between pushMatrix and popMatrix, and no drawSlot for
     * rows out of view.
     */
    private static byte[] lists(byte[] bytes, String draw, String limits, String amount) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            String self = node.name;
            boolean slot = !draw.equals("drawScreen");
            int changes = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                for (AbstractInsnNode insn : m.instructions.toArray()) {
                    if (!(insn instanceof MethodInsnNode)) {
                        continue;
                    }
                    MethodInsnNode call = (MethodInsnNode) insn;
                    if (call.name.equals("getEventDWheel")) {
                        AbstractInsnNode half = insn;
                        while (half != null && half.getOpcode() != IDIV) {
                            half = half.getNext();
                        }
                        if (half != null) {
                            m.instructions.insert(half, new MethodInsnNode(INVOKESTATIC, "corvid/theme/Lists", "wheel", "(ILjava/lang/Object;)I", false));
                            m.instructions.insert(half, new VarInsnNode(ALOAD, 0));
                            changes++;
                        }
                    } else if (m.name.equals(draw) && m.desc.equals("(IIF)V") && call.name.equals(limits)) {
                        InsnList list = new InsnList();
                        list.add(new VarInsnNode(ALOAD, 0));
                        list.add(new InsnNode(DUP));
                        list.add(new InsnNode(DUP));
                        list.add(new FieldInsnNode(GETFIELD, self, amount, "F"));
                        list.add(new VarInsnNode(ALOAD, 0));
                        if (slot) {
                            list.add(new MethodInsnNode(INVOKEVIRTUAL, self, "func_148135_f", "()I", false));
                        } else {
                            // As applyScrollLimits works it out.
                            list.add(new MethodInsnNode(INVOKEVIRTUAL, self, "getContentHeight", "()I", false));
                            list.add(new VarInsnNode(ALOAD, 0));
                            list.add(new FieldInsnNode(GETFIELD, self, "top", "I"));
                            list.add(new VarInsnNode(ALOAD, 0));
                            list.add(new FieldInsnNode(GETFIELD, self, "bottom", "I"));
                            list.add(new MethodInsnNode(INVOKESTATIC, "corvid/theme/Lists", "limit", "(III)I", false));
                        }
                        list.add(new MethodInsnNode(INVOKESTATIC, "corvid/theme/Lists", "scroll", "(Ljava/lang/Object;FI)F", false));
                        list.add(new FieldInsnNode(PUTFIELD, self, amount, "F"));
                        m.instructions.insert(insn, list);
                        changes++;
                    } else if (slot && m.name.equals(draw) && call.name.equals("func_148120_b")) {
                        InsnList list = new InsnList();
                        list.add(new VarInsnNode(ALOAD, 0));
                        list.add(new FieldInsnNode(GETFIELD, self, amount, "F"));
                        list.add(new MethodInsnNode(INVOKESTATIC, "corvid/theme/Lists", "push", "(F)V", false));
                        m.instructions.insertBefore(insn, list);
                        m.instructions.insert(insn, new MethodInsnNode(INVOKESTATIC, "net/minecraft/client/renderer/GlStateManager", "func_179121_F", "()V", false));
                        changes++;
                    } else if (slot && m.name.equals("func_148120_b") && call.name.equals("func_178040_a")) {
                        AbstractInsnNode step = insn;
                        while (step != null && step.getOpcode() != IINC) {
                            step = step.getNext();
                        }
                        if (step == null) {
                            continue;
                        }
                        LabelNode next = new LabelNode();
                        InsnList list = new InsnList();
                        list.add(new VarInsnNode(ALOAD, 0));
                        list.add(new MethodInsnNode(INVOKESTATIC, "corvid/theme/Lists", "skips", "(Ljava/lang/Object;)Z", false));
                        list.add(new JumpInsnNode(IFNE, next));
                        m.instructions.insert(insn, list);
                        m.instructions.insertBefore(step, next);
                        m.instructions.insertBefore(step, new FrameNode(F_SAME, 0, null, 0, null));
                        changes++;
                    }
                }
            }
            System.out.println("[corvid] smooth list hooks: " + changes);
            if (changes != (slot ? 4 : 2)) {
                return bytes;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] lists scroll as before: " + t);
            return bytes;
        }
    }

    /** ProgressManager's push, pop and step: each draws a frame of Corvid's loading screen as it returns. */
    private static byte[] loadingSteps(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            int changes = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                boolean hooked = m.name.equals("push") && m.desc.endsWith("Z)Lnet/minecraftforge/fml/common/ProgressManager$ProgressBar;")
                        || m.name.equals("pop") || m.name.equals("step") && m.desc.equals("(Ljava/lang/String;)V");
                if (!hooked) {
                    continue;
                }
                for (AbstractInsnNode insn : m.instructions.toArray()) {
                    if (insn.getOpcode() == RETURN || insn.getOpcode() == ARETURN) {
                        m.instructions.insertBefore(insn, new MethodInsnNode(INVOKESTATIC, "corvid/theme/LoadingScreen", "update", "()V", false));
                        changes++;
                    }
                }
            }
            if (changes == 0) {
                return bytes;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] loading screen steps left out: " + t);
            return bytes;
        }
    }

    /** IntegratedServer.initiateShutdown: its wait for the server thread goes through ServerStop.await, which gives up once that thread is gone. */
    private static byte[] serverStop(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            int changes = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (!(m.name.equals("func_71263_m") || m.name.equals("initiateShutdown")) || !m.desc.equals("()V")) {
                    continue;
                }
                for (AbstractInsnNode insn : m.instructions.toArray()) {
                    if (insn.getOpcode() == INVOKESTATIC && ((MethodInsnNode) insn).owner.equals("com/google/common/util/concurrent/Futures")
                            && ((MethodInsnNode) insn).name.equals("getUnchecked")) {
                        m.instructions.set(insn, new MethodInsnNode(INVOKESTATIC, "corvid/feature/ServerStop", "await",
                                "(Ljava/util/concurrent/Future;)Ljava/lang/Object;", false));
                        changes++;
                    }
                }
            }
            if (changes == 0) {
                System.out.println("[corvid] IntegratedServer.initiateShutdown not as expected; Save and Quit waits as vanilla");
                return bytes;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            System.out.println("[corvid] Save and Quit stops waiting for a server that already stopped");
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] IntegratedServer left as it was: " + t);
            return bytes;
        }
    }

    private static final java.util.List<String> WORLD_LOAD = java.util.Arrays.asList("net.minecraft.server.management.PlayerManager$PlayerInstance",
            "net.minecraft.server.MinecraftServer", "net.minecraft.client.Minecraft", "net.minecraft.world.WorldServer");
    private static final String WORLD_LOAD_HOOKS = "corvid/feature/WorldLoad";

    /**
     * Singleplayer worlds open without waiting for terrain (WorldLoad): new chunks a player is to be sent and the spawn
     * area are queued (PlayerInstance's constructor and removePlayer, MinecraftServer.initialWorldChunkLoad), and Minecraft.launchIntegratedServer looks whether the server is up every 10 ms, not 200. WorldServer.updateBlocks passes over the chunks still queued.
     */
    private static byte[] worldLoad(String transformedName, byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, ClassReader.EXPAND_FRAMES);
            int changes = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                InsnList list = new InsnList();
                LabelNode on = new LabelNode();
                if (node.name.equals("net/minecraft/server/management/PlayerManager$PlayerInstance")
                        && (m.name.equals("<init>") || m.name.equals("func_73252_b"))) {
                    for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                        if (insn.getOpcode() != INVOKEVIRTUAL) {
                            continue;
                        }
                        MethodInsnNode call = (MethodInsnNode) insn;
                        String hook = call.owner.equals("net/minecraft/world/gen/ChunkProviderServer") && call.name.equals("func_73158_c") ? "playerChunk"
                                : call.owner.equals("net/minecraft/world/WorldServer") && call.name.equals("func_72964_e") ? "leavingChunk" : null;
                        if (hook != null && call.desc.equals("(II)Lnet/minecraft/world/chunk/Chunk;")) {
                            MethodInsnNode instead = new MethodInsnNode(INVOKESTATIC, WORLD_LOAD_HOOKS, hook, "(L" + call.owner + ";II)Lnet/minecraft/world/chunk/Chunk;", false);
                            m.instructions.set(call, instead);
                            insn = instead;
                            changes++;
                        }
                    }
                    continue;
                } else if (m.name.equals("func_71222_d") && m.desc.equals("()V")) {
                    list.add(new VarInsnNode(ALOAD, 0));
                    list.add(new MethodInsnNode(INVOKESTATIC, WORLD_LOAD_HOOKS, "skipSpawnLoad", "(Lnet/minecraft/server/MinecraftServer;)Z", false));
                    list.add(new JumpInsnNode(IFEQ, on));
                    list.add(new InsnNode(RETURN));
                    list.add(on);
                    list.add(new FrameNode(F_NEW, 1, new Object[] {node.name}, 0, new Object[0]));
                } else if (m.name.equals("func_147456_g") && m.desc.equals("()V")) {
                    String at = "net/minecraft/world/ChunkCoordIntPair";
                    LabelNode next = null;
                    for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                        if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).name.equals("hasNext")) {
                            AbstractInsnNode back = insn;
                            while (back != null && !(back instanceof LabelNode)) {
                                back = back.getPrevious();
                            }
                            next = (LabelNode) back;
                        } else if (next != null && insn.getOpcode() == ASTORE && insn.getPrevious().getOpcode() == CHECKCAST
                                && ((TypeInsnNode) insn.getPrevious()).desc.equals(at)) {
                            InsnList skip = new InsnList();
                            skip.add(new VarInsnNode(ALOAD, 0));
                            skip.add(new VarInsnNode(ALOAD, ((VarInsnNode) insn).var));
                            skip.add(new MethodInsnNode(INVOKESTATIC, WORLD_LOAD_HOOKS, "queued", "(Lnet/minecraft/world/World;L" + at + ";)Z", false));
                            skip.add(new JumpInsnNode(IFNE, next));
                            m.instructions.insert(insn, skip);
                            changes++;
                        }
                    }
                    continue;
                } else if (m.name.equals("func_71371_a")) {
                    for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                        if (insn instanceof LdcInsnNode && Long.valueOf(200L).equals(((LdcInsnNode) insn).cst)) {
                            ((LdcInsnNode) insn).cst = Long.valueOf(10L);
                            changes++;
                        }
                    }
                    continue;
                } else {
                    continue;
                }
                m.instructions.insert(list);
                changes++;
            }
            if (changes == 0) {
                System.out.println("[corvid] " + transformedName + " not as expected; worlds load as vanilla there");
                return bytes;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            System.out.println("[corvid] worlds open without waiting for terrain: " + changes + " change(s) in " + transformedName);
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] " + transformedName + " left as it was: " + t);
            return bytes;
        }
    }

    /** Texture loading decodes PNGs with Png.read and reads pixels with Pixels.argb: the same images and pixels, faster. */
    private static byte[] fastPixels(String transformedName, byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            int changes = 0;
            for (Object o : node.methods) {
                for (AbstractInsnNode insn = ((MethodNode) o).instructions.getFirst(); insn != null; insn = insn.getNext()) {
                    if (insn.getOpcode() == INVOKEVIRTUAL && ((MethodInsnNode) insn).owner.equals("java/awt/image/BufferedImage")
                            && ((MethodInsnNode) insn).name.equals("getRGB") && ((MethodInsnNode) insn).desc.equals("(IIII[III)[I")) {
                        MethodInsnNode call = (MethodInsnNode) insn;
                        call.setOpcode(INVOKESTATIC);
                        call.owner = "corvid/feature/Pixels";
                        call.name = "argb";
                        call.desc = "(Ljava/awt/image/BufferedImage;IIII[III)[I";
                        changes++;
                    } else if (insn.getOpcode() == INVOKESTATIC && ((MethodInsnNode) insn).owner.equals("javax/imageio/ImageIO")
                            && ((MethodInsnNode) insn).name.equals("read") && ((MethodInsnNode) insn).desc.equals("(Ljava/io/InputStream;)Ljava/awt/image/BufferedImage;")) {
                        ((MethodInsnNode) insn).owner = "corvid/feature/Png";
                        changes++;
                    }
                }
            }
            if (changes == 0) {
                return bytes;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            System.out.println("[corvid] textures decoded and read directly: " + changes + " call(s) in " + transformedName);
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] " + transformedName + " left as it was: " + t);
            return bytes;
        }
    }

    /** OptiFine's shader sources reach OpenGL through ShaderFix.source. */
    private static byte[] shaderSources(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            int changes = 0;
            for (Object o : node.methods) {
                for (AbstractInsnNode insn = ((MethodNode) o).instructions.getFirst(); insn != null; insn = insn.getNext()) {
                    if (insn.getOpcode() == INVOKESTATIC && ((MethodInsnNode) insn).owner.equals("org/lwjgl/opengl/ARBShaderObjects")
                            && ((MethodInsnNode) insn).name.equals("glShaderSourceARB") && ((MethodInsnNode) insn).desc.equals("(ILjava/lang/CharSequence;)V")) {
                        ((MethodInsnNode) insn).owner = "corvid/feature/ShaderFix";
                        ((MethodInsnNode) insn).name = "source";
                        changes++;
                    }
                }
            }
            if (changes == 0) {
                return bytes;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            System.out.println("[corvid] shader sources checked for GLSL 1.20 flat: " + changes + " call(s)");
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] OptiFine shaders left as they were: " + t);
            return bytes;
        }
    }

    /** ShaderPackParser asks ShaderFix whether a file uses a switch. */
    private static byte[] optionScan(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            int changes = 0;
            for (Object o : node.methods) {
                for (AbstractInsnNode insn = ((MethodNode) o).instructions.getFirst(); insn != null; insn = insn.getNext()) {
                    if (insn.getOpcode() == INVOKESTATIC && ((MethodInsnNode) insn).owner.equals("net/optifine/shaders/config/ShaderPackParser")
                            && ((MethodInsnNode) insn).name.equals("isOptionUsed")) {
                        ((MethodInsnNode) insn).owner = "corvid/feature/ShaderFix";
                        ((MethodInsnNode) insn).name = "optionUsed";
                        ((MethodInsnNode) insn).desc = "(Ljava/lang/Object;[Ljava/lang/String;)Z";
                        changes++;
                    }
                }
            }
            if (changes == 0) {
                return bytes;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] OptiFine shader options left as they were: " + t);
            return bytes;
        }
    }

    /** buildPropertyValueTable finds each neighbour state through BlockTables.neighbour instead of a map copy and lookup. */
    private static byte[] blockTables(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            int changes = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (!m.name.equals("func_177235_a") || !m.desc.equals("(Ljava/util/Map;)V")) {
                    continue;
                }
                for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                    AbstractInsnNode next = insn.getNext();
                    if (insn.getOpcode() == INVOKESPECIAL && ((MethodInsnNode) insn).owner.equals(node.name)
                            && ((MethodInsnNode) insn).desc.equals("(Lnet/minecraft/block/properties/IProperty;Ljava/lang/Comparable;)Ljava/util/Map;")
                            && next != null && next.getOpcode() == INVOKEINTERFACE && ((MethodInsnNode) next).owner.equals("java/util/Map")
                            && ((MethodInsnNode) next).name.equals("get")) {
                        m.instructions.remove(next);
                        MethodInsnNode hook = new MethodInsnNode(INVOKESTATIC, "corvid/feature/BlockTables", "neighbour", "(Ljava/util/Map;"
                                + "Lnet/minecraft/block/state/IBlockState;Lnet/minecraft/block/properties/IProperty;Ljava/lang/Comparable;)Ljava/lang/Object;", false);
                        m.instructions.set(insn, hook);
                        insn = hook;
                        changes++;
                    }
                }
            }
            if (changes != 1) {
                System.out.println("[corvid] BlockState$StateImplementation not as expected; block state tables built as vanilla");
                return bytes;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            System.out.println("[corvid] block state tables built by index");
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] block state tables left as vanilla: " + t);
            return bytes;
        }
    }

    private static final String RELOADS = "corvid/feature/Reloads";

    /**
     * Minecraft.refreshResources asks Reloads.defer first; FMLClientHandler.stripSpecialChars and ModelLoader's model
     * sort go through Reloads, which does the same work once instead of per block.
     */
    private static byte[] reloads(String transformedName, byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, ClassReader.EXPAND_FRAMES);
            int changes = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (node.name.equals("net/minecraft/client/Minecraft")) {
                    if (m.name.equals("func_110436_a") && m.desc.equals("()V")) {
                        InsnList list = new InsnList();
                        LabelNode on = new LabelNode();
                        list.add(new MethodInsnNode(INVOKESTATIC, RELOADS, "defer", "()Z", false));
                        list.add(new JumpInsnNode(IFEQ, on));
                        list.add(new InsnNode(RETURN));
                        list.add(on);
                        list.add(new FrameNode(F_NEW, 1, new Object[] {node.name}, 0, new Object[0]));
                        m.instructions.insert(list);
                        changes++;
                    }
                    continue;
                }
                for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                    if (insn.getOpcode() != INVOKESTATIC) {
                        continue;
                    }
                    MethodInsnNode call = (MethodInsnNode) insn;
                    if (m.name.equals("stripSpecialChars") && call.owner.equals("com/google/common/base/CharMatcher") && call.name.equals("anyOf")) {
                        call.owner = RELOADS;
                        changes++;
                    } else if (call.owner.equals("java/util/Collections") && call.name.equals("sort") && call.desc.equals("(Ljava/util/List;Ljava/util/Comparator;)V")) {
                        call.owner = RELOADS;
                        changes++;
                    }
                }
            }
            if (changes == 0) {
                System.out.println("[corvid] " + transformedName + " not as expected; reloads as vanilla there");
                return bytes;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            System.out.println("[corvid] faster resource reloads: " + changes + " change(s) in " + transformedName);
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] " + transformedName + " left as it was: " + t);
            return bytes;
        }
    }

    private static final String SAVE_TICKS = "corvid/feature/SaveTicks";

    private static byte[] saveTicks(String transformedName, byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, ClassReader.EXPAND_FRAMES);
            int changes = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (m.name.equals("func_175712_a") && m.desc.equals("(Lnet/minecraft/world/gen/structure/StructureBoundingBox;Z)Ljava/util/List;")) {
                    InsnList list = new InsnList();
                    LabelNode walk = new LabelNode();
                    list.add(new VarInsnNode(ALOAD, 0));
                    list.add(new VarInsnNode(ALOAD, 1));
                    list.add(new VarInsnNode(ILOAD, 2));
                    list.add(new MethodInsnNode(INVOKESTATIC, SAVE_TICKS, "indexed",
                            "(Lnet/minecraft/world/WorldServer;Lnet/minecraft/world/gen/structure/StructureBoundingBox;Z)Z", false));
                    list.add(new JumpInsnNode(IFEQ, walk));
                    list.add(new MethodInsnNode(INVOKESTATIC, SAVE_TICKS, "answer", "()Ljava/util/List;", false));
                    list.add(new InsnNode(ARETURN));
                    list.add(walk);
                    list.add(new FrameNode(F_NEW, 3, new Object[] {node.name, "net/minecraft/world/gen/structure/StructureBoundingBox", INTEGER},
                            0, new Object[0]));
                    m.instructions.insert(list);
                    changes++;
                } else if (m.name.equals("func_73151_a") && m.desc.equals("(ZLnet/minecraft/util/IProgressUpdate;)Z")
                        || node.name.endsWith("ChunkProviderServer") && m.name.equals("func_73156_b") && m.desc.equals("()Z")) {
                    for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                        if (insn.getOpcode() == IRETURN) {
                            m.instructions.insertBefore(insn, new MethodInsnNode(INVOKESTATIC, SAVE_TICKS, "end", "()V", false));
                        }
                    }
                    m.instructions.insert(new MethodInsnNode(INVOKESTATIC, SAVE_TICKS, m.name.equals("func_73156_b") ? "beginUnload" : "begin", "()V", false));
                    changes++;
                }
            }
            if (changes == 0) {
                System.out.println("[corvid] " + transformedName + " not as expected; chunk saves walk block updates as vanilla");
                return bytes;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            System.out.println("[corvid] chunk saves split block updates by chunk in " + transformedName);
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] " + transformedName + " left as it was: " + t);
            return bytes;
        }
    }

    /** Render.doRenderShadowAndFire: {@code if (Visuals.noShadow(entity)) return;} first. */
    private static byte[] culledShadows(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, ClassReader.EXPAND_FRAMES);
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (!m.name.equals("func_76979_b") || !m.desc.equals("(Lnet/minecraft/entity/Entity;DDDFF)V")) {
                    continue;
                }
                InsnList list = new InsnList();
                LabelNode go = new LabelNode();
                list.add(new VarInsnNode(ALOAD, 1));
                list.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/Visuals", "noShadow", "(Lnet/minecraft/entity/Entity;)Z", false));
                list.add(new JumpInsnNode(IFEQ, go));
                list.add(new InsnNode(RETURN));
                list.add(go);
                list.add(new FrameNode(F_NEW, 7, new Object[] {node.name, "net/minecraft/entity/Entity", DOUBLE, DOUBLE, DOUBLE, FLOAT, FLOAT}, 0,
                        new Object[0]));
                m.instructions.insert(list);
                ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                node.accept(writer);
                System.out.println("[corvid] entity culling: no shadow under culled players");
                return writer.toByteArray();
            }
            System.out.println("[corvid] Render.doRenderShadowAndFire not found; culled players keep their shadow");
            return bytes;
        } catch (Throwable t) {
            System.out.println("[corvid] Render shadows left as they were: " + t);
            return bytes;
        }
    }

    /** RendererLivingEntity.doRender: {@code if (Visuals.nameOnly(entity)) { renderName(entity, x, y, z); return; }} first. */
    private static byte[] culledNames(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, ClassReader.EXPAND_FRAMES);
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (is(m, "func_177067_a", "renderName", "(Lnet/minecraft/entity/EntityLivingBase;DDD)V")) {
                    // A sneaking player's name is drawn right there, not by renderLivingLabel.
                    InsnList test = new InsnList();
                    test.add(new VarInsnNode(ALOAD, 1));
                    test.add(new VarInsnNode(DLOAD, 2));
                    test.add(new VarInsnNode(DLOAD, 4));
                    test.add(new VarInsnNode(DLOAD, 6));
                    test.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/NameTags", "sneakingNear", "(Lnet/minecraft/entity/Entity;DDD)Z", false));
                    returnIf(m, test, node.name, "net/minecraft/entity/EntityLivingBase", DOUBLE, DOUBLE, DOUBLE);
                }
            }
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (!m.name.equals("func_76986_a") || !m.desc.equals("(Lnet/minecraft/entity/EntityLivingBase;DDDFF)V")) {
                    continue;
                }
                InsnList list = new InsnList();
                LabelNode go = new LabelNode();
                list.add(new VarInsnNode(ALOAD, 1));
                list.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/Visuals", "nameOnly", "(Lnet/minecraft/entity/Entity;)Z", false));
                list.add(new JumpInsnNode(IFEQ, go));
                list.add(new VarInsnNode(ALOAD, 0));
                list.add(new VarInsnNode(ALOAD, 1));
                list.add(new VarInsnNode(DLOAD, 2));
                list.add(new VarInsnNode(DLOAD, 4));
                list.add(new VarInsnNode(DLOAD, 6));
                list.add(new MethodInsnNode(INVOKEVIRTUAL, "net/minecraft/client/renderer/entity/Render", "func_177067_a",
                        "(Lnet/minecraft/entity/Entity;DDD)V", false));
                list.add(new InsnNode(RETURN));
                list.add(go);
                list.add(new FrameNode(F_NEW, 7, new Object[] {node.name, "net/minecraft/entity/EntityLivingBase", DOUBLE, DOUBLE, DOUBLE, FLOAT,
                        FLOAT}, 0, new Object[0]));
                m.instructions.insert(list);
                for (AbstractInsnNode insn : m.instructions.toArray()) {
                    if (insn.getOpcode() == INVOKESTATIC && ((MethodInsnNode) insn).name.equals("func_179129_p")) {
                        m.instructions.insertBefore(insn, new VarInsnNode(ALOAD, 1));
                        m.instructions.set(insn, new MethodInsnNode(INVOKESTATIC, "corvid/feature/Visuals", "cullModel", "(Lnet/minecraft/entity/Entity;)V", false));
                        System.setProperty("corvid.insideHooked", "true");
                    }
                }
                ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                node.accept(writer);
                System.out.println("[corvid] entity culling: players behind blocks drawn as their name tag");
                return writer.toByteArray();
            }
            System.out.println("[corvid] RendererLivingEntity.doRender not found; players are never culled");
            return bytes;
        } catch (Throwable t) {
            System.out.println("[corvid] RendererLivingEntity culled names left out: " + t);
            return bytes;
        }
    }

    /** RendererLivingEntity.renderName: entity.getDisplayName().getFormattedText() through DisplayNames, once a tick. */
    private static byte[] displayNames(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            int changes = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (!m.name.equals("func_177067_a")) {
                    continue;
                }
                for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                    AbstractInsnNode next = insn.getNext();
                    if (insn.getOpcode() == INVOKEVIRTUAL && ((MethodInsnNode) insn).name.equals("func_145748_c_")
                            && ((MethodInsnNode) insn).desc.equals("()Lnet/minecraft/util/IChatComponent;")
                            && next != null && next.getOpcode() == INVOKEINTERFACE && ((MethodInsnNode) next).name.equals("func_150254_d")) {
                        MethodInsnNode call = new MethodInsnNode(INVOKESTATIC, "corvid/feature/DisplayNames", "formatted",
                                "(Lnet/minecraft/entity/Entity;)Ljava/lang/String;", false);
                        m.instructions.remove(next);
                        m.instructions.set(insn, call);
                        insn = call;
                        changes++;
                    }
                }
            }
            if (changes == 0) {
                System.out.println("[corvid] RendererLivingEntity.renderName not as expected; names over heads built every frame");
                return bytes;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            System.out.println("[corvid] names over heads built once a tick (" + changes + ")");
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] RendererLivingEntity names left as they were: " + t);
            return bytes;
        }
    }

    private static byte[] corpseNames(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            int changes = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (!m.name.equals("func_77043_a")) {
                    continue;
                }
                for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                    if (insn.getOpcode() == INVOKEVIRTUAL && ((MethodInsnNode) insn).name.equals("func_70005_c_")
                            && ((MethodInsnNode) insn).desc.equals("()Ljava/lang/String;")) {
                        MethodInsnNode call = new MethodInsnNode(INVOKESTATIC, "corvid/feature/Watchers", "corpseName",
                                "(Lnet/minecraft/entity/Entity;)Ljava/lang/String;", false);
                        m.instructions.set(insn, call);
                        insn = call;
                        changes++;
                    }
                }
            }
            if (changes == 0) {
                System.out.println("[corvid] RendererLivingEntity not as expected; names looked up as before");
                return bytes;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            System.out.println("[corvid] Dinnerbone check skips mobs without a name (" + changes + " sites)");
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] RendererLivingEntity left as it was: " + t);
            return bytes;
        }
    }

    private static byte[] dataWatcher(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, ClassReader.EXPAND_FRAMES);
            String entry = "L" + node.name + "$WatchableObject;";
            boolean fields = false;
            for (Object o : node.fields) {
                org.objectweb.asm.tree.FieldNode f = (org.objectweb.asm.tree.FieldNode) o;
                fields |= f.name.equals("field_75695_b") && f.desc.equals("Ljava/util/Map;");
            }
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (fields && m.name.equals("func_75691_i") && m.desc.equals("(I)" + entry)) {
                    InsnList list = new InsnList();
                    LabelNode locked = new LabelNode();
                    list.add(new VarInsnNode(ALOAD, 0));
                    list.add(new FieldInsnNode(GETFIELD, node.name, "field_151511_a", "Lnet/minecraft/entity/Entity;"));
                    list.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/Watchers", "lockFree", "(Lnet/minecraft/entity/Entity;)Z", false));
                    list.add(new JumpInsnNode(IFEQ, locked));
                    // By id from an array filled as entries are read: entries are never replaced, only their values.
                    node.fields.add(new org.objectweb.asm.tree.FieldNode(ACC_PRIVATE, "corvid$ids", "[Ljava/lang/Object;", null, null));
                    LabelNode miss = new LabelNode();
                    list.add(new VarInsnNode(ALOAD, 0));
                    list.add(new FieldInsnNode(GETFIELD, node.name, "corvid$ids", "[Ljava/lang/Object;"));
                    list.add(new VarInsnNode(ILOAD, 1));
                    list.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/Watchers", "byId", "([Ljava/lang/Object;I)Ljava/lang/Object;", false));
                    list.add(new InsnNode(DUP));
                    list.add(new JumpInsnNode(IFNULL, miss));
                    list.add(new TypeInsnNode(CHECKCAST, node.name + "$WatchableObject"));
                    list.add(new InsnNode(ARETURN));
                    list.add(miss);
                    list.add(new FrameNode(F_NEW, 2, new Object[] {node.name, INTEGER}, 1, new Object[] {"java/lang/Object"}));
                    list.add(new InsnNode(POP));
                    list.add(new VarInsnNode(ALOAD, 0));
                    list.add(new VarInsnNode(ALOAD, 0));
                    list.add(new FieldInsnNode(GETFIELD, node.name, "corvid$ids", "[Ljava/lang/Object;"));
                    list.add(new VarInsnNode(ALOAD, 0));
                    list.add(new FieldInsnNode(GETFIELD, node.name, "field_75695_b", "Ljava/util/Map;"));
                    list.add(new VarInsnNode(ILOAD, 1));
                    list.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/Watchers", "remember", "([Ljava/lang/Object;Ljava/util/Map;I)[Ljava/lang/Object;", false));
                    list.add(new FieldInsnNode(PUTFIELD, node.name, "corvid$ids", "[Ljava/lang/Object;"));
                    list.add(new VarInsnNode(ALOAD, 0));
                    list.add(new FieldInsnNode(GETFIELD, node.name, "field_75695_b", "Ljava/util/Map;"));
                    list.add(new VarInsnNode(ILOAD, 1));
                    list.add(new MethodInsnNode(INVOKESTATIC, "java/lang/Integer", "valueOf", "(I)Ljava/lang/Integer;", false));
                    list.add(new MethodInsnNode(INVOKEINTERFACE, "java/util/Map", "get", "(Ljava/lang/Object;)Ljava/lang/Object;", true));
                    list.add(new TypeInsnNode(CHECKCAST, node.name + "$WatchableObject"));
                    list.add(new InsnNode(ARETURN));
                    list.add(locked);
                    list.add(new FrameNode(F_NEW, 2, new Object[] {node.name, INTEGER}, 0, new Object[0]));
                    m.instructions.insert(list);
                    boolean flat = flatBytes(node);
                    ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                    node.accept(writer);
                    System.out.println("[corvid] entity data read without a lock on the client thread, flags kept in place: " + flat);
                    return writer.toByteArray();
                }
            }
            System.out.println("[corvid] DataWatcher not as expected; left as it was");
            return bytes;
        } catch (Throwable t) {
            System.out.println("[corvid] DataWatcher left as it was: " + t);
            return bytes;
        }
    }

    /**
     * DataWatcher.getWatchableObjectByte: ids 0 to 15 (an entity's flags, asked several times a frame) also kept in two longs
     * of the watcher itself, corvid$has telling which. Each time one of its entries is set, all are forgotten.
     */
    private static boolean flatBytes(ClassNode node) {
        MethodNode read = null;
        java.util.List<AbstractInsnNode> sets = new java.util.ArrayList<AbstractInsnNode>();
        java.util.List<MethodNode> in = new java.util.ArrayList<MethodNode>();
        for (Object o : node.methods) {
            MethodNode m = (MethodNode) o;
            if (m.name.equals("func_75683_a") && m.desc.equals("(I)B")) {
                read = m;
            }
            for (AbstractInsnNode insn : m.instructions.toArray()) {
                if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).owner.equals(node.name + "$WatchableObject")
                        && ((MethodInsnNode) insn).name.equals("func_75673_a")) {
                    if ((m.access & ACC_STATIC) != 0) {
                        return false;
                    }
                    sets.add(insn);
                    in.add(m);
                }
            }
        }
        if (read == null || sets.size() != 2) {
            return false;
        }
        node.fields.add(new org.objectweb.asm.tree.FieldNode(ACC_PRIVATE, "corvid$has", "I", null, null));
        node.fields.add(new org.objectweb.asm.tree.FieldNode(ACC_PRIVATE, "corvid$low", "J", null, null));
        node.fields.add(new org.objectweb.asm.tree.FieldNode(ACC_PRIVATE, "corvid$high", "J", null, null));
        for (int i = 0; i < sets.size(); i++) {
            InsnList forget = new InsnList();
            forget.add(new VarInsnNode(ALOAD, 0));
            forget.add(new InsnNode(ICONST_0));
            forget.add(new FieldInsnNode(PUTFIELD, node.name, "corvid$has", "I"));
            in.get(i).instructions.insert(sets.get(i), forget);
        }
        InsnList first = new InsnList();
        LabelNode miss = new LabelNode();
        first.add(new VarInsnNode(ALOAD, 0));
        first.add(new FieldInsnNode(GETFIELD, node.name, "corvid$has", "I"));
        first.add(new VarInsnNode(ILOAD, 1));
        first.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/Watchers", "has", "(II)Z", false));
        first.add(new JumpInsnNode(IFEQ, miss));
        first.add(new VarInsnNode(ALOAD, 0));
        first.add(new FieldInsnNode(GETFIELD, node.name, "corvid$low", "J"));
        first.add(new VarInsnNode(ALOAD, 0));
        first.add(new FieldInsnNode(GETFIELD, node.name, "corvid$high", "J"));
        first.add(new VarInsnNode(ILOAD, 1));
        first.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/Watchers", "value", "(JJI)B", false));
        first.add(new InsnNode(IRETURN));
        first.add(miss);
        first.add(new FrameNode(F_NEW, 2, new Object[] {node.name, INTEGER}, 0, new Object[0]));
        for (AbstractInsnNode insn : read.instructions.toArray()) {
            if (insn.getOpcode() != IRETURN) {
                continue;
            }
            InsnList keep = new InsnList();
            LabelNode done = new LabelNode();
            keep.add(new VarInsnNode(ISTORE, 2));
            keep.add(new VarInsnNode(ALOAD, 0));
            keep.add(new FieldInsnNode(GETFIELD, node.name, "field_151511_a", "Lnet/minecraft/entity/Entity;"));
            keep.add(new VarInsnNode(ILOAD, 1));
            keep.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/Watchers", "keeps", "(Lnet/minecraft/entity/Entity;I)Z", false));
            keep.add(new JumpInsnNode(IFEQ, done));
            for (int half = 0; half < 2; half++) {
                String to = half == 0 ? "corvid$low" : "corvid$high";
                keep.add(new VarInsnNode(ALOAD, 0));
                keep.add(new VarInsnNode(ALOAD, 0));
                keep.add(new FieldInsnNode(GETFIELD, node.name, to, "J"));
                keep.add(new VarInsnNode(ILOAD, 1));
                keep.add(new VarInsnNode(ILOAD, 2));
                keep.add(new InsnNode(half == 0 ? ICONST_0 : ICONST_1));
                keep.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/Watchers", "with", "(JIII)J", false));
                keep.add(new FieldInsnNode(PUTFIELD, node.name, to, "J"));
            }
            keep.add(new VarInsnNode(ALOAD, 0));
            keep.add(new InsnNode(DUP));
            keep.add(new FieldInsnNode(GETFIELD, node.name, "corvid$has", "I"));
            keep.add(new InsnNode(ICONST_1));
            keep.add(new VarInsnNode(ILOAD, 1));
            keep.add(new InsnNode(ISHL));
            keep.add(new InsnNode(IOR));
            keep.add(new FieldInsnNode(PUTFIELD, node.name, "corvid$has", "I"));
            keep.add(done);
            keep.add(new FrameNode(F_NEW, 3, new Object[] {node.name, INTEGER, INTEGER}, 0, new Object[0]));
            keep.add(new VarInsnNode(ILOAD, 2));
            read.instructions.insertBefore(insn, keep);
        }
        read.instructions.insert(first);
        return true;
    }

    private static byte[] xaeroFramebuffer(String transformedName, byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            int changes = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (m.name.equals("bindFramebuffer") && m.desc.equals("(III)V") && (m.access & ACC_STATIC) != 0) {
                    InsnList list = new InsnList();
                    list.add(new VarInsnNode(ILOAD, 2));
                    list.add(new MethodInsnNode(INVOKESTATIC, "corvid/HudCache", "bindTarget", "(I)I", false));
                    list.add(new VarInsnNode(ISTORE, 2));
                    m.instructions.insert(list);
                    changes++;
                }
            }
            if (changes == 0) {
                System.out.println("[corvid] " + transformedName + " not as expected; its binds are not redirected");
                return bytes;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            System.out.println("[corvid] framebuffer binds redirected in " + transformedName);
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] " + transformedName + " left as it was: " + t);
            return bytes;
        }
    }

    private static final java.util.Set<String> VISUALS =new java.util.HashSet<String>(java.util.Arrays.asList(
            "net.minecraft.client.renderer.BlockRendererDispatcher", "net.minecraft.client.renderer.BlockModelRenderer", "net.minecraft.client.gui.MapItemRenderer$Instance", "net.minecraft.client.gui.MapItemRenderer", "net.minecraft.client.renderer.entity.RenderManager",
            "net.minecraft.client.renderer.entity.layers.LayerArrow", "net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher",
            "net.minecraft.client.particle.EffectRenderer", "net.minecraft.client.renderer.tileentity.RenderItemFrame",
            "net.minecraft.client.renderer.EntityRenderer", "net.minecraft.client.Minecraft",
            "net.minecraftforge.fml.client.SplashProgress", "net.minecraftforge.client.ForgeHooksClient",
            "net.minecraft.client.renderer.entity.Render", "net.minecraft.client.renderer.RenderGlobal",
            "net.minecraft.client.renderer.entity.layers.LayerArmorBase", "net.minecraft.client.renderer.entity.RenderItem",
            "net.minecraft.client.renderer.GlStateManager", "net.minecraft.client.renderer.OpenGlHelper", "net.minecraft.tileentity.TileEntitySkull",
            "net.minecraft.client.resources.SkinManager", "net.minecraft.world.biome.BiomeColorHelper", "net.optifine.CustomColors",
            "net.minecraft.client.multiplayer.WorldClient"));

    /** The Graphics page's hiding (corvid.feature.Visuals): an early return where each thing is drawn or added. */
    private static byte[] visuals(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, ClassReader.EXPAND_FRAMES);
            String self = node.name;
            int changes = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (is(m, "func_175018_a", "renderBlock", "(Lnet/minecraft/block/state/IBlockState;Lnet/minecraft/util/BlockPos;"
                        + "Lnet/minecraft/world/IBlockAccess;Lnet/minecraft/client/renderer/WorldRenderer;)Z")) {
                    hideIf(m, "block", "(Lnet/minecraft/block/state/IBlockState;)Z", 1, true, self, "net/minecraft/block/state/IBlockState",
                            "net/minecraft/util/BlockPos", "net/minecraft/world/IBlockAccess", "net/minecraft/client/renderer/WorldRenderer");
                    changes++;
                } else if (is(m, "func_147939_a", "doRenderEntity", "(Lnet/minecraft/entity/Entity;DDDFFZ)Z")) {
                    hideIf(m, "entity", "(Lnet/minecraft/entity/Entity;)Z", 1, true, self, "net/minecraft/entity/Entity", DOUBLE, DOUBLE,
                            DOUBLE, FLOAT, FLOAT, INTEGER);
                    changes++;
                } else if (is(m, "func_177141_a", "doRenderLayer", "(Lnet/minecraft/entity/EntityLivingBase;FFFFFFF)V")
                        && self.equals("net/minecraft/client/renderer/entity/layers/LayerArrow")) {
                    hideIf(m, "stuckArrows", "()Z", -1, false, self, "net/minecraft/entity/EntityLivingBase", FLOAT, FLOAT, FLOAT,
                            FLOAT, FLOAT, FLOAT, FLOAT);
                    changes++;
                } else if (is(m, "func_178469_a", "renderTileEntityAt", "(Lnet/minecraft/tileentity/TileEntity;DDDFI)V")) {
                    hideIf(m, "tileEntity", "(Lnet/minecraft/tileentity/TileEntity;)Z", 1, false, self,
                            "net/minecraft/tileentity/TileEntity", DOUBLE, DOUBLE, DOUBLE, FLOAT, INTEGER);
                    changes++;
                } else if (is(m, "func_178925_a", "updateEffectAlphaLayer", "(Ljava/util/List;)V")) {
                    changes += redirect(m, INVOKEINTERFACE, "java/util/List", "removeAll", "removeAll", "corvid/feature/Particles", "removeDead",
                            "(Ljava/util/List;Ljava/util/Collection;)Z");
                } else if (is(m, "func_78874_a", "renderParticles", "(Lnet/minecraft/entity/Entity;F)V")
                        || is(m, "func_78872_b", "renderLitParticles", "(Lnet/minecraft/entity/Entity;F)V")) {
                    changes += redirect(m, INVOKEVIRTUAL, "net/minecraft/client/particle/EntityFX", "func_180434_a", "renderParticle",
                            "corvid/feature/Particles", "render", "(Lnet/minecraft/client/particle/EntityFX;"
                            + "Lnet/minecraft/client/renderer/WorldRenderer;Lnet/minecraft/entity/Entity;FFFFFF)V");
                } else if (is(m, "func_78873_a", "addEffect", "(Lnet/minecraft/client/particle/EntityFX;)V")) {
                    hideIf(m, "particle", "(Lnet/minecraft/client/particle/EntityFX;)Z", 1, false, self,
                            "net/minecraft/client/particle/EntityFX");
                    changes++;
                } else if (is(m, "func_180533_a", "addBlockDestroyEffects", "(Lnet/minecraft/util/BlockPos;Lnet/minecraft/block/state/IBlockState;)V")) {
                    hideIf(m, "breaking", "()Z", -1, false, self, "net/minecraft/util/BlockPos", "net/minecraft/block/state/IBlockState");
                    changes++;
                } else if (is(m, "func_180532_a", "addBlockHitEffects", "(Lnet/minecraft/util/BlockPos;Lnet/minecraft/util/EnumFacing;)V")) {
                    hideIf(m, "breaking", "()Z", -1, false, self, "net/minecraft/util/BlockPos", "net/minecraft/util/EnumFacing");
                    changes++;
                } else if (is(m, "func_78479_a", "setupCameraTransform", "(FI)V")) {
                    for (AbstractInsnNode insn : m.instructions.toArray()) {
                        if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).desc.equals("(F)V")
                                && (((MethodInsnNode) insn).name.equals("func_78475_f") || ((MethodInsnNode) insn).name.equals("setupViewBobbing"))) {
                            m.instructions.set(insn, new MethodInsnNode(INVOKESTATIC, "corvid/feature/Visuals", "cameraBobbing",
                                    "(Lnet/minecraft/client/renderer/EntityRenderer;F)V", false));
                            changes++;
                        }
                    }
                } else if (m.name.equals("<clinit>") && self.equals("net/minecraft/client/Minecraft")) {
                    // The picture on the screen while the game starts (Mojang's logo) becomes Corvid's.
                    for (AbstractInsnNode insn : m.instructions.toArray()) {
                        if (insn instanceof LdcInsnNode && "textures/gui/title/mojang.png".equals(((LdcInsnNode) insn).cst)) {
                            ((LdcInsnNode) insn).cst = "corvid:textures/gui/splash.png";
                            changes++;
                        }
                    }
                } else if (m.name.equals("func_180510_a") && self.equals("net/minecraft/client/Minecraft")) {
                    // Corvid's loading screen draws the first frame instead (theme/LoadingScreen).
                    InsnList first = new InsnList();
                    first.add(new MethodInsnNode(INVOKESTATIC, "corvid/theme/LoadingScreen", "first", "()V", false));
                    first.add(new InsnNode(RETURN));
                    m.instructions.insert(first);
                    // modern189's dark Mojang screen turns black into white: Corvid's picture is read as it is drawn.
                    // OptiFine swaps any dynamic texture named "logo" for mojang.png: Corvid's goes by another name.
                    for (AbstractInsnNode insn : m.instructions.toArray()) {
                        if (insn instanceof LdcInsnNode && "logo".equals(((LdcInsnNode) insn).cst)) {
                            ((LdcInsnNode) insn).cst = "corvid_splash";
                            changes++;
                        } else if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).owner.equals("javax/imageio/ImageIO")
                                && ((MethodInsnNode) insn).name.equals("read")
                                && ((MethodInsnNode) insn).desc.equals("(Ljava/io/InputStream;)Ljava/awt/image/BufferedImage;")) {
                            ((MethodInsnNode) insn).owner = "corvid/theme/Menus";
                            ((MethodInsnNode) insn).name = "splashImage";
                            changes++;
                        }
                    }
                } else if (is(m, "func_71353_a", "loadWorld", "(Lnet/minecraft/client/multiplayer/WorldClient;Ljava/lang/String;)V")
                        && self.equals("net/minecraft/client/Minecraft")) {
                    // Leaving a world waited until all of it was saved (feature/ServerStop.leave).
                    m.instructions.insert(new MethodInsnNode(INVOKESTATIC, "corvid/feature/ServerStop", "finish", "()V", false));
                    for (AbstractInsnNode insn : m.instructions.toArray()) {
                        if (insn.getOpcode() == INVOKEVIRTUAL && ((MethodInsnNode) insn).desc.equals("()Z")
                                && (((MethodInsnNode) insn).name.equals("func_71241_aa") || ((MethodInsnNode) insn).name.equals("isServerStopped"))) {
                            m.instructions.set(insn, new MethodInsnNode(INVOKESTATIC, "corvid/feature/ServerStop", "leave",
                                    "(Lnet/minecraft/server/MinecraftServer;)Z", false));
                            changes++;
                        }
                    }
                    // Every world change (a lobby to a game) waited for a full System.gc(): skipped (feature/ServerStop.worldGc).
                    for (AbstractInsnNode insn : m.instructions.toArray()) {
                        if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).owner.equals("java/lang/System")
                                && ((MethodInsnNode) insn).name.equals("gc")) {
                            ((MethodInsnNode) insn).owner = "corvid/feature/ServerStop";
                            ((MethodInsnNode) insn).name = "worldGc";
                            changes++;
                        }
                    }
                } else if (m.name.equals("start") && m.desc.equals("()V") && self.equals("net/minecraftforge/fml/client/SplashProgress")
                        && !"forge".equals(System.getProperty("corvid.splash"))) {
                    // No Forge loading screen: Minecraft's own one (Corvid's picture) shows while mods load.
                    InsnList skip = new InsnList();
                    skip.add(new InsnNode(RETURN));
                    m.instructions.insert(skip);
                    changes++;
                } else if (is(m, "func_76975_c", "renderShadow", "(Lnet/minecraft/entity/Entity;DDDFF)V")) {
                    InsnList test = new InsnList();
                    test.add(new VarInsnNode(ALOAD, 0));
                    test.add(new VarInsnNode(ALOAD, 1));
                    test.add(new VarInsnNode(DLOAD, 2));
                    test.add(new VarInsnNode(DLOAD, 4));
                    test.add(new VarInsnNode(DLOAD, 6));
                    test.add(new VarInsnNode(FLOAD, 8));
                    test.add(new VarInsnNode(FLOAD, 9));
                    test.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/Visuals", "shadow",
                            "(Lnet/minecraft/client/renderer/entity/Render;Lnet/minecraft/entity/Entity;DDDFF)Z", false));
                    returnIf(m, test, self, "net/minecraft/entity/Entity", DOUBLE, DOUBLE, DOUBLE, FLOAT, FLOAT);
                    changes++;
                } else if (is(m, "func_147906_a", "renderLivingLabel", "(Lnet/minecraft/entity/Entity;Ljava/lang/String;DDDI)V")
                        && self.equals("net/minecraft/client/renderer/entity/Render")) {
                    InsnList test = new InsnList();
                    test.add(new VarInsnNode(ALOAD, 1));
                    test.add(new VarInsnNode(ALOAD, 2));
                    test.add(new VarInsnNode(DLOAD, 3));
                    test.add(new VarInsnNode(DLOAD, 5));
                    test.add(new VarInsnNode(DLOAD, 7));
                    test.add(new VarInsnNode(ILOAD, 9));
                    test.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/Visuals", "nameTag",
                            "(Lnet/minecraft/entity/Entity;Ljava/lang/String;DDDI)Z", false));
                    returnIf(m, test, self, "net/minecraft/entity/Entity", "java/lang/String", DOUBLE, DOUBLE, DOUBLE, INTEGER);
                    changes++;
                } else if (is(m, "func_180446_a", "renderEntities",
                        "(Lnet/minecraft/entity/Entity;Lnet/minecraft/client/renderer/culling/ICamera;F)V")) {
                    secondPassLists(m);
                    m.instructions.insert(new MethodInsnNode(INVOKESTATIC, "corvid/feature/NameTags", "entitiesStart", "()V", false));
                    m.instructions.insert(new MethodInsnNode(INVOKESTATIC, "corvid/feature/Particles", "camera",
                            "(Lnet/minecraft/client/renderer/culling/ICamera;)V", false));
                    m.instructions.insert(new VarInsnNode(ALOAD, 2));
                    for (org.objectweb.asm.tree.AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                        if (insn.getOpcode() == RETURN) {
                            m.instructions.insertBefore(insn, new MethodInsnNode(INVOKESTATIC, "corvid/feature/FastShadows", "flush", "()V", false));
                            m.instructions.insertBefore(insn, new MethodInsnNode(INVOKESTATIC, "corvid/feature/NameTags", "flush", "()V", false));
                        }
                    }
                    changes++;
                } else if (is(m, "func_177183_a", "renderGlint", "(Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/client/model/ModelBase;FFFFFFF)V")) {
                    // The glint's two passes: `i < 2` asks Visuals how many.
                    for (org.objectweb.asm.tree.AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                        if (insn.getOpcode() == ICONST_2 && insn.getNext() != null && insn.getNext().getOpcode() == IF_ICMPGE) {
                            m.instructions.set(insn, new MethodInsnNode(INVOKESTATIC, "corvid/feature/Visuals", "glintPasses", "()I", false));
                            changes++;
                            break;
                        }
                    }
                    // The glint's purple, GlStateManager.color(0.38, 0.19, 0.608, 1): Glint Colour may change it.
                    for (org.objectweb.asm.tree.AbstractInsnNode insn : m.instructions.toArray()) {
                        if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).owner.endsWith("GlStateManager")
                                && (((MethodInsnNode) insn).name.equals("func_179131_c") || ((MethodInsnNode) insn).name.equals("color"))
                                && ((MethodInsnNode) insn).desc.equals("(FFFF)V")) {
                            m.instructions.set(insn, new MethodInsnNode(INVOKESTATIC, "corvid/feature/OldAnimations", "armorGlint", "(FFFF)V", false));
                            changes++;
                        }
                    }
                } else if (is(m, "func_178262_a", "renderModelBrightnessColor", "(Lnet/minecraft/client/resources/model/IBakedModel;FFFF)V")
                        && self.equals("net/minecraft/client/renderer/BlockModelRenderer")) {
                    InsnList test = new InsnList();
                    test.add(new VarInsnNode(ALOAD, 0));
                    test.add(new VarInsnNode(ALOAD, 1));
                    test.add(new VarInsnNode(FLOAD, 2));
                    test.add(new VarInsnNode(FLOAD, 3));
                    test.add(new VarInsnNode(FLOAD, 4));
                    test.add(new VarInsnNode(FLOAD, 5));
                    test.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/Visuals", "blockModel", "(Lnet/minecraft/client/renderer/BlockModelRenderer;"
                            + "Lnet/minecraft/client/resources/model/IBakedModel;FFFF)Z", false));
                    returnIf(m, test, self, "net/minecraft/client/resources/model/IBakedModel", FLOAT, FLOAT, FLOAT, FLOAT);
                    changes++;
                } else if (is(m, "func_175045_a", "renderModel",
                        "(Lnet/minecraft/client/resources/model/IBakedModel;ILnet/minecraft/item/ItemStack;)V")) {
                    InsnList test = new InsnList();
                    test.add(new VarInsnNode(ALOAD, 0));
                    test.add(new VarInsnNode(ALOAD, 1));
                    test.add(new VarInsnNode(ILOAD, 2));
                    test.add(new VarInsnNode(ALOAD, 3));
                    test.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/Visuals", "itemModel", "(Lnet/minecraft/client/renderer/entity/RenderItem;"
                            + "Lnet/minecraft/client/resources/model/IBakedModel;ILnet/minecraft/item/ItemStack;)Z", false));
                    returnIf(m, test, self, "net/minecraft/client/resources/model/IBakedModel", INTEGER, "net/minecraft/item/ItemStack");
                    changes++;
                } else if (is(m, "func_180285_a", "getColorAtPos", "(Lnet/minecraft/world/IBlockAccess;Lnet/minecraft/util/BlockPos;Lnet/minecraft/world/biome/BiomeColorHelper$ColorResolver;)I")
                        && self.equals("net/minecraft/world/biome/BiomeColorHelper")) {
                    m.instructions.insert(blend(0, 1, 2, "vanilla", m.desc));
                    changes++;
                } else if (self.equals("net/optifine/CustomColors") && smoothColors(m) > 0) {
                    changes++;
                } else if (m.name.equals("getSmoothColorMultiplier") && self.equals("net/optifine/CustomColors")
                        && Type.getArgumentTypes(m.desc).length == 5 && Type.getReturnType(m.desc) == Type.INT_TYPE) {
                    m.instructions.insert(blend(1, 2, 3, "optifine", m.desc));
                    changes++;
                } else if (is(m, "func_174884_b", "updateGameProfile", "(Lcom/mojang/authlib/GameProfile;)Lcom/mojang/authlib/GameProfile;")
                        && self.equals("net/minecraft/tileentity/TileEntitySkull")) {
                    InsnList list = new InsnList();
                    LabelNode vanilla = new LabelNode();
                    list.add(new VarInsnNode(ALOAD, 0));
                    list.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/SkullProfiles", "update",
                            "(Ljava/lang/Object;)Ljava/lang/Object;", false));
                    list.add(new InsnNode(DUP));
                    list.add(new JumpInsnNode(IFNULL, vanilla));
                    list.add(new TypeInsnNode(CHECKCAST, "com/mojang/authlib/GameProfile"));
                    list.add(new InsnNode(ARETURN));
                    list.add(vanilla);
                    list.add(new FrameNode(F_NEW, 1, new Object[] {"com/mojang/authlib/GameProfile"}, 1, new Object[] {"java/lang/Object"}));
                    list.add(new InsnNode(POP));
                    m.instructions.insert(list);
                    changes++;
                } else if (is(m, "func_152788_a", "loadSkinFromCache", "(Lcom/mojang/authlib/GameProfile;)Ljava/util/Map;")
                        && self.equals("net/minecraft/client/resources/SkinManager")) {
                    InsnList list = new InsnList();
                    list.add(new VarInsnNode(ALOAD, 1));
                    list.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/SkullProfiles", "complete",
                            "(Ljava/lang/Object;)Ljava/lang/Object;", false));
                    list.add(new TypeInsnNode(CHECKCAST, "com/mojang/authlib/GameProfile"));
                    list.add(new VarInsnNode(ASTORE, 1));
                    m.instructions.insert(list);
                    changes++;
                } else if (is(m, "func_179120_a", "tryBlendFuncSeparate", "(IIII)V") && self.equals("net/minecraft/client/renderer/GlStateManager")) {
                    // While the HUD is drawn into GUI Pre Render's picture, alpha adds up as for colours multiplied by
                    // their alpha (see HudCache.alphaSrc), and the factors always reach OpenGL: blendFunc sets OpenGL's
                    // alpha factors without telling GlStateManager, whose memory of them can then be wrong.
                    InsnList list = new InsnList();
                    LabelNode vanilla = new LabelNode();
                    list.add(new FieldInsnNode(GETSTATIC, "corvid/HudCache", "capturing", "Z"));
                    list.add(new JumpInsnNode(IFEQ, vanilla));
                    list.add(new VarInsnNode(ILOAD, 1));
                    list.add(new MethodInsnNode(INVOKESTATIC, "corvid/HudCache", "alphaSrc", "(I)I", false));
                    list.add(new VarInsnNode(ISTORE, 2));
                    list.add(new VarInsnNode(ILOAD, 1));
                    list.add(new MethodInsnNode(INVOKESTATIC, "corvid/HudCache", "alphaDst", "(I)I", false));
                    list.add(new VarInsnNode(ISTORE, 3));
                    list.add(new VarInsnNode(ILOAD, 0));
                    list.add(new VarInsnNode(ILOAD, 1));
                    list.add(new VarInsnNode(ILOAD, 2));
                    list.add(new VarInsnNode(ILOAD, 3));
                    list.add(new MethodInsnNode(INVOKESTATIC, "corvid/HudCache", "glBlend", "(IIII)V", false));
                    list.add(vanilla);
                    list.add(new FrameNode(F_NEW, 4, new Object[] {INTEGER, INTEGER, INTEGER, INTEGER}, 0, new Object[0]));
                    m.instructions.insert(list);
                    changes++;
                } else if (is(m, "func_148821_a", "glBlendFunc", "(IIII)V") && self.equals("net/minecraft/client/renderer/OpenGlHelper")) {
                    // Code that sets the blend factors on OpenGlHelper itself, past GlStateManager.
                    InsnList list = new InsnList();
                    LabelNode vanilla = new LabelNode();
                    list.add(new FieldInsnNode(GETSTATIC, "corvid/HudCache", "capturing", "Z"));
                    list.add(new JumpInsnNode(IFEQ, vanilla));
                    list.add(new VarInsnNode(ILOAD, 1));
                    list.add(new MethodInsnNode(INVOKESTATIC, "corvid/HudCache", "alphaSrc", "(I)I", false));
                    list.add(new VarInsnNode(ISTORE, 2));
                    list.add(new VarInsnNode(ILOAD, 1));
                    list.add(new MethodInsnNode(INVOKESTATIC, "corvid/HudCache", "alphaDst", "(I)I", false));
                    list.add(new VarInsnNode(ISTORE, 3));
                    list.add(vanilla);
                    list.add(new FrameNode(F_NEW, 4, new Object[] {INTEGER, INTEGER, INTEGER, INTEGER}, 0, new Object[0]));
                    m.instructions.insert(list);
                    changes++;
                } else if (is(m, "func_153171_g", "glBindFramebuffer", "(II)V") && self.equals("net/minecraft/client/renderer/OpenGlHelper")) {
                    InsnList list = new InsnList();
                    list.add(new VarInsnNode(ILOAD, 1));
                    list.add(new MethodInsnNode(INVOKESTATIC, "corvid/HudCache", "bindTarget", "(I)I", false));
                    list.add(new VarInsnNode(ISTORE, 1));
                    m.instructions.insert(list);
                    changes++;
                } else if (self.equals("net/minecraft/client/renderer/GlStateManager") && (is(m, "func_179109_b", "translate", "(FFF)V")
                        || is(m, "func_179137_b", "translate", "(DDD)V") || is(m, "func_179152_a", "scale", "(FFF)V")
                        || is(m, "func_179139_a", "scale", "(DDD)V") || is(m, "func_179114_b", "rotate", "(FFFF)V"))) {
                    m.instructions.insert(skipIdentity(m.desc, m.name.equals("func_179152_a") || m.name.equals("func_179139_a")
                            || m.name.equals("scale")));
                    changes++;
                } else if (is(m, "func_179112_b", "blendFunc", "(II)V") && self.equals("net/minecraft/client/renderer/GlStateManager")) {
                    InsnList list = new InsnList();
                    LabelNode vanilla = new LabelNode();
                    list.add(new FieldInsnNode(GETSTATIC, "corvid/HudCache", "capturing", "Z"));
                    list.add(new JumpInsnNode(IFEQ, vanilla));
                    list.add(new VarInsnNode(ILOAD, 0));
                    list.add(new VarInsnNode(ILOAD, 1));
                    list.add(new InsnNode(ICONST_1));
                    list.add(new IntInsnNode(SIPUSH, 771));
                    list.add(new MethodInsnNode(INVOKESTATIC, self, m.name.equals("blendFunc") ? "tryBlendFuncSeparate" : "func_179120_a", "(IIII)V", false));
                    list.add(new InsnNode(RETURN));
                    list.add(vanilla);
                    list.add(new FrameNode(F_NEW, 2, new Object[] {INTEGER, INTEGER}, 0, new Object[0]));
                    m.instructions.insert(list);
                    changes++;
                } else if (self.equals("net/minecraft/client/renderer/EntityRenderer")
                        && (m.name.equals("func_181560_a") || m.name.equals("updateCameraAndRender"))) {
                    for (org.objectweb.asm.tree.AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                        if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).owner.equals("net/minecraft/client/gui/GuiIngame")
                                && (((MethodInsnNode) insn).name.equals("func_175180_a") || ((MethodInsnNode) insn).name.equals("renderGameOverlay"))
                                && ((MethodInsnNode) insn).desc.equals("(F)V")) {
                            m.instructions.set(insn, new MethodInsnNode(INVOKESTATIC, "corvid/feature/Visuals", "overlay",
                                    "(Lnet/minecraft/client/gui/GuiIngame;F)V", false));
                            changes++;
                            break;
                        }
                    }
                } else if (is(m, "func_73029_E", "doVoidFogParticles", "(III)V") && self.equals("net/minecraft/client/multiplayer/WorldClient")) {
                    InsnList test = new InsnList();
                    test.add(new VarInsnNode(ALOAD, 0));
                    test.add(new VarInsnNode(ILOAD, 1));
                    test.add(new VarInsnNode(ILOAD, 2));
                    test.add(new VarInsnNode(ILOAD, 3));
                    test.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/DisplayTicks", "done", "(L" + self + ";III)Z", false));
                    returnIf(m, test, self, INTEGER, INTEGER, INTEGER);
                    changes++;
                } else if (is(m, "func_147456_g", "updateBlocks", "()V") && self.equals("net/minecraft/client/multiplayer/WorldClient")) {
                    // `seen.retainAll(active)` and `active.iterator()` go through ActiveChunks.
                    AbstractInsnNode seen = null;
                    for (AbstractInsnNode insn : m.instructions.toArray()) {
                        if (seen == null && insn.getOpcode() == GETFIELD && ((FieldInsnNode) insn).desc.equals("Ljava/util/Set;")) {
                            seen = insn;
                        } else if (seen != null && insn.getOpcode() == INVOKEINTERFACE && ((MethodInsnNode) insn).name.equals("retainAll")) {
                            m.instructions.set(insn, new MethodInsnNode(INVOKESTATIC, "corvid/feature/ActiveChunks", "retain",
                                    "(Ljava/util/Set;Ljava/util/Collection;)Z", false));
                            changes++;
                        } else if (seen != null && insn.getOpcode() == INVOKEINTERFACE && ((MethodInsnNode) insn).name.equals("iterator")) {
                            m.instructions.insertBefore(insn, new VarInsnNode(ALOAD, 0));
                            m.instructions.insertBefore(insn, seen.clone(null));
                            m.instructions.set(insn, new MethodInsnNode(INVOKESTATIC, "corvid/feature/ActiveChunks", "unseen",
                                    "(Ljava/util/Set;Ljava/util/Set;)Ljava/util/Iterator;", false));
                            changes++;
                        }
                    }
                } else if (m.name.equals("getSkyBlendColour") && self.equals("net/minecraftforge/client/ForgeHooksClient")) {
                    // Forge blends up to 1681 biomes at once, and its cache never matches: it keeps the position's Y as the Z.
                    m.instructions.clear();
                    m.tryCatchBlocks.clear();
                    if (m.localVariables != null) {
                        m.localVariables.clear();
                    }
                    m.instructions.add(new VarInsnNode(ALOAD, 0));
                    m.instructions.add(new VarInsnNode(ALOAD, 1));
                    m.instructions.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/SkyBlend", "colour", m.desc, false));
                    m.instructions.add(new InsnNode(IRETURN));
                    changes++;
                } else if (is(m, "func_82402_b", "renderItem", "(Lnet/minecraft/entity/item/EntityItemFrame;)V")) {
                    hideIf(m, "frameItem", "(Lnet/minecraft/entity/item/EntityItemFrame;)Z", 1, false, self,
                            "net/minecraft/entity/item/EntityItemFrame");
                    changes++;
                    // new EntityItem(world, 0, 0, 0, stack) each frame for each framed item: one is kept and given the stack.
                    for (org.objectweb.asm.tree.AbstractInsnNode insn : m.instructions.toArray()) {
                        if (insn.getOpcode() == NEW && ((TypeInsnNode) insn).desc.equals("net/minecraft/entity/item/EntityItem")
                                && insn.getNext().getOpcode() == DUP) {
                            m.instructions.remove(insn.getNext());
                            m.instructions.remove(insn);
                        } else if (insn.getOpcode() == INVOKEVIRTUAL && ((MethodInsnNode) insn).owner.equals("net/minecraft/item/ItemMap")
                                && ((MethodInsnNode) insn).desc.equals("(Lnet/minecraft/item/ItemStack;Lnet/minecraft/world/World;)Lnet/minecraft/world/storage/MapData;")) {
                            m.instructions.set(insn, new MethodInsnNode(INVOKESTATIC, "corvid/feature/Visuals", "frameMap",
                                    "(Lnet/minecraft/item/ItemMap;Lnet/minecraft/item/ItemStack;Lnet/minecraft/world/World;)Lnet/minecraft/world/storage/MapData;", false));
                        } else if (insn.getOpcode() == INVOKESPECIAL && ((MethodInsnNode) insn).owner.equals("net/minecraft/entity/item/EntityItem")) {
                            m.instructions.set(insn, new MethodInsnNode(INVOKESTATIC, "corvid/feature/Visuals", "frameEntity",
                                    "(Lnet/minecraft/world/World;DDDLnet/minecraft/item/ItemStack;)Lnet/minecraft/entity/item/EntityItem;", false));
                        }
                    }
                } else if (is(m, "func_148250_a", "renderMap", "(Lnet/minecraft/world/storage/MapData;Z)V") && self.equals("net/minecraft/client/gui/MapItemRenderer")) {
                    for (org.objectweb.asm.tree.AbstractInsnNode insn : m.instructions.toArray()) {
                        if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).owner.equals(self)
                                && (((MethodInsnNode) insn).name.equals("func_148248_b") || ((MethodInsnNode) insn).name.equals("getMapRendererInstance"))) {
                            String desc = ((MethodInsnNode) insn).desc;
                            InsnList found = new InsnList();
                            found.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/Visuals", "mapInstance",
                                    "(Ljava/lang/Object;Lnet/minecraft/world/storage/MapData;)Ljava/lang/Object;", false));
                            found.add(new TypeInsnNode(CHECKCAST, Type.getReturnType(desc).getInternalName()));
                            m.instructions.insert(insn, found);
                            m.instructions.remove(insn);
                            changes++;
                            break;
                        }
                    }
                } else if (is(m, "func_148249_a", "clearLoadedMaps", "()V") && self.equals("net/minecraft/client/gui/MapItemRenderer")) {
                    m.instructions.insert(new MethodInsnNode(INVOKESTATIC, "corvid/feature/Visuals", "mapsCleared", "()V", false));
                    changes++;
                } else if (is(m, "func_148237_a", "render", "(Z)V") && self.endsWith("MapItemRenderer$Instance")) {
                    String texture = null;
                    for (Object f : node.fields) {
                        if (((org.objectweb.asm.tree.FieldNode) f).desc.equals("Lnet/minecraft/client/renderer/texture/DynamicTexture;")) {
                            texture = ((org.objectweb.asm.tree.FieldNode) f).name;
                        }
                    }
                    // The map's texture: bound by its id, not looked up among all the game's textures by name.
                    for (org.objectweb.asm.tree.AbstractInsnNode insn : m.instructions.toArray()) {
                        if (texture != null && insn.getOpcode() == INVOKEVIRTUAL && ((MethodInsnNode) insn).owner.endsWith("TextureManager")
                                && (((MethodInsnNode) insn).name.equals("func_110577_a") || ((MethodInsnNode) insn).name.equals("bindTexture"))) {
                            InsnList bind = new InsnList();
                            bind.add(new VarInsnNode(ALOAD, 0));
                            bind.add(new FieldInsnNode(GETFIELD, self, texture, "Lnet/minecraft/client/renderer/texture/DynamicTexture;"));
                            bind.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/Visuals", "mapBind", "(Lnet/minecraft/client/renderer/texture/TextureManager;"
                                    + "Lnet/minecraft/util/ResourceLocation;Lnet/minecraft/client/renderer/texture/DynamicTexture;)V", false));
                            m.instructions.insert(insn, bind);
                            m.instructions.remove(insn);
                            changes++;
                            break;
                        }
                    }
                    // The map's own square, the same 128x128 quad for every map, every frame: the first draw in render.
                    MethodInsnNode begin = null;
                    for (org.objectweb.asm.tree.AbstractInsnNode insn : m.instructions.toArray()) {
                        if (begin == null && insn.getOpcode() == INVOKEVIRTUAL && ((MethodInsnNode) insn).owner.endsWith("WorldRenderer")
                                && (((MethodInsnNode) insn).name.equals("func_181668_a") || ((MethodInsnNode) insn).name.equals("begin"))) {
                            begin = (MethodInsnNode) insn;
                        }
                        if (insn.getOpcode() == INVOKEVIRTUAL && ((MethodInsnNode) insn).owner.endsWith("Tessellator") && ((MethodInsnNode) insn).desc.equals("()V")
                                && (((MethodInsnNode) insn).name.equals("func_78381_a") || ((MethodInsnNode) insn).name.equals("draw"))) {
                            MethodInsnNode quad = new MethodInsnNode(INVOKESTATIC, "corvid/feature/Visuals", "mapQuad",
                                    "(Lnet/minecraft/client/renderer/Tessellator;)V", false);
                            m.instructions.set(insn, quad);
                            changes++;
                            // Once the square is in its list, its vertices are not built at all: from the begin's statement
                            // (aload worldRenderer, bipush 7, getstatic format) straight past the draw. Vanilla's locals there:
                            // this, the flag, x, y, the Tessellator, its WorldRenderer and the inset.
                            org.objectweb.asm.tree.AbstractInsnNode start = begin == null ? null : begin.getPrevious().getPrevious().getPrevious();
                            if (start != null && start.getOpcode() == ALOAD && m.maxLocals >= 7 && ((VarInsnNode) start).var == 5) {
                                LabelNode after = new LabelNode();
                                InsnList skip = new InsnList();
                                skip.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/Visuals", "mapQuadDrawn", "()Z", false));
                                skip.add(new JumpInsnNode(IFNE, after));
                                m.instructions.insertBefore(start, skip);
                                InsnList land = new InsnList();
                                land.add(after);
                                land.add(new FrameNode(F_NEW, 7, new Object[] {self, INTEGER, INTEGER, INTEGER,
                                    "net/minecraft/client/renderer/Tessellator", "net/minecraft/client/renderer/WorldRenderer", FLOAT}, 0, new Object[0]));
                                m.instructions.insert(quad, land);
                            }
                            break;
                        }
                    }
                } else if (is(m, "func_148236_a", "updateMapTexture", "()V")) {
                    FieldInsnNode data = null;
                    for (org.objectweb.asm.tree.AbstractInsnNode insn : m.instructions.toArray()) {
                        if (data == null && insn.getOpcode() == GETFIELD && ((FieldInsnNode) insn).desc.equals("Lnet/minecraft/world/storage/MapData;")) {
                            data = (FieldInsnNode) insn;
                        }
                    }
                    if (data != null) {
                        InsnList test = new InsnList();
                        test.add(new VarInsnNode(ALOAD, 0));
                        test.add(new VarInsnNode(ALOAD, 0));
                        test.add(new FieldInsnNode(GETFIELD, data.owner, data.name, data.desc));
                        test.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/Visuals", "mapUnchanged",
                                "(Ljava/lang/Object;Lnet/minecraft/world/storage/MapData;)Z", false));
                        returnIf(m, test, self);
                        changes++;
                    }
                    for (org.objectweb.asm.tree.AbstractInsnNode insn : m.instructions.toArray()) {
                        if (insn.getOpcode() == INVOKEVIRTUAL && ((MethodInsnNode) insn).desc.equals("(I)I")
                                && (((MethodInsnNode) insn).name.equals("func_151643_b") || ((MethodInsnNode) insn).name.equals("getMapColor"))) {
                            m.instructions.set(insn, new MethodInsnNode(INVOKESTATIC, "corvid/feature/Visuals", "mapColor",
                                    "(Lnet/minecraft/block/material/MapColor;I)I", false));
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
            System.out.println("[corvid] graphics options in " + node.name + " (" + changes + ")");
            return writer.toByteArray();
        } catch (RuntimeException e) {
            System.out.println("[corvid] graphics options skipped: " + e);
            return bytes;
        }
    }

    /** {@code if (Visuals.<test>(arg)) return [false];} at the start of m; arg is a local slot, or -1 for none. */
    private static void hideIf(MethodNode m, String test, String desc, int arg, boolean returnsBoolean, Object... locals) {
        InsnList list = new InsnList();
        if (arg >= 0) {
            list.add(new VarInsnNode(ALOAD, arg));
        }
        list.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/Visuals", test, desc, false));
        LabelNode vanilla = new LabelNode();
        list.add(new JumpInsnNode(IFEQ, vanilla));
        if (returnsBoolean) {
            list.add(new InsnNode(ICONST_0));
            list.add(new InsnNode(IRETURN));
        } else {
            list.add(new InsnNode(RETURN));
        }
        list.add(vanilla);
        list.add(new FrameNode(F_NEW, locals.length, locals, 0, new Object[0]));
        m.instructions.insert(list);
    }

    /**
     * Biome Blend's hook at the top of a static colour method: (access, pos, colour source) from these argument
     * slots go to BiomeBlend, and anything but VANILLA is returned at once.
     */
    private static InsnList blend(int access, int pos, int source, String name, String desc) {
        InsnList list = new InsnList();
        LabelNode vanilla = new LabelNode();
        list.add(new VarInsnNode(ALOAD, access));
        list.add(new VarInsnNode(ALOAD, pos));
        list.add(new VarInsnNode(ALOAD, source));
        list.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/BiomeBlend", name,
                "(Lnet/minecraft/world/IBlockAccess;Lnet/minecraft/util/BlockPos;Ljava/lang/Object;)I", false));
        list.add(new InsnNode(DUP));
        list.add(new LdcInsnNode(Integer.MIN_VALUE));
        list.add(new JumpInsnNode(IF_ICMPEQ, vanilla));
        list.add(new InsnNode(IRETURN));
        list.add(vanilla);
        Type[] args = Type.getArgumentTypes(desc);
        Object[] locals = new Object[args.length];
        for (int i = 0; i < args.length; i++) {
            locals[i] = args[i].getInternalName();
        }
        list.add(new FrameNode(F_NEW, locals.length, locals, 1, new Object[] {INTEGER}));
        list.add(new InsnNode(POP));
        return list;
    }

    /**
     * Every call in m to owner's method (by SRG or MCP name) becomes a call to the static method `to` in `into`, whose
     * arguments are the receiver (unless the call was static) and the call's own; returns how many.
     */
    /**
     * ResourcePackListEntry.drawEntry: the arrows over a hovered pack's icon (resource_packs.png, bound and set white just
     * before) are drawn in the theme's accent; white again before the method returns.
     */
    private static byte[] packArrows(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            int changes = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (!is(m, "func_180790_a", "drawEntry", "(IIIIIIIZ)V")) {
                    continue;
                }
                boolean bound = false;
                for (AbstractInsnNode insn : m.instructions.toArray()) {
                    if (insn instanceof MethodInsnNode) {
                        MethodInsnNode call = (MethodInsnNode) insn;
                        if ((call.name.equals("func_110577_a") || call.name.equals("bindTexture")) && insn.getPrevious() instanceof FieldInsnNode
                                && ((FieldInsnNode) insn.getPrevious()).owner.equals(node.name)) {
                            bound = true;
                        } else if (bound && call.owner.equals("net/minecraft/client/renderer/GlStateManager") && call.desc.equals("(FFFF)V")) {
                            m.instructions.insert(insn, new MethodInsnNode(INVOKESTATIC, "corvid/theme/Tint", "packArrows", "()V", false));
                            bound = false;
                            changes++;
                        }
                    } else if (insn.getOpcode() == RETURN && changes > 0) {
                        m.instructions.insertBefore(insn, new MethodInsnNode(INVOKESTATIC, "corvid/theme/Tint", "packArrowsDone", "()V", false));
                    }
                }
            }
            if (changes == 0) {
                System.out.println("[corvid] ResourcePackListEntry not as expected: pack arrows keep their colour");
                return bytes;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            System.out.println("[corvid] pack arrows in the theme colour");
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] ResourcePackListEntry left as it was: " + t);
            return bytes;
        }
    }

    /** GuiVideoSettings.drawScreen: OptiFine's version and "Minecraft 1.8.9" in the bottom corners are left out. */
    private static byte[] noVersionLines(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            int changes = 0;
            String desc = "(Lnet/minecraft/client/gui/Gui;Lnet/minecraft/client/gui/FontRenderer;Ljava/lang/String;III)V";
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (is(m, "func_73863_a", "drawScreen", "(IIF)V")) {
                    for (String owner : new String[] {node.name, "net/minecraft/client/gui/Gui", "net/minecraft/client/gui/GuiScreen"}) {
                        changes += redirect(m, INVOKEVIRTUAL, owner, "func_73731_b", "drawString", "corvid/theme/Menus", "versionLine", desc);
                    }
                }
            }
            if (changes == 0) {
                return bytes;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            System.out.println("[corvid] version lines left out of Video Settings (" + changes + ")");
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] GuiVideoSettings left as it was: " + t);
            return bytes;
        }
    }

    private static int redirect(MethodNode m, int opcode, String owner, String srg, String name, String into, String to, String desc) {
        int n = 0;
        for (AbstractInsnNode insn : m.instructions.toArray()) {
            if (insn.getOpcode() == opcode && insn instanceof MethodInsnNode) {
                MethodInsnNode call = (MethodInsnNode) insn;
                if (call.owner.equals(owner) && (call.name.equals(srg) || call.name.equals(name))) {
                    m.instructions.set(insn, new MethodInsnNode(INVOKESTATIC, into, to, desc, false));
                    n++;
                }
            }
        }
        return n;
    }

    /**
     * RenderGlobal.renderBlockLayer: between its "filterempty" and "render_" profiler sections it goes over renderInfos to
     * keep the sections with something in the layer. There renderInfos becomes ChunkSearch.layerInfos(renderInfos, layer):
     * the same loop over only those sections (or the whole list when ChunkSearch has none for this frame).
     */
    private static byte[] layerLists(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            int changes = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (!m.name.equals("func_174977_a") || !m.desc.equals("(Lnet/minecraft/util/EnumWorldBlockLayer;DILnet/minecraft/entity/Entity;)I")) {
                    continue;
                }
                boolean inside = false;
                for (AbstractInsnNode insn : m.instructions.toArray()) {
                    if (insn instanceof org.objectweb.asm.tree.LdcInsnNode) {
                        Object c = ((org.objectweb.asm.tree.LdcInsnNode) insn).cst;
                        if ("filterempty".equals(c)) {
                            inside = true;
                        } else if ("render_".equals(c)) {
                            inside = false;
                        }
                    } else if (inside && insn.getOpcode() == GETFIELD && ((FieldInsnNode) insn).owner.equals(node.name)
                            && ((FieldInsnNode) insn).name.equals("field_72755_R")) {
                        InsnList call = new InsnList();
                        call.add(new VarInsnNode(ALOAD, 1));
                        call.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/ChunkSearch", "layerInfos",
                                "(Ljava/util/List;Lnet/minecraft/util/EnumWorldBlockLayer;)Ljava/util/List;", false));
                        m.instructions.insert(insn, call);
                        changes++;
                    }
                }
                if (changes > 0 && bulkAdd(m)) {
                    System.setProperty("corvid.bulkHooked", "true");
                    changes++;
                }
            }
            if (changes == 0) {
                System.out.println("[corvid] RenderGlobal.renderBlockLayer not as expected; every section looked at for each layer");
                return bytes;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            System.out.println("[corvid] each block layer goes over only its own sections (" + changes + ")");
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] RenderGlobal.renderBlockLayer left as it was: " + t);
            return bytes;
        }
    }

    /**
     * renderBlockLayer's one addRenderChunk call (the filter loop): right after the loop, where the count it kept is
     * read, the count becomes ChunkSearch.bulkAdd(renderContainer, layer, count).
     */
    private static boolean bulkAdd(MethodNode m) {
        MethodInsnNode add = null;
        for (AbstractInsnNode insn : m.instructions.toArray()) {
            if (insn.getOpcode() == INVOKEVIRTUAL && ((MethodInsnNode) insn).owner.equals("net/minecraft/client/renderer/ChunkRenderContainer")
                    && ((MethodInsnNode) insn).name.equals("func_178002_a")) {
                if (add != null) {
                    return false;
                }
                add = (MethodInsnNode) insn;
            }
        }
        if (add == null) {
            return false;
        }
        FieldInsnNode container = null;
        org.objectweb.asm.tree.IincInsnNode count = null;
        for (AbstractInsnNode insn = add.getPrevious(); insn != null && (container == null || count == null); insn = insn.getPrevious()) {
            if (container == null && insn.getOpcode() == GETFIELD
                    && ((FieldInsnNode) insn).desc.equals("Lnet/minecraft/client/renderer/ChunkRenderContainer;")) {
                container = (FieldInsnNode) insn;
            } else if (count == null && insn instanceof org.objectweb.asm.tree.IincInsnNode && ((org.objectweb.asm.tree.IincInsnNode) insn).incr == 1) {
                count = (org.objectweb.asm.tree.IincInsnNode) insn;
            }
        }
        if (container == null || count == null) {
            return false;
        }
        for (AbstractInsnNode insn = add.getNext(); insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() == ILOAD && ((VarInsnNode) insn).var == count.var) {
                InsnList call = new InsnList();
                call.add(new VarInsnNode(ALOAD, 0));
                call.add(new FieldInsnNode(GETFIELD, container.owner, container.name, container.desc));
                call.add(new VarInsnNode(ALOAD, 1));
                call.add(new VarInsnNode(ILOAD, count.var));
                call.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/ChunkSearch", "bulkAdd", "(Lnet/minecraft/client/renderer/ChunkRenderContainer;"
                        + "Lnet/minecraft/util/EnumWorldBlockLayer;I)I", false));
                call.add(new VarInsnNode(ISTORE, count.var));
                m.instructions.insertBefore(insn, call);
                return true;
            }
        }
        return false;
    }

    /** TileEntitySignRenderer.renderTileEntityAt: a line's split and formatted text come from corvid.feature.SignText. */
    private static byte[] signText(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            int changes = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (!m.name.equals("func_180535_a") && !m.name.equals("renderTileEntityAt")
                        || !m.desc.equals("(Lnet/minecraft/tileentity/TileEntitySign;DDDFI)V")) {
                    continue;
                }
                changes += redirect(m, INVOKESTATIC, "net/minecraft/client/gui/GuiUtilRenderComponents", "func_178908_a", "splitText",
                        "corvid/feature/SignText", "split",
                        "(Lnet/minecraft/util/IChatComponent;ILnet/minecraft/client/gui/FontRenderer;ZZ)Ljava/util/List;");
                changes += redirect(m, INVOKEINTERFACE, "net/minecraft/util/IChatComponent", "func_150254_d", "getFormattedText",
                        "corvid/feature/SignText", "formatted", "(Lnet/minecraft/util/IChatComponent;)Ljava/lang/String;");
            }
            if (changes < 2) {
                System.out.println("[corvid] TileEntitySignRenderer not as expected; sign text worked out every frame");
                return bytes;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            System.out.println("[corvid] sign text kept between frames (" + changes + " calls)");
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] TileEntitySignRenderer left as it was: " + t);
            return bytes;
        }
    }

    private static boolean is(MethodNode m, String srg, String name, String desc) {
        return (m.name.equals(srg) || m.name.equals(name)) && m.desc.equals(desc);
    }

    /**
     * {@code if (OldAnimations.<test>) return;} at the start of m; `test` leaves an int (boolean) on the stack and
     * `locals` are the method's arguments as a stack map frame sees them, `this` first.
     */
    private static void returnIf(MethodNode m, InsnList test, Object... locals) {
        LabelNode vanilla = new LabelNode();
        test.add(new JumpInsnNode(IFEQ, vanilla));
        test.add(new InsnNode(RETURN));
        test.add(vanilla);
        test.add(new FrameNode(F_NEW, locals.length, locals, 0, new Object[0]));
        m.instructions.insert(test);
    }

    private static InsnList call(String name, String desc, AbstractInsnNode... before) {
        InsnList list = new InsnList();
        for (AbstractInsnNode insn : before) {
            list.add(insn);
        }
        list.add(new MethodInsnNode(INVOKESTATIC, OA, name, desc, false));
        return list;
    }

    /** The 1.7 options of corvid.feature.OldAnimations, one small hook per method; each only if it is found. */
    private static byte[] oldAnimations(String className, byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, ClassReader.EXPAND_FRAMES);
            String self = node.name;
            int changes = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (is(m, "func_78482_e", "hurtCameraEffect", "(F)V")) {
                    for (AbstractInsnNode insn : m.instructions.toArray()) {
                        if (insn instanceof LdcInsnNode && Float.valueOf(14.0f).equals(((LdcInsnNode) insn).cst)) {
                            m.instructions.insert(insn, call("shake", "(F)F"));
                            changes++;
                        }
                    }
                } else if (is(m, "func_78467_g", "orientCamera", "(F)V")) {
                    for (AbstractInsnNode insn : m.instructions.toArray()) {
                        if (insn.getOpcode() == INVOKEVIRTUAL && isCall(insn, "func_70047_e", "getEyeHeight")) {
                            InsnList eye = call("eyeHeight", "(Lnet/minecraft/entity/Entity;F)F", new VarInsnNode(FLOAD, 1));
                            m.instructions.insert(insn, eye);
                            m.instructions.remove(insn);
                            changes++;
                            break;
                        }
                    }
                } else if (is(m, "func_85094_b", "renderDebugBoundingBox", "(Lnet/minecraft/entity/Entity;DDDFF)V")) {
                    returnIf(m, call("hitbox", "(Lnet/minecraft/entity/Entity;DDD)Z", new VarInsnNode(ALOAD, 1),
                            new VarInsnNode(DLOAD, 2), new VarInsnNode(DLOAD, 4), new VarInsnNode(DLOAD, 6)),
                            self, "net/minecraft/entity/Entity", DOUBLE, DOUBLE, DOUBLE, FLOAT, FLOAT);
                    changes++;
                } else if (is(m, "func_175378_g", "updateActivePotionEffects", "()V")) {
                    InsnList test = call("centeredInventory", "()Z");
                    LabelNode vanilla = new LabelNode();
                    test.add(new JumpInsnNode(IFEQ, vanilla));
                    test.add(new VarInsnNode(ALOAD, 0));
                    test.add(new VarInsnNode(ALOAD, 0));
                    test.add(new FieldInsnNode(GETFIELD, self, "field_146294_l", "I"));
                    test.add(new VarInsnNode(ALOAD, 0));
                    test.add(new FieldInsnNode(GETFIELD, self, "field_146999_f", "I"));
                    test.add(new InsnNode(ISUB));
                    test.add(new InsnNode(ICONST_2));
                    test.add(new InsnNode(IDIV));
                    test.add(new FieldInsnNode(PUTFIELD, self, "field_147003_i", "I"));
                    test.add(new VarInsnNode(ALOAD, 0));
                    test.add(new MethodInsnNode(INVOKESTATIC, OA, "hasEffects", "()Z", false));
                    test.add(new FieldInsnNode(PUTFIELD, self, "field_147045_u", "Z"));
                    test.add(new InsnNode(RETURN));
                    test.add(vanilla);
                    test.add(new FrameNode(F_NEW, 1, new Object[] {self}, 0, new Object[0]));
                    m.instructions.insert(test);
                    changes++;
                } else if (m.name.equals("renderHealth") && m.desc.equals("(II)V")) {
                    boolean rem = false;
                    for (AbstractInsnNode insn : m.instructions.toArray()) {
                        if (insn.getOpcode() == LREM) {
                            rem = true;
                        } else if (rem && insn.getOpcode() == ISTORE) {
                            int var = ((VarInsnNode) insn).var;
                            InsnList blink = call("hearts", "(Z)Z", new VarInsnNode(ILOAD, var));
                            blink.add(new VarInsnNode(ISTORE, var));
                            m.instructions.insert(insn, blink);
                            changes++;
                            break;
                        }
                    }
                } else if (is(m, "func_175040_a", "renderItemModelTransform", "(Lnet/minecraft/item/ItemStack;"
                        + "Lnet/minecraft/client/resources/model/IBakedModel;Lnet/minecraft/client/renderer/block/model/ItemCameraTransforms$TransformType;)V")) {
                    for (AbstractInsnNode insn : m.instructions.toArray()) {
                        if (insn.getOpcode() == INVOKESTATIC && ((MethodInsnNode) insn).owner.equals("net/minecraftforge/client/ForgeHooksClient")
                                && ((MethodInsnNode) insn).name.equals("handleCameraTransforms")) {
                            ((MethodInsnNode) insn).owner = OA;
                            ((MethodInsnNode) insn).name = "cameraTransforms";
                            m.instructions.insert(call("stack", "(Lnet/minecraft/item/ItemStack;)V", new VarInsnNode(ALOAD, 1)));
                            changes++;
                            break;
                        }
                    }
                } else if (is(m, "func_175049_a", "renderItemModelForEntity", "(Lnet/minecraft/item/ItemStack;Lnet/minecraft/entity/EntityLivingBase;"
                        + "Lnet/minecraft/client/renderer/block/model/ItemCameraTransforms$TransformType;)V")) {
                    m.instructions.insert(call("holder", "(Lnet/minecraft/entity/EntityLivingBase;)V", new VarInsnNode(ALOAD, 2)));
                    changes++;
                } else if (is(m, "func_180451_a", "renderEffect", "(Lnet/minecraft/client/resources/model/IBakedModel;)V")) {
                    for (AbstractInsnNode insn : m.instructions.toArray()) {
                        if (insn instanceof LdcInsnNode && Integer.valueOf(-8372020).equals(((LdcInsnNode) insn).cst)) {
                            m.instructions.insert(insn, call("glintColor", "(I)I"));
                            changes++;
                        }
                    }
                } else if (is(m, "func_76986_a", "doRender", "(Lnet/minecraft/entity/Entity;DDDFF)V")
                        && className.endsWith("RenderSnowball")) {
                    for (AbstractInsnNode insn : m.instructions.toArray()) {
                        if (insn.getOpcode() == INVOKEVIRTUAL && isCall(insn, "func_181564_a", "renderItem")) {
                            m.instructions.set(insn, new MethodInsnNode(INVOKESTATIC, OA, "projectile",
                                    "(Lnet/minecraft/client/renderer/entity/RenderItem;Lnet/minecraft/item/ItemStack;"
                                    + "Lnet/minecraft/client/renderer/block/model/ItemCameraTransforms$TransformType;)V", false));
                            changes++;
                        }
                    }
                } else if (is(m, "func_175154_l", "getSkinType", "()Ljava/lang/String;")) {
                    for (AbstractInsnNode insn : m.instructions.toArray()) {
                        if (insn.getOpcode() == ARETURN) {
                            m.instructions.insertBefore(insn, call("skinType", "(Ljava/lang/String;)Ljava/lang/String;"));
                            changes++;
                        }
                    }
                } else if (is(m, "func_78087_a", "setRotationAngles", "(FFFFFFLnet/minecraft/entity/Entity;)V")
                        && className.endsWith("ModelBiped")) {
                    for (AbstractInsnNode insn : m.instructions.toArray()) {
                        if (insn.getOpcode() == RETURN) {
                            m.instructions.insertBefore(insn, call("pose", "(Lnet/minecraft/client/model/ModelBiped;)V",
                                    new VarInsnNode(ALOAD, 0)));
                            changes++;
                        }
                    }
                }
            }
            if (changes == 0) {
                System.out.println("[corvid] " + className + " left as it was: no old animation sites");
                return bytes;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            System.out.println("[corvid] old animations in " + className.substring(className.lastIndexOf('.') + 1) + " (" + changes + ")");
            return writer.toByteArray();
        } catch (Throwable t) {
            System.out.println("[corvid] " + className + " left as it was: " + t);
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
                if (is(m, "func_178098_a", "doBowTransformations", "(FLnet/minecraft/client/entity/AbstractClientPlayer;)V")) {
                    for (AbstractInsnNode insn : m.instructions.toArray()) {
                        if (insn.getOpcode() == INVOKESTATIC && isCall(insn, "func_179152_a", "scale")) {
                            m.instructions.insertBefore(insn, call("bowStretchBegin", "()V"));
                            m.instructions.insert(insn, call("bowStretchEnd", "()V"));
                            changes++;
                        }
                    }
                    continue;
                }
                if (is(m, "func_78441_a", "updateEquippedItem", "()V")) {
                    returnIf(m, call("equip", "(Lnet/minecraft/client/renderer/ItemRenderer;)Z", new VarInsnNode(ALOAD, 0)), node.name);
                    changes++;
                    continue;
                }
                if (!(m.name.equals("func_78440_a") || m.name.equals("renderItemInFirstPerson")) || !m.desc.equals("(F)V")) {
                    continue;
                }
                for (AbstractInsnNode insn : m.instructions.toArray()) {
                    if (insn.getOpcode() == RETURN) {
                        m.instructions.insertBefore(insn, call("handEnd", "()V"));
                    }
                }
                m.instructions.insert(call("handBegin", "()V"));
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
                System.out.println("[corvid] ItemRenderer left as it was: no sites");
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

    /** LoadingScreenRenderer.setLoadingProgress: Menus.loading right after the dirt is drawn (the first Tessellator.draw). */
    private static byte[] loadingScreen(byte[] bytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, ClassReader.EXPAND_FRAMES);
            int changes = 0;
            for (Object o : node.methods) {
                MethodNode m = (MethodNode) o;
                if (!(m.name.equals("func_73718_a") || m.name.equals("setLoadingProgress")) || !m.desc.equals("(I)V")) {
                    continue;
                }
                boolean dirt = false;
                for (AbstractInsnNode insn : m.instructions.toArray()) {
                    if (insn instanceof FieldInsnNode && (((FieldInsnNode) insn).name.equals("field_110325_k")
                            || ((FieldInsnNode) insn).name.equals("optionsBackground"))) {
                        dirt = true;
                    } else if (dirt && insn instanceof MethodInsnNode
                            && (((MethodInsnNode) insn).name.equals("func_78381_a") || ((MethodInsnNode) insn).name.equals("draw"))) {
                        m.instructions.insert(insn, new MethodInsnNode(INVOKESTATIC, MENUS, "loading", "()V", false));
                        changes++;
                        break;
                    }
                }
            }
            if (changes == 0) {
                return bytes;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            System.out.println("[corvid] LoadingScreenRenderer: Corvid background while loading");
            return writer.toByteArray();
        } catch (RuntimeException e) {
            System.out.println("[corvid] LoadingScreenRenderer left as it is: " + e);
            return bytes;
        }
    }

    /** CustomColors' sky, fog and under-fluid colours ask corvid.feature.SmoothColors instead of CustomColormap.getColorSmooth. */
    private static int smoothColors(MethodNode m) {
        int n = 0;
        for (AbstractInsnNode insn : m.instructions.toArray()) {
            if (insn.getOpcode() == INVOKEVIRTUAL && ((MethodInsnNode) insn).owner.equals("net/optifine/CustomColormap")
                    && ((MethodInsnNode) insn).name.equals("getColorSmooth")
                    && ((MethodInsnNode) insn).desc.equals("(Lnet/minecraft/world/IBlockAccess;DDDI)I")) {
                m.instructions.set(insn, new MethodInsnNode(INVOKESTATIC, "corvid/feature/SmoothColors", "get",
                        "(Ljava/lang/Object;Lnet/minecraft/world/IBlockAccess;DDDI)I", false));
                n++;
            }
        }
        return n;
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
    private static final String FONT_BATCH = "corvid/feature/FontBatch";

    /** GlStateManager.translate, scale, rotate: {@code if (SkipIdentity.enabled && <no change>) { SkipIdentity.skipped++; return; }} */
    private static InsnList skipIdentity(String desc, boolean scale) {
        InsnList list = new InsnList();
        LabelNode vanilla = new LabelNode();
        boolean wide = desc.equals("(DDD)V");
        list.add(new FieldInsnNode(GETSTATIC, "corvid/feature/SkipIdentity", "enabled", "Z"));
        list.add(new JumpInsnNode(IFEQ, vanilla));
        int args = desc.equals("(FFFF)V") ? 1 : 3;
        for (int i = 0; i < args; i++) {
            if (wide) {
                list.add(new VarInsnNode(DLOAD, i * 2));
                list.add(new InsnNode(scale ? DCONST_1 : DCONST_0));
                list.add(new InsnNode(DCMPL));
            } else {
                list.add(new VarInsnNode(FLOAD, i));
                list.add(new InsnNode(scale ? FCONST_1 : FCONST_0));
                list.add(new InsnNode(FCMPL));
            }
            list.add(new JumpInsnNode(IFNE, vanilla));
        }
        list.add(new FieldInsnNode(GETSTATIC, "corvid/feature/SkipIdentity", "skipped", "J"));
        list.add(new InsnNode(LCONST_1));
        list.add(new InsnNode(LADD));
        list.add(new FieldInsnNode(PUTSTATIC, "corvid/feature/SkipIdentity", "skipped", "J"));
        list.add(new InsnNode(RETURN));
        list.add(vanilla);
        Object t = wide ? DOUBLE : FLOAT;
        Object[] locals = desc.equals("(FFFF)V") ? new Object[] {t, t, t, t} : new Object[] {t, t, t};
        list.add(new FrameNode(F_NEW, locals.length, locals, 0, new Object[0]));
        return list;
    }

    /** renderDefaultChar, renderUnicodeChar: their glBegin..glEnd go to FontBatch, which is told each texture bound. */
    private static int fontBatch(MethodNode m) {
        int n = 0;
        for (String[] gl : new String[][] {{"glBegin", "(I)V"}, {"glTexCoord2f", "(FF)V"}, {"glVertex3f", "(FFF)V"}, {"glEnd", "()V"}}) {
            n += redirect(m, INVOKESTATIC, "org/lwjgl/opengl/GL11", gl[0], gl[0], FONT_BATCH, gl[0], gl[1]);
        }
        for (AbstractInsnNode insn : m.instructions.toArray()) {
            if (insn.getOpcode() == INVOKEVIRTUAL && ((MethodInsnNode) insn).desc.equals("(Lnet/minecraft/util/ResourceLocation;)V")
                    && (((MethodInsnNode) insn).name.equals("bindTexture") || ((MethodInsnNode) insn).name.equals("func_110577_a"))) {
                InsnList hook = new InsnList();
                hook.add(new InsnNode(DUP));
                hook.add(new MethodInsnNode(INVOKESTATIC, FONT_BATCH, "texture", "(Ljava/lang/Object;)V", false));
                m.instructions.insertBefore(insn, hook);
                n++;
            }
        }
        return n;
    }

    /** renderStringAtPos, doDraw: the letters so far are drawn before any GlStateManager call but the colour, and any tessellator use. */
    private static int fontFlushes(MethodNode m) {
        int n = 0;
        for (AbstractInsnNode insn : m.instructions.toArray()) {
            if (!(insn instanceof MethodInsnNode)) {
                continue;
            }
            MethodInsnNode call = (MethodInsnNode) insn;
            boolean state = call.owner.equals("net/minecraft/client/renderer/GlStateManager") && !call.name.equals("func_179131_c")
                    && !call.name.equals("color");
            boolean draws = call.owner.equals("net/minecraft/client/renderer/Tessellator") || call.owner.equals("net/minecraft/client/renderer/WorldRenderer")
                    || call.owner.equals("org/lwjgl/opengl/GL11");
            if (state || draws) {
                m.instructions.insertBefore(insn, new MethodInsnNode(INVOKESTATIC, FONT_BATCH, "stateFlush", "()V", false));
                n++;
            }
        }
        return n;
    }

    /** doDraw: {@code if (NameTags.lines(posX, posY, width, struck, underlined, FONT_HEIGHT)) { posX += width; return; }} */
    private static InsnList tagLines() {
        InsnList list = new InsnList();
        LabelNode vanilla = new LabelNode();
        list.add(new VarInsnNode(ALOAD, 0));
        list.add(new FieldInsnNode(GETFIELD, FONT, "field_78295_j", "F"));
        list.add(new VarInsnNode(ALOAD, 0));
        list.add(new FieldInsnNode(GETFIELD, FONT, "field_78296_k", "F"));
        list.add(new VarInsnNode(FLOAD, 1));
        for (String[] field : new String[][] {{"field_78299_w", "Z"}, {"field_78300_v", "Z"}, {"field_78288_b", "I"}}) {
            list.add(new VarInsnNode(ALOAD, 0));
            list.add(new FieldInsnNode(GETFIELD, FONT, field[0], field[1]));
        }
        list.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/NameTags", "lines", "(FFFZZI)Z", false));
        list.add(new JumpInsnNode(IFEQ, vanilla));
        list.add(new VarInsnNode(ALOAD, 0));
        list.add(new InsnNode(DUP));
        list.add(new FieldInsnNode(GETFIELD, FONT, "field_78295_j", "F"));
        list.add(new VarInsnNode(FLOAD, 1));
        list.add(new InsnNode(FADD));
        list.add(new FieldInsnNode(PUTFIELD, FONT, "field_78295_j", "F"));
        list.add(new InsnNode(RETURN));
        list.add(vanilla);
        list.add(new FrameNode(F_NEW, 2, new Object[] {FONT, FLOAT}, 0, new Object[0]));
        return list;
    }

    /** renderDefaultChar and renderUnicodeChar: {@code float w = HdFont.draw(this, posX, posY, ch, italic); if (w >= 0) return w;} */
    private static InsnList fontDrawHook(String method, String type) {
        InsnList list = new InsnList();
        LabelNode vanilla = new LabelNode();
        list.add(new VarInsnNode(ALOAD, 0));
        list.add(new VarInsnNode(ALOAD, 0));
        list.add(new FieldInsnNode(GETFIELD, FONT, "field_78295_j", "F"));
        list.add(new VarInsnNode(ALOAD, 0));
        list.add(new FieldInsnNode(GETFIELD, FONT, "field_78296_k", "F"));
        list.add(new VarInsnNode(ILOAD, 1));
        list.add(new VarInsnNode(ILOAD, 2));
        list.add(new MethodInsnNode(INVOKESTATIC, "corvid/feature/HdFont", method, "(L" + FONT + ";FF" + type + "Z)F", false));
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

    private static InsnList buttonHook(String self, boolean readable) {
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
        list.add(new FrameNode(F_NEW, 4, new Object[] {self, MC, INTEGER, INTEGER}, 1, new Object[] {INTEGER}));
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
