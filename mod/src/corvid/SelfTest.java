package corvid;

import java.io.File;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import corvid.feature.ChatMentions;
import corvid.feature.Zoom;
import corvid.gui.HudEditorScreen;
import corvid.gui.MenuScreen;
import corvid.gui.SettingsScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiNewChat;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * With -Dcorvid.selftest: opens a flat world, switches every module on, opens each screen (with a screenshot to look
 * at), checks toggle sprint, zoom, compact chat, fullbright and the config file, prints RESULT lines and quits.
 */
final class SelfTest {
    private static final String WORLD = "corvid-selftest";
    private final Minecraft mc = Minecraft.getMinecraft();
    private int ticks, step;
    private boolean started;

    static void registerIfAsked() {
        if (Boolean.getBoolean("corvid.selftest")) {
            FMLCommonHandler.instance().bus().register(new SelfTest());
        }
    }

    private static void result(String name, boolean pass, String detail) {
        System.out.println("[corvid] RESULT " + name + " " + (pass ? "PASS" : "FAIL") + " " + detail);
    }

    private net.minecraft.client.gui.GuiScreen multiplayer;

    private int autoTextWait;
    private int entityBefore;
    private int entityDistance;
    private int tintAccent, tintDecoded, tintRecoloured;
    private static final net.minecraft.util.ResourceLocation TINT_ART = new net.minecraft.util.ResourceLocation("corvid", "textures/gui/emblem.png");
    private boolean entityEmpty;
    private int searchWaits;

    private int mobCount;
    private int[] mobPixels;

    /** The frame as it is now (bottom row first), ARGB. */
    private long itemFrames;
    private boolean lobbyHd;
    private String marketStatus;

    private int[] pixels() {
        net.minecraft.client.shader.Framebuffer fb = mc.getFramebuffer();
        int w = fb.framebufferTextureWidth, h = fb.framebufferTextureHeight;
        java.nio.IntBuffer buf = org.lwjgl.BufferUtils.createIntBuffer(w * h);
        net.minecraft.client.renderer.GlStateManager.bindTexture(fb.framebufferTexture);
        org.lwjgl.opengl.GL11.glGetTexImage(org.lwjgl.opengl.GL11.GL_TEXTURE_2D, 0, org.lwjgl.opengl.GL12.GL_BGRA,
                org.lwjgl.opengl.GL12.GL_UNSIGNED_INT_8_8_8_8_REV, buf);
        int[] out = new int[w * h];
        buf.get(out);
        return out;
    }
    private boolean mobBlur, tagBlur;

    /** Clicks a header tab of the menu window, x from the window's left edge. */
    private static void clickTab(int x) {
        net.minecraft.client.gui.GuiScreen screen = Minecraft.getMinecraft().currentScreen;
        net.minecraft.client.gui.ScaledResolution res = new net.minecraft.client.gui.ScaledResolution(Minecraft.getMinecraft());
        int wx = Math.max(6, res.getScaledWidth() / 40), wy = Math.max(6, Math.min(res.getScaledHeight() / 8, (res.getScaledHeight() - 250) / 2));
        try {
            for (java.lang.reflect.Method click : screen.getClass().getDeclaredMethods()) {
                if ((click.getName().equals("mouseClicked") || click.getName().equals("func_73864_a")) && click.getParameterCount() == 3) {
                    click.setAccessible(true);
                    click.invoke(screen, wx + 12 + x, wy + 38, 0);
                }
            }
        } catch (ReflectiveOperationException e) {
            System.out.println("[corvid] clickTab " + e);
        }
    }

    /** Every module with a background, its soft edge on, with something to show. */
    private void softEdgeSetUp() {
        java.util.List<Module> all = new java.util.ArrayList<Module>(Modules.hud());
        all.addAll(java.util.Arrays.asList(Modules.scoreboard, Modules.roundedChat, Modules.tabList, Modules.debugMenu, Modules.nametags));
        for (Module m : all) {
            if (m != Modules.get("keystrokes")) {
                setting(m, m == Modules.roundedChat ? "roundedchat.softedge" : "softedge").set(1);
            }
        }
        for (String id : new String[] {"scoreboard", "chat", "tablist", "debugmenu", "nametags", "keystrokes", "fps", "cps", "coords"}) {
            Modules.get(id).setEnabled(true);
        }
        setting(Modules.scoreboard, "numbers").set(1);
        net.minecraft.scoreboard.Scoreboard board = mc.theWorld.getScoreboard();
        if (board.getObjective("softedge") != null) {
            board.removeObjective(board.getObjective("softedge"));
        }
        net.minecraft.scoreboard.ScoreObjective side = board.addScoreObjective("softedge", net.minecraft.scoreboard.IScoreObjectiveCriteria.DUMMY);
        side.setDisplayName("\u00a7e\u00a7lSKYWARS");
        board.setObjectiveInDisplaySlot(1, side);
        String[] lines = {"\u00a7ewww.corvid.test", "\u00a71", "Mode: \u00a7cInsane", "Map: \u00a7aPlateau", "\u00a72", "Players left: \u00a7a12", "Next Event:"};
        for (int i = 0; i < lines.length; i++) {
            board.getValueFromObjective(lines[i], side).setScorePoints(i + 1);
        }
        for (int i = 1; i <= 4; i++) {
            mc.ingameGUI.getChatGUI().printChatMessage(new net.minecraft.util.ChatComponentText("Soft edge chat line " + i));
        }
        net.minecraft.client.entity.EntityOtherPlayerMP npc = new net.minecraft.client.entity.EntityOtherPlayerMP(mc.theWorld,
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "SoftEdge"));
        npc.setPositionAndRotation(mc.thePlayer.posX, mc.thePlayer.posY, mc.thePlayer.posZ + 3, 180, 0);
        mc.theWorld.addEntityToWorld(-9359, npc);
        mc.thePlayer.rotationYaw = 0;
        mc.thePlayer.rotationPitch = 0;
        mc.displayGuiScreen(null);
    }

    private void softEdgeCheck() {
        screenshot("corvid-soft-edge-world.png");
        int errors = Failures.count;
        mc.getFramebuffer().bindFramebuffer(true);
        mc.entityRenderer.setupOverlayRendering();
        net.minecraft.client.gui.ScaledResolution res = new net.minecraft.client.gui.ScaledResolution(mc);
        int f = res.getScaleFactor(), size = 8;
        // On white: a plain background from 40 to 80, its edge out to 88; read along its middle and down its corner.
        net.minecraft.client.gui.Gui.drawRect(0, 0, res.getScaledWidth(), res.getScaledHeight(), -1);
        net.minecraft.client.gui.Gui.drawRect(40, 40, 80, 80, 0x80000000);
        Render.softEdge(40, 40, 80, 80, 0, 0, size, 0x80000000);
        java.nio.ByteBuffer row = org.lwjgl.BufferUtils.createByteBuffer(4 * 40 * f);
        org.lwjgl.opengl.GL11.glReadPixels(60 * f, mc.displayHeight - 60 * f, 40 * f, 1, org.lwjgl.opengl.GL11.GL_RGBA, org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE, row);
        int step = 0, back = 0, inside = row.get(0) & 0xFF, outside = row.get(4 * (28 * f + 1)) & 0xFF;
        for (int i = 1; i < 40 * f; i++) {
            int d = (row.get(4 * i) & 0xFF) - (row.get(4 * i - 4) & 0xFF);
            step = Math.max(step, d);
            back = Math.max(back, -d);
        }
        // The fastest a smooth fade over 8 GUI pixels can change is 1.5 times its average.
        int most = (int) Math.ceil(1.5 * (255 - inside) / (size * f)) + 2;
        net.minecraft.client.gui.Gui.drawRect(0, 0, res.getScaledWidth(), res.getScaledHeight(), 0xFFB8C4CC);
        mc.ingameGUI.renderGameOverlay(1);
        screenshot("corvid-soft-edge-hud.png");
        net.minecraft.client.gui.Gui.drawRect(0, 0, res.getScaledWidth(), res.getScaledHeight(), 0xFFB8C4CC);
        mc.ingameGUI.getTabList().setHeader(new net.minecraft.util.ChatComponentText("Soft edge header"));
        mc.ingameGUI.getTabList().setFooter(new net.minecraft.util.ChatComponentText("Soft edge footer"));
        mc.gameSettings.showDebugInfo = true;
        Modules.debugMenu.take(java.util.Arrays.asList("Minecraft 1.8.9", "250 fps", "", "XYZ: 1 / 2 / 3"), java.util.Arrays.asList("Java 25", "", "Mem: 40%"));
        Modules.debugMenu.draw(false);
        corvid.feature.TabList.render(mc.ingameGUI.getTabList(), res.getScaledWidth(), mc.theWorld.getScoreboard(), null);
        mc.gameSettings.showDebugInfo = false;
        screenshot("corvid-soft-edge-tab.png");
        boolean ok = back == 0 && step <= most && outside == 255 && inside < 140 && Failures.count == errors;
        result("soft-edge", ok, "from " + inside + " inside to " + outside + " outside, biggest step " + step + " (allowed " + most
                + "), steps back " + back + ", modules failed " + (Failures.count - errors));
    }

    private int cornerTicks, f3Drawn;
    private final int[] seenChunks = new int[4];

    private int chunksSeen() {
        try {
            Field f = net.minecraft.client.renderer.RenderGlobal.class.getDeclaredField(
                    net.minecraft.launchwrapper.Launch.blackboard.get("fml.deobfuscatedEnvironment") == Boolean.TRUE ? "renderInfos" : "field_72755_R");
            f.setAccessible(true);
            return ((java.util.List<?>) f.get(mc.renderGlobal)).size();
        } catch (ReflectiveOperationException e) {
            return -1;
        }
    }

    private static double migrated(Module m, String from, double value, String to) {
        com.google.gson.JsonObject o = new com.google.gson.JsonObject();
        o.addProperty(from, value);
        m.migrate(o);
        return o.has(to) ? o.get(to).getAsDouble() : -1;
    }

    /** The world after a zoom with the camera still, Fullbright's key and level, corner sizes and their old settings. */
    private boolean cornersZoomKey() {
        int t = cornerTicks++;
        if (t == 0) {
            softEdgeSetUp();
            for (Module m : new Module[] {Modules.scoreboard, Modules.tabList, Modules.get("keystrokes"), Modules.get("coords"), Modules.get("fps")}) {
                setting(m, "rounded").set(1);
                setting(m, "radius").set(8);
                if (m != Modules.get("keystrokes")) {
                    setting(m, "softedge").set(0);
                }
            }
            setting(Modules.roundedChat, "roundedchat.softedge").set(0);
            setting(Modules.roundedChat, "roundedchat.rounded").set(1);
            setting(Modules.nametags, "rounded").set(1);
            setting(Modules.nametags, "softedge").set(0);
            setting(Modules.nametags, "background").set(0xC0000000L);
            setting(Modules.debugMenu, "rounded").set(1);
            setting(Modules.debugMenu, "softedge").set(0);
            mc.gameSettings.thirdPersonView = 0;
            setting(Modules.roundedChat, "roundedchat.radius").set(8);
            Modules.zoom.setEnabled(true);
        } else if (t == 60) {
            screenshot("corvid-corners.png");
            f3Drawn = corvid.feature.DebugMenu.drawn;
            mc.gameSettings.showDebugInfo = true;
        } else if (t == 90) {
            screenshot("corvid-corners-f3.png");
            result("f3-menu", corvid.feature.DebugMenu.drawn > f3Drawn, "F3 opened in the game is drawn by F3 Menu: " + (corvid.feature.DebugMenu.drawn - f3Drawn) + " sides");
            mc.gameSettings.showDebugInfo = false;
        } else if (t >= 200 && t < 680) {
            // 12 zooms of 40 ticks (a zoom out takes about 14; Minecraft's way is looked at sooner, before a chunk built by chance hides it), every other one searched as Minecraft does; the camera never moves.
            int at = (t - 200) % 40, fixed = (t - 200) / 40 % 2, look = fixed == 1 ? 36 : 22;
            if (at == 0) {
                corvid.feature.ChunkQueue.watchView = fixed == 1;
                Zoom.testZoom = true;
            } else if (at >= 2 && at < 8) {
                Modules.zoom.scroll(120);
            } else if (at == 14) {
                seenChunks[2] = chunksSeen();
                Zoom.testZoom = false;
            } else if (at == look) {
                seenChunks[3] = chunksSeen();
                mc.renderGlobal.setDisplayListEntitiesDirty();
            } else if (at == look + 2) {
                seenChunks[fixed] = Math.max(seenChunks[fixed], chunksSeen() - seenChunks[3]);
            }
        } else if (t == 680) {
            corvid.feature.ChunkQueue.watchView = true;
            result("zoom-out", seenChunks[0] > 10 && seenChunks[1] == 0, "most sections missing after a zoom, of " + chunksSeen() + " (" + seenChunks[2]
                    + " zoomed in): " + seenChunks[0] + " searched as Minecraft does, " + seenChunks[1] + " with the fix");
            net.minecraft.scoreboard.Scoreboard board = mc.theWorld.getScoreboard();
            board.setObjectiveInDisplaySlot(0, board.getObjectiveInDisplaySlot(1));
            setting(Modules.scoreboard, "blur").set(1);
            setting(Modules.scoreboard, "softedge").set(1);
            setting(Modules.tabList, "blur").set(1);
            KeyBinding.setKeyBindState(mc.gameSettings.keyBindPlayerList.getKeyCode(), true);
        } else if (t == 705) {
            screenshot("corvid-corners-tab.png");
            KeyBinding.setKeyBindState(mc.gameSettings.keyBindPlayerList.getKeyCode(), false);
            boolean was = Modules.fullbright.enabled();
            int keyWas = Keys.fullbright.getKeyCode();
            setting(Modules.fullbright, "key").set(org.lwjgl.input.Keyboard.KEY_NUMPAD7);
            KeyBinding.onTick(org.lwjgl.input.Keyboard.KEY_NUMPAD7);
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.fml.common.gameevent.InputEvent.KeyInputEvent());
            boolean flipped = Modules.fullbright.enabled() != was;
            Modules.fullbright.setEnabled(was);
            setting(Modules.fullbright, "key").set(keyWas);
            boolean start = setting(Modules.fullbright, "amount").defaultValue == 100 && Keys.fullbright.getKeyCodeDefault() == 0
                    && Modules.fullbright.name.equals("Fullbright");
            double[] old = {migrated(Modules.fullbright, "level", 50, "amount"), migrated(Modules.fullbright, "level", 25, "amount"),
                migrated(Modules.get("fps"), "radius", 0, "rounded"), migrated(Modules.get("fps"), "radius", 5, "rounded"),
                migrated(Modules.get("fps"), "radius", 5, "radius"), migrated(Modules.get("fps"), "radius", 0, "radius"),
                migrated(Modules.get("fps"), "rounded", 0, "rounded"), migrated(Modules.chat, "roundedchat.radius", 0, "roundedchat.rounded"), migrated(Modules.theme, "rounded", 0, "buttonradius")};
            com.google.gson.JsonObject shared = new com.google.gson.JsonParser().parse("{\"fps\":{\"settings\":{\"radius\":0}}}").getAsJsonObject();
            boolean fromShared = Config.filtered(shared).getAsJsonObject("fps").getAsJsonObject("settings").get("rounded").getAsDouble() == 0;
            result("fullbright-key", flipped && start, "its key flips it " + flipped + ", starts at 100 with no key " + start);
            result("old-settings", java.util.Arrays.equals(old, new double[] {-1, 25, 0, 1, 5, -1, 0, 0, 0}) && fromShared && Failures.count == 0,
                    java.util.Arrays.toString(old) + ", from a shared profile " + fromShared);
            mc.displayGuiScreen(new corvid.gui.SettingsScreen(null, Modules.fullbright));
        } else if (t == 720) {
            screenshot("corvid-fullbright.png");
            try {
                Field page = corvid.gui.OptionsScreen.class.getDeclaredField("page");
                page.setAccessible(true);
                page.setInt(null, 3);
            } catch (ReflectiveOperationException e) {
                System.out.println("[corvid] options page: " + e);
            }
            mc.displayGuiScreen(new corvid.gui.OptionsScreen(null, false));
        } else if (t == 735) {
            screenshot("corvid-controls.png");
            mc.displayGuiScreen(null);
            return false;
        }
        return true;
    }

    private int blurTicks, blurCopies;
    private long blurFrames, blurSince;
    private final double[] blurFps = new double[4];
    private String blurSeen;

    private void allBlur(int on) {
        java.util.List<Module> all = new java.util.ArrayList<Module>(Modules.hud());
        all.addAll(java.util.Arrays.asList(Modules.scoreboard, Modules.roundedChat, Modules.tabList, Modules.debugMenu, Modules.nametags));
        for (Module m : all) {
            setting(m, m == Modules.roundedChat ? "roundedchat.blur" : "blur").set(on);
        }
    }

    /** Background blur: a fine pattern comes out even, the modules look right, and FPS with it on and off, each with GUI Pre Render on and off. */
    private boolean backgroundBlur() {
        int t = blurTicks++;
        if (t == 0) {
            softEdgeSetUp();
            // The self-test switches every module on; this one would blur them all.
            Modules.backgroundBlur.setEnabled(false);
            allBlur(1);
        } else if (t == 30) {
            screenshot("corvid-blur-world.png");
            net.minecraft.client.gui.ScaledResolution res = new net.minecraft.client.gui.ScaledResolution(mc);
            mc.getFramebuffer().bindFramebuffer(true);
            mc.entityRenderer.setupOverlayRendering();
            Render.beginRects();
            for (int x = 0; x < res.getScaledWidth(); x += 2) {
                Render.rect(x, 0, x + 1, res.getScaledHeight(), 0xFFFFFFFF);
                Render.rect(x + 1, 0, x + 2, res.getScaledHeight(), 0xFF000000);
            }
            Render.endRects();
            corvid.theme.Frost.capture();
            corvid.theme.Frost.blur(100, 100, 160, 140, 3, 3, 0, 4, true);
            int f = res.getScaleFactor(), low = 255, high = 0;
            java.nio.ByteBuffer row = org.lwjgl.BufferUtils.createByteBuffer(4 * 50 * f);
            org.lwjgl.opengl.GL11.glReadPixels(105 * f, mc.displayHeight - 120 * f, 50 * f, 1, org.lwjgl.opengl.GL11.GL_RGBA, org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE, row);
            for (int i = 0; i < 50 * f; i++) {
                low = Math.min(low, row.get(4 * i) & 0xFF);
                high = Math.max(high, row.get(4 * i) & 0xFF);
            }
            allBlur(0);
            blurCopies = corvid.theme.Frost.copies;
            blurSeen = low + " to " + high;
            if (low < 110 || high > 145) {
                blurSeen += " (not even)";
            }
        } else if (t == 40) {
            // The Background Blur mod does it for all of them at once, only while it is on.
            Modules.backgroundBlur.setEnabled(true);
            boolean all = Modules.scoreboard.blurs() && Modules.tabList.blurs();
            Modules.backgroundBlur.setEnabled(false);
            if (!all || Modules.scoreboard.blurs()) {
                blurSeen += " (not even: Background Blur mod)";
            }
            blurSeen += ", copies made while every blur is off: " + (corvid.theme.Frost.copies - blurCopies);
        } else if (t > 40) {
            int at = (t - 41) % 20, round = (t - 41) / 80, mode = ((t - 41) / 20 + round) % 4;
            if (at == 0) {
                allBlur(mode % 2);
                setting(Modules.nametags, "blur").set(0);
                Modules.visuals.hudCache.set(mode / 2);
            } else if (at == 4) {
                blurFrames = Events.renderFrames;
                blurSince = System.nanoTime();
            } else if (at == 19) {
                blurFps[mode] += (Events.renderFrames - blurFrames) * 1e9 / (System.nanoTime() - blurSince) / 6;
            }
            if (t == 41 + 480 - 1) {
                Modules.visuals.hudCache.set(1);
                result("background-blur", !blurSeen.contains("not even") && blurSeen.endsWith(": 0") && Failures.count == 0,
                        "black and white lines blurred to " + blurSeen + String.format("; FPS without / with blur on every HUD module: GUI Pre Render off %.0f / %.0f, on %.0f / %.0f",
                        blurFps[0], blurFps[1], blurFps[2], blurFps[3]));
                return false;
            }
        }
        return true;
    }

    private int lookAt, lookTicks;

    /** The clean look on a screen of each kind, one after another; true while there is more. */
    private boolean cleanLook() {
        if (lookTicks++ == 0) {
            Modules.theme.buttonStyle.set(lookAt == 5 ? 1 : 0);
            net.minecraft.client.gui.GuiScreen screen = lookAt == 0 || lookAt == 5 ? new net.minecraft.client.gui.GuiIngameMenu()
                    : lookAt == 1 ? new net.minecraft.client.gui.GuiScreenOptionsSounds(null, mc.gameSettings)
                    : lookAt == 2 ? new corvid.gui.SettingsScreen(null, Modules.theme) : lookAt == 3 ? new corvid.gui.MenuScreen(null)
                    : new corvid.gui.OptionsScreen(null, false);
            mc.displayGuiScreen(screen);
            return true;
        }
        if (lookTicks < 20) {
            return true;
        }
        screenshot("corvid-clean-" + lookAt + ".png");
        lookTicks = 0;
        if (++lookAt < 6) {
            return true;
        }
        mc.displayGuiScreen(null);
        Modules.theme.buttonStyle.set(0);
        result("clean-look", Modules.theme.clean() && Failures.count == 0, "pause menu, sound sliders, Theme, mods and settings drawn in the clean look");
        return false;
    }

    private int pauseTitlesBefore;
    /** The marketplace deletes: a wrong key keeps a share, its key or (for an older share) its author takes it out. */
    private void marketDeleteCheck() {
        String key = "0123456789abcdef0123456789abcdef";
        java.util.function.BiFunction<String, Long, String> line = (body, time) -> {
            com.google.gson.JsonObject m = new com.google.gson.JsonObject();
            m.addProperty("event", "message");
            m.addProperty("id", "t" + time);
            m.addProperty("time", time);
            m.addProperty("message", body);
            return m.toString();
        };
        java.util.Map<String, corvid.feature.ProfileMarket.Entry> all = new java.util.LinkedHashMap<>();
        corvid.feature.ProfileMarket.Entry owned = corvid.feature.ProfileMarket.fromMessage(line.apply(
                "{\"name\":\"PvP\",\"author\":\"Seby\",\"profile\":{},\"owner\":\"" + corvid.feature.ProfileMarket.sha256(key) + "\"}", 100L));
        corvid.feature.ProfileMarket.Entry old = corvid.feature.ProfileMarket.fromMessage(line.apply(
                "{\"name\":\"Old\",\"author\":\"Seby\",\"profile\":{}}", 100L));
        all.put("seby/pvp", owned);
        all.put("seby/old", old);
        String share = "{\"name\":\"PvP\",\"author\":\"Seby\",\"profile\":{},\"owner\":\"" + corvid.feature.ProfileMarket.sha256("next") + "\"";
        java.util.Map<String, corvid.feature.ProfileMarket.Entry> taken = new java.util.LinkedHashMap<>(all);
        corvid.feature.ProfileMarket.put(taken, corvid.feature.ProfileMarket.fromMessage(line.apply(share + "}", 150L)));
        boolean safe = taken.get("seby/pvp") == owned;
        corvid.feature.ProfileMarket.put(taken, corvid.feature.ProfileMarket.fromMessage(line.apply(share + ",\"key\":\"" + key + "\"}", 160L)));
        result("market-takeover", safe && taken.get("seby/pvp") != owned, "a share without the key left the profile alone: " + safe
                + ", its owner's update took its place: " + (taken.get("seby/pvp") != owned));
        java.util.List<String[]> wrong = new java.util.ArrayList<>();
        wrong.add(corvid.feature.ProfileMarket.deleteMessage(line.apply("{\"delete\":\"PvP\",\"author\":\"Seby\",\"key\":\"nope\"}", 200L)));
        corvid.feature.ProfileMarket.applyDeletes(all, wrong);
        boolean keptOnWrongKey = all.containsKey("seby/pvp");
        java.util.List<String[]> right = new java.util.ArrayList<>();
        right.add(corvid.feature.ProfileMarket.deleteMessage(line.apply("{\"delete\":\"PvP\",\"author\":\"Seby\",\"key\":\"" + key + "\"}", 200L)));
        right.add(corvid.feature.ProfileMarket.deleteMessage(line.apply("{\"delete\":\"Old\",\"author\":\"Seby\",\"key\":\"\"}", 200L)));
        corvid.feature.ProfileMarket.applyDeletes(all, right);
        result("market-delete", keptOnWrongKey && all.isEmpty() && !Modules.cape.listed,
                "kept with a wrong key: " + keptOnWrongKey + ", deleted with the key and the older share by name: " + all.isEmpty()
                + ", Cape in the mod menu: " + Modules.cape.listed);
    }

    /** Leaves the world and loads a new default one (612), then the same one again (615); 613 and 616 wait until it is played. */
    private void worldLoad(int step) {
        switch (step) {
        case 612:
        case 615:
            loadStart = System.nanoTime();
            corvid.theme.Menus.leaveWorld();
            mc.loadWorld(null);
            if (step == 612) {
                delete(new File(mc.mcDataDir, "saves/corvid-loadtest"));
            }
            mc.launchIntegratedServer("corvid-loadtest", "corvid-loadtest", new WorldSettings(189L, WorldSettings.GameType.SURVIVAL,
                    true, false, WorldType.DEFAULT));
            loadReturned[step == 612 ? 0 : 1] = (System.nanoTime() - loadStart) / 1_000_000;
            break;
        case 613:
        case 616:
            if (mc.currentScreen != null) {
                this.step = step - 1;
                break;
            }
            loadPlayed[step == 613 ? 0 : 1] = (System.nanoTime() - loadStart) / 1_000_000;
            if (step == 616) {
                result("world-load", loadPlayed[0] < 1500 && corvid.feature.WorldLoad.spawnSkipped >= 2 && corvid.feature.WorldLoad.deferred > 0,
                        String.format("new world: launch returned after %d ms, playing after %d ms; same world again: %d ms, %d ms (leaving the"
                        + " first included); every queued chunk made after %d ms; spawn loads queued %d, chunks queued for later %d, still waiting %d", loadReturned[0], loadPlayed[0],
                        loadReturned[1], loadPlayed[1], loadFilled, corvid.feature.WorldLoad.spawnSkipped, corvid.feature.WorldLoad.deferred,
                        corvid.feature.WorldLoad.waiting()));
            }
            break;
        case 614:
            if (corvid.feature.WorldLoad.waiting() > 0 && System.nanoTime() - loadStart < 30_000_000_000L) {
                this.step = step - 1;
                break;
            }
            loadFilled = (System.nanoTime() - loadStart) / 1_000_000;
            break;
        default:
            break;
        }
    }

    /**
     * Checks Pixels.argb against getRGB and Png.read against ImageIO, then applies a 128x pack (made from the vanilla
     * textures, in the test home) and times reloads with and without them.
     */
    private void resourceReload() {
        String wrong = pixelsMismatch();
        net.minecraft.client.resources.ResourcePackRepository repo = mc.getResourcePackRepository();
        repo.updateRepositoryEntriesAll();
        java.util.List<net.minecraft.client.resources.ResourcePackRepository.Entry> packs = new java.util.ArrayList<>();
        for (Object o : repo.getRepositoryEntriesAll()) {
            net.minecraft.client.resources.ResourcePackRepository.Entry e = (net.minecraft.client.resources.ResourcePackRepository.Entry) o;
            if (e.getResourcePackName().equals("corvid-hd-test.zip")) {
                packs.add(e);
            }
        }
        repo.setRepositories(packs);
        long[] took = new long[4];
        for (int i = 0; i < took.length; i++) {
            corvid.feature.Pixels.fast = corvid.feature.Png.fast = i % 2 == 1;
            long start = System.nanoTime();
            mc.refreshResources();
            took[i] = (System.nanoTime() - start) / 1_000_000;
        }
        corvid.feature.Pixels.fast = corvid.feature.Png.fast = true;
        repo.setRepositories(new java.util.ArrayList<net.minecraft.client.resources.ResourcePackRepository.Entry>());
        mc.refreshResources();
        result("resource-reload", wrong == null && packs.size() == 1 && Failures.count == 0, "Pixels.argb differs from getRGB: " + wrong
                + "; 128x pack found: " + packs.size() + "; reloads with ImageIO and getRGB " + took[0] + " and " + took[2] + " ms, with Png and Pixels "
                + took[1] + " and " + took[3] + " ms");
    }

    /** Every state of every block: withProperty for each other value gives the state whose properties match, found by search. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private void blockTablesCheck() {
        int checked = 0;
        String wrong = null;
        for (Object o : net.minecraft.block.Block.blockRegistry) {
            java.util.List<net.minecraft.block.state.IBlockState> valid = ((net.minecraft.block.Block) o).getBlockState().getValidStates();
            java.util.Map<java.util.Map, net.minecraft.block.state.IBlockState> byProperties = new java.util.HashMap<>();
            for (net.minecraft.block.state.IBlockState s : valid) {
                byProperties.put(new java.util.HashMap(s.getProperties()), s);
            }
            for (net.minecraft.block.state.IBlockState s : valid) {
                for (Object p : s.getPropertyNames()) {
                    net.minecraft.block.properties.IProperty property = (net.minecraft.block.properties.IProperty) p;
                    for (Object v : property.getAllowedValues()) {
                        java.util.Map want = new java.util.HashMap(s.getProperties());
                        want.put(property, v);
                        if (s.withProperty(property, (Comparable) v) != byProperties.get(want) && wrong == null) {
                            wrong = s + " with " + property.getName() + "=" + v;
                        }
                        checked++;
                    }
                }
            }
        }
        result("block-tables", wrong == null && checked > 10_000, "neighbour states checked: " + checked + ", first wrong: " + wrong);
    }

    /**
     * Natural Textures: OptiFine's own list is loaded and turns gravel's top at some places. Shaders: a GLSL 1.20 shader
     * with flat compiles after ShaderFix (on a strict driver, such as AMD's, not before).
     */
    private void naturalAndShaders() {
        String natural;
        try {
            boolean was = (boolean) mc.gameSettings.getClass().getField("ofNaturalTextures").get(mc.gameSettings);
            mc.gameSettings.getClass().getField("ofNaturalTextures").set(mc.gameSettings, true);
            Class<?> nt = Class.forName("net.optifine.NaturalTextures");
            nt.getMethod("update").invoke(null);
            java.util.List<net.minecraft.client.renderer.block.model.BakedQuad> quads = mc.getBlockRendererDispatcher().getBlockModelShapes()
                    .getModelForState(net.minecraft.init.Blocks.gravel.getDefaultState()).getFaceQuads(net.minecraft.util.EnumFacing.UP);
            java.lang.reflect.Method turn = nt.getMethod("getNaturalTexture", net.minecraft.util.BlockPos.class,
                    net.minecraft.client.renderer.block.model.BakedQuad.class);
            int turned = 0;
            for (int x = 0; x < 8; x++) {
                for (int z = 0; z < 8; z++) {
                    turned += turn.invoke(null, new net.minecraft.util.BlockPos(x, 64, z), quads.get(0)) != quads.get(0) ? 1 : 0;
                }
            }
            mc.gameSettings.getClass().getField("ofNaturalTextures").set(mc.gameSettings, was);
            nt.getMethod("update").invoke(null);
            natural = "gravel tops turned at " + turned + " of 64 places";
        } catch (ReflectiveOperationException | RuntimeException e) {
            natural = "failed: " + e;
        }
        String source = "#version 120\nflat varying vec4 color;\nvoid main() { gl_FragColor = color; }\n";
        boolean raw = compiles(source), fixed = compiles(corvid.feature.ShaderFix.fix(source));
        result("natural-shaders", natural.startsWith("gravel") && !natural.startsWith("gravel tops turned at 0 ") && fixed,
                "Natural Textures: " + natural + "; GLSL 1.20 flat shader compiles as written: " + raw + ", fixed: " + fixed
                + "; sources fixed while loading: " + corvid.feature.ShaderFix.fixed);
    }

    /** The shader pack's options read by OptiFine's own scan and by ShaderFix's: the same options, and the time each takes. */
    private void shaderOptions() {
        try {
            Class<?> shaders = Class.forName("net.optifine.shaders.Shaders");
            java.lang.reflect.Field pack = shaders.getDeclaredField("shaderPack"), dims = shaders.getDeclaredField("shaderPackDimensions"),
                    programs = shaders.getDeclaredField("programs");
            pack.setAccessible(true);
            dims.setAccessible(true);
            programs.setAccessible(true);
            Object p = programs.get(null);
            String[] names = (String[]) p.getClass().getMethod("getProgramNames").invoke(p);
            java.lang.reflect.Method parse = Class.forName("net.optifine.shaders.config.ShaderPackParser").getMethod("parseShaderPackOptions",
                    Class.forName("net.optifine.shaders.IShaderPack"), String[].class, java.util.List.class);
            String[] seen = new String[2];
            long[] took = new long[2];
            for (int pass = 0; pass < 4; pass++) {
                corvid.feature.ShaderFix.optionSets = pass % 2 == 0;
                long start = System.nanoTime();
                Object[] options = (Object[]) parse.invoke(null, pack.get(null), names, dims.get(null));
                took[pass % 2] = System.nanoTime() - start;
                StringBuilder all = new StringBuilder();
                for (Object o : options) {
                    all.append(o.getClass().getMethod("getName").invoke(o)).append('=').append(o.getClass().getMethod("getValueDefault").invoke(o))
                            .append(o.getClass().getMethod("isEnabled").invoke(o)).append(java.util.Arrays.toString((Object[]) o.getClass().getMethod("getPaths").invoke(o))).append(';');
                }
                seen[pass % 2] = all.toString();
            }
            corvid.feature.ShaderFix.optionSets = true;
            result("shader-options", seen[0].equals(seen[1]) && seen[0].length() > 100, String.format("options the same: %b (%d characters);"
                    + " read in %d ms, as OptiFine reads them %d ms", seen[0].equals(seen[1]), seen[0].length(), took[0] / 1000000, took[1] / 1000000));
        } catch (ReflectiveOperationException | RuntimeException e) {
            result("shader-options", false, "failed: " + e);
        }
    }

    private static final String[] FILTER_NAMES = {"as set", "mipmap levels 0", "mipmap type trilinear", "anisotropic 16", "as set again"};
    private final double[] filterFps = new double[FILTER_NAMES.length];
    private final String[] filterGl = new String[FILTER_NAMES.length];
    private int filterTick;

    /**
     * Without shaders, looking at the horizon: under each texture filtering setting, 3 s to settle after the reload, then
     * 2 s of frame rate. Holds its step until all are done.
     */
    private void filterFps(int at) {
        if (at != 1451) {
            return;
        }
        int config = filterTick / 100, offset = filterTick % 100;
        filterTick++;
        if (config >= FILTER_NAMES.length) {
            StringBuilder out = new StringBuilder();
            for (int i = 0; i < FILTER_NAMES.length; i++) {
                out.append(String.format("%s %.0f fps (%s); ", FILTER_NAMES[i], filterFps[i], filterGl[i]));
            }
            mc.gameSettings.hideGUI = false;
            result("filter-fps", true, out.toString());
            return;
        }
        step = at - 1;
        try {
            if (offset == 0) {
                mc.gameSettings.hideGUI = true;
                mc.thePlayer.rotationPitch = 0;
                mc.thePlayer.rotationYaw = 0;
                Class<?> gs = mc.gameSettings.getClass();
                int levels = config == 1 ? 0 : 4;
                gs.getField("ofMipmapType").setInt(mc.gameSettings, config == 2 ? 3 : 0);
                gs.getField("ofAfLevel").setInt(mc.gameSettings, config == 3 ? 16 : 1);
                mc.gameSettings.mipmapLevels = levels;
                mc.getTextureMapBlocks().setMipmapLevels(levels);
                mc.refreshResources();
                System.out.println("[corvid] filter window " + FILTER_NAMES[config] + " from " + System.currentTimeMillis());
            } else if (offset == 60) {
                fpsStart();
            } else if (offset == 99) {
                filterFps[config] = fpsEnd();
                net.minecraft.client.renderer.GlStateManager.bindTexture(mc.getTextureMapBlocks().getGlTextureId());
                filterGl[config] = "min filter " + Integer.toHexString(org.lwjgl.opengl.GL11.glGetTexParameteri(3553, 0x2801)) + ", max level "
                        + org.lwjgl.opengl.GL11.glGetTexParameteri(3553, 0x813D) + ", anisotropy " + org.lwjgl.opengl.GL11.glGetTexParameterf(3553, 0x84FE);
                System.out.println("[corvid] filter window end " + System.currentTimeMillis());
            }
        } catch (ReflectiveOperationException e) {
            result("filter-fps", false, e.toString());
        }
    }

    private int aaTick;
    private final double[] aaFps = new double[2];
    private final int[] aaEdge = new int[2];
    private String aaSamples;

    /**
     * Antialiasing (OptiFine's AA level, set before the start): the window's samples, how many pixels along a drawn
     * diagonal come out in between (smoothed), and the frame rate, with Minecraft's framebuffer on (as it plays) and off.
     */
    private void antialiasing() {
        int mode = aaTick / 100, offset = aaTick % 100;
        aaTick++;
        if (mode >= 2) {
            mc.gameSettings.fboEnable = true;
            mc.gameSettings.hideGUI = false;
            result("antialiasing", true, String.format("%s; framebuffer on (as played): %d smoothed edge pixels, %.0f fps;"
                    + " framebuffer off: %d smoothed edge pixels, %.0f fps", aaSamples, aaEdge[0], aaFps[0], aaEdge[1], aaFps[1]));
            return;
        }
        step = 1600;
        if (offset == 0) {
            mc.gameSettings.hideGUI = true;
            mc.thePlayer.rotationPitch = 0;
            mc.thePlayer.rotationYaw = 0;
            mc.gameSettings.fboEnable = mode == 0;
            if (mode == 0) {
                org.lwjgl.opengl.GL30.glBindFramebuffer(org.lwjgl.opengl.GL30.GL_FRAMEBUFFER, 0);
                aaSamples = "window samples " + org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL13.GL_SAMPLES) + ", AA level "
                        + net.minecraft.client.renderer.OpenGlHelper.isFramebufferEnabled();
                try {
                    aaSamples = "window samples " + org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL13.GL_SAMPLES) + ", OptiFine AA level "
                            + mc.gameSettings.getClass().getField("ofAaLevel").getInt(mc.gameSettings);
                } catch (ReflectiveOperationException e) {
                    aaSamples += " (" + e + ")";
                }
            }
        } else if (offset == 20) {
            aaEdge[mode] = edgePixels();
            fpsStart();
        } else if (offset == 99) {
            aaFps[mode] = fpsEnd();
        }
    }

    /** Draws a white diagonal on black where the frame is drawn and counts its pixels that are neither (smoothed). */
    private int edgePixels() {
        boolean fbo = net.minecraft.client.renderer.OpenGlHelper.isFramebufferEnabled();
        if (fbo) {
            mc.getFramebuffer().bindFramebuffer(true);
        } else {
            org.lwjgl.opengl.GL30.glBindFramebuffer(org.lwjgl.opengl.GL30.GL_FRAMEBUFFER, 0);
            org.lwjgl.opengl.GL11.glDrawBuffer(org.lwjgl.opengl.GL11.GL_BACK);
            org.lwjgl.opengl.GL11.glViewport(0, 0, mc.displayWidth, mc.displayHeight);
        }
        org.lwjgl.opengl.GL11.glMatrixMode(org.lwjgl.opengl.GL11.GL_PROJECTION);
        org.lwjgl.opengl.GL11.glPushMatrix();
        org.lwjgl.opengl.GL11.glLoadIdentity();
        org.lwjgl.opengl.GL11.glOrtho(0, mc.displayWidth, 0, mc.displayHeight, -1, 1);
        org.lwjgl.opengl.GL11.glMatrixMode(org.lwjgl.opengl.GL11.GL_MODELVIEW);
        org.lwjgl.opengl.GL11.glPushMatrix();
        org.lwjgl.opengl.GL11.glLoadIdentity();
        net.minecraft.client.renderer.GlStateManager.disableTexture2D();
        net.minecraft.client.renderer.GlStateManager.disableDepth();
        net.minecraft.client.renderer.GlStateManager.disableBlend();
        net.minecraft.client.renderer.GlStateManager.disableAlpha();
        net.minecraft.client.renderer.GlStateManager.disableLighting();
        net.minecraft.client.renderer.GlStateManager.disableFog();
        net.minecraft.client.renderer.GlStateManager.color(0, 0, 0, 1);
        org.lwjgl.opengl.GL11.glBegin(org.lwjgl.opengl.GL11.GL_QUADS);
        org.lwjgl.opengl.GL11.glVertex2f(0, 0);
        org.lwjgl.opengl.GL11.glVertex2f(64, 0);
        org.lwjgl.opengl.GL11.glVertex2f(64, 64);
        org.lwjgl.opengl.GL11.glVertex2f(0, 64);
        org.lwjgl.opengl.GL11.glEnd();
        net.minecraft.client.renderer.GlStateManager.color(1, 1, 1, 1);
        org.lwjgl.opengl.GL11.glBegin(org.lwjgl.opengl.GL11.GL_TRIANGLES);
        org.lwjgl.opengl.GL11.glVertex2f(0, 0);
        org.lwjgl.opengl.GL11.glVertex2f(64, 0);
        org.lwjgl.opengl.GL11.glVertex2f(0, 37);
        org.lwjgl.opengl.GL11.glEnd();
        java.nio.ByteBuffer buf = org.lwjgl.BufferUtils.createByteBuffer(64 * 64 * 4);
        if (!fbo) {
            org.lwjgl.opengl.GL11.glReadBuffer(org.lwjgl.opengl.GL11.GL_BACK);
        }
        org.lwjgl.opengl.GL11.glReadPixels(0, 0, 64, 64, org.lwjgl.opengl.GL11.GL_RGBA, org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE, buf);
        org.lwjgl.opengl.GL11.glPopMatrix();
        org.lwjgl.opengl.GL11.glMatrixMode(org.lwjgl.opengl.GL11.GL_PROJECTION);
        org.lwjgl.opengl.GL11.glPopMatrix();
        org.lwjgl.opengl.GL11.glMatrixMode(org.lwjgl.opengl.GL11.GL_MODELVIEW);
        net.minecraft.client.renderer.GlStateManager.enableTexture2D();
        net.minecraft.client.renderer.GlStateManager.enableDepth();
        int between = 0;
        for (int i = 0; i < 64 * 64; i++) {
            int r = buf.get(i * 4) & 255;
            between += r > 20 && r < 235 ? 1 : 0;
        }
        return between;
    }

    private static final String[] SHADER_COSTS = {"shader AA off", "shader AA 4x", "shader AA off again"};
    private static final String[] MAX_COSTS = {"all at max", "OptiFine multi-texture off (AF 1, AA 0; window still multisampled)",
        "all at max again", "multi-texture and multisampling off", "all at max a third time"};
    private int costTick;
    private final double[] costFps = new double[6];
    private final StringBuilder costGl = new StringBuilder();

    /**
     * Frame rate under heavy texture settings, 3 s each after 1 s to settle, looking at the horizon. With a shader pack:
     * OptiFine's shader antialiasing off, 4x, off. Without, started with everything at its highest: each of anisotropic
     * filtering, the window's multisampling and the block atlas's mipmaps switched off where OpenGL uses it, then all.
     */
    private void costs(boolean shaders) {
        String[] names = shaders ? SHADER_COSTS : MAX_COSTS;
        int phase = costTick / 80, offset = costTick % 80;
        costTick++;
        if (phase >= names.length) {
            StringBuilder out = new StringBuilder();
            for (int i = 0; i < names.length; i++) {
                out.append(String.format("%s %.0f fps; ", names[i], costFps[i]));
            }
            mc.gameSettings.hideGUI = false;
            for (int i = 0; i < 30 && !shaders; i++) {
                mc.theWorld.removeEntityFromWorld(-8500 - i);
                mc.theWorld.removeEntityFromWorld(-8600 - i);
            }
            result(shaders ? "shader-aa-cost" : "max-settings-cost", true, out + costGl.toString());
            return;
        }
        step--;
        if (offset == 0) {
            mc.gameSettings.hideGUI = true;
            mc.thePlayer.rotationPitch = 0;
            mc.thePlayer.rotationYaw = 0;
            if (shaders) {
                try {
                    Class<?> sh = Class.forName("net.optifine.shaders.Shaders");
                    sh.getField("configAntialiasingLevel").setInt(null, phase == 1 ? 4 : 0);
                    boolean set = (boolean) mc.entityRenderer.getClass().getMethod("setFxaaShader", int.class).invoke(mc.entityRenderer, phase == 1 ? 4 : 0);
                    costGl.append(names[phase]).append(": set ").append(set).append(", post shader ").append(mc.entityRenderer.getShaderGroup() != null).append("; ");
                } catch (ReflectiveOperationException e) {
                    costGl.append(e);
                }
                return;
            }
            if (phase == 0) {
                for (int i = 0; i < 30; i++) {
                    net.minecraft.entity.item.EntityArmorStand stand = new net.minecraft.entity.item.EntityArmorStand(mc.theWorld);
                    double angle = i * Math.PI * 2 / 30;
                    stand.setPosition(mc.thePlayer.posX + Math.sin(angle) * 5, mc.thePlayer.posY, mc.thePlayer.posZ + 4 + Math.cos(angle) * 3);
                    stand.setCurrentItemOrArmor(0, new net.minecraft.item.ItemStack(net.minecraft.init.Items.diamond_sword));
                    stand.setCurrentItemOrArmor(1, new net.minecraft.item.ItemStack(net.minecraft.init.Items.diamond_boots));
                    stand.setCurrentItemOrArmor(2, new net.minecraft.item.ItemStack(net.minecraft.init.Items.diamond_leggings));
                    stand.setCurrentItemOrArmor(3, new net.minecraft.item.ItemStack(net.minecraft.init.Items.diamond_chestplate));
                    stand.setCurrentItemOrArmor(4, new net.minecraft.item.ItemStack(net.minecraft.init.Items.diamond_helmet));
                    mc.theWorld.addEntityToWorld(-8500 - i, stand);
                    net.minecraft.entity.item.EntityItem item = new net.minecraft.entity.item.EntityItem(mc.theWorld, mc.thePlayer.posX + Math.sin(angle) * 3,
                            mc.thePlayer.posY + 1, mc.thePlayer.posZ + 4 + Math.cos(angle) * 2, new net.minecraft.item.ItemStack(i % 2 == 0
                            ? net.minecraft.init.Blocks.wool : net.minecraft.init.Blocks.planks, 1, i % 16));
                    mc.theWorld.addEntityToWorld(-8600 - i, item);
                }
            }
            try {
                boolean multi = phase != 1 && phase != 3;
                mc.gameSettings.getClass().getField("ofAfLevel").setInt(mc.gameSettings, multi ? 16 : 1);
                mc.gameSettings.getClass().getField("ofAaLevel").setInt(mc.gameSettings, multi ? 16 : 0);
            } catch (ReflectiveOperationException e) {
                costGl.append(e);
            }
            if (phase == 3) {
                org.lwjgl.opengl.GL11.glDisable(org.lwjgl.opengl.GL13.GL_MULTISAMPLE);
            } else {
                org.lwjgl.opengl.GL11.glEnable(org.lwjgl.opengl.GL13.GL_MULTISAMPLE);
            }
            int atlas = mc.getTextureMapBlocks().getGlTextureId();
            net.minecraft.client.renderer.GlStateManager.bindTexture(atlas);
            if (phase == 0) {
                costGl.append(String.format("as loaded: window samples %d, anisotropy %.0f, min filter %x, max level %d",
                        org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL13.GL_SAMPLES), org.lwjgl.opengl.GL11.glGetTexParameterf(3553, 0x84FE),
                        org.lwjgl.opengl.GL11.glGetTexParameteri(3553, 0x2801), org.lwjgl.opengl.GL11.glGetTexParameteri(3553, 0x813D)));
            }
        } else if (offset == 20) {
            fpsStart();
        } else if (offset == 79) {
            costFps[phase] = fpsEnd();
        }
    }

    private int applyTick;
    private final StringBuilder applied = new StringBuilder();
    private boolean appliedOk = true, motionWas;

    /**
     * The shader antialiasing picked the way the shaders menu picks it (level, then the shaders reloaded), without leaving
     * the world and with Menu Blur in use while it is picked (as in the menu): FXAA 4x is in place a few ticks after the
     * menu closes, and gone after off is picked. Motion Blur is off meanwhile: it comes before FXAA.
     */
    private int tipTick;
    private int sectionTick;
    private int bowTick;
    private boolean bowWas;
    private double bowSpeed;
    /** Self-test 1611: each frame's length and when it ended (wall clock, to find it in the profile). */
    static long[] frameNanos;
    private static long[] frameAt;
    private static int frameCount;
    private static long lastFrame;

    static void frame() {
        long now = System.nanoTime();
        if (lastFrame != 0 && frameCount < frameNanos.length) {
            frameNanos[frameCount] = now - lastFrame;
            frameAt[frameCount++] = System.currentTimeMillis();
        }
        lastFrame = now;
    }

    private int skinTick, walkTick, hudTick, settingTick, f1Tick, fsTick, crowdTick;
    private final double[] crowdFps = new double[4], wallFps = new double[4];
    private int wallTick;
    private int[] wallOrigin;
    private double cullWas;
    private boolean slimeShadowsWas;
    private boolean wallHidden, wallWhole;
    private final List<net.minecraft.entity.Entity> crowd = new java.util.ArrayList<>();
    private boolean fsWas;
    private final double[] fsFps = new double[4];
    private final double[] f1Fps = new double[4];
    private final double[][] costs = new double[10][4];
    private double hudWas;
    private final double[] hudFps = new double[4];
    private boolean animWas;
    private String skinOwn, skinOff;
    private net.minecraft.world.WorldSettings.GameType bowMode;
    private net.minecraft.item.ItemStack bowStack;
    private int sneakTick;
    private boolean sneakWas;
    private final StringBuilder sneakEyes = new StringBuilder();
    private double[] fpsWas;

    /** Fog Customizer's settings with the mouse resting on the row whose name is cut short: its tooltip shows. */
    private void settingTip() {
        int t = tipTick++;
        step--;
        try {
            if (t == 0) {
                mc.displayGuiScreen(new corvid.gui.SettingsScreen(null, Modules.fog));
            } else if (t == 5) {
                Object screen = mc.currentScreen;
                java.util.List<?> list = (java.util.List<?>) page(screen, "rows");
                int i = 0;
                while (!(list.get(i) instanceof Setting) || !((Setting) list.get(i)).name.startsWith("Override vanilla fog values")) {
                    i++;
                }
                tipTarget = list.get(i);
                int scale = new net.minecraft.client.gui.ScaledResolution(mc).getScaleFactor();
                int[] at = rowAt(screen, tipTarget);
                int x = at[0] * scale, y = at[1] * scale;
                org.lwjgl.input.Mouse.setCursorPosition(x, mc.displayHeight - y);
            } else if (t == 60) {
                screenshot("corvid-setting-tip.png");
                result("setting-tip", corvid.gui.Draw.tipDrawn == tipTarget && ((Setting) tipTarget).description() != null,
                        "tooltip over \"" + ((Setting) tipTarget).name + "\": " + (corvid.gui.Draw.tipDrawn == tipTarget ? "shown" : "not shown"));
                mc.displayGuiScreen(null);
                step++;
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            result("setting-tip", false, e.toString());
            mc.displayGuiScreen(null);
            step++;
        }
    }

    private Object tipTarget;

    private static Object page(Object screen, String name) throws ReflectiveOperationException {
        Field f = screen.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(screen);
    }

    /** On the whole screen, a point 40 right and 8 down in a row of an open mod page. */
    private static int[] rowAt(Object screen, Object row) throws ReflectiveOperationException {
        java.lang.reflect.Method rowY = screen.getClass().getDeclaredMethod("rowY", Object.class), left = screen.getClass().getDeclaredMethod("contentX");
        rowY.setAccessible(true);
        left.setAccessible(true);
        return onScreen(screen, (Integer) left.invoke(screen) + 40, (Integer) rowY.invoke(screen, row) + 8);
    }

    private static int[] onScreen(Object screen, int x, int y) throws ReflectiveOperationException {
        Object window = page(screen, "window");
        return new int[] {(Integer) page(window, "x") + x, (Integer) page(window, "y") + y};
    }

    private static void mouse(Object screen, int[] at, String srg, String name) throws ReflectiveOperationException {
        for (java.lang.reflect.Method m : screen.getClass().getDeclaredMethods()) {
            if ((m.getName().equals(srg) || m.getName().equals(name)) && m.getParameterCount() == 3) {
                m.setAccessible(true);
                m.invoke(screen, at[0], at[1], 0);
                return;
            }
        }
        throw new NoSuchMethodException(name);
    }

    private static void press(net.minecraft.client.gui.GuiScreen screen, int[] at) throws ReflectiveOperationException {
        mouse(screen, at, "func_73864_a", "mouseClicked");
        mouse(screen, at, "func_146286_b", "mouseReleased");
    }

    private int tabTick;

    /** The tab list as a server sends it: a header, a footer and many players, on one rounded panel. */
    @SuppressWarnings("unchecked")
    private int invTick;

    /**
     * The player in the inventory hides what is behind: the screen drawn over red and over blue, a pixel that changes
     * less than the bare background but still changes is a see-through player. 3D Skin's outer layer has half clear pixels.
     */
    private boolean inventoryPlayer() {
        if (invTick == 0) {
            if (System.getProperty("corvid.selftest.profile") != null) {
                Config.loadProfile(System.getProperty("corvid.selftest.profile"));
            }
            java.awt.image.BufferedImage skin = new java.awt.image.BufferedImage(64, 64, java.awt.image.BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < 64; y++) {
                for (int x = 0; x < 64; x++) {
                    boolean outer = y < 16 ? x >= 32 : y >= 32 && (y < 48 || x < 16 || x >= 48);
                    skin.setRGB(x, y, outer ? (x + y & 3) == 0 ? 0x8040C040 : 0 : 0xFFC08040);
                }
            }
            mc.getTextureManager().loadTexture(mc.thePlayer.getLocationSkin(), new net.minecraft.client.renderer.texture.DynamicTexture(skin));
            Modules.get("skinlayers").setEnabled(true);
            setting(Modules.get("skinlayers"), "transparent").set(1);
            // Its blurred picture of the world would cover the two colours.
            tagBlur = Modules.backgroundBlur.enabled();
            Modules.backgroundBlur.setEnabled(false);
            mc.playerController.setGameType(WorldSettings.GameType.SURVIVAL);
            mc.displayGuiScreen(new net.minecraft.client.gui.inventory.GuiInventory(mc.thePlayer));
        }
        if (++invTick < 40) {
            return true;
        }
        screenshot("corvid-inventory-player.png");
        net.minecraft.client.gui.ScaledResolution sr = new net.minecraft.client.gui.ScaledResolution(mc);
        int k = sr.getScaleFactor(), left = (sr.getScaledWidth() - 176) / 2, top = (sr.getScaledHeight() - 166) / 2;
        int w = 50 * k, h = 70 * k, x = (left + 27) * k, y = mc.displayHeight - (top + 78) * k;
        java.nio.ByteBuffer[] seen = new java.nio.ByteBuffer[2];
        // The held sword's glint moves between the two draws.
        mc.thePlayer.inventory.mainInventory[mc.thePlayer.inventory.currentItem] = null;
        for (int i = 0; i < 2; i++) {
            mc.getFramebuffer().bindFramebuffer(true);
            mc.entityRenderer.setupOverlayRendering();
            net.minecraft.client.renderer.GlStateManager.clearColor(i == 0 ? 1 : 0, 0, i, 1);
            net.minecraft.client.renderer.GlStateManager.clear(16640);
            // The player looks where the mouse was one draw ago, so the first draw only settles the pose.
            for (int draw = i; draw < 2; draw++) {
                net.minecraft.client.renderer.GlStateManager.clear(16640);
                // What some mod before it left behind.
                net.minecraft.client.renderer.GlStateManager.disableDepth();
                mc.currentScreen.drawScreen(0, 0, 0);
            }
            mc.getFramebuffer().bindFramebuffer(true);
            seen[i] = org.lwjgl.BufferUtils.createByteBuffer(w * h * 4);
            org.lwjgl.opengl.GL11.glPixelStorei(org.lwjgl.opengl.GL11.GL_PACK_ALIGNMENT, 1);
            org.lwjgl.opengl.GL11.glReadPixels(x, y, w, h, org.lwjgl.opengl.GL11.GL_RGBA, org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE, seen[i]);
        }
        int[] diff = new int[w * h];
        int most = 0, solid = 0, through = 0;
        for (int i = 0; i < diff.length; i++) {
            diff[i] = Math.abs((seen[0].get(i * 4) & 255) - (seen[1].get(i * 4) & 255));
            most = Math.max(most, diff[i]);
        }
        for (int d : diff) {
            solid += d <= 2 ? 1 : 0;
            through += d > 2 && d < most - 6 ? 1 : 0;
        }
        mc.displayGuiScreen(null);
        Modules.backgroundBlur.setEnabled(tagBlur);
        result("inventory-player", most > 20 && solid > w * h / 10 && through < w * h / 200, "over red and blue: " + solid + " solid, " + through
                + " see-through of " + w * h + " pixels (bare background changes by " + most + ")");
        return false;
    }

    /** Every slider in the options menus (Minecraft's and OptiFine's) pressed and dragged as the mouse does. */
    private void sliders() {
        java.util.List<String> stuck = new java.util.ArrayList<String>(), kinds = new java.util.ArrayList<String>();
        java.io.File options = new java.io.File(mc.mcDataDir, "options.txt"), optifine = new java.io.File(mc.mcDataDir, "optionsof.txt");
        int moved = 0;
        try {
            byte[] was = java.nio.file.Files.readAllBytes(options.toPath()), wasOf = optifine.exists() ? java.nio.file.Files.readAllBytes(optifine.toPath()) : null;
            net.minecraft.client.gui.GuiScreen video = new net.minecraft.client.gui.GuiVideoSettings(null, mc.gameSettings);
            java.util.List<net.minecraft.client.gui.GuiScreen> screens = new java.util.ArrayList<net.minecraft.client.gui.GuiScreen>(java.util.Arrays.asList(
                    video, new net.minecraft.client.gui.GuiOptions(null, mc.gameSettings), new net.minecraft.client.gui.GuiControls(null, mc.gameSettings),
                    new net.minecraft.client.gui.GuiScreenOptionsSounds(null, mc.gameSettings), new net.minecraft.client.gui.ScreenChatOptions(null, mc.gameSettings)));
            for (String name : new String[] {"GuiDetailSettingsOF", "GuiQualitySettingsOF", "GuiPerformanceSettingsOF", "GuiAnimationSettingsOF", "GuiOtherSettingsOF"}) {
                try {
                    screens.add((net.minecraft.client.gui.GuiScreen) Class.forName("net.optifine.gui." + name)
                            .getConstructor(net.minecraft.client.gui.GuiScreen.class, net.minecraft.client.settings.GameSettings.class).newInstance(null, mc.gameSettings));
                } catch (ReflectiveOperationException e) {
                    System.out.println("[corvid] no " + name + ": " + e);
                }
            }
            java.lang.reflect.Method press = null;
            java.lang.reflect.Field list = null;
            for (java.lang.reflect.Method m : net.minecraft.client.gui.GuiScreen.class.getDeclaredMethods()) {
                if (m.getName().equals("func_73864_a") || m.getName().equals("mouseClicked")) {
                    press = m;
                }
            }
            for (java.lang.reflect.Field x : net.minecraft.client.gui.GuiScreen.class.getDeclaredFields()) {
                if (x.getName().equals("field_146292_n") || x.getName().equals("buttonList")) {
                    list = x;
                }
            }
            press.setAccessible(true);
            list.setAccessible(true);
            for (net.minecraft.client.gui.GuiScreen screen : screens) {
                mc.displayGuiScreen(screen);
                for (Object o : new java.util.ArrayList<Object>((java.util.List<?>) list.get(screen))) {
                    net.minecraft.client.gui.GuiButton b = (net.minecraft.client.gui.GuiButton) o;
                    java.lang.reflect.Field value = null;
                    for (Class<?> c = b.getClass(); c != net.minecraft.client.gui.GuiButton.class; c = c.getSuperclass()) {
                        for (java.lang.reflect.Field x : c.getDeclaredFields()) {
                            if (x.getType() == float.class && value == null && !java.lang.reflect.Modifier.isFinal(x.getModifiers())) {
                                value = x;
                            }
                        }
                    }
                    if (value == null || !b.enabled || !b.visible) {
                        continue;
                    }
                    value.setAccessible(true);
                    int y = b.yPosition + 8, wide = b.getButtonWidth();
                    if (screen.getClass().getSimpleName().equals("GuiQualitySettingsOF")) {
                        // Built again at every click by OptiFine: theme/QualitySliders takes the mouse there.
                        corvid.theme.QualitySliders.press(b.xPosition + wide / 5, y);
                        float from = value.getFloat(b);
                        String words = b.displayString;
                        corvid.theme.QualitySliders.drag(b.xPosition + wide * 4 / 5);
                        float to = value.getFloat(b);
                        boolean told = !words.equals(b.displayString) && corvid.theme.QualitySliders.release()
                                && ((java.util.List<?>) list.get(screen)).contains(b);
                        System.out.println("[corvid] quality slider: " + words + " -> " + b.displayString);
                        if (to - from > 0.3f && told) {
                            moved++;
                        } else {
                            stuck.add(words + " " + from + " -> " + b.displayString + " " + to);
                        }
                        continue;
                    }
                    press.invoke(screen, b.xPosition + wide / 5, y, 0);
                    screen.drawScreen(b.xPosition + wide / 5, y, 0);
                    float low = value.getFloat(b);
                    screen.drawScreen(b.xPosition + wide * 4 / 5, y, 0);
                    float high = value.getFloat(b);
                    b.mouseReleased(b.xPosition + wide * 4 / 5, y);
                    if (high - low > 0.3f) {
                        moved++;
                    } else {
                        stuck.add((((java.util.List<?>) list.get(screen)).contains(b) ? "" : "(rebuilt) ") + screen.getClass().getSimpleName() + ": " + b.displayString + " " + low + " -> " + high);
                    }
                    if (!kinds.contains(b.getClass().getSimpleName())) {
                        kinds.add(b.getClass().getSimpleName());
                    }
                }
            }
            // Tooltips in the theme: OptiFine's comes after the mouse rests 0.7 s, an item's at once.
            net.minecraft.client.gui.GuiScreen detail = screens.get(5);
            mc.displayGuiScreen(detail);
            net.minecraft.client.gui.GuiButton over = (net.minecraft.client.gui.GuiButton) ((java.util.List<?>) list.get(detail)).get(5);
            int before = corvid.theme.Tooltips.drawn;
            for (int i = 0; i < 2; i++) {
                mc.entityRenderer.setupOverlayRendering();
                detail.drawScreen(over.xPosition + 20, over.yPosition + 8, 0);
                Thread.sleep(800);
            }
            net.minecraftforge.fml.client.config.GuiUtils.drawHoveringText(new java.util.ArrayList<String>(new net.minecraft.item.ItemStack(
                    net.minecraft.init.Items.diamond_sword).getTooltip(mc.thePlayer, true)), 10, 40, detail.width, detail.height, -1, mc.fontRendererObj);
            screenshot("corvid-tooltips.png");
            result("tooltips", corvid.theme.Tooltips.drawn == before + 2, corvid.theme.Tooltips.drawn - before + " tooltips drawn in the theme (OptiFine's and an item's)");
            mc.displayGuiScreen(null);
            java.nio.file.Files.write(options.toPath(), was);
            if (wasOf != null) {
                java.nio.file.Files.write(optifine.toPath(), wasOf);
            }
            mc.gameSettings.loadOptions();
        } catch (ReflectiveOperationException | InterruptedException | java.io.IOException e) {
            stuck.add(e.toString());
        }
        result("sliders", stuck.isEmpty() && moved > 5, moved + " sliders follow the mouse " + kinds + "; stuck: " + stuck);
    }

    /** One armoured mob and a player in the same armour standing, then sneaking, drawn with its glints taken from the armour and modelled again: every vertex must agree. */
    private String glintCheck() {
        net.minecraft.entity.monster.EntityZombie z = null;
        for (net.minecraft.entity.Entity e : mc.theWorld.loadedEntityList) {
            if (e instanceof net.minecraft.entity.monster.EntityZombie && ((net.minecraft.entity.monster.EntityZombie) e).getEquipmentInSlot(4) != null) {
                z = (net.minecraft.entity.monster.EntityZombie) e;
            }
        }
        if (z == null) {
            return "no mob";
        }
        String out = "same";
        net.minecraft.client.entity.EntityOtherPlayerMP player = new net.minecraft.client.entity.EntityOtherPlayerMP(mc.theWorld,
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "Armored"));
        for (int slot = 0; slot < 5; slot++) {
            player.setCurrentItemOrArmor(slot, z.getEquipmentInSlot(slot));
        }
        for (int sneak = 0; sneak < 4; sneak++) {
            net.minecraft.entity.EntityLivingBase drawn = sneak < 2 ? z : player;
            drawn.setSneaking(sneak % 2 == 1);
            java.util.List<String> made = new java.util.ArrayList<String>();
            int[] draws = new int[2];
            for (int pass = 0; pass < 2; pass++) {
                corvid.feature.ModelBatch.again = corvid.feature.ModelBatch.together = pass == 1;
                corvid.feature.ModelBatch.captured = new java.util.ArrayList<float[]>();
                mc.getRenderManager().renderEntityWithPosYaw(drawn, 0, 0, 0, 0, 1);
                java.util.List<String> all = new java.util.ArrayList<String>();
                for (float[] a : corvid.feature.ModelBatch.captured) {
                    for (int v = 0; v < a.length; v += 8) {
                        all.add(java.util.Arrays.toString(java.util.Arrays.copyOfRange(a, v, v + 8)));
                    }
                }
                // The glints come in another order, so only which vertices were drawn is compared; the picture below has the rest.
                java.util.Collections.sort(all);
                draws[pass] = corvid.feature.ModelBatch.captured.size();
                corvid.feature.ModelBatch.captured = null;
                if (pass == 0) {
                    made = all;
                } else if (made.isEmpty() || !made.equals(all)) {
                    out = "DIFFERENT (" + made.size() + " and " + all.size() + ")";
                }
            }
            out += ", " + made.size() + " vertices in " + draws[0] + " and " + draws[1] + " draws";
        }
        z.setSneaking(false);
        for (net.minecraft.entity.EntityLivingBase drawn : new net.minecraft.entity.EntityLivingBase[] {z, player}) {
            int[] apart = portrait(drawn, false), once = portrait(drawn, true);
            int differ = 0, lit = 0, most = 0;
            for (int i = 0; i < apart.length; i++) {
                for (int shift = 0; shift < 24; shift += 8) {
                    most = Math.max(most, Math.abs((apart[i] >> shift & 0xFF) - (once[i] >> shift & 0xFF)));
                }
                lit += (apart[i] & 0xFFFFFF) != 0 ? 1 : 0;
                differ += apart[i] != once[i] ? 1 : 0;
            }
            if (lit < 5000 || differ > 0) {
                out = out.replaceFirst("same", "DIFFERENT PICTURE");
            }
            out += ", " + differ + " of " + lit + " pixels differ by at most " + most;
        }
        // Client thread time and time with the GPU's work, six turns each, taking turns.
        long[] cpu = new long[2], all = new long[2];
        for (int turn = 0; turn < 14; turn++) {
            int mode = turn % 2;
            corvid.feature.ModelBatch.together = mode == 1;
            org.lwjgl.opengl.GL11.glFinish();
            long from = System.nanoTime();
            for (int i = 0; i < 2000; i++) {
                mc.getRenderManager().renderEntityWithPosYaw(z, 0, 0, 0, 0, 1);
            }
            long mid = System.nanoTime();
            org.lwjgl.opengl.GL11.glFinish();
            if (turn > 1) {
                cpu[mode] += mid - from;
                all[mode] += System.nanoTime() - from;
            }
        }
        corvid.feature.ModelBatch.again = corvid.feature.ModelBatch.together = true;
        out += String.format(", a mob %.2f and %.2f us (with the GPU %.2f and %.2f)", cpu[0] / 12e6, cpu[1] / 12e6, all[0] / 12e6, all[1] / 12e6);
        return out + ", " + corvid.feature.ModelBatch.reused + " glints reused";
    }

    /** The mob as the inventory draws a player, in a picture of its own. */
    private int[] portrait(net.minecraft.entity.EntityLivingBase e, boolean together) {
        corvid.feature.ModelBatch.together = together;
        net.minecraft.client.shader.Framebuffer picture = new net.minecraft.client.shader.Framebuffer(512, 512, true);
        picture.framebufferClear();
        picture.bindFramebuffer(true);
        org.lwjgl.opengl.GL11.glMatrixMode(org.lwjgl.opengl.GL11.GL_PROJECTION);
        org.lwjgl.opengl.GL11.glPushMatrix();
        org.lwjgl.opengl.GL11.glLoadIdentity();
        org.lwjgl.opengl.GL11.glOrtho(0, 512, 512, 0, 1000, 3000);
        org.lwjgl.opengl.GL11.glMatrixMode(org.lwjgl.opengl.GL11.GL_MODELVIEW);
        org.lwjgl.opengl.GL11.glPushMatrix();
        org.lwjgl.opengl.GL11.glLoadIdentity();
        org.lwjgl.opengl.GL11.glTranslatef(0, 0, -2000);
        net.minecraft.client.renderer.GlStateManager.enableDepth();
        net.minecraft.client.renderer.GlStateManager.depthMask(true);
        net.minecraft.client.renderer.GlStateManager.depthFunc(515);
        net.minecraft.client.renderer.GlStateManager.disableBlend();
        net.minecraft.client.renderer.GlStateManager.color(1, 1, 1, 1);
        net.minecraft.client.gui.inventory.GuiInventory.drawEntityOnScreen(256, 480, 200, 60, 40, e);
        java.nio.IntBuffer read = org.lwjgl.BufferUtils.createIntBuffer(512 * 512);
        org.lwjgl.opengl.GL11.glReadPixels(0, 0, 512, 512, org.lwjgl.opengl.GL12.GL_BGRA, org.lwjgl.opengl.GL12.GL_UNSIGNED_INT_8_8_8_8_REV, read);
        int[] out = new int[512 * 512];
        read.get(out);
        org.lwjgl.opengl.GL11.glPopMatrix();
        org.lwjgl.opengl.GL11.glMatrixMode(org.lwjgl.opengl.GL11.GL_PROJECTION);
        org.lwjgl.opengl.GL11.glPopMatrix();
        org.lwjgl.opengl.GL11.glMatrixMode(org.lwjgl.opengl.GL11.GL_MODELVIEW);
        picture.deleteFramebuffer();
        mc.getFramebuffer().bindFramebuffer(true);
        java.awt.image.BufferedImage image = new java.awt.image.BufferedImage(512, 512, java.awt.image.BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 512; y++) {
            image.setRGB(0, y, 512, 1, out, (511 - y) * 512, 512);
        }
        try {
            javax.imageio.ImageIO.write(image, "png", new File(mc.mcDataDir, "screenshots/corvid-glint-" + e.getName() + "-" + together + ".png"));
        } catch (java.io.IOException ex) {
            throw new RuntimeException(ex);
        }
        return out;
    }

    private String zoomBad = "";

    private static KeyBinding zoomKey(String id) {
        for (Setting s : Modules.zoom.settings) {
            if (s.id.equals(id)) {
                return s.binding;
            }
        }
        return null;
    }

    /** The Zoom page with OptiFine's zoom (1) or Corvid's (0): the settings it shows and who has a key. */
    private void zoomPage(int optifine) {
        KeyBinding of = zoomKey("optifinekey");
        if (of == null) {
            zoomBad = "no OptiFine";
            return;
        }
        Modules.zoom.setEnabled(true);
        Setting use = setting(Modules.zoom, "optifine");
        use.set(0);
        Modules.zoom.tick();
        use.set(optifine);
        Modules.zoom.tick();
        String shown = "";
        for (Setting s : Modules.zoom.settings) {
            shown += s.shown() ? s.id + " " : "";
        }
        String want = optifine == 1 ? "key optifine optifinekey " : "key optifine toggle scroll smooth animate scrollspeed factor sensitivity ";
        if (!shown.equals(want) || of.getKeyCode() != (optifine == 1 ? of.getKeyCodeDefault() : 0) || Keys.zoom.getKeyCodeDefault() != 0) {
            zoomBad += "[" + optifine + ": shows " + shown + ", OptiFine key " + of.getKeyCode() + ", Corvid key default " + Keys.zoom.getKeyCodeDefault() + "] ";
        }
        mc.displayGuiScreen(new corvid.gui.SettingsScreen(new corvid.gui.MenuScreen(null), Modules.zoom));
    }

    private static java.util.UUID offlineId(String name) {
        return java.util.UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private int fontTick;

    /** Every font on screen at once, with letters Minecraft's own font lacks, a name tag, and CPS with round corners. */
    private boolean fonts() {
        Module cps = Modules.get("cps");
        if (fontTick == 0) {
            if (System.getProperty("corvid.selftest.profile") != null) {
                Config.loadProfile(System.getProperty("corvid.selftest.profile"));
            }
            Modules.hdFont.setEnabled(true);
            cps.setEnabled(true);
            setting(cps, "background").set(1);
            setting(cps, "font").set(5);
            net.minecraft.entity.item.EntityArmorStand tag = new net.minecraft.entity.item.EntityArmorStand(mc.theWorld);
            net.minecraft.util.Vec3 look = mc.thePlayer.getLookVec();
            tag.setPosition(mc.thePlayer.posX + look.xCoord * 3, mc.thePlayer.posY - 0.5, mc.thePlayer.posZ + look.zCoord * 3);
            tag.setCustomNameTag("\u00a7bName tag \u0219\u021b\u0103 \u2764");
            tag.setAlwaysRenderNameTag(true);
            ((net.minecraft.client.multiplayer.WorldClient) mc.theWorld).addEntityToWorld(-777, tag);
            mc.displayGuiScreen(new net.minecraft.client.gui.GuiScreen() {
                @Override
                public void drawScreen(int mouseX, int mouseY, float partialTicks) {
                    corvid.Setting pick = corvid.feature.HdFont.own();
                    drawRect(0, 20, 330, 150, 0xC0101014);
                    for (int i = 0; i < 9; i++) {
                        pick.set(i);
                        int was = corvid.feature.HdFont.use(pick);
                        String s = pick.display() + ": Quick 0123 \u0219\u021b\u0103\u00ee\u00e2 \u041f\u0440\u0438\u0432\u0435\u0442 \u03a9 \u2764 \u2605 \u279c \u2588\u2502";
                        fontRendererObj.drawString(s, 4, 24 + i * 13, -1);
                        drawRect(6 + fontRendererObj.getStringWidth(s), 24 + i * 13, 7 + fontRendererObj.getStringWidth(s), 32 + i * 13, 0xFFFF4040);
                        corvid.feature.HdFont.back(was);
                    }
                }
            });
        }
        if (++fontTick == 12) {
            screenshot("corvid-fonts.png");
            mc.displayGuiScreen(null);
        }
        if (fontTick < 40) {
            return true;
        }
        screenshot("corvid-font-world.png");
        mc.theWorld.removeEntityFromWorld(-777);
        corvid.Setting pick = corvid.feature.HdFont.own();
        int[] widths = new int[9];
        for (int i = 0; i < 9; i++) {
            pick.set(i);
            int was = corvid.feature.HdFont.use(pick);
            widths[i] = mc.fontRendererObj.getStringWidth("Smooth \u0219\u021b\u0103");
            corvid.feature.HdFont.back(was);
        }
        boolean global = widths[0] == widths[2 + (int) setting(Modules.hdFont, "font").get()];
        result("fonts", global && setting(cps, "rounded").on() && widths[1] != widths[2] && widths[8] != widths[2], "widths: " + java.util.Arrays.toString(widths) + ", CPS corners " + setting(cps, "rounded").on());
        try {
            String sealed = corvid.feature.FriendInvites.sealCheck();
            result("friends-sealed", !sealed.contains("false"), sealed);
        } catch (Exception e) {
            result("friends-sealed", false, e.toString());
        }
        return false;
    }

    private boolean tabCorners() {
        int t = tabTick++;
        try {
            java.util.Map<java.util.UUID, net.minecraft.client.network.NetworkPlayerInfo> players = null;
            for (Field f : net.minecraft.client.network.NetHandlerPlayClient.class.getDeclaredFields()) {
                if (f.getType() == java.util.Map.class) {
                    f.setAccessible(true);
                    players = (java.util.Map<java.util.UUID, net.minecraft.client.network.NetworkPlayerInfo>) f.get(mc.thePlayer.sendQueue);
                }
            }
            net.minecraft.client.gui.GuiPlayerTabOverlay tab = mc.ingameGUI.getTabList();
            if (t == 0) {
                Modules.tabList.setEnabled(true);
                for (int i = 0; i < 30; i++) {
                    java.util.UUID id = new java.util.UUID(7, i);
                    players.put(id, new net.minecraft.client.network.NetworkPlayerInfo(new com.mojang.authlib.GameProfile(id, "TabPlayer" + i)));
                }
                tab.setHeader(new net.minecraft.util.ChatComponentText("\u00a7eYou are playing on \u00a7ncorvid.test"));
                tab.setFooter(new net.minecraft.util.ChatComponentText("\u00a7aRanks and more\n\u00a7bstore.corvid.test"));
                setting(Modules.tabList, "rounded").set(1);
                setting(Modules.tabList, "radius").set(8);
                setting(Modules.tabList, "softedge").set(0);
                setting(Modules.tabList, "blur").set(0);
                KeyBinding.setKeyBindState(mc.gameSettings.keyBindPlayerList.getKeyCode(), true);
            } else if (t == 25) {
                screenshot("corvid-tab-round.png");
                setting(Modules.tabList, "borderwidth").set(2);
            } else if (t == 28) {
                screenshot("corvid-tab-border.png");
                setting(Modules.tabList, "borderwidth").set(0);
                setting(Modules.tabList, "softedge").set(1);
                setting(Modules.tabList, "blur").set(1);
            } else if (t == 31) {
                screenshot("corvid-tab-soft.png");
                setting(Modules.tabList, "rounded").set(0);
                setting(Modules.tabList, "softedge").set(0);
                setting(Modules.tabList, "blur").set(0);
            } else if (t == 34) {
                screenshot("corvid-tab-square.png");
                KeyBinding.setKeyBindState(mc.gameSettings.keyBindPlayerList.getKeyCode(), false);
                for (int i = 0; i < 30; i++) {
                    players.remove(new java.util.UUID(7, i));
                }
                tab.resetFooterHeader();
                result("tab-corners", Failures.count == 0, "round, bordered, soft and square tab lists drawn with a header and a footer");
                return false;
            }
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            result("tab-corners", false, e.toString());
            return false;
        }
    }

    private int pageTick;
    private final int[] sizeColumns = new int[3];

    private int sizeWait;

    private void pressSize(int at) {
        try {
            sizeColumns[at] = (Integer) page(pageMenu, "columns");
            mouse(pageMenu, onScreen(pageMenu, corvid.gui.MenuScreen.sizeButton(pageMenu.width), 38), "func_73864_a", "mouseClicked");
            sizeColumns[at + 1] = (Integer) page(pageMenu, "columns");
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }
    private MenuScreen pageMenu;
    private final StringBuilder pageBad = new StringBuilder();

    private void pageCheck(boolean ok, String what) {
        if (!ok) {
            pageBad.append(what).append("; ");
        }
    }

    /** A mod's page in the menu window, pressed as the mouse does: sections, folding, a switch, a slider, its own switch, back. */
    private boolean modPage() {
        int t = pageTick++;
        Module fps = Modules.get("fps");
        try {
            net.minecraft.client.gui.GuiScreen screen = mc.currentScreen;
            if (t == 0) {
                mc.displayGuiScreen(pageMenu = new MenuScreen(null));
            } else if (t == 25) {
                screenshot("corvid-mods.png");
                mc.displayGuiScreen(new SettingsScreen(pageMenu, fps));
            } else if (t == 45) {
                screenshot("corvid-mod-page.png");
                java.util.List<?> rows = (java.util.List<?>) page(screen, "rows");
                Setting flag = null, number = null;
                for (Object r : rows) {
                    if (r instanceof Setting && flag == null && ((Setting) r).kind == Setting.Kind.BOOLEAN) {
                        flag = (Setting) r;
                    }
                    if (r instanceof Setting && number == null && ((Setting) r).kind == Setting.Kind.NUMBER) {
                        number = (Setting) r;
                    }
                }
                double flagWas = flag.get(), numberWas = number.get();
                press(screen, rowAt(screen, flag));
                pageCheck(flag.get() != flagWas, flag.name + " did not switch");
                flag.set(flagWas);
                int all = rows.size();
                press(screen, rowAt(screen, "General"));
                screen.drawScreen(0, 0, 0);
                pageCheck(rows.size() < all, "General did not fold");
                press(screen, rowAt(screen, "General"));
                screen.drawScreen(0, 0, 0);
                pageCheck(rows.size() == all, "General did not open again");
                press(screen, rowAt(screen, number));
                pageCheck(number.get() != numberWas, number.name + " did not slide");
                number.set(numberWas);
                boolean on = fps.enabled();
                net.minecraft.client.gui.GuiScreen s = screen;
                press(screen, onScreen(screen, 106 + (s.width - 120) * 3 / 4, s.height - 18));
                pageCheck(fps.enabled() != on, "Enabled did not switch the mod");
                fps.setEnabled(on);
                press(screen, onScreen(screen, 40, 50 + 19 + 8));
                pageCheck("Color".equals(page(screen, "picked")), "the second section is not Color");
            } else if (t == 60) {
                press(screen, onScreen(screen, 106 + 8, 58));
            } else if (t == 62) {
                pageCheck(screen == pageMenu, "back did not go to Mods");
                mc.displayGuiScreen(new SettingsScreen(pageMenu, Modules.get("armor")));
            } else if (t == 80) {
                screenshot("corvid-mod-page-long.png");
                java.util.List<?> rows = (java.util.List<?>) page(screen, "rows");
                press(screen, onScreen(screen, 40, 50 + 19 + 8));
                for (int i = 0; i < 60; i++) {
                    Thread.sleep(16);
                    screen.drawScreen(0, 0, 0);
                }
                for (Object r : rows) {
                    if (r instanceof Setting && ((Setting) r).kind == Setting.Kind.COLOR) {
                        press(screen, rowAt(screen, r));
                        break;
                    }
                }
                pageCheck(page(screen, "picker") != null, "no colour picker");
            } else if (t == 85) {
                screenshot("corvid-mod-page-color.png");
                mc.displayGuiScreen(new SettingsScreen(pageMenu, Modules.time));
                setting(Modules.time, "sky").set(0);
                setting(Modules.time, "freeze").set(1);
                setting(Modules.time, "preset").set(3);
            } else if (t == 92) {
                screenshot("corvid-mod-page-time.png");
                java.util.List<?> rows = (java.util.List<?>) page(screen, "rows");
                pageCheck(rows.contains(setting(Modules.time, "freeze")) && rows.contains(setting(Modules.time, "preset")), "no Freeze time with the default sky");
                setting(Modules.time, "sky").set(2);
                screen.drawScreen(0, 0, 0);
                rows = (java.util.List<?>) page(screen, "rows");
                pageCheck(rows.size() == 2, "time settings left with the End sky: " + rows.size() + " rows");
                mc.theWorld.setWorldTime(1234);
                Modules.time.apply();
                pageCheck(mc.theWorld.getWorldTime() == 1234, "the time is still changed with the End sky");
                setting(Modules.time, "sky").set(0);
                Modules.time.apply();
                pageCheck(mc.theWorld.getWorldTime() == 18000, "midnight is not kept with the default sky");
                setting(Modules.time, "preset").set(0);
                mc.displayGuiScreen(new SettingsScreen(pageMenu, Modules.toggleSprint));
            } else if (t == 100) {
                screenshot("corvid-mod-page-text.png");
                net.minecraft.client.gui.GuiScreen s = screen;
                press(screen, onScreen(screen, s.width - 16, 14));
            } else if (t == 115) {
                pageCheck(mc.currentScreen == null, "X did not close the menu");
                mc.displayGuiScreen(new corvid.gui.OptionsScreen(null, false));
            } else if (t == 135) {
                screenshot("corvid-options-page.png");
                mc.displayGuiScreen(null);
                pageCheck(Failures.count == 0, Failures.count + " failures");
                result("mod-page", pageBad.length() == 0, pageBad.length() == 0 ? "sections, folding, switch, slider, colour picker, Enabled, back and X work" : pageBad.toString());
                return false;
            }
            return true;
        } catch (ReflectiveOperationException | InterruptedException | RuntimeException e) {
            e.printStackTrace();
            result("mod-page", false, pageBad + e.toString());
            mc.displayGuiScreen(null);
            return false;
        }
    }

    private int toolTick;
    private double[] crosshairWas;
    private String[] crosshairTexts;
    private boolean crosshairOn;

    private static String crosshairLogic() throws ReflectiveOperationException {
        StringBuilder bad = new StringBuilder();
        for (int size : new int[] {15, 16, 32, 64}) {
            for (double px = 0.5; px < 4.6; px += 0.01) {
                int[] at = corvid.feature.CrosshairPicture.edges(size, px);
                for (int i = 0; i < size; i++) {
                    if (at[i + 1] < at[i] || at[i + 1] - at[i] != at[size - i] - at[size - i - 1]) {
                        return "edges of " + size + " at " + px + " are not the same from both ends; ";
                    }
                }
            }
        }
        java.util.Set<String> shapes = new java.util.HashSet<String>();
        for (corvid.feature.CrosshairPicture p : corvid.feature.CrosshairPicture.OWN) {
            shapes.add(java.util.Arrays.toString(p.argb));
        }
        if (shapes.size() != 36) {
            bad.append(shapes.size()).append(" different presets; ");
        }
        int[] painted = {1, 2, 2, 4};
        for (int mirror = 0; mirror < 4; mirror++) {
            corvid.feature.CrosshairPicture p = new corvid.feature.CrosshairPicture(16);
            p.paint(2, 3, 0x80FF0000, mirror);
            p.paint(-1, 40, -1, mirror);
            p = corvid.feature.CrosshairPicture.read(p.png());
            int n = 0;
            for (int c : p.argb) {
                n += c == 0x80FF0000 ? 1 : 0;
            }
            if (n != painted[mirror] || p.argb[3 * 16 + 2] == 0 || (p.argb[3 * 16 + 13] != 0) != (mirror % 2 == 1)) {
                bad.append("mirror ").append(mirror).append(" painted ").append(n).append("; ");
            }
        }
        com.google.gson.JsonObject root = new com.google.gson.JsonParser().parse("{'cps':{'settings':{'bgcolor':1711276032}},"
                + "'fps':{'settings':{'bgcolor':1711276033}}}").getAsJsonObject();
        java.lang.reflect.Method half = Config.class.getDeclaredMethod("halfBackgrounds", com.google.gson.JsonObject.class);
        half.setAccessible(true);
        half.invoke(null, root);
        if (!root.toString().equals("{\"cps\":{\"settings\":{\"bgcolor\":2.147483648E9}},\"fps\":{\"settings\":{\"bgcolor\":1711276033}}}")) {
            bad.append("backgrounds: ").append(root).append("; ");
        }
        return bad.toString();
    }

    private static int number(Object screen, String method) throws ReflectiveOperationException {
        java.lang.reflect.Method m = screen.getClass().getDeclaredMethod(method);
        m.setAccessible(true);
        return (Integer) m.invoke(screen);
    }

    /** Reset Mod's question, the scrollbar, CPS's options, the three crosshairs with their page, Friends in the menu, a slider's knob over its words. */
    private boolean menuTools() {
        int t = toolTick++;
        try {
            net.minecraft.client.gui.GuiScreen screen = mc.currentScreen;
            Module cross = Modules.crosshair;
            if (t == 0) {
                pageBad.setLength(0);
                pageBad.append(crosshairLogic());
                Combat.click(1);
                Thread.sleep(500);
                Combat.click(1);
                Thread.sleep(700);
                double rate = Combat.rate(1);
                pageCheck(rate > 0.45 && rate < 0.7, "a click 200 ms past its second counts " + rate);
                mc.displayGuiScreen(pageMenu = new MenuScreen(null));
            } else if (t == 15) {
                screenshot("corvid-menu-friends.png");
                press(screen, onScreen(screen, 50, screen.height - 61));
            } else if (t == 17) {
                pageCheck(screen instanceof corvid.gui.FriendsScreen, "Friends did not open");
                Modules.theme.menuOpacity.set(30);
                mc.displayGuiScreen(new SettingsScreen(pageMenu, Modules.cps));
            } else if (t == 35) {
                screenshot("corvid-cps-page.png");
                setting(Modules.cps, "notext").set(1);
                press(screen, onScreen(screen, 106 + (screen.width - 120) / 4, screen.height - 18));
                pageCheck((Boolean) page(screen, "asking") && setting(Modules.cps, "notext").on(), "Reset Mod did not ask");
            } else if (t == 38) {
                screenshot("corvid-reset-mod.png");
                press(screen, onScreen(screen, screen.width / 2 + 60, screen.height / 2 + 23));
                pageCheck(!(Boolean) page(screen, "asking") && setting(Modules.cps, "notext").on(), "Cancel did not leave the settings");
                press(screen, onScreen(screen, 106 + (screen.width - 120) / 4, screen.height - 18));
                press(screen, onScreen(screen, screen.width / 2 - 60, screen.height / 2 + 23));
                pageCheck(!(Boolean) page(screen, "asking") && !setting(Modules.cps, "notext").on(), "Reset did not reset");
                int max = number(screen, "maxScroll");
                pageCheck(max > 0, "the CPS page does not scroll");
                press(screen, onScreen(screen, screen.width - 8, screen.height - 36));
                pageCheck((Integer) page(screen, "scroll") == max, "the scrollbar went to " + page(screen, "scroll") + " of " + max);
                mouse(screen, new int[] {0, 0}, "func_146286_b", "mouseReleased");
            } else if (t == 50) {
                screenshot("corvid-cps-page-end.png");
                Modules.theme.menuOpacity.reset();
                crosshairOn = cross.enabled();
                crosshairWas = cross.settings.stream().mapToDouble(Setting::get).toArray();
                crosshairTexts = cross.settings.stream().map(Setting::text).toArray(String[]::new);
                for (Setting s : cross.settings) {
                    s.reset();
                }
                setting(cross, "dot").set(1);
                setting(cross, "gap").set(3);
                mc.displayGuiScreen(new SettingsScreen(pageMenu, cross));
            } else if (t == 65) {
                screenshot("corvid-crosshair-custom.png");
                press(screen, onScreen(screen, 106 + (screen.width - 120) / 2, 72 + 10));
                pageCheck(Modules.crosshair.mode.index() == 1, "Preset did not open");
            } else if (t == 70) {
                screenshot("corvid-crosshair-preset.png");
                press(screen, onScreen(screen, screen.width - 8, screen.height - 100));
            } else if (t == 75) {
                screenshot("corvid-crosshair-presets.png");
                Object part = null;
                for (Object r : (java.util.List<?>) page(screen, "rows")) {
                    part = "PRESETS".equals(r.toString()) ? r : part;
                }
                java.lang.reflect.Method rowY = screen.getClass().getDeclaredMethod("rowY", Object.class);
                rowY.setAccessible(true);
                press(screen, onScreen(screen, 106 + 4 * 37 + 10, (Integer) rowY.invoke(screen, part) + 2 + 2 * 37 + 10));
                int columns = (screen.width - 120 + 5) / 37;
                pageCheck(Modules.crosshair.preset.index() == 2 * columns + 4, "preset " + Modules.crosshair.preset.index() + " picked, not " + (2 * columns + 4));
                Modules.crosshair.mode.set(2);
                Modules.crosshair.mirror.set(3);
                setting(cross, "pencil").set(0xFF40FF40L);
                Field scroll = screen.getClass().getDeclaredField("scroll");
                scroll.setAccessible(true);
                scroll.set(screen, 0);
            } else if (t == 90) {
                for (int i = 0; i < 6; i++) {
                    press(screen, onScreen(screen, 106 + 8 * (i + 2) + 3, 72 + 24 + 2 + 8 * (i / 2 + 5) + 3));
                    mouse(screen, new int[] {0, 0}, "func_146286_b", "mouseReleased");
                }
                int n = 0;
                for (int c : Modules.crosshair.canvas().argb) {
                    n += c == 0xFF40FF40 ? 1 : 0;
                }
                pageCheck(n == 24, n + " pixels drawn on the canvas, not 24");
            } else if (t == 92) {
                screenshot("corvid-crosshair-canvas.png");
                cross.setEnabled(true);
                mc.displayGuiScreen(null);
            } else if (t == 100) {
                screenshot("corvid-crosshair-drawn.png");
                Modules.crosshair.mode.set(1);
                setting(cross, "presetcolored").set(0);
                setting(cross, "presetextra").set(0.5);
            } else if (t == 105) {
                screenshot("corvid-crosshair-extra.png");
                for (int i = 0; i < crosshairWas.length; i++) {
                    cross.settings.get(i).set(crosshairWas[i]);
                    cross.settings.get(i).setText(crosshairTexts[i]);
                }
                cross.setEnabled(crosshairOn);
                mc.displayGuiScreen(new net.minecraft.client.gui.GuiVideoSettings(null, mc.gameSettings));
            } else if (t == 125) {
                screenshot("corvid-slider-knob.png");
                mc.displayGuiScreen(new corvid.gui.OptionsScreen(null, false));
            } else if (t == 145) {
                screenshot("corvid-options-page.png");
                mc.displayGuiScreen(new net.minecraft.client.gui.GuiIngameMenu());
            } else if (t == 165) {
                screenshot("corvid-pause-art.png");
                mc.displayGuiScreen(null);
                pageCheck(Failures.count == 0, Failures.count + " failures");
                result("menu-tools", pageBad.length() == 0, pageBad.length() == 0
                        ? "Reset Mod asks, the scrollbar drags, Friends opens, presets and mirrored canvas work, decimals fall smoothly" : pageBad.toString());
                return false;
            }
            return true;
        } catch (ReflectiveOperationException | InterruptedException | RuntimeException e) {
            e.printStackTrace();
            result("menu-tools", false, pageBad + e.toString());
            mc.displayGuiScreen(null);
            return false;
        }
    }

    private void applyWithoutRejoin() {
        int t = applyTick++;
        step--;
        try {
            Class<?> sh = Class.forName("net.optifine.shaders.Shaders");
            java.lang.reflect.Field groups = mc.entityRenderer.getClass().getDeclaredField("fxaaShaders");
            groups.setAccessible(true);
            if (t == 0) {
                mc.displayGuiScreen(null);
                motionWas = Modules.motionBlur.enabled();
                Modules.motionBlur.setEnabled(false);
            } else if (t == 10 || t == 50) {
                mc.displayGuiScreen(new net.minecraft.client.gui.GuiScreen() {
                });
            } else if (t == 13 || t == 53) {
                sh.getField("configAntialiasingLevel").setInt(null, t == 13 ? 4 : 0);
                sh.getMethod("uninit").invoke(null);
            } else if (t == 15 || t == 55) {
                mc.displayGuiScreen(null);
            } else if (t == 40 || t == 80) {
                Object fxaa4 = ((Object[]) groups.get(mc.entityRenderer))[4];
                boolean on = fxaa4 != null && mc.entityRenderer.getShaderGroup() == fxaa4;
                appliedOk &= on == (t == 40);
                applied.append(t == 40 ? "shader AA 4x picked: FXAA 4x in place " : "shader AA off picked: FXAA 4x in place ").append(on).append(" (post shader ").append(mc.entityRenderer.getShaderGroup() == null ? "none"
                        : mc.entityRenderer.getShaderGroup().getShaderGroupName()).append(", FXAA groups ")
                        .append(java.util.Arrays.toString((Object[]) groups.get(mc.entityRenderer))).append("); ");
            } else if (t > 80) {
                step++;
                Modules.motionBlur.setEnabled(motionWas);
                result("apply-without-rejoin", appliedOk, applied.toString());
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            step++;
            result("apply-without-rejoin", false, applied + "failed: " + e);
        }
    }

    private static boolean compiles(String source) {
        int shader = org.lwjgl.opengl.ARBShaderObjects.glCreateShaderObjectARB(org.lwjgl.opengl.ARBFragmentShader.GL_FRAGMENT_SHADER_ARB);
        org.lwjgl.opengl.ARBShaderObjects.glShaderSourceARB(shader, source);
        org.lwjgl.opengl.ARBShaderObjects.glCompileShaderARB(shader);
        boolean ok = org.lwjgl.opengl.ARBShaderObjects.glGetObjectParameteriARB(shader, org.lwjgl.opengl.ARBShaderObjects.GL_OBJECT_COMPILE_STATUS_ARB) != 0;
        org.lwjgl.opengl.ARBShaderObjects.glDeleteObjectARB(shader);
        return ok;
    }

    private String qualityClicks;

    private void qualityCheck() {
        boolean made = !corvid.feature.Reloads.pending;
        long start = System.nanoTime();
        mc.refreshResources();
        result("quality-clicks", qualityClicks.endsWith("closed") && made && Failures.count == 0, qualityClicks + "; reload made after leaving: " + made
                + "; one more reload takes " + (System.nanoTime() - start) / 1_000_000 + " ms");
    }

    /** Opens OptiFine's Quality page, clicks every option once, logs how long each click held the game, and leaves it. */
    private void qualityClicks() {
        StringBuilder took = new StringBuilder();
        try {
            Class<?> page = Class.forName("net.optifine.gui.GuiQualitySettingsOF");
            mc.displayGuiScreen((net.minecraft.client.gui.GuiScreen) page.getConstructor(net.minecraft.client.gui.GuiScreen.class,
                    net.minecraft.client.settings.GameSettings.class).newInstance(null, mc.gameSettings));
            for (java.lang.reflect.Field f : page.getDeclaredFields()) {
                if (f.getType() != net.minecraft.client.settings.GameSettings.Options[].class) {
                    continue;
                }
                f.setAccessible(true);
                for (net.minecraft.client.settings.GameSettings.Options option : (net.minecraft.client.settings.GameSettings.Options[]) f.get(null)) {
                    if (option == null) {
                        continue;
                    }
                    long start = System.nanoTime();
                    mc.gameSettings.setOptionValue(option, 1);
                    took.append(option.name()).append(' ').append((System.nanoTime() - start) / 1_000_000).append(" ms, ");
                }
            }
        } catch (ReflectiveOperationException e) {
            took.append(e);
        }
        took.append("reloads put off: ").append(corvid.feature.Reloads.deferred).append(", waiting: ").append(corvid.feature.Reloads.pending);
        mc.displayGuiScreen(null);
        qualityClicks = took + ", page closed";
    }

    /** The first image kind where Pixels.argb and getRGB disagree, or null. */
    private static String pixelsMismatch() {
        java.util.Random random = new java.util.Random(189);
        java.util.List<java.awt.image.BufferedImage> images = new java.util.ArrayList<>();
        for (int type : new int[] {java.awt.image.BufferedImage.TYPE_INT_ARGB, java.awt.image.BufferedImage.TYPE_INT_RGB, java.awt.image.BufferedImage.TYPE_4BYTE_ABGR,
                java.awt.image.BufferedImage.TYPE_3BYTE_BGR, java.awt.image.BufferedImage.TYPE_BYTE_GRAY, java.awt.image.BufferedImage.TYPE_BYTE_INDEXED,
                java.awt.image.BufferedImage.TYPE_BYTE_BINARY}) {
            java.awt.image.BufferedImage image = new java.awt.image.BufferedImage(37, 23, type);
            for (int y = 0; y < 23; y++) {
                for (int x = 0; x < 37; x++) {
                    image.setRGB(x, y, random.nextInt());
                }
            }
            images.add(image);
            images.add(image.getSubimage(3, 2, 20, 15));
            try {
                java.io.ByteArrayOutputStream png = new java.io.ByteArrayOutputStream();
                javax.imageio.ImageIO.write(image, "png", png);
                java.awt.image.BufferedImage read = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(png.toByteArray()));
                java.awt.image.BufferedImage mine = corvid.feature.Png.read(new java.io.ByteArrayInputStream(png.toByteArray()));
                if (!java.util.Arrays.equals(read.getRGB(0, 0, 37, 23, null, 0, 37), mine.getRGB(0, 0, 37, 23, null, 0, 37))) {
                    return "Png.read of " + read;
                }
                images.add(read);
            } catch (java.io.IOException e) {
                return "PNG round trip: " + e;
            }
        }
        for (java.awt.image.BufferedImage image : images) {
            int w = image.getWidth() - 2, h = image.getHeight() - 3, scan = w + 5;
            int[] want = image.getRGB(1, 2, w, h, new int[scan * h + 4], 4, scan);
            int[] got = corvid.feature.Pixels.argb(image, 1, 2, w, h, new int[scan * h + 4], 4, scan);
            if (!java.util.Arrays.equals(want, got)) {
                return image.toString();
            }
        }
        return null;
    }

    private long loadStart, loadFilled;
    private final long[] loadReturned = new long[2], loadPlayed = new long[2];
    private Object skinInfo;
    private java.lang.reflect.Field skinField;
    private net.minecraft.util.ResourceLocation skinWas;
    private boolean skinLayersWas;
    private int viewWas, drawnBefore;

    /** Gives the player a skin whose outer layer is a checker with holes and half see-through pixels, and turns to look at it. */
    private void skinLayersSetup() throws ReflectiveOperationException {
        net.minecraft.client.renderer.texture.DynamicTexture texture = new net.minecraft.client.renderer.texture.DynamicTexture(64, 64);
        int[] pixels = texture.getTextureData();
        for (int t = 0; t < 64; t++) {
            for (int s = 0; s < 64; s++) {
                int c = (s / 2 + t / 2) % 2 == 0 ? 0xFFE0303C : 0xFF3050E0;
                pixels[t * 64 + s] = (s * 7 + t * 3) % 11 == 0 ? 0 : (s + t) % 13 == 0 ? c & 0x80FFFFFF : c;
            }
        }
        texture.updateDynamicTexture();
        net.minecraft.util.ResourceLocation skin = mc.getTextureManager().getDynamicTextureLocation("corvidtest3dskin", texture);
        skinInfo = mc.getNetHandler().getPlayerInfo(mc.thePlayer.getUniqueID());
        for (java.lang.reflect.Field f : net.minecraft.client.network.NetworkPlayerInfo.class.getDeclaredFields()) {
            if (f.getType() == net.minecraft.util.ResourceLocation.class) {
                skinField = f;
                break;
            }
        }
        skinField.setAccessible(true);
        skinWas = (net.minecraft.util.ResourceLocation) skinField.get(skinInfo);
        skinField.set(skinInfo, skin);
        skinLayersWas = Modules.skinLayers.enabled();
        Modules.skinLayers.setEnabled(true);
        viewWas = mc.gameSettings.thirdPersonView;
        mc.gameSettings.thirdPersonView = 2;
        mc.thePlayer.rotationPitch = 0;
        mc.displayGuiScreen(null);
        drawnBefore = corvid.feature.SkinLayers.drawn;
    }

    private void skinLayersCheck() throws ReflectiveOperationException {
        int[] head = {32, 0, -4, -8, -4, 8, 8, 8}, white = new int[64 * 64];
        java.util.Arrays.fill(white, 0xFFFFFFFF);
        int fast = corvid.feature.SkinLayers.mesh(white, 64, head, true, false, null), fancy = corvid.feature.SkinLayers.mesh(white, 64, head, true, true, null);
        int[] half = white.clone();
        java.util.Arrays.fill(half, 0x80FFFFFF);
        int seeThrough = corvid.feature.SkinLayers.mesh(half, 64, head, true, false, null), solidOnly = corvid.feature.SkinLayers.mesh(half, 64, head, false, false, null);
        int drawn = corvid.feature.SkinLayers.drawn - drawnBefore;
        screenshot("corvid-3dskin.png");
        skinField.set(skinInfo, skinWas);
        mc.gameSettings.thirdPersonView = viewWas;
        Modules.skinLayers.setEnabled(skinLayersWas);
        result("skin-layers", fast == 576 && fancy == 2304 && seeThrough == 576 && solidOnly == 0 && drawn > 0,
                "a full hat: " + fast + " faces fast (want 576), " + fancy + " fancy (want 2304); half see-through hat " + seeThrough
                + " with Transparent pixels, " + solidOnly + " without; frames with 3D layers: " + drawn);
    }

    private Module starred, starTarget;
    private java.util.Map<Module, Boolean> enabledBefore;
    private boolean starredFirst;

    private java.util.List<?> menuList() {
        try {
            java.lang.reflect.Field f = MenuScreen.class.getDeclaredField("shown");
            f.setAccessible(true);
            return (java.util.List<?>) f.get(mc.currentScreen);
        } catch (ReflectiveOperationException e) {
            return java.util.Collections.emptyList();
        }
    }

    /** Clicks the favourite star of the menu's card i the way the mouse would: in whole-screen coordinates. */
    private void clickStar(int i) {
        try {
            Object screen = mc.currentScreen;
            java.lang.reflect.Method cx = MenuScreen.class.getDeclaredMethod("cardX", int.class), cy = MenuScreen.class.getDeclaredMethod("cardY", int.class);
            cx.setAccessible(true);
            cy.setAccessible(true);
            java.lang.reflect.Field cw = MenuScreen.class.getDeclaredField("cardW"), wf = MenuScreen.class.getDeclaredField("window");
            cw.setAccessible(true);
            wf.setAccessible(true);
            Object window = wf.get(screen);
            java.lang.reflect.Field wx = window.getClass().getDeclaredField("x"), wy = window.getClass().getDeclaredField("y");
            wx.setAccessible(true);
            wy.setAccessible(true);
            java.lang.reflect.Method ch = MenuScreen.class.getDeclaredMethod("cardH");
            ch.setAccessible(true);
            int x = (int) cx.invoke(screen, i) + cw.getInt(screen) - 9 + wx.getInt(window),
                    y = (int) cy.invoke(screen, i) + (int) ch.invoke(screen) - 9 + wy.getInt(window);
            call(screen, MenuScreen.class, 3, x, y, 0);
        } catch (ReflectiveOperationException e) {
            System.out.println("[corvid] clickStar " + e);
        }
    }
    private final boolean[] switchedOpen = new boolean[2];

    /** Whether a Corvid menu screen counts as opened long ago: it came from a tab and skips the opening animation. */
    private static boolean alreadyOpen(Object screen) {
        try {
            java.lang.reflect.Field f = screen.getClass().getDeclaredField("opened");
            f.setAccessible(true);
            return System.currentTimeMillis() - f.getLong(screen) > 2000;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }
    private boolean menuFromPause;

    /** Calls a screen's mouseClicked (3 arguments) or keyTyped (2), declared in `in`, under either name. */
    private static void call(Object screen, Class<?> in, int arity, Object... args) {
        try {
            for (java.lang.reflect.Method m : in.getDeclaredMethods()) {
                String n = m.getName();
                boolean click = n.equals("mouseClicked") || n.equals("func_73864_a"), key = n.equals("keyTyped") || n.equals("func_73869_a");
                if (m.getParameterCount() == arity && (arity == 3 ? click : key)) {
                    m.setAccessible(true);
                    m.invoke(screen, args);
                }
            }
        } catch (ReflectiveOperationException e) {
            System.out.println("[corvid] call " + e);
        }
    }

    private void screenshot(String name) {
        ScreenShotHelper.saveScreenshot(mc.mcDataDir, name, mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        try {
            if (!started && ONLY != null && ticks < 54 && !Boolean.getBoolean("corvid.selftest.menus")) {
                // A run of chosen steps skips the options screens, but still looks at the title screen.
                ticks = 54;
            }
            if (!started) {
                ++ticks;
                if (ticks == 20) {
                    menu = mc.currentScreen;
                    mc.displayGuiScreen(new net.minecraft.client.gui.GuiOptions(menu, mc.gameSettings));
                } else if (ticks == 30) {
                    screenshot("corvid-options.png");
                    outBackgrounds = "options " + corvid.theme.Menus.lastBackground;
                    skyAt = corvid.theme.Menus.skyTime;
                    mc.displayGuiScreen(new net.minecraft.client.gui.GuiControls(mc.currentScreen, mc.gameSettings));
                } else if (ticks == 40) {
                    screenshot("corvid-controls.png");
                    outBackgrounds += ", controls " + corvid.theme.Menus.lastBackground;
                    corvid.theme.Menus.lastBackground = "";
                    controls();
                    mc.displayGuiScreen(new net.minecraft.client.gui.GuiMultiplayer(menu));
                } else if (ticks == 46) {
                    screenshot("corvid-multiplayer.png");
                    outBackgrounds += ", multiplayer " + corvid.theme.Menus.lastBackground;
                    corvid.theme.Menus.lastBackground = "";
                    mc.displayGuiScreen(new net.minecraft.client.gui.GuiSelectWorld(menu));
                } else if (ticks == 52) {
                    screenshot("corvid-singleplayer.png");
                    outBackgrounds += ", singleplayer " + corvid.theme.Menus.lastBackground;
                    float turned = corvid.theme.Menus.skyTime - skyAt;
                    result("menu-panorama", outBackgrounds.equals("options panorama, controls panorama, multiplayer panorama, singleplayer panorama")
                            && turned > 10, outBackgrounds + String.format("; panorama time went on %.1f ticks in 22 ticks", turned));
                    mc.displayGuiScreen(menu);
                } else if (ticks == 55) {
                    screenshot("corvid-mainmenu.png");
                    String text = corvid.theme.Menus.splash, title = org.lwjgl.opengl.Display.getTitle();
                    result("branding", "Corvid Client 1.8.9".equals(title) && text != null && !text.isEmpty(),
                            "window \"" + title + "\", splash \"" + text + "\"");
                    result("menu-art", corvid.theme.ThemedButtons.drawn > 0 && Failures.count == 0,
                            "main menu, options and controls drawn without a world, " + corvid.theme.ThemedButtons.drawn
                            + " themed buttons and sliders");
                }
                if (Boolean.getBoolean("corvid.selftest.menus")) {
                    if (ticks == 56) {
                        menu = mc.currentScreen;
                        mc.displayGuiScreen(new net.minecraft.client.gui.GuiOptions(menu, mc.gameSettings));
                    } else if (ticks == 66) {
                        screenshot("corvid-options-after-title.png");
                    } else if (ticks == 68) {
                        mc.displayGuiScreen(menu);
                        double[] title = strip("corvid-mainmenu.png"), options = strip("corvid-options-after-title.png");
                        result("panorama-same-in-menus", Math.abs(title[0] - options[0]) <= 3 && Math.abs(title[1] - options[1]) <= 3, String.format(
                                "mean brightness left of the buttons, top and bottom half: title %.1f / %.1f, options %.1f / %.1f",
                                title[0], title[1], options[0], options[1]));
                    }
                }
                if (ticks == (Boolean.getBoolean("corvid.selftest.menus") ? 70 : 60)) {
                    ticks = 0;
                    started = true;
                    // The run switches modules off and on; the setup it started with is put back when it ends.
                    Config.saveProfile(BACKUP);
                    delete(new File(mc.mcDataDir, "saves/" + WORLD));
                    mc.launchIntegratedServer(WORLD, WORLD, new WorldSettings(189L, WorldSettings.GameType.CREATIVE,
                            false, false, WorldType.FLAT));
                }
                return;
            }
            if (mc.thePlayer == null || ++ticks < 60) {
                return;
            }
            if (run(++step)) {
                FMLCommonHandler.instance().bus().unregister(this);
                restoreSetup();
                mc.shutdown();
            }
        } catch (Throwable t) {
            FMLCommonHandler.instance().bus().unregister(this);
            result("selftest", false, t.toString());
            t.printStackTrace();
            restoreSetup();
            mc.shutdown();
        }
    }

    /** A highlight's motion: it stretches as it moves. */
    private void highlightMotion() throws InterruptedException {
        corvid.gui.Draw.droplet("selftest-drop", 0, 80);
        Thread.sleep(16);
        float[] drop = corvid.gui.Draw.droplet("selftest-drop", 84, 80);
        float stretch = drop[1] - drop[0];
        result("highlight-motion", stretch > 82 && drop[2] > 0, String.format("the moving highlight stretched to %.1f px (80 at rest)", stretch));
    }

    private long closeAsked;

    private static final String BACKUP = "Selftest backup";

    private static void restoreSetup() {
        if (Config.profiles().contains(BACKUP)) {
            Config.loadProfile(BACKUP);
            Config.deleteProfile(BACKUP);
            Config.active = null;
        }
    }

    private net.minecraft.client.gui.GuiScreen menu;
    private long fpsFrames, fpsTime;
    private final double[] fps = new double[13];
    private int visibleHidden, shadowQuads;
    private final int[] turningScans = new int[4];
    private final double[] searchFps = new double[2], searchCpu = new double[2], regionFps = new double[2], fontFps = new double[2], identityFps = new double[2];
    private double bulkFps, translucentFps;
    private boolean spritesCovered;
    private final double[] npcFps = new double[3], borderFps = new double[2], namesFps = new double[2], namesCpu = new double[2];
    private double mapBuiltFps, mapBuiltCpu;
    private String menuBackgrounds = "", outBackgrounds = "";
    private float skyAt;
    private boolean customCrosshair;
    private int namesLimit;
    private boolean namesVsync;

    private static void setting(String module, String id, double value) {
        for (Setting st : Modules.get(module).settings) {
            if (st.id.equals(id)) {
                st.set(value);
            }
        }
    }
    private int skyDistance;
    private long skyWalks;
    private boolean fontBlur, fontHd;
    private final double[] turning = new double[4], turningCpu = new double[4], glint = new double[4], scenes = new double[4], lobby = new double[5], entityMs = new double[2], noFbo = new double[2];
    private String pictures = "";

    /** Clears every mob and item in front of the wall, then puts 100 dropped stacks (0), 30 named mobs (1) or nothing (2). */
    private void scene(final int kind) {
        final int px = (int) Math.floor(mc.thePlayer.posX), py = (int) Math.floor(mc.thePlayer.posY), pz = (int) Math.floor(mc.thePlayer.posZ);
        final net.minecraft.server.MinecraftServer server = mc.getIntegratedServer();
        server.addScheduledTask(new Runnable() {
            public void run() {
                net.minecraft.world.WorldServer w = server.worldServerForDimension(0);
                for (Object o : new java.util.ArrayList<Object>(w.loadedEntityList)) {
                    if (!(o instanceof net.minecraft.entity.player.EntityPlayer)) {
                        ((net.minecraft.entity.Entity) o).setDead();
                    }
                }
                for (int i = 0; kind == 0 && i < 100; i++) {
                    net.minecraft.item.ItemStack stack = i % 2 == 0 ? new net.minecraft.item.ItemStack(net.minecraft.init.Blocks.cobblestone, 64)
                            : new net.minecraft.item.ItemStack(net.minecraft.init.Items.golden_apple, 64);
                    net.minecraft.entity.item.EntityItem item = new net.minecraft.entity.item.EntityItem(w, px - 4.5 + (i % 10), py + 0.5,
                            pz + 1.5 + (i / 10) * 0.25, stack);
                    item.setInfinitePickupDelay();
                    item.motionX = item.motionY = item.motionZ = 0;
                    w.spawnEntityInWorld(item);
                }
                for (int i = 0; kind == 1 && i < 30; i++) {
                    net.minecraft.entity.passive.EntityPig pig = new net.minecraft.entity.passive.EntityPig(w);
                    net.minecraft.nbt.NBTTagCompound tag = new net.minecraft.nbt.NBTTagCompound();
                    pig.writeToNBT(tag);
                    tag.setBoolean("NoAI", true);
                    tag.setString("CustomName", "Player" + i + " [12.5]");
                    tag.setBoolean("CustomNameVisible", true);
                    pig.readFromNBT(tag);
                    pig.setPosition(px - 4.5 + (i % 10), py, pz + 1.5 + (i / 10) * 0.8);
                    w.spawnEntityInWorld(pig);
                }
                // Thrown eggs and snowballs hanging in the air in front, 3 to 6 blocks away.
                for (int i = 0; kind == 4 && i < 12; i++) {
                    net.minecraft.entity.projectile.EntityThrowable t = i % 2 == 0 ? new net.minecraft.entity.projectile.EntityEgg(w)
                            : new net.minecraft.entity.projectile.EntitySnowball(w);
                    // Behind the player (north), away from the walls earlier scenes built; the camera turns to face them.
                    t.setPosition(px + 1.5 - (i % 6) * 0.6, py + 1.2 + (i / 6) * 0.5, pz - 2.5);
                    t.motionX = t.motionZ = 0;
                    t.motionY = 0.3;
                    w.spawnEntityInWorld(t);
                }
                // A lobby: armour stands in front and behind, a third of them named like holograms.
                for (int i = 0; kind == 3 && i < 1000; i++) {
                    net.minecraft.entity.item.EntityArmorStand stand = new net.minecraft.entity.item.EntityArmorStand(w);
                    if (i % 3 == 0) {
                        stand.setCustomNameTag("Hologram line " + i);
                        stand.setAlwaysRenderNameTag(true);
                    }
                    if (i % 50 == 0) {
                        net.minecraft.item.ItemStack head = new net.minecraft.item.ItemStack(net.minecraft.init.Items.skull, 1, 3);
                        head.setTagCompound(new net.minecraft.nbt.NBTTagCompound());
                        head.getTagCompound().setString("SkullOwner", i % 100 == 0 ? "Notch" : "jeb_");
                        stand.setCurrentItemOrArmor(4, head);
                    }
                    int row = (i / 2) / 40, col = (i / 2) % 40;
                    stand.setPosition(px - 20 + col, py, i % 2 == 0 ? pz + 2 + row : pz - 2 - row);
                    w.spawnEntityInWorld(stand);
                }
            }
        });
    }
    private Object profile;

    /** An OptiFine int or boolean option field (booleans as 0 or 1), -1 without it. */
    private static void setOptiFineInt(String name, int value) {
        try {
            java.lang.reflect.Field f = net.minecraft.client.settings.GameSettings.class.getDeclaredField(name);
            f.setAccessible(true);
            f.setInt(Minecraft.getMinecraft().gameSettings, value);
        } catch (ReflectiveOperationException | RuntimeException e) {
            System.out.println("[corvid] " + name + ": " + e);
        }
    }

    private static int optiFineInt(String name) {
        try {
            java.lang.reflect.Field f = net.minecraft.client.settings.GameSettings.class.getDeclaredField(name);
            f.setAccessible(true);
            Object v = f.get(Minecraft.getMinecraft().gameSettings);
            return v instanceof Boolean ? ((Boolean) v ? 1 : 0) : ((Number) v).intValue();
        } catch (ReflectiveOperationException | RuntimeException e) {
            return -1;
        }
    }

    private static java.util.List<net.minecraft.client.gui.GuiScreen> videoPages(net.minecraft.client.gui.GuiScreen video) {
        java.util.List<net.minecraft.client.gui.GuiScreen> pages = new java.util.ArrayList<net.minecraft.client.gui.GuiScreen>();
        pages.add(video);
        for (String name : new String[] {"GuiQualitySettingsOF", "GuiDetailSettingsOF", "GuiAnimationSettingsOF", "GuiPerformanceSettingsOF", "GuiOtherSettingsOF"}) {
            try {
                pages.add((net.minecraft.client.gui.GuiScreen) Class.forName("net.optifine.gui." + name)
                        .getConstructor(net.minecraft.client.gui.GuiScreen.class, net.minecraft.client.settings.GameSettings.class)
                        .newInstance(video, Minecraft.getMinecraft().gameSettings));
            } catch (ReflectiveOperationException | RuntimeException e) {
                continue;
            }
        }
        return pages;
    }

    @SuppressWarnings("unchecked")
    private static java.util.List<net.minecraft.client.gui.GuiButton> screenButtons(net.minecraft.client.gui.GuiScreen screen) {
        try {
            java.lang.reflect.Field f;
            try {
                f = net.minecraft.client.gui.GuiScreen.class.getDeclaredField("field_146292_n");
            } catch (NoSuchFieldException e) {
                f = net.minecraft.client.gui.GuiScreen.class.getDeclaredField("buttonList");
            }
            f.setAccessible(true);
            return (java.util.List<net.minecraft.client.gui.GuiButton>) f.get(screen);
        } catch (ReflectiveOperationException e) {
            return java.util.Collections.emptyList();
        }
    }

    /** Each thrown egg and snowball on the client: where it is and whether Entity Culling leaves it out. */
    private void projectiles(String when) {
        StringBuilder sb = new StringBuilder();
        for (Object o : mc.theWorld.loadedEntityList) {
            if (o instanceof net.minecraft.entity.projectile.EntityThrowable) {
                net.minecraft.entity.Entity e = (net.minecraft.entity.Entity) o;
                sb.append(String.format(" %s@%.1f,%.1f,%.1f%s", e.getClass().getSimpleName().replace("Entity", ""), e.posX, e.posY, e.posZ,
                        Modules.visuals.culling.on() && corvid.feature.Culling.hidden(e) ? " culled" : ""));
            }
        }
        System.out.println("[corvid] PROJECTILES " + when + ":" + sb);
    }

    /** A Java Flight Recorder recording sampling every millisecond (-Dcorvid.profile=true only), or null. */
    private static Object profileStart() {
        if (!Boolean.getBoolean("corvid.profile")) {
            return null;
        }
        try {
            Class<?> recording = Class.forName("jdk.jfr.Recording"), settings = Class.forName("jdk.jfr.EventSettings");
            Object r = recording.getConstructor().newInstance();
            for (String event : new String[] {"jdk.ExecutionSample", "jdk.NativeMethodSample"}) {
                Object s = recording.getMethod("enable", String.class).invoke(r, event);
                settings.getMethod("withPeriod", java.time.Duration.class).invoke(s, java.time.Duration.ofMillis(1));
            }
            recording.getMethod("enable", String.class).invoke(r, "jdk.ObjectAllocationSample");
            recording.getMethod("start").invoke(r);
            return r;
        } catch (ReflectiveOperationException | RuntimeException e) {
            System.out.println("[corvid] no profile: " + e);
            return null;
        }
    }

    private void profileEnd(Object r, String file) {
        if (r == null) {
            return;
        }
        try {
            r.getClass().getMethod("dump", java.nio.file.Path.class).invoke(r, new File(mc.mcDataDir, file).toPath());
            r.getClass().getMethod("close").invoke(r);
        } catch (ReflectiveOperationException | RuntimeException e) {
            System.out.println("[corvid] profile not saved: " + e);
        }
    }

    private long cpuFrames, cpuTime;

    /** CPU time the client thread spends per frame (what a faster graphics card cannot hide), from here to cpuEnd. */
    private void cpuStart() {
        cpuFrames = frames();
        cpuTime = java.lang.management.ManagementFactory.getThreadMXBean().getCurrentThreadCpuTime();
    }

    /** Microseconds of client thread CPU per frame since cpuStart. */
    private double cpuEnd() {
        long frames = Math.max(1, frames() - cpuFrames);
        return (java.lang.management.ManagementFactory.getThreadMXBean().getCurrentThreadCpuTime() - cpuTime) / 1e3 / frames;
    }

    /** Self-test 1613: one setting as the player has it (changed false) or changed. */
    private void costSet(int i, boolean changed) throws ReflectiveOperationException {
        net.minecraft.client.settings.GameSettings g = mc.gameSettings;
        Class<?> c = g.getClass();
        if (i == 0 && c.getField("ofCustomSky").getBoolean(g) == changed) {
            g.setOptionValue(net.minecraft.client.settings.GameSettings.Options.valueOf("CUSTOM_SKY"), 1);
        } else if (i == 1) {
            c.getField("ofStars").setBoolean(g, !changed);
        } else if (i == 2) {
            c.getField("ofFogType").setInt(g, changed ? 3 : 2);
        } else if (i == 3) {
            g.renderDistanceChunks = changed ? 8 : 16;
        } else if (i == 4 && g.fancyGraphics == changed) {
            g.setOptionValue(net.minecraft.client.settings.GameSettings.Options.GRAPHICS, 1);
        } else if (i == 5) {
            g.ambientOcclusion = changed ? 0 : 2;
            mc.renderGlobal.loadRenderers();
        } else if (i == 6) {
            c.getField("ofConnectedTextures").setInt(g, changed ? 3 : 1);
            mc.renderGlobal.loadRenderers();
        } else if (i == 7 && c.getField("ofCustomColors").getBoolean(g) == changed) {
            g.setOptionValue(net.minecraft.client.settings.GameSettings.Options.valueOf("CUSTOM_COLORS"), 1);
        } else if (i == 8) {
            c.getField("ofTrees").setInt(g, changed ? 1 : 2);
            mc.renderGlobal.loadRenderers();
        } else if (i == 9) {
            g.hideGUI = changed;
        }
    }

    private void fpsStart() {
        fpsFrames = frames();
        fpsTime = System.nanoTime();
    }

    private double fpsEnd() {
        return (frames() - fpsFrames) / ((System.nanoTime() - fpsTime) / 1e9);
    }

    /** Frames drawn so far, counted by Minecraft's own counter in its debug line. */
    private long frames() {
        return Events.renderFrames;
    }

    /** Every row of Controls' key list exists (an empty row crashed the screen when scrolled to the bottom). */
    private void controls() throws ReflectiveOperationException {
        Object list = null;
        for (Field f : net.minecraft.client.gui.GuiControls.class.getDeclaredFields()) {
            if (net.minecraft.client.gui.GuiKeyBindingList.class.isAssignableFrom(f.getType())) {
                f.setAccessible(true);
                list = f.get(mc.currentScreen);
            }
        }
        java.lang.reflect.Method size = null;
        for (String name : new String[] {"func_148127_b", "getSize"}) {
            try {
                size = net.minecraft.client.gui.GuiKeyBindingList.class.getDeclaredMethod(name);
            } catch (NoSuchMethodException e) {
                continue;
            }
        }
        size.setAccessible(true);
        int rows = (Integer) size.invoke(list), empty = 0;
        for (int i = 0; i < rows; i++) {
            if (((net.minecraft.client.gui.GuiKeyBindingList) list).getListEntry(i) == null) {
                empty++;
            }
        }
        result("controls", rows > 0 && empty == 0, rows + " rows in Controls, " + empty + " empty");
        result("saved-keys", Keys.restored > 0, Keys.restored + " Corvid keys put back from options.txt at start (toggle sprint key "
                + Keys.toggleSprint.getKeyCode() + ")");
    }

    /** The frame rate comparisons (culling, chunk search, fonts, NPCs, borders) run only with -Dcorvid.selftest.perf=true. */
    private static final boolean PERF = Boolean.getBoolean("corvid.selftest.perf");
    private static final int[][] PERF_STEPS = {{102, 380}, {381, 461}, {500, 700}, {741, 1139}, {1150, 2080}, {2410, 2602},
        {2620, 3053}, {3061, 3282}};

    /** Modules whose settings the module test leaves alone: they change the window or the video settings. */
    private static final java.util.Set<String> UNTOUCHED = new java.util.HashSet<String>(java.util.Arrays.asList("ninefix", "visuals", "debugmenu"));
    private java.util.List<Module> moduleQueue;
    private int moduleVariant, moduleRuns;
    private final java.util.List<String> moduleFailed = new java.util.ArrayList<String>();

    /**
     * One module a tick, three ticks each: every setting at its low end, then its high end, then back to default, with a
     * frame drawn after each. A module that throws (reported to Failures) is named in the result.
     */
    private boolean moduleTest() {
        if (moduleQueue == null) {
            moduleQueue = new java.util.ArrayList<Module>();
            for (Module m : Modules.all) {
                if (!UNTOUCHED.contains(m.id)) {
                    moduleQueue.add(m);
                }
            }
        }
        if (moduleQueue.isEmpty()) {
            return true;
        }
        Module m = moduleQueue.get(0);
        if (moduleVariant > 0 && Failures.count > moduleFailures && !moduleFailed.contains(m.id)) {
            moduleFailed.add(m.id);
        }
        if (moduleVariant == 3) {
            moduleQueue.remove(0);
            moduleVariant = 0;
            return moduleQueue.isEmpty();
        }
        moduleFailures = Failures.count;
        m.setEnabled(true);
        for (Setting s : m.settings) {
            if (moduleVariant == 2) {
                s.reset();
                continue;
            }
            boolean high = moduleVariant == 1;
            switch (s.kind) {
                case BOOLEAN:
                    s.set(high ? 1 : 0);
                    break;
                case NUMBER:
                    s.set(high ? s.max : s.min);
                    break;
                case CHOICE:
                    s.set(high ? s.choices.length - 1 : 0);
                    break;
                case TEXT:
                    s.setText(high ? "Corvid test" : "");
                    break;
                case COLOR:
                    s.setColor(high ? 0xFF33AAFF : 0x00000000, high ? 1 : 0, 0.5);
                    break;
                default:
                    break;
            }
        }
        moduleVariant++;
        moduleRuns++;
        return false;
    }

    private int moduleFailures;

    /** -Dcorvid.selftest.only=a-b,c-d: only the world's setup, those steps and Save and Quit run (a test of a minute or two). */
    private static String heartTag;
    private static int plainBatched;
    private static final int[][] ONLY = only(System.getProperty("corvid.selftest.only"));

    private static int[][] only(String spec) {
        if (spec == null || spec.trim().isEmpty()) {
            return null;
        }
        String[] parts = spec.split(",");
        int[][] ranges = new int[parts.length][];
        for (int i = 0; i < parts.length; i++) {
            String[] ab = parts[i].trim().split("-");
            ranges[i] = new int[] {Integer.parseInt(ab[0]), Integer.parseInt(ab[ab.length - 1])};
        }
        return ranges;
    }

    /**
     * A profile shared and got back, without the network: what is shared is only what differs from how Corvid starts,
     * never a private module or text; getting it brings its looks back and leaves your friends and texts alone.
     */
    private void marketCheck() {
        Setting friends = setting(Modules.get("friends"), "names"), text = setting(Modules.get("customtext"), "text");
        String friendsWas = friends.text(), textWas = text.text();
        boolean fogWas = Modules.fog.enabled(), starWas = Modules.fog.favourite;
        Modules.fog.favourite = true;
        friends.setText("MarketFriend");
        text.setText("MarketText9");
        Modules.fog.setEnabled(!fogWas);
        Config.saveProfile("Market test");
        com.google.gson.JsonObject shared = Config.shareable("Market test");
        String body = corvid.feature.ProfileMarket.body("Market test", shared);
        com.google.gson.JsonObject message = new com.google.gson.JsonObject();
        message.addProperty("event", "message");
        message.addProperty("id", "Selftest1");
        message.addProperty("time", System.currentTimeMillis() / 1000);
        message.addProperty("message", body);
        corvid.feature.ProfileMarket.Entry entry = corvid.feature.ProfileMarket.fromMessage(message.toString());
        Modules.fog.setEnabled(fogWas);
        friends.setText("Kept");
        text.setText("kept");
        boolean got = entry != null && Config.saveShared("Market got", entry.profile);
        boolean starKept = Modules.fog.favourite;
        Modules.fog.favourite = starWas;
        boolean ok = starKept && !shared.toString().contains("favourite") && body != null && !shared.has("friends") && !shared.toString().contains("MarketText9")
                && got && Modules.fog.enabled() == !fogWas && friends.text().equals("Kept") && text.text().equals("kept")
                && Config.profiles().contains("Default");
        result("marketplace", ok, "shared " + (shared == null ? "nothing" : shared.entrySet().size() + " changed modules") + " in "
                + (body == null ? "-" : body.length()) + " bytes; got back: " + got + ", Fog as shared " + (Modules.fog.enabled() == !fogWas)
                + ", favourite kept " + starKept + ", friends and texts kept " + (friends.text().equals("Kept") && text.text().equals("kept")) + "; Default profile there "
                + Config.profiles().contains("Default"));
        Config.deleteProfile("Market test");
        Config.deleteProfile("Market got");
        Config.active = null;
        Modules.fog.setEnabled(fogWas);
        friends.setText(friendsWas);
        text.setText(textWas);
        Config.save();
    }

    private static Setting setting(Module module, String id) {
        for (Setting s : module.settings) {
            if (s.id.equals(id)) {
                return s;
            }
        }
        throw new IllegalStateException(module.id + "." + id);
    }

    /** Self-tests 1612-1617: frame rate and culling checks, kept out of run(), whose size ASM has to stay under. */
    /** Self-test 1619: GPU timestamps at frame start, after the world, at the HUD and at frame end. */
    static int[] gpuQueries;
    private static int gpuFrame, gpuNext, gpuTick;
    private static final int GPU_FRAMES = 400;

    static void gpuMark(int point) {
        if (gpuFrame >= GPU_FRAMES || point < gpuNext || point > 0 && gpuNext == 0 || point == 3 && gpuNext < 2) {
            return;
        }
        if (point == 3 && gpuNext == 2) {
            // The cached HUD skips the overlay events on most frames: the HUD part is then empty.
            org.lwjgl.opengl.GL33.glQueryCounter(gpuQueries[gpuFrame * 4 + 2], org.lwjgl.opengl.GL33.GL_TIMESTAMP);
        }
        org.lwjgl.opengl.GL33.glQueryCounter(gpuQueries[gpuFrame * 4 + point], org.lwjgl.opengl.GL33.GL_TIMESTAMP);
        gpuNext = (point + 1) % 4;
        if (point == 3) {
            gpuFrame++;
        }
    }

    private static int ctmTick, ctmWas;
    private static long ctmCpu;
    private static final long[][] CTM_CPU = new long[3][2];
    private static Object ctmProfile;

    private static long batcherCpu() {
        java.lang.management.ThreadMXBean bean = java.lang.management.ManagementFactory.getThreadMXBean();
        long sum = 0;
        for (java.lang.management.ThreadInfo info : bean.getThreadInfo(bean.getAllThreadIds())) {
            if (info != null && info.getThreadName().startsWith("Chunk Batcher")) {
                sum += Math.max(0, bean.getThreadCpuTime(info.getThreadId()));
            }
        }
        return sum;
    }

    /** Self-test 1620: chunk builder CPU time over a field of glass and panes with connected textures off, fast and fancy. */
    private void ctmCost() throws Exception {
        ctmTick++;
        this.step--;
        Object g = mc.gameSettings;
        Field field = g.getClass().getField("ofConnectedTextures");
        if (ctmTick == 1) {
            ctmWas = field.getInt(g);
            final net.minecraft.world.WorldServer ws = mc.getIntegratedServer().worldServerForDimension(mc.thePlayer.dimension);
            final int px = net.minecraft.util.MathHelper.floor_double(mc.thePlayer.posX), py = net.minecraft.util.MathHelper.floor_double(mc.thePlayer.posY),
                    pz = net.minecraft.util.MathHelper.floor_double(mc.thePlayer.posZ);
            mc.getIntegratedServer().addScheduledTask(() -> {
                net.minecraft.block.state.IBlockState[] kinds = {net.minecraft.init.Blocks.glass.getDefaultState(),
                        net.minecraft.init.Blocks.stained_glass.getDefaultState(), net.minecraft.init.Blocks.glass_pane.getDefaultState(),
                        net.minecraft.init.Blocks.stained_glass_pane.getDefaultState()};
                for (int x = -48; x <= 48; x++) {
                    for (int z = -48; z <= 48; z++) {
                        if (Math.abs(x) < 3 && Math.abs(z) < 3) {
                            continue;
                        }
                        for (int y = 0; y < 12; y++) {
                            if ((x + y + z) % 4 == 0) {
                                continue;
                            }
                            net.minecraft.block.state.IBlockState state = kinds[Math.floorMod(x / 3 + z / 3 + y / 4, 4)];
                            if (state.getBlock() instanceof net.minecraft.block.BlockStainedGlass || state.getBlock() instanceof net.minecraft.block.BlockStainedGlassPane) {
                                state = state.getBlock().getStateFromMeta(Math.floorMod(x / 6 + z / 6, 16));
                            }
                            ws.setBlockState(new net.minecraft.util.BlockPos(px + x, py + y, pz + z), state, 2);
                        }
                    }
                }
            });
        }
        int[] modes = {3, 1, 2};
        int round = (ctmTick - 100) / 80;
        if (ctmTick >= 100 && (ctmTick - 100) % 80 == 0) {
            if (round > 0) {
                int prev = round - 1;
                CTM_CPU[prev % 3][prev / 3] = batcherCpu() - ctmCpu;
                if (prev == 4) {
                    profileEnd(ctmProfile, "corvid-ctm.jfr");
                }
            }
            if (round < 6) {
                field.setInt(g, modes[round % 3]);
                if (round == 4) {
                    ctmProfile = profileStart();
                }
                ctmCpu = batcherCpu();
                mc.renderGlobal.loadRenderers();
            } else {
                field.setInt(g, ctmWas);
                mc.renderGlobal.loadRenderers();
                result("ctm-cost", true, String.format("chunk builder CPU for one full rebuild (two rounds each): off %d/%d ms, fast %d/%d ms, fancy %d/%d ms",
                        CTM_CPU[0][0] / 1000000, CTM_CPU[0][1] / 1000000, CTM_CPU[1][0] / 1000000, CTM_CPU[1][1] / 1000000,
                        CTM_CPU[2][0] / 1000000, CTM_CPU[2][1] / 1000000));
                this.step++;
            }
        }
    }

    private static int fxTick;
    private static long fxFrames, fxTime;
    private static final double[] FX_FPS = new double[4];
    private static final long[] FX_SHOWN = new long[4], FX_HIDDEN = new long[4];
    private static long fxDrawn, fxCulled;

    /** Self-test 1621: a PvP-like particle storm (crits, magic crits, smoke, hearts), half in view and half behind. */
    private void particleStorm() {
        fxTick++;
        this.step--;
        if (fxTick == 1) {
            mc.gameSettings.limitFramerate = 260;
            mc.gameSettings.particleSetting = 0;
            mc.displayGuiScreen(null);
        }
        net.minecraft.util.EnumParticleTypes[] kinds = {net.minecraft.util.EnumParticleTypes.CRIT, net.minecraft.util.EnumParticleTypes.CRIT_MAGIC,
                net.minecraft.util.EnumParticleTypes.SMOKE_NORMAL, net.minecraft.util.EnumParticleTypes.HEART, net.minecraft.util.EnumParticleTypes.REDSTONE};
        double yaw = Math.toRadians(mc.thePlayer.rotationYaw);
        java.util.Random r = new java.util.Random(fxTick);
        for (int i = 0; i < 400; i++) {
            double d = i % 2 == 0 ? 8 : -12;
            double cx = mc.thePlayer.posX - Math.sin(yaw) * d, cz = mc.thePlayer.posZ + Math.cos(yaw) * d, cy = mc.thePlayer.posY + 1;
            mc.theWorld.spawnParticle(kinds[i / 2 % kinds.length], cx + r.nextGaussian() * 2, cy + r.nextGaussian(), cz + r.nextGaussian() * 2,
                    r.nextGaussian() * 0.2, r.nextDouble() * 0.2, r.nextGaussian() * 0.2);
        }
        if (fxTick >= 60 && (fxTick - 60) % 80 == 0) {
            int phase = (fxTick - 60) / 80;
            if (phase > 0) {
                FX_FPS[phase - 1] = (frames() - fxFrames) * 1e9 / (System.nanoTime() - fxTime);
                FX_SHOWN[phase - 1] = corvid.feature.Particles.drawn - fxDrawn;
                FX_HIDDEN[phase - 1] = corvid.feature.Particles.culled - fxCulled;
            }
            if (phase == 4) {
                corvid.feature.Particles.classic = false;
                double share0 = FX_HIDDEN[0] / (double) Math.max(1, FX_HIDDEN[0] + FX_SHOWN[0]);
                double share1 = FX_HIDDEN[1] / (double) Math.max(1, FX_HIDDEN[1] + FX_SHOWN[1]);
                result("particle-storm", share1 > 0.3 && share1 <= share0 + 0.02, String.format("%s particles: box test %.0f / %.0f fps, sphere test and"
                        + " one-pass removal %.0f / %.0f fps; hidden (half are behind) box %.0f%%, sphere %.0f%%", mc.effectRenderer.getStatistics(),
                        FX_FPS[0], FX_FPS[2], FX_FPS[1], FX_FPS[3], share0 * 100, share1 * 100));
                this.step++;
                return;
            }
            corvid.feature.Particles.classic = phase % 2 == 0;
            fxDrawn = corvid.feature.Particles.drawn;
            fxCulled = corvid.feature.Particles.culled;
            fxFrames = frames();
            fxTime = System.nanoTime();
        }
    }

    private static int lobbyTick;
    private static int[] lobbyShadows;
    private static final double[] LOBBYCPU = new double[2];
    private int capeWait;
    private static boolean styledTags;
    private static double batchedTags;
    private static final double[] LOBBYFPS = new double[2];
    private static long lobbyFrames, lobbyTime;
    private static final java.util.List<net.minecraft.client.entity.EntityOtherPlayerMP> LOBBY = new java.util.ArrayList<>();

    private int[] lobbyDraws = new int[2];

    /** Self-test 1622: 40 players in enchanted diamond armour with swords, swinging and walking in view; FPS and a profile. */
    private void lobby() {
        lobbyTick++;
        this.step--;
        if (lobbyTick == 1) {
            // Its blurred tags are drawn one by one, past the batch counted below.
            styledTags = Modules.get("nametags").enabled();
            Modules.get("nametags").setEnabled(false);
            batchedTags = Modules.visuals.fastTags.get();
            Modules.visuals.fastTags.set(1);
            if (System.getProperty("corvid.selftest.profile") != null) {
                Config.loadProfile(System.getProperty("corvid.selftest.profile"));
            }
            mc.gameSettings.enableVsync = false;
            org.lwjgl.opengl.Display.setVSyncEnabled(false);
            mc.gameSettings.limitFramerate = Integer.getInteger("corvid.selftest.fpsCap", 260);
            mc.displayGuiScreen(null);
            mc.thePlayer.rotationYaw = 0;
            mc.thePlayer.rotationPitch = 10;
            for (int i = 0; i < 40; i++) {
                net.minecraft.client.entity.EntityOtherPlayerMP npc = new net.minecraft.client.entity.EntityOtherPlayerMP(mc.theWorld,
                        new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "Player" + i));
                npc.setPositionAndRotation(mc.thePlayer.posX - 6 + (i % 8) * 1.7, mc.thePlayer.posY, mc.thePlayer.posZ + 4 + (i / 8) * 2, 180, 0);
                net.minecraft.item.Item[] armor = {net.minecraft.init.Items.diamond_boots, net.minecraft.init.Items.diamond_leggings,
                    net.minecraft.init.Items.diamond_chestplate, net.minecraft.init.Items.diamond_helmet};
                for (int slot = 0; slot < 4; slot++) {
                    net.minecraft.item.ItemStack piece = new net.minecraft.item.ItemStack(armor[slot]);
                    piece.addEnchantment(net.minecraft.enchantment.Enchantment.protection, 1);
                    npc.setCurrentItemOrArmor(slot + 1, piece);
                }
                net.minecraft.item.ItemStack sword = new net.minecraft.item.ItemStack(net.minecraft.init.Items.diamond_sword);
                sword.addEnchantment(net.minecraft.enchantment.Enchantment.sharpness, 1);
                npc.setCurrentItemOrArmor(0, sword);
                mc.theWorld.addEntityToWorld(-9100 - i, npc);
                LOBBY.add(npc);
            }
        }
        for (int i = 0; i < LOBBY.size(); i++) {
            net.minecraft.client.entity.EntityOtherPlayerMP npc = LOBBY.get(i);
            if ((lobbyTick + i) % 6 == 0) {
                npc.swingItem();
            }
            npc.setPositionAndRotation2(npc.posX + Math.sin((lobbyTick + i * 7) * 0.1) * 0.2, npc.posY, npc.posZ, 180 + (lobbyTick * 3 + i * 20) % 90 - 45, 0, 3, false);
        }
        if (lobbyTick == 40) {
            screenshot("corvid-players.png");
        }
        if (lobbyTick >= 60 && (lobbyTick - 60) % 50 == 0) {
            int at = (lobbyTick - 60) / 50;
            if (at > 0) {
                LOBBYFPS[(at - 1) % 2] += (frames() - lobbyFrames) * 1e9 / (System.nanoTime() - lobbyTime) / 5;
                LOBBYCPU[(at - 1) % 2] += cpuEnd() / 5;
            }
            corvid.feature.ChunkSearch.buffers = at % 2 == 0;
            mc.renderGlobal.setDisplayListEntitiesDirty();
            if (at == 0) {
                profile = profileStart();
            } else if (at == 1) {
                profileEnd(profile, "corvid-players.jfr");
            }
            lobbyFrames = frames();
            lobbyTime = System.nanoTime();
            cpuStart();
        }
        if (lobbyTick == 505) {
            lobbyShadows = corvid.feature.FastShadows.check();
            try {
                lobbyDraws = corvid.feature.ChunkSearch.regionDraws();
            } catch (ReflectiveOperationException e) {
                System.out.println("[corvid] " + e);
            }
            GlCount.reset();
        }
        if (lobbyTick == 560) {
            GlCount.dump("lobby, 40 armoured players");
            for (int i = 0; i < LOBBY.size(); i++) {
                mc.theWorld.removeEntityFromWorld(-9100 - i);
            }
            LOBBY.clear();
            corvid.feature.ChunkSearch.buffers = true;
            // Past the 5 seconds tags are kept: laid out again, they once came back empty.
            int tags = corvid.feature.NameTags.lastTags, letters = corvid.feature.NameTags.lastLetters;
            screenshot("corvid-players-names.png");
            Modules.get("nametags").setEnabled(styledTags);
            Modules.visuals.fastTags.set(batchedTags);
            result("tag-letters", tags > 0 && letters >= tags * 7, letters + " letters on " + tags + " name tags after 25 s");
            result("lobby", lobbyShadows[0] > 0 && lobbyShadows[1] == 0 && lobbyDraws[1] > 0 && lobbyDraws[0] == lobbyDraws[1], String.format("40 players in"
                    + " enchanted diamond armour swinging swords, all in view: terrain grouped by buffer %.0f fps (%.0f us CPU a frame), by region alone %.0f (%.0f us);"
                    + " %d draws for %d buffers; ground kept wrong: %d of %d",
                    LOBBYFPS[0], LOBBYCPU[0], LOBBYFPS[1], LOBBYCPU[1], lobbyDraws[0], lobbyDraws[1], lobbyShadows[1], lobbyShadows[0]));
            this.step++;
        }
    }

    private static long wallRays;
    private static final double[] wallRayNs = new double[2];

    /** Self-test 1623: the screen's middle, summed over frames, with the vanilla crosshair on and off, GUI Pre Render on and off. */
    static int probePhase = -1;
    private static final long[] PROBE_SUM = new long[4];
    private static final int[] PROBE_FRAMES = new int[4];
    private static int probeTick;
    private static boolean probeCacheWas;

    static void probe() {
        java.nio.ByteBuffer px = org.lwjgl.BufferUtils.createByteBuffer(20 * 20 * 4);
        org.lwjgl.opengl.GL11.glReadPixels(mc().displayWidth / 2 - 10, mc().displayHeight / 2 - 10, 20, 20, org.lwjgl.opengl.GL11.GL_RGBA,
                org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE, px);
        long sum = 0;
        for (int i = 0; i < 20 * 20 * 4; i++) {
            if (i % 4 != 3) {
                sum += px.get(i) & 0xFF;
            }
        }
        PROBE_SUM[probePhase] += sum;
        PROBE_FRAMES[probePhase]++;
    }

    private static Minecraft mc() {
        return Minecraft.getMinecraft();
    }

    private void crosshairProbe() throws ReflectiveOperationException {
        probeTick++;
        this.step--;
        Field on = net.minecraftforge.client.GuiIngameForge.class.getDeclaredField("renderCrosshairs");
        if (probeTick == 1) {
            mc.displayGuiScreen(null);
            mc.gameSettings.hideGUI = false;
            mc.gameSettings.thirdPersonView = 0;
            mc.thePlayer.rotationPitch = -30;
            probeCacheWas = Modules.visuals.hudCache.on();
            // The self-test switched every module on at the start; the modules as the config file has them instead.
            Config.load(new File(mc.mcDataDir, "config"));
            System.out.println("[corvid] crosshair probe with Custom Crosshair " + (Modules.crosshair.enabled() ? "on" : "off"));
        }
        if (probeTick == 50) {
            screenshot("corvid-vanilla-crosshair.png");
        }
        if (probeTick % 30 == 0 && probeTick <= 150) {
            int phase = probeTick / 30 - 1;
            if (phase >= 4) {
                probePhase = -1;
                on.setBoolean(null, true);
                Modules.visuals.hudCache.set(probeCacheWas ? 1 : 0);
                double[] avg = new double[4];
                for (int i = 0; i < 4; i++) {
                    avg[i] = PROBE_FRAMES[i] == 0 ? -1 : PROBE_SUM[i] / (double) PROBE_FRAMES[i];
                }
                boolean cached = Math.abs(avg[0] - avg[1]) > 500, plain = Math.abs(avg[2] - avg[3]) > 500;
                result("crosshair", cached && plain, String.format("middle of the screen summed: GUI Pre Render on, crosshair %.0f vs none %.0f (drawn: %s);"
                        + " off, crosshair %.0f vs none %.0f (drawn: %s)", avg[0], avg[1], cached, avg[2], avg[3], plain));
                this.step++;
                return;
            }
            Modules.visuals.hudCache.set(phase < 2 ? 1 : 0);
            on.setBoolean(null, phase % 2 == 0);
            probePhase = phase;
        }
    }

    /** Self-test 1624: a selected pack's entry drawn hovered, its arrows read back with the theme colour and without. */
    static Object arrowEntry;
    private static int arrowTick;
    private static final java.util.List<int[]> ARROWS = new java.util.ArrayList<>();

    static void arrowProbe() {
        Minecraft mc = mc();
        mc.entityRenderer.setupOverlayRendering();
        int scale = new net.minecraft.client.gui.ScaledResolution(mc).getScaleFactor();
        int[] out;
        for (int pass = 0; pass < 2 && ARROWS.size() < 2; pass++) {
            corvid.theme.Tint.arrowsOff = ARROWS.size() == 1;
            net.minecraft.client.gui.Gui.drawRect(0, 0, 40, 40, 0xFF000000);
            ((net.minecraft.client.resources.ResourcePackListEntry) arrowEntry).drawEntry(0, 0, 0, 200, 36, 30, 10, true);
            java.nio.ByteBuffer px = org.lwjgl.BufferUtils.createByteBuffer(32 * scale * 32 * scale * 4);
            org.lwjgl.opengl.GL11.glReadPixels(0, mc.displayHeight - 32 * scale, 32 * scale, 32 * scale, org.lwjgl.opengl.GL11.GL_RGBA,
                    org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE, px);
            out = new int[32 * scale * 32 * scale];
            for (int i = 0; i < out.length; i++) {
                out[i] = (px.get(i * 4) & 0xFF) << 16 | (px.get(i * 4 + 1) & 0xFF) << 8 | px.get(i * 4 + 2) & 0xFF;
            }
            ARROWS.add(out);
        }
        corvid.theme.Tint.arrowsOff = false;
    }

    private void arrowCheck() throws ReflectiveOperationException {
        arrowTick++;
        this.step--;
        if (arrowTick == 1) {
            net.minecraft.client.gui.GuiScreenResourcePacks screen = new net.minecraft.client.gui.GuiScreenResourcePacks(null);
            mc.displayGuiScreen(screen);
            java.util.List<?> selected = null;
            int lists = 0;
            for (Field f : net.minecraft.client.gui.GuiScreenResourcePacks.class.getDeclaredFields()) {
                if (f.getType() == java.util.List.class) {
                    f.setAccessible(true);
                    if (++lists == 2) {
                        selected = (java.util.List<?>) f.get(screen);
                    }
                }
            }
            arrowEntry = selected == null || selected.isEmpty() ? null : selected.get(0);
            if (arrowEntry == null) {
                result("pack-arrows", false, "no selected pack entry");
                this.step++;
            }
        }
        if (arrowTick > 1 && ARROWS.size() >= 2 || arrowTick == 60) {
            arrowEntry = null;
            mc.displayGuiScreen(null);
            int changed = 0, tinted = 0;
            if (ARROWS.size() >= 2) {
                int[] a = ARROWS.get(0), b = ARROWS.get(1);
                for (int i = 0; i < a.length; i++) {
                    if (a[i] != b[i]) {
                        changed++;
                        int r = a[i] >> 16 & 0xFF, g = a[i] >> 8 & 0xFF, bl = a[i] & 0xFF;
                        if (Math.max(r, Math.max(g, bl)) - Math.min(r, Math.min(g, bl)) > 30) {
                            tinted++;
                        }
                    }
                }
            }
            result("pack-arrows", changed > 20 && tinted > 20, String.format("hovered pack entry: %d pixels differ with the theme colour, %d of them coloured (accent %06X)",
                    changed, tinted, Modules.theme.accent() & 0xFFFFFF));
            this.step++;
        }
    }

    /** Self-test 1625: a fishing rod cast and reeled in over and over in F5, hooks drawn far from the player counted. */
    static boolean spawnFixOff;
    static int hookPhase = -1;
    private static final int[] HOOK_FRAMES = new int[2], HOOK_FAR = new int[2];
    private int hookTick;
    private net.minecraft.item.ItemStack hookStack;

    static void hookProbe(float partial) {
        if (mc().theWorld == null) {
            return;
        }
        for (Object o : mc().theWorld.loadedEntityList) {
            if (o instanceof net.minecraft.entity.projectile.EntityFishHook) {
                net.minecraft.entity.projectile.EntityFishHook h = (net.minecraft.entity.projectile.EntityFishHook) o;
                double x = h.lastTickPosX + (h.posX - h.lastTickPosX) * partial - mc().thePlayer.posX;
                double y = h.lastTickPosY + (h.posY - h.lastTickPosY) * partial - mc().thePlayer.posY;
                double z = h.lastTickPosZ + (h.posZ - h.lastTickPosZ) * partial - mc().thePlayer.posZ;
                if (x * x + y * y + z * z > 40 * 40) {
                    HOOK_FAR[hookPhase]++;
                }
            }
        }
        HOOK_FRAMES[hookPhase]++;
    }

    private void hookCheck() {
        hookTick++;
        this.step--;
        net.minecraft.entity.player.EntityPlayerMP server = net.minecraft.server.MinecraftServer.getServer().getConfigurationManager()
                .getPlayerByUsername(mc.thePlayer.getName());
        int slot = mc.thePlayer.inventory.currentItem;
        if (hookTick == 1) {
            mc.displayGuiScreen(null);
            mc.gameSettings.hideGUI = false;
            hookStack = server.inventory.getStackInSlot(slot);
            server.inventory.setInventorySlotContents(slot, new net.minecraft.item.ItemStack(net.minecraft.init.Items.fishing_rod));
            mc.thePlayer.inventory.setInventorySlotContents(slot, new net.minecraft.item.ItemStack(net.minecraft.init.Items.fishing_rod));
            mc.thePlayer.rotationPitch = 0;
            mc.gameSettings.thirdPersonView = 2;
            spawnFixOff = true;
            hookPhase = 0;
        }
        if (hookTick == 200) {
            spawnFixOff = false;
            hookPhase = 1;
        }
        if (hookTick > 1 && hookTick < 400 && hookTick % 5 == 0 && mc.thePlayer.getHeldItem() != null) {
            mc.playerController.sendUseItem(mc.thePlayer, mc.theWorld, mc.thePlayer.getHeldItem());
        }
        if (hookTick == 400) {
            hookPhase = -1;
            if (mc.thePlayer.fishEntity == null) {
                mc.playerController.sendUseItem(mc.thePlayer, mc.theWorld, mc.thePlayer.getHeldItem());
            }
        }
        if (hookTick == 420) {
            screenshot("corvid-crosshair-f5.png");
            mc.gameSettings.thirdPersonView = 0;
        }
        if (hookTick == 430) {
            screenshot("corvid-crosshair.png");
            mc.playerController.sendUseItem(mc.thePlayer, mc.theWorld, mc.thePlayer.getHeldItem());
            server.inventory.setInventorySlotContents(slot, hookStack);
            mc.thePlayer.inventory.setInventorySlotContents(slot, hookStack == null ? null : hookStack.copy());
            result("rod-line", HOOK_FAR[0] > 0 && HOOK_FAR[1] == 0, String.format("rod cast and reeled in 80 times in F5: frames with a hook drawn over 40 blocks away,"
                    + " as before %d of %d, with the spawn position fixed %d of %d", HOOK_FAR[0], HOOK_FRAMES[0], HOOK_FAR[1], HOOK_FRAMES[1]));
            this.step++;
        }
    }

    private int videoTick;

    /** Self-test 1626: Video Settings and the title screen, pictures taken; the lines Video Settings left out. */
    private void videoCheck() {
        videoTick++;
        this.step--;
        if (videoTick == 1) {
            mc.displayGuiScreen(new net.minecraft.client.gui.GuiVideoSettings(null, mc.gameSettings));
        }
        if (videoTick == 40) {
            screenshot("corvid-video-settings.png");
            mc.displayGuiScreen(new net.minecraft.client.gui.GuiMainMenu());
        }
        if (videoTick == 100) {
            screenshot("corvid-title-buttons.png");
            mc.displayGuiScreen(null);
            result("video-version", corvid.theme.Menus.versionLines.size() == 2, "lines left out of Video Settings: " + corvid.theme.Menus.versionLines);
            this.step++;
        }
    }

    private int ownSkinTick;

    /** Self-test 1627: a skin by UUID from the session server, as the title screen's account box asks for its own. */
    private void ownSkinCheck() {
        ownSkinTick++;
        this.step--;
        net.minecraft.util.ResourceLocation skin = corvid.feature.SkullProfiles.skinById("069a79f444e94726a5befca90e38aaf5", "Notch");
        if (skin != null || ownSkinTick == 400) {
            result("own-skin", skin != null, "skin by UUID from the session server: " + skin + " after " + ownSkinTick + " ticks");
            this.step++;
        }
    }

    private int swingTick;
    private final int[] swingSeen = new int[2];

    /** Self-test 1628: a second swing 2 ticks into the first does not cut it short, with Always Swing or without. */
    private void swingCheck() {
        swingTick++;
        this.step--;
        boolean was = Modules.oldAnimations.enabled();
        Modules.oldAnimations.setEnabled(true);
        Setting always = null;
        for (Setting s : Modules.oldAnimations.settings) {
            if (s.id.equals("alwaysswing")) {
                always = s;
            }
        }
        if (swingTick == 1 || swingTick == 20) {
            always.set(swingTick == 1 ? 1 : 0);
            mc.thePlayer.swingItem();
        }
        if (swingTick == 3 || swingTick == 22) {
            mc.thePlayer.swingItem();
            swingSeen[swingTick == 3 ? 0 : 1] = mc.thePlayer.swingProgressInt;
        }
        if (swingTick == 30) {
            always.set(1);
            Modules.oldAnimations.setEnabled(was);
            result("always-swing", swingSeen[0] > 0 && swingSeen[1] > 0, "swing progress right after a second swing 2 ticks into the first: with Always Swing "
                    + swingSeen[0] + ", without " + swingSeen[1] + " (both finish, none cut short)");
            this.step++;
        }
    }

    private int fontTagTick;

    /** Self-test 1629: a player with a team prefix and a below-name score, with the user's config and Custom Font on, then off. */
    private void fontTagCheck() throws Exception {
        fontTagTick++;
        this.step--;
        if (fontTagTick == 1) {
            Config.load(new File(mc.mcDataDir, "config"));
            net.minecraft.client.entity.EntityOtherPlayerMP npc = new net.minecraft.client.entity.EntityOtherPlayerMP(mc.theWorld,
                    new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "falkon"));
            npc.setPositionAndRotation(mc.thePlayer.posX, mc.thePlayer.posY, mc.thePlayer.posZ + 4, 180, 0);
            mc.theWorld.addEntityToWorld(-9002, npc);
            mc.thePlayer.rotationYaw = 0;
            mc.thePlayer.rotationPitch = 0;
            net.minecraft.scoreboard.Scoreboard board = mc.theWorld.getScoreboard();
            net.minecraft.scoreboard.ScorePlayerTeam team = board.createTeam("tagtest");
            team.setNamePrefix("\u00a79\u25cf \u00a79");
            board.addPlayerToTeam("falkon", "tagtest");
            net.minecraft.scoreboard.ScoreObjective hp = board.addScoreObjective("taghp", net.minecraft.scoreboard.IScoreObjectiveCriteria.DUMMY);
            hp.setDisplayName("\u00a7c\u2764");
            board.setObjectiveInDisplaySlot(2, hp);
            board.getValueFromObjective("falkon", hp).setScorePoints(20);
            Modules.hdFont.setEnabled(true);
            System.out.println("[corvid] tag test: nametags " + Modules.nametags.enabled() + ", fast tags " + Modules.visuals.fastTags.get() + ", hd font " + Modules.hdFont.enabled());
        }
        if (fontTagTick % 40 == 30) {
            mc.displayGuiScreen(null);
        }
        if (fontTagTick == 40) {
            screenshot("corvid-tag-hdfont.png");
            Modules.nametags.setEnabled(true);
        }
        if (fontTagTick == 80) {
            screenshot("corvid-tag-hdfont-nametags.png");
            Modules.nametags.setEnabled(false);
            Modules.hdFont.setEnabled(false);
        }
        if (fontTagTick == 120) {
            screenshot("corvid-tag-vanilla.png");
            result("font-tags", true, "screenshots taken");
            this.step++;
        }
    }

    /** The order byRegion must give: regions in order of first sight, each region's entries in their own order. */
    private static java.util.List<Object> regionOrder(java.util.List<Object> list, int[] region) {
        java.util.LinkedHashMap<Integer, java.util.List<Object>> groups = new java.util.LinkedHashMap<>();
        for (int i = 0; i < list.size(); i++) {
            groups.computeIfAbsent(region[i], k -> new java.util.ArrayList<>()).add(list.get(i));
        }
        java.util.List<Object> out = new java.util.ArrayList<>();
        groups.values().forEach(out::addAll);
        return out;
    }

    /** byRegion as it was before 0.11.183 (each entry's group searched twice, an array made each call), to time against. */
    private static void oldByRegion(java.util.ArrayList<Object> list, int[] region) {
        int n = list.size(), groups = 0;
        int[] key = new int[64], start = new int[65];
        Object[] temp = new Object[n];
        for (int i = 0; i < n; i++) {
            int g = 0;
            while (g < groups && key[g] != region[i]) {
                g++;
            }
            if (g == groups) {
                if (groups == key.length) {
                    return;
                }
                key[groups++] = region[i];
            }
            start[g + 1]++;
        }
        if (groups < 2) {
            return;
        }
        for (int g = 1; g <= groups; g++) {
            start[g] += start[g - 1];
        }
        int[] to = new int[n];
        for (int i = 0; i < n; i++) {
            int g = 0;
            while (key[g] != region[i]) {
                g++;
            }
            to[i] = start[g]++;
            temp[to[i]] = list.get(i);
        }
        for (int i = 0; i < n; i++) {
            list.set(i, temp[i]);
        }
    }

    /** Self-test 1630: ChunkSearch.byRegion against the plain grouping, on runs of regions as the search makes them, and its time. */
    private void regionCheck() {
        java.util.Random rnd = new java.util.Random(7);
        int bad = 0;
        long nanos = 0, oldNanos = 0, calls = 0;
        for (int round = 0; round < 400; round++) {
            int n = 200 + rnd.nextInt(3000), regions = 1 + rnd.nextInt(round % 5 == 0 ? 400 : 30);
            int[] region = new int[n];
            java.util.ArrayList<Object> list = new java.util.ArrayList<>(), same = new java.util.ArrayList<>();
            int r = rnd.nextInt(regions);
            for (int i = 0; i < n; i++) {
                if (rnd.nextInt(12) == 0) {
                    r = rnd.nextInt(regions);
                }
                region[i] = r * 65537;
                list.add("e" + i);
                same.add(null);
            }
            java.util.List<Object> want = regionOrder(list, region);
            boolean over = new java.util.HashSet<Integer>(java.util.Arrays.stream(region).boxed().collect(java.util.stream.Collectors.toList())).size() > 256;
            java.util.List<Object> before = new java.util.ArrayList<>(list);
            java.util.ArrayList<Object> copy = new java.util.ArrayList<>(list);
            long o0 = System.nanoTime();
            oldByRegion(copy, region);
            oldNanos += System.nanoTime() - o0;
            long t0 = System.nanoTime();
            corvid.feature.ChunkSearch.byRegion(list, region);
            nanos += System.nanoTime() - t0;
            calls++;
            if (!list.equals(over ? before : want)) {
                bad++;
            }
        }
        result("by-region", bad == 0, calls + " lists of 200-3200 sections grouped by region (some past 256 regions, left as they were): "
                + bad + " differing from the plain grouping; " + nanos / 1000 / calls + " us a list, before " + oldNanos / 1000 / calls + " us");
    }

    private int tileTick;
    private boolean tileBlur;
    private final double[] tileFps = new double[2];

    /** Self-test 1631: 400 chests, ender chests and skulls, paused, drawn part by part and through the model batch: fps and pixels. */
    private void tileBatchCheck() throws Exception {
        tileTick++;
        this.step--;
        int px = (int) Math.floor(mc.thePlayer.posX), py = (int) Math.floor(mc.thePlayer.posY), pz = (int) Math.floor(mc.thePlayer.posZ);
        if (tileTick == 1) {
            net.minecraft.block.state.IBlockState[] kinds = {net.minecraft.init.Blocks.chest.getDefaultState(),
                net.minecraft.init.Blocks.ender_chest.getDefaultState(), net.minecraft.init.Blocks.skull.getDefaultState()
                        .withProperty(net.minecraft.block.BlockSkull.FACING, net.minecraft.util.EnumFacing.UP)};
            for (int i = 0; i < 400; i++) {
                net.minecraft.util.BlockPos at = new net.minecraft.util.BlockPos(px - 10 + i % 20 + (i % 20 >= 10 ? 1 : 0), py + i / 200, pz + 3 + i / 20 % 10 * 2);
                mc.theWorld.setBlockState(at, kinds[i % 3], 0);
            }
            mc.thePlayer.rotationYaw = 0;
            mc.thePlayer.rotationPitch = 25;
            mc.gameSettings.hideGUI = true;
            mc.displayGuiScreen(new net.minecraft.client.gui.GuiScreen() {
                @Override
                public boolean doesGuiPauseGame() {
                    return true;
                }
            });
            tileBlur = Modules.menuBlur.enabled();
            Modules.menuBlur.setEnabled(false);
            corvid.feature.ModelBatch.tiles = false;
        } else if (tileTick == 30 || tileTick == 70) {
            screenshot(tileTick == 30 ? "corvid-tiles-parts.png" : "corvid-tiles-batched.png");
            fpsStart();
        } else if (tileTick == 60) {
            tileFps[0] = fpsEnd();
            corvid.feature.ModelBatch.tiles = true;
        } else if (tileTick == 100) {
            tileFps[1] = fpsEnd();
            java.io.File dir = new java.io.File(mc.mcDataDir, "screenshots");
            java.awt.image.BufferedImage a = javax.imageio.ImageIO.read(new java.io.File(dir, "corvid-tiles-parts.png"));
            java.awt.image.BufferedImage b = javax.imageio.ImageIO.read(new java.io.File(dir, "corvid-tiles-batched.png"));
            // The middle of the screen only: the HUD around it (fps, clock, glinting hotbar items) changes between the shots.
            int differ = 0, x0 = a.getWidth() / 4, x1 = a.getWidth() * 3 / 4, y0 = a.getHeight() / 5, y1 = a.getHeight() * 3 / 5;
            for (int y = y0; y < y1; y++) {
                for (int x = x0; x < x1; x++) {
                    int p = a.getRGB(x, y), q = b.getRGB(x, y), most = 0;
                    for (int shift = 0; shift < 24; shift += 8) {
                        most = Math.max(most, Math.abs((p >> shift & 255) - (q >> shift & 255)));
                    }
                    // One part in 255 is the rounding of a vertex moved on the CPU instead of by the GL matrix.
                    differ += most > 2 ? 1 : 0;
                }
            }
            for (int i = 0; i < 400; i++) {
                mc.theWorld.setBlockState(new net.minecraft.util.BlockPos(px - 10 + i % 20 + (i % 20 >= 10 ? 1 : 0), py + i / 200, pz + 3 + i / 20 % 10 * 2),
                        net.minecraft.init.Blocks.air.getDefaultState(), 0);
            }
            mc.displayGuiScreen(null);
            mc.gameSettings.hideGUI = false;
            Modules.menuBlur.setEnabled(tileBlur);
            int total = (x1 - x0) * (y1 - y0);
            result("tile-batch", Failures.count == 0 && differ == 0 && tileFps[1] > tileFps[0], String.format("400 chests, ender chests and skulls, paused,"
                    + " 0.5 s each: part by part %.0f fps, through the model batch %.0f fps; %d of %d pixels in the middle differ by more than 2 of 255", tileFps[0], tileFps[1], differ, total));
            this.step++;
        }
    }

    private int chestTick;
    private final StringBuilder chestOpened = new StringBuilder();

    /** Self-test 1632: right-click on a chest with a sword, a block, an ender pearl and an empty hand, each must open it. */
    private void chestOpenCheck() throws Exception {
        chestTick++;
        this.step--;
        net.minecraft.item.ItemStack[] held = {new net.minecraft.item.ItemStack(net.minecraft.init.Items.diamond_sword),
            new net.minecraft.item.ItemStack(net.minecraft.init.Blocks.wool, 64), new net.minecraft.item.ItemStack(net.minecraft.init.Items.ender_pearl, 16), null};
        int at = chestTick / 20, phase = chestTick % 20;
        if (chestTick == 1) {
            Config.load(new File(mc.mcDataDir, "config"));
            net.minecraft.server.MinecraftServer server = mc.getIntegratedServer();
            net.minecraft.entity.player.EntityPlayerMP sp = server.getConfigurationManager().getPlayerByUUID(mc.thePlayer.getUniqueID());
            net.minecraft.util.BlockPos pos = new net.minecraft.util.BlockPos(sp.posX, sp.posY, sp.posZ + 2);
            sp.worldObj.setBlockState(pos, net.minecraft.init.Blocks.chest.getDefaultState());
            sp.worldObj.setBlockState(pos.up(), net.minecraft.init.Blocks.air.getDefaultState());
            mc.thePlayer.rotationYaw = 0;
            mc.thePlayer.rotationPitch = 35;
            mc.displayGuiScreen(null);
        } else if (at < held.length && phase == 5) {
            mc.displayGuiScreen(null);
            mc.thePlayer.inventory.currentItem = 0;
            net.minecraft.entity.player.EntityPlayerMP sp = mc.getIntegratedServer().getConfigurationManager().getPlayerByUUID(mc.thePlayer.getUniqueID());
            sp.inventory.setInventorySlotContents(0, held[at] == null ? null : held[at].copy());
        } else if (at < held.length && phase == 12) {
            java.lang.reflect.Method click = net.minecraft.client.Minecraft.class.getDeclaredMethod(
                    net.minecraft.launchwrapper.Launch.blackboard.get("fml.deobfuscatedEnvironment") == Boolean.TRUE ? "rightClickMouse" : "func_147121_ag");
            click.setAccessible(true);
            System.out.println("[corvid] chest test: holding " + mc.thePlayer.getHeldItem() + ", looking at " + mc.objectMouseOver);
            click.invoke(mc);
        } else if (at < held.length && phase == 19) {
            boolean open = mc.currentScreen instanceof net.minecraft.client.gui.inventory.GuiChest;
            chestOpened.append(held[at] == null ? "empty hand" : held[at].getItem().getUnlocalizedName()).append(open ? " opens, " : " DOES NOT open, ");
        } else if (at == held.length) {
            mc.displayGuiScreen(null);
            result("chest-open", !chestOpened.toString().contains("NOT"), "right-click on a chest: " + chestOpened);
            this.step++;
        }
    }

    private int farTick, farView;
    private final double[] farFps = new double[2];

    /**
     * Self-test 1633: as on Bed Wars, render distance 16 and the server sending 5 chunks around; the section search with
     * columns of chunks not loaded searched and skipped, 1.5 s each, and the entity list made both ways.
     */
    private void farColumnsCheck() throws Exception {
        farTick++;
        this.step--;
        if (farTick == 1) {
            farView = mc.gameSettings.renderDistanceChunks;
            mc.gameSettings.renderDistanceChunks = 16;
            mc.renderGlobal.loadRenderers();
            mc.thePlayer.rotationYaw = 0;
            mc.thePlayer.rotationPitch = 0;
        } else if (farTick == 150) {
            // What a server with view distance 5 does past it: the chunks are unloaded on the client.
            for (int dx = -16; dx <= 16; dx++) {
                for (int dz = -16; dz <= 16; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) > 5) {
                        mc.theWorld.doPreChunk(mc.thePlayer.chunkCoordX + dx, mc.thePlayer.chunkCoordZ + dz, false);
                    }
                }
            }
            Events.spin = 6;
        } else if (farTick >= 240 && (farTick - 240) % 60 == 0) {
            // A whole turn each, so both ways look at the same things; the first turn only settles.
            int turn = (farTick - 240) / 60;
            if (turn > 0) {
                farFps[1 - turn % 2] += fpsEnd() / 3;
            }
            corvid.feature.ChunkSearch.skipUnloaded = turn % 2 == 1;
            if (turn < 6) {
                fpsStart();
                return;
            }
            corvid.feature.ChunkSearch.skipUnloaded = true;
            Events.spin = 0;
            long skipped = corvid.feature.ChunkSearch.unloadedColumns / Math.max(1, (long) (farFps[1] * 9));
            int unloaded = 0;
            for (int dx = -16; dx <= 16; dx++) {
                for (int dz = -16; dz <= 16; dz++) {
                    unloaded += mc.theWorld.getChunkFromChunkCoords(mc.thePlayer.chunkCoordX + dx, mc.thePlayer.chunkCoordZ + dz).isLoaded() ? 0 : 1;
                }
            }
            result("far-columns", Failures.count == 0 && skipped > 0 && farFps[1] > farFps[0], String.format("render distance 16, server"
                    + " sending 5 (%d of 1089 columns not loaded), camera turning: every column searched %.0f fps, columns not loaded skipped %.0f fps"
                    + " (%d skipped a frame)", unloaded, farFps[0], farFps[1], skipped));
            mc.gameSettings.renderDistanceChunks = farView;
            mc.renderGlobal.loadRenderers();
            this.step++;
        }
    }

    /**
     * Self-test 1634: chests in random rubble seen from random places; a chest counts as in sight when a ray reaches any
     * of 150 points on its faces. Culled while in sight, with the wider box alone and with the chest's own corners too.
     */
    private void chestCullCheck() throws Exception {
        java.lang.reflect.Method check = corvid.feature.Culling.class.getDeclaredMethod("check", Object.class, net.minecraft.entity.Entity.class,
                net.minecraft.world.World.class);
        java.lang.reflect.Method clear = corvid.feature.Culling.class.getDeclaredMethod("clear", net.minecraft.world.World.class,
                double.class, double.class, double.class, double.class, double.class, double.class);
        check.setAccessible(true);
        clear.setAccessible(true);
        java.util.Random rnd = new java.util.Random(11);
        int ox = (int) Math.floor(mc.thePlayer.posX), oy = 120, oz = (int) Math.floor(mc.thePlayer.posZ);
        net.minecraft.util.BlockPos chest = new net.minecraft.util.BlockPos(ox, oy, oz);
        net.minecraft.client.entity.EntityOtherPlayerMP viewer = new net.minecraft.client.entity.EntityOtherPlayerMP(mc.theWorld,
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "Viewer"));
        int[] wrong = new int[3], hiddenRight = new int[3];
        int[] grids = {0, 3, 4};
        int inSight = 0, cases = 0;
        for (int round = 0; round < 300; round++) {
            for (int dx = -3; dx <= 3; dx++) {
                for (int dy = -3; dy <= 3; dy++) {
                    for (int dz = -3; dz <= 3; dz++) {
                        boolean stone = (dx != 0 || dy != 0 || dz != 0) && rnd.nextInt(100) < 45;
                        mc.theWorld.setBlockState(chest.add(dx, dy, dz), stone ? net.minecraft.init.Blocks.stone.getDefaultState()
                                : net.minecraft.init.Blocks.air.getDefaultState(), 0);
                    }
                }
            }
            mc.theWorld.setBlockState(chest, net.minecraft.init.Blocks.chest.getDefaultState(), 0);
            net.minecraft.tileentity.TileEntity tile = mc.theWorld.getTileEntity(chest);
            for (int view = 0; view < 20; view++) {
                double a = rnd.nextDouble() * Math.PI * 2, b = (rnd.nextDouble() - 0.5) * Math.PI * 0.8, r = 6 + rnd.nextDouble() * 4;
                double vx = ox + 0.5 + Math.cos(a) * Math.cos(b) * r, vy = oy + 0.5 + Math.sin(b) * r, vz = oz + 0.5 + Math.sin(a) * Math.cos(b) * r;
                viewer.setPosition(vx, vy - viewer.getEyeHeight(), vz);
                boolean seen = false;
                for (int face = 0; face < 6 && !seen; face++) {
                    for (int i = 0; i < 25 && !seen; i++) {
                        double u = 0.02 + 0.96 * (i % 5) / 4, w = 0.02 + 0.96 * (i / 5) / 4, fixed = face % 2 == 0 ? 0.02 : 0.98;
                        double[] q = face < 2 ? new double[] {fixed, u, w} : face < 4 ? new double[] {u, fixed, w} : new double[] {u, w, fixed};
                        seen = (boolean) clear.invoke(null, mc.theWorld, vx, vy, vz, ox + q[0], oy + q[1], oz + q[2]);
                    }
                }
                cases++;
                inSight += seen ? 1 : 0;
                for (int mode = 0; mode < 3; mode++) {
                    corvid.feature.Culling.faceGrid = grids[mode];
                    boolean culled = (boolean) check.invoke(null, tile, viewer, mc.theWorld);
                    wrong[mode] += seen && culled ? 1 : 0;
                    hiddenRight[mode] += !seen && culled ? 1 : 0;
                }
            }
        }
        corvid.feature.Culling.faceGrid = 4;
        for (int dx = -3; dx <= 3; dx++) {
            for (int dy = -3; dy <= 3; dy++) {
                for (int dz = -3; dz <= 3; dz++) {
                    mc.theWorld.setBlockState(chest.add(dx, dy, dz), net.minecraft.init.Blocks.air.getDefaultState(), 0);
                }
            }
        }
        result("chest-culling", wrong[2] * 20 <= inSight && hiddenRight[2] > 0, String.format("%d chests in rubble seen from random"
                + " places, %d in sight: culled while in sight %d with the wider box alone, %d with 3x3 points on the faces turned"
                + " to the camera, %d with 4x4; culled while out of sight %d, %d and %d", cases, inSight, wrong[0], wrong[1], wrong[2],
                hiddenRight[0], hiddenRight[1], hiddenRight[2]));
    }

    private int holeTick;
    private float holeYaw;
    private boolean holeWas;
    private int holeKey;

    /**
     * Self-test 1635: Perspective turned half round, against F5 with the player itself turned that way: pixels apart
     * (the middle, where the player stands, left out) with the sections in view found again and left as they were.
     */
    private void perspectiveHolesCheck() throws Exception {
        holeTick++;
        this.step--;
        corvid.feature.Perspective p = Modules.perspective;
        if (holeTick == 1) {
            holeWas = p.enabled();
            p.setEnabled(true);
            // A bound key that is not held ends Perspective on the next tick.
            holeKey = corvid.Keys.perspective.getKeyCode();
            corvid.Keys.perspective.setKeyCode(0);
            holeYaw = mc.thePlayer.rotationYaw;
            mc.thePlayer.rotationPitch = mc.thePlayer.prevRotationPitch = 10;
            mc.gameSettings.hideGUI = true;
            mc.gameSettings.thirdPersonView = 1;
            mc.thePlayer.rotationYaw = mc.thePlayer.prevRotationYaw = holeYaw + 180;
        } else if (holeTick == 40) {
            screenshot("corvid-holes-f5.png");
            mc.thePlayer.rotationYaw = mc.thePlayer.prevRotationYaw = holeYaw;
        } else if (holeTick == 60 || holeTick == 120) {
            corvid.feature.Perspective.refreshTerrain = holeTick == 120;
            p.press(true);
        } else if (holeTick == 80 || holeTick == 140) {
            corvid.feature.Perspective.turn(mc.thePlayer, 1200, 0);
        } else if (holeTick == 100 || holeTick == 160) {
            screenshot(holeTick == 100 ? "corvid-holes-old.png" : "corvid-holes-new.png");
            p.press(false);
            mc.gameSettings.thirdPersonView = 1;
        } else if (holeTick == 170) {
            java.io.File dir = new java.io.File(mc.mcDataDir, "screenshots");
            java.awt.image.BufferedImage f5 = javax.imageio.ImageIO.read(new java.io.File(dir, "corvid-holes-f5.png"));
            int[] apart = new int[2];
            String[] names = {"corvid-holes-old.png", "corvid-holes-new.png"};
            int total = 0;
            for (int n = 0; n < 2; n++) {
                java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(new java.io.File(dir, names[n]));
                total = 0;
                for (int y = 0; y < f5.getHeight(); y++) {
                    for (int x = 0; x < f5.getWidth(); x++) {
                        if (Math.abs(x - f5.getWidth() / 2) < f5.getWidth() / 6 && Math.abs(y - f5.getHeight() / 2) < f5.getHeight() / 4) {
                            continue;
                        }
                        total++;
                        int a = f5.getRGB(x, y), b = img.getRGB(x, y), most = 0;
                        for (int shift = 0; shift < 24; shift += 8) {
                            most = Math.max(most, Math.abs((a >> shift & 255) - (b >> shift & 255)));
                        }
                        apart[n] += most > 24 ? 1 : 0;
                    }
                }
            }
            corvid.feature.Perspective.refreshTerrain = true;
            mc.gameSettings.thirdPersonView = 0;
            mc.gameSettings.hideGUI = false;
            p.setEnabled(holeWas);
            corvid.Keys.perspective.setKeyCode(holeKey);
            result("perspective-holes", apart[1] * 1000 < total, String.format("Perspective turned half round against F5"
                    + " facing that way, %d pixels outside the player: %d apart with the sections in view left as they were, %d found again",
                    total, apart[0], apart[1]));
            this.step++;
        }
    }

    private int roomTick;
    private final int[] roomSections = new int[3];

    /**
     * Self-test 1636: the player shut in a stone room. Sections in OptiFine's list in first person (walls stop the search),
     * in F5 with the search stopping at walls, and in F5 going on through them.
     */
    private void roomSectionsCheck() throws Exception {
        roomTick++;
        this.step--;
        net.minecraft.util.BlockPos feet = new net.minecraft.util.BlockPos(mc.thePlayer.posX, mc.thePlayer.posY, mc.thePlayer.posZ);
        int x0 = (feet.getX() >> 4 << 4) - 1, y0 = (feet.getY() >> 4 << 4) - 1, z0 = (feet.getZ() >> 4 << 4) - 1;
        java.lang.reflect.Field infos = net.minecraft.client.renderer.RenderGlobal.class.getDeclaredField(
                net.minecraft.launchwrapper.Launch.blackboard.get("fml.deobfuscatedEnvironment") == Boolean.TRUE ? "renderInfos" : "field_72755_R");
        infos.setAccessible(true);
        if (roomTick == 160 || roomTick == 210 || roomTick == 250 || roomTick == 290) {
            // A walk made afresh for each way, not one kept from before the walls were built.
            corvid.feature.ChunkSearch.changed();
            mc.renderGlobal.setDisplayListEntitiesDirty();
        }
        if (roomTick == 1) {
            // A wall of stone on every side of the eyes' section, just outside it: the search cannot leave it.
            net.minecraft.world.World w = mc.getIntegratedServer().worldServers[0];
            for (int a = 0; a < 18; a++) {
                for (int b = 0; b < 18; b++) {
                    for (net.minecraft.util.BlockPos at : new net.minecraft.util.BlockPos[] {new net.minecraft.util.BlockPos(x0, y0 + a, z0 + b),
                        new net.minecraft.util.BlockPos(x0 + 17, y0 + a, z0 + b), new net.minecraft.util.BlockPos(x0 + a, y0 + 17, z0 + b),
                        new net.minecraft.util.BlockPos(x0 + a, y0, z0 + b), new net.minecraft.util.BlockPos(x0 + a, y0 + b, z0),
                        new net.minecraft.util.BlockPos(x0 + a, y0 + b, z0 + 17)}) {
                        if (at.getY() >= 0) {
                            w.setBlockState(at, net.minecraft.init.Blocks.stone.getDefaultState());
                        }
                    }
                }
            }
            mc.gameSettings.thirdPersonView = 0;
        } else if (roomTick == 200) {
            roomSections[0] = ((java.util.List<?>) infos.get(mc.renderGlobal)).size();
            Events.thirdPersonThroughWalls = false;
            mc.gameSettings.thirdPersonView = 1;
        } else if (roomTick == 240) {
            roomSections[1] = ((java.util.List<?>) infos.get(mc.renderGlobal)).size();
            Events.thirdPersonThroughWalls = true;
        } else if (roomTick == 280) {
            roomSections[2] = ((java.util.List<?>) infos.get(mc.renderGlobal)).size();
            mc.gameSettings.thirdPersonView = 0;
        } else if (roomTick == 320) {
            int back = ((java.util.List<?>) infos.get(mc.renderGlobal)).size();
            net.minecraft.world.World w = mc.getIntegratedServer().worldServers[0];
            for (int x = x0; x <= x0 + 17; x++) {
                for (int y = Math.max(0, y0); y <= y0 + 17; y++) {
                    for (int z = z0; z <= z0 + 17; z++) {
                        if (x == x0 || x == x0 + 17 || y == y0 || y == y0 + 17 || z == z0 || z == z0 + 17) {
                            w.setBlockState(new net.minecraft.util.BlockPos(x, y, z), w.getBlockState(new net.minecraft.util.BlockPos(x, y, z + 64)));
                        }
                    }
                }
            }
            result("third-person-room", roomSections[2] > roomSections[1] * 2 && back * 2 < roomSections[2], String.format("player shut in a stone"
                    + " room, sections in the list: first person %d, F5 stopping at walls %d, F5 through walls %d, first person again %d",
                    roomSections[0], roomSections[1], roomSections[2], back));
            this.step++;
        }
    }

    private int airSwingTick;
    private final int[] airSwingTicks = new int[2];

    /** Self-test 1637: blocking with a sword, the attack key held, Always Swing on: ticks the arm swings looking at the sky, then at the ground. */
    private void airBlockHitCheck() {
        airSwingTick++;
        this.step--;
        Setting always = null;
        for (Setting s : Modules.oldAnimations.settings) {
            if (s.id.equals("alwaysswing")) {
                always = s;
            }
        }
        int round = airSwingTick <= 60 ? 0 : 1;
        int t = airSwingTick - round * 60;
        if (t == 1) {
            Modules.oldAnimations.setEnabled(true);
            always.set(1);
            mc.thePlayer.rotationPitch = round == 0 ? -90 : 90;
            net.minecraft.item.ItemStack sword = new net.minecraft.item.ItemStack(net.minecraft.init.Items.diamond_sword);
            mc.thePlayer.inventory.setInventorySlotContents(mc.thePlayer.inventory.currentItem, sword);
            net.minecraft.client.settings.KeyBinding.setKeyBindState(mc.gameSettings.keyBindUseItem.getKeyCode(), true);
            net.minecraft.client.settings.KeyBinding.setKeyBindState(mc.gameSettings.keyBindAttack.getKeyCode(), true);
            mc.thePlayer.setItemInUse(sword, 72000);
        } else if (t > 10 && t <= 50 && mc.thePlayer.isUsingItem() && mc.thePlayer.isSwingInProgress) {
            airSwingTicks[round]++;
        } else if (t == 55) {
            net.minecraft.client.settings.KeyBinding.setKeyBindState(mc.gameSettings.keyBindAttack.getKeyCode(), false);
            net.minecraft.client.settings.KeyBinding.setKeyBindState(mc.gameSettings.keyBindUseItem.getKeyCode(), false);
            mc.thePlayer.stopUsingItem();
            if (round == 1) {
                always.set(1);
                mc.thePlayer.rotationPitch = 0;
                result("air-block-hit", airSwingTicks[0] == 0 && airSwingTicks[1] >= 36, "blocking with a sword, attack held, Always Swing on,"
                        + " ticks of 40 the arm swings: at the sky " + airSwingTicks[0] + ", at the ground " + airSwingTicks[1]);
                this.step++;
            }
        }
    }

    private int posTick, posCountBefore;

    /**
     * Self-test 1638: a player spawn packet with no metadata, read from bytes as from a server, spawns the player without an error; then
     * the server moves the player 3 blocks up and the position set is logged.
     */
    private void spawnAndLagbackCheck() throws Exception {
        posTick++;
        this.step--;
        if (posTick == 1) {
            io.netty.buffer.ByteBuf raw = io.netty.buffer.Unpooled.buffer();
            net.minecraft.network.PacketBuffer buf = new net.minecraft.network.PacketBuffer(raw);
            java.util.UUID id = mc.thePlayer.getUniqueID();
            buf.writeVarIntToBuffer(-9100);
            buf.writeLong(id.getMostSignificantBits());
            buf.writeLong(id.getLeastSignificantBits());
            buf.writeInt((int) (mc.thePlayer.posX * 32) + 64);
            buf.writeInt((int) (mc.thePlayer.posY * 32));
            buf.writeInt((int) (mc.thePlayer.posZ * 32));
            buf.writeByte(0);
            buf.writeByte(0);
            buf.writeShort(0);
            buf.writeByte(127);
            net.minecraft.network.play.server.S0CPacketSpawnPlayer packet = new net.minecraft.network.play.server.S0CPacketSpawnPlayer();
            packet.readPacketData(buf);
            String error = "none";
            try {
                packet.processPacket(mc.getNetHandler());
            } catch (RuntimeException e) {
                error = e.toString();
            }
            net.minecraft.entity.Entity spawned = mc.theWorld.getEntityByID(-9100);
            if (spawned != null) {
                mc.theWorld.removeEntityFromWorld(-9100);
            }
            result("spawn-no-metadata", spawned != null && "none".equals(error), "player spawn packet with no metadata: spawned "
                    + (spawned != null) + ", error " + error);
            posCountBefore = corvid.feature.Lagback.count;
            final java.util.UUID own = id;
            mc.getIntegratedServer().addScheduledTask(() -> {
                net.minecraft.entity.player.EntityPlayerMP p = mc.getIntegratedServer().getConfigurationManager().getPlayerByUUID(own);
                p.playerNetServerHandler.setPlayerLocation(p.posX, p.posY + 3, p.posZ, p.rotationYaw, p.rotationPitch);
            });
        } else if (posTick == 40) {
            String last = String.valueOf(corvid.feature.Lagback.last);
            result("lagback-log", corvid.feature.Lagback.count == posCountBefore + 1 && last.startsWith("moved 3.00 blocks"),
                    "server moved the player 3 blocks up: position sets logged " + (corvid.feature.Lagback.count - posCountBefore) + ", \"" + last + "\"");
            this.step++;
        }
    }

    /** Self-test 1639: sidebar score lines and HD font character lookups answer as the regular expression and indexOf did, and how long each takes. */
    private void sidebarTextCheck() {
        String[] lines = {"\u00a7c12", "\u00a7c-3", "\u00a7c", "\u00a7c-", "\u00a7cR \u00a7fRed: \u00a7a\u2714", "\u00a7c1a", "\u00a7a12", "12",
            "\u00a7c\u0663", "\u00a7c007", "\u00a7c--1", "", "\u00a7", "\u00a7cDiamond II in \u00a7a05:42"};
        int wrong = 0;
        for (String line : lines) {
            if (corvid.feature.Scoreboard.number(line) != line.matches("\u00a7c-?\\d+")) {
                wrong++;
            }
        }
        java.util.Random r = new java.util.Random(189);
        for (int n = 0; n < 200000; n++) {
            StringBuilder b = new StringBuilder();
            int len = r.nextInt(6);
            for (int i = 0; i < len; i++) {
                b.append("\u00a7c-0123456789a\u0663 ".charAt(r.nextInt(16)));
            }
            String line = b.toString();
            if (corvid.feature.Scoreboard.number(line) != line.matches("\u00a7c-?\\d+")) {
                wrong++;
            }
        }
        long[] nanos = new long[2];
        int sink = 0;
        for (int round = 0; round < 6; round++) {
            long t = System.nanoTime();
            for (int i = 0; i < 20000; i++) {
                sink += lines[i % lines.length].matches("\u00a7c-?\\d+") ? 1 : 0;
            }
            nanos[0] += System.nanoTime() - t;
            t = System.nanoTime();
            for (int i = 0; i < 20000; i++) {
                sink += corvid.feature.Scoreboard.number(lines[i % lines.length]) ? 1 : 0;
            }
            nanos[1] += System.nanoTime() - t;
        }
        int fontWrong = corvid.feature.HdFont.indexMismatches();
        result("sidebar-text", wrong == 0 && fontWrong == 0 && nanos[1] < nanos[0], String.format("score lines answering otherwise than the"
                + " regular expression: %d of 200014; a line checked by the expression %.0f ns, by hand %.0f ns; HD font characters indexed"
                + " otherwise than indexOf: %d of 65536 (%d)", wrong, nanos[0] / 120000.0, nanos[1] / 120000.0, fontWrong, sink & 1));
    }

    private int bossTick, bossBuiltBefore;
    private long bossFramesBefore;
    private net.minecraft.entity.boss.EntityWither bossServer;
    private boolean bossFirstRight;

    /** Self-test 1640: a named wither in view: the boss bar's name, how often it is built, and a renamed boss shown within a tick or two. */
    private void bossNameCheck() {
        bossTick++;
        this.step--;
        if (bossTick == 1) {
            net.minecraft.world.WorldServer ws = mc.getIntegratedServer().worldServerForDimension(mc.thePlayer.dimension);
            bossServer = new net.minecraft.entity.boss.EntityWither(ws);
            bossServer.setLocationAndAngles(mc.thePlayer.posX, mc.thePlayer.posY + 1, mc.thePlayer.posZ + 8, 180, 0);
            bossServer.setNoAI(true);
            bossServer.setCustomNameTag("\u00a7aBed Wars \u00a7f05:42");
            ws.spawnEntityInWorld(bossServer);
            mc.thePlayer.rotationYaw = 0;
            mc.thePlayer.rotationPitch = 0;
            mc.gameSettings.thirdPersonView = 0;
        } else if (bossTick == 40) {
            net.minecraft.entity.Entity seen = mc.theWorld.getEntityByID(bossServer.getEntityId());
            bossFirstRight = seen != null && seen.getDisplayName().getFormattedText().equals(net.minecraft.entity.boss.BossStatus.bossName);
            bossBuiltBefore = corvid.feature.BossName.built;
            bossFramesBefore = corvid.Events.renderFrames;
        } else if (bossTick == 80) {
            final net.minecraft.entity.boss.EntityWither w = bossServer;
            mc.getIntegratedServer().addScheduledTask(() -> w.setCustomNameTag("\u00a7cBed Wars \u00a7f05:41"));
        } else if (bossTick == 84) {
            int built = corvid.feature.BossName.built - bossBuiltBefore;
            long frames = corvid.Events.renderFrames - bossFramesBefore;
            String shown = String.valueOf(net.minecraft.entity.boss.BossStatus.bossName);
            final net.minecraft.entity.boss.EntityWither w = bossServer;
            mc.getIntegratedServer().addScheduledTask(w::setDead);
            boolean renamed = shown.contains("\u00a7c") && shown.contains("05:41");
            result("boss-name", bossFirstRight && renamed && built > 0 && built <= 50 && frames > built * 5, String.format("named wither in view:"
                    + " bar name right %b, renamed shown %b (\"%s\"); names built %d over %d frames", bossFirstRight, renamed, shown, built, frames));
            this.step++;
        }
    }

    private int entityListTick;
    private final java.util.List<Integer> entityListIds = new java.util.ArrayList<Integer>();

    /**
     * Self-test 1641: 80 armour stands around, the camera turning for 4 s, OptiFine's entity list made both ways each
     * time (from the kept sections, from the world's entities): lists that differ and the time of each.
     */
    private void entityListCheck() {
        entityListTick++;
        this.step--;
        if (entityListTick == 1) {
            java.util.Random r = new java.util.Random(189);
            for (int i = 0; i < 80; i++) {
                net.minecraft.entity.item.EntityArmorStand stand = new net.minecraft.entity.item.EntityArmorStand(mc.theWorld);
                stand.setPosition(mc.thePlayer.posX + r.nextInt(121) - 60, mc.thePlayer.posY + r.nextInt(30) - 4, mc.thePlayer.posZ + r.nextInt(121) - 60);
                mc.theWorld.addEntityToWorld(-8400 - i, stand);
                entityListIds.add(-8400 - i);
            }
            Events.spin = 3;
            corvid.feature.ChunkSearch.verifyPasses = 0;
            corvid.feature.ChunkSearch.verifyMismatches = 0;
            java.util.Arrays.fill(corvid.feature.ChunkSearch.verifyNanos, 0);
            corvid.feature.ChunkSearch.verify = true;
        } else if (entityListTick == 30) {
            // A stand moved into another section mid-test, then one removed: the lists must still agree.
            net.minecraft.entity.Entity e = mc.theWorld.getEntityByID(entityListIds.get(0));
            if (e != null) {
                e.setPosition(e.posX + 20, e.posY, e.posZ);
            }
            mc.theWorld.removeEntityFromWorld(entityListIds.remove(1));
        } else if (entityListTick == 80) {
            corvid.feature.ChunkSearch.verify = false;
            Events.spin = 0;
            for (int id : entityListIds) {
                mc.theWorld.removeEntityFromWorld(id);
            }
            entityListIds.clear();
            long passes = corvid.feature.ChunkSearch.verifyPasses, wrong = corvid.feature.ChunkSearch.verifyMismatches;
            long[] n = corvid.feature.ChunkSearch.verifyNanos;
            result("entity-list", passes > 500 && wrong == 0, String.format("80 armour stands, camera turning 4 s: %d"
                    + " entity lists made both ways, %d differing; from the kept sections %.1f us, from the world's entities %.1f us; %d sections in the last",
                    passes, wrong, n[0] / 1e3 / Math.max(1, passes), n[1] / 1e3 / Math.max(1, passes), corvid.feature.ChunkSearch.entitySections));
            this.step++;
        }
    }

    private int plainTick;
    private double plainWas;
    private long plainRays, plainFrames;
    private final double[] plainRate = new double[2];
    private boolean plainHidden, plainChestHidden;
    private net.minecraft.entity.passive.EntityVillager plainMob;

    /**
     * Self-test 1642: an unnamed villager and a chest behind a wall: left out, rays a frame with the answer kept 30 ms
     * and kept until the next tick, and both drawn again within two ticks of the wall going.
     */
    private void plainCullCheck() {
        plainTick++;
        this.step--;
        net.minecraft.world.WorldServer ws = mc.getIntegratedServer().worldServerForDimension(mc.thePlayer.dimension);
        int px = net.minecraft.util.MathHelper.floor_double(mc.thePlayer.posX), py = net.minecraft.util.MathHelper.floor_double(mc.thePlayer.posY),
                pz = net.minecraft.util.MathHelper.floor_double(mc.thePlayer.posZ);
        net.minecraft.util.BlockPos chest = new net.minecraft.util.BlockPos(px + 2, py, pz + 6);
        if (plainTick == 1) {
            plainWas = Modules.visuals.culling.get();
            Modules.visuals.culling.set(1);
            mc.gameSettings.thirdPersonView = 0;
            for (int x = -6; x <= 6; x++) {
                for (int y = -1; y <= 4; y++) {
                    ws.setBlockState(new net.minecraft.util.BlockPos(px + x, py + y, pz + 3), net.minecraft.init.Blocks.stone.getDefaultState());
                }
            }
            ws.setBlockState(chest, net.minecraft.init.Blocks.chest.getDefaultState());
            plainMob = new net.minecraft.entity.passive.EntityVillager(ws);
            plainMob.setLocationAndAngles(px - 1.5, py, pz + 6.5, 180, 0);
            plainMob.setNoAI(true);
            ws.spawnEntityInWorld(plainMob);
        }
        mc.thePlayer.rotationYaw = 0;
        mc.thePlayer.rotationPitch = 10;
        net.minecraft.entity.Entity mob = mc.theWorld.getEntityByID(plainMob.getEntityId());
        net.minecraft.tileentity.TileEntity tile = mc.theWorld.getTileEntity(chest);
        if (plainTick == 60 || plainTick == 120) {
            int mode = plainTick / 60 - 1;
            if (mode == 1) {
                plainRate[0] = (corvid.feature.Culling.rays - plainRays) / (double) Math.max(1, corvid.Events.renderFrames - plainFrames);
            }
            corvid.feature.Culling.perTick = mode == 1;
            plainRays = corvid.feature.Culling.rays;
            plainFrames = corvid.Events.renderFrames;
        }
        if (plainTick == 175) {
            plainRate[1] = (corvid.feature.Culling.rays - plainRays) / (double) Math.max(1, corvid.Events.renderFrames - plainFrames);
            plainHidden = mob != null && corvid.feature.Culling.hidden(mob);
            plainChestHidden = tile != null && corvid.feature.Culling.hidden(tile);
            for (int x = -6; x <= 6; x++) {
                for (int y = -1; y <= 4; y++) {
                    ws.setBlockToAir(new net.minecraft.util.BlockPos(px + x, py + y, pz + 3));
                }
            }
        }
        if (plainTick == 180) {
            boolean shown = mob != null && !corvid.feature.Culling.hidden(mob), chestShown = tile != null && !corvid.feature.Culling.hidden(tile);
            ws.setBlockToAir(chest);
            plainMob.setDead();
            Modules.visuals.culling.set(plainWas);
            corvid.feature.Culling.perTick = true;
            result("cull-plain", plainHidden && plainChestHidden && shown && chestShown && plainRate[1] < plainRate[0], String.format(
                    "villager and chest behind a wall left out: %b, %b; drawn again after the wall went: %b, %b; rays a frame: answer kept"
                    + " 30 ms %.2f, kept until the next tick %.2f", plainHidden, plainChestHidden, shown, chestShown, plainRate[0], plainRate[1]));
            this.step++;
        }
    }

    private int toastTick;
    private long toastDraws, toastFrames;
    private final long[] toastRate = new long[4];

    /**
     * Self-test 1643: a toast on screen: drawn into the HUD's picture (as often as the HUD) in game, and on every frame
     * over an open screen.
     */
    private void toastTextCheck() {
        toastTick++;
        this.step--;
        if (toastTick == 1) {
            mc.displayGuiScreen(null);
            corvid.Toasts.show("Recording 20 seconds", "keep playing", 8000);
        } else if (toastTick == 20 || toastTick == 60) {
            toastDraws = corvid.Toasts.draws;
            toastFrames = corvid.Events.renderFrames;
        } else if (toastTick == 40 || toastTick == 80) {
            if (toastTick == 40) {
                screenshot("toast-hud");
            }
            int i = toastTick == 40 ? 0 : 2;
            toastRate[i] = corvid.Toasts.draws - toastDraws;
            toastRate[i + 1] = corvid.Events.renderFrames - toastFrames;
            if (toastTick == 40) {
                mc.displayGuiScreen(new net.minecraft.client.gui.GuiChat());
            } else {
                mc.displayGuiScreen(null);
                result("toast-hud", toastRate[0] < toastRate[1] / 3 && toastRate[0] > 20 && toastRate[2] >= toastRate[3] - 2, String.format(
                        "toast in game: drawn %d times in %d frames (with the HUD's picture); over the chat screen %d in %d", toastRate[0],
                        toastRate[1], toastRate[2], toastRate[3]));
                this.step++;
            }
        }
    }

    private int loadedTick;
    private final long[] loadedNanos = new long[2], loadedFills = new long[2], loadedKept = new long[2];
    private long loadedNanosBefore, loadedFillsBefore;

    /** Self-test 1644: the camera turning, the section search filling with columns' loaded state read every frame and once a tick. */
    private void loadedColumnsCheck() {
        loadedTick++;
        this.step--;
        if (loadedTick == 1) {
            mc.displayGuiScreen(null);
            Events.spin = 3;
            corvid.feature.ChunkSearch.check = true;
        }
        if (loadedTick >= 20 && loadedTick <= 220 && loadedTick % 20 == 0) {
            int way = corvid.feature.ChunkSearch.loadedPerTick ? 1 : 0;
            long nanos = corvid.feature.ChunkSearch.fillNanos[0] + corvid.feature.ChunkSearch.fillNanos[1],
                    fills = corvid.feature.ChunkSearch.fills[0] + corvid.feature.ChunkSearch.fills[1];
            if (loadedTick > 20) {
                loadedNanos[way] += nanos - loadedNanosBefore;
                loadedFills[way] += fills - loadedFillsBefore;
                loadedKept[way] += corvid.feature.ChunkSearch.missing;
                corvid.feature.ChunkSearch.missing = 0;
            }
            loadedNanosBefore = nanos;
            loadedFillsBefore = fills;
            corvid.feature.ChunkSearch.loadedPerTick = (loadedTick / 20) % 2 == 0;
        }
        if (loadedTick == 221) {
            Events.spin = 0;
            corvid.feature.ChunkSearch.check = false;
            corvid.feature.ChunkSearch.loadedPerTick = true;
            double old = loadedNanos[0] / 1e3 / Math.max(1, loadedFills[0]), now = loadedNanos[1] / 1e3 / Math.max(1, loadedFills[1]);
            result("loaded-columns", now < old && loadedFills[0] > 100 && loadedFills[1] > 100 && loadedKept[1] <= loadedKept[0], String.format("camera turning 10 s: a section"
                    + " search fill %.1f us reading columns' chunks every frame, %.1f us once a tick (%d / %d fills); sections OptiFine's own"
                    + " search would draw that were missing %d / %d", old, now, loadedFills[0], loadedFills[1], loadedKept[0], loadedKept[1]));
            this.step++;
        }
    }

    private void perfSteps(int step) throws Exception {
        if (step == 1644) {
            loadedColumnsCheck();
        }
        if (step == 1643) {
            toastTextCheck();
        }
        if (step == 1642) {
            plainCullCheck();
        }
        if (step == 1641) {
            entityListCheck();
        }
        if (step == 1640) {
            bossNameCheck();
        }
        if (step == 1639) {
            sidebarTextCheck();
        }
        if (step == 1638) {
            spawnAndLagbackCheck();
        }
        if (step == 1637) {
            airBlockHitCheck();
        }
        if (step == 1636) {
            roomSectionsCheck();
        }
        if (step == 1635) {
            perspectiveHolesCheck();
        }
        if (step == 1634) {
            chestCullCheck();
        }
        if (step == 1633) {
            farColumnsCheck();
        }
        if (step == 1632) {
            chestOpenCheck();
        }
        if (step == 1631) {
            tileBatchCheck();
        }
        if (step == 1630) {
            regionCheck();
        }
        if (step == 1629) {
            fontTagCheck();
        }
        if (step == 1628) {
            swingCheck();
        }
        if (step == 1627) {
            ownSkinCheck();
        }
        if (step == 1626) {
            videoCheck();
        }
        if (step == 1625) {
            hookCheck();
        }
        if (step == 1624) {
            arrowCheck();
        }
        if (step == 1623) {
            crosshairProbe();
        }
        if (step == 1622) {
            lobby();
        }
        if (step == 1621) {
            particleStorm();
        }
        if (step == 1620) {
            ctmCost();
        }
        if (step == 1619) {
            gpuTick++;
            this.step--;
            if (gpuTick == 1 && Boolean.getBoolean("corvid.selftest.gpuNoFbo")) {
                mc.gameSettings.fboEnable = false;
                mc.getFramebuffer().createBindFramebuffer(mc.displayWidth, mc.displayHeight);
            }
            if (gpuTick == 40) {
                java.nio.IntBuffer ids = org.lwjgl.BufferUtils.createIntBuffer(GPU_FRAMES * 4);
                org.lwjgl.opengl.GL15.glGenQueries(ids);
                int[] q = new int[GPU_FRAMES * 4];
                ids.get(q);
                gpuFrame = 0;
                gpuNext = 0;
                gpuQueries = q;
            }
            if (gpuQueries != null && gpuFrame >= GPU_FRAMES) {
                int[] q = gpuQueries;
                gpuQueries = null;
                long[][] parts = new long[4][GPU_FRAMES - 1];
                for (int f = 0; f < GPU_FRAMES - 1; f++) {
                    long[] t = new long[5];
                    for (int p = 0; p < 4; p++) {
                        t[p] = org.lwjgl.opengl.GL33.glGetQueryObjectui64(q[f * 4 + p], org.lwjgl.opengl.GL15.GL_QUERY_RESULT);
                    }
                    t[4] = org.lwjgl.opengl.GL33.glGetQueryObjectui64(q[(f + 1) * 4], org.lwjgl.opengl.GL15.GL_QUERY_RESULT);
                    for (int p = 0; p < 4; p++) {
                        parts[p][f] = t[p + 1] - t[p];
                    }
                }
                java.nio.IntBuffer ids = org.lwjgl.BufferUtils.createIntBuffer(q.length);
                ids.put(q).flip();
                org.lwjgl.opengl.GL15.glDeleteQueries(ids);
                String[] names = {"world", "hand", "hud+gui", "swap+between"};
                StringBuilder out = new StringBuilder();
                long total = 0;
                for (int p = 0; p < 4; p++) {
                    long[] s = parts[p].clone();
                    java.util.Arrays.sort(s);
                    total += s[s.length / 2];
                    out.append(String.format(" %s %.3f ms;", names[p], s[s.length / 2] / 1e6));
                }
                result("gpu-split", true, "median GPU time per frame part:" + out + String.format(" sum %.3f ms, fps %d", total / 1e6, Minecraft.getDebugFPS()));
                this.step++;
            }
        }
        if (step == 1617) {
            wallTick++;
            this.step--;
            net.minecraft.world.WorldServer ws = mc.getIntegratedServer().worldServerForDimension(mc.thePlayer.dimension);
            int px = net.minecraft.util.MathHelper.floor_double(mc.thePlayer.posX), py = net.minecraft.util.MathHelper.floor_double(mc.thePlayer.posY),
                    pz = net.minecraft.util.MathHelper.floor_double(mc.thePlayer.posZ);
            if (wallTick == 1) {
                mc.gameSettings.limitFramerate = 260;
                mc.gameSettings.enableVsync = false;
                org.lwjgl.opengl.Display.setVSyncEnabled(false);
                mc.displayGuiScreen(null);
                mc.gameSettings.thirdPersonView = 0;
                wallOrigin = new int[] {px, py, pz};
                cullWas = Modules.visuals.culling.get();
                Modules.visuals.culling.set(1);
                for (int x = -10; x <= 10; x++) {
                    for (int y = -1; y <= 5; y++) {
                        ws.setBlockState(new net.minecraft.util.BlockPos(px + x, py + y, pz + 3), net.minecraft.init.Blocks.stone.getDefaultState());
                    }
                }
                for (int i = 0; i < 40; i++) {
                    net.minecraft.entity.passive.EntityVillager z = new net.minecraft.entity.passive.EntityVillager(ws);
                    z.setLocationAndAngles(px + 0.5 + (i % 10) - 5, py, pz + 6.5 + i / 10, 180, 0);
                    z.setNoAI(true);
                    z.setAlwaysRenderNameTag(true);
                    z.setCustomNameTag("Behind" + i);
                    ws.spawnEntityInWorld(z);
                    crowd.add(z);
                }
            }
            mc.thePlayer.rotationYaw = 0;
            mc.thePlayer.rotationPitch = 0;
            net.minecraft.entity.Entity seen = crowd.isEmpty() ? null : mc.theWorld.getEntityByID(crowd.get(15).getEntityId());
            if (wallTick == 80) {
                wallHidden = seen != null && corvid.feature.Visuals.nameOnly(seen);
                wallWhole = seen != null && corvid.feature.Culling.hidden(seen);
            }
            if (wallTick > 80 && wallTick <= 441 && (wallTick - 81) % 30 == 0) {
                int phase = (wallTick - 81) / 30;
                if (phase > 0) {
                    double fps = fpsEnd();
                    int was = (phase - 1) % 3;
                    wallFps[was] += fps / 4;
                    if (was < 2) {
                        wallRayNs[was] = (corvid.feature.Culling.rays - wallRays) / Math.max(1.0, fps * 1.5);
                    }
                }
                Modules.visuals.culling.set(phase % 3 == 2 ? 0 : 1);
                corvid.feature.Culling.perTick = phase % 3 != 0;
                wallRays = corvid.feature.Culling.rays;
                fpsStart();
            }
            if (wallTick == 482) {
                corvid.feature.Culling.perTick = true;
                Modules.visuals.culling.set(1);
                for (int x = -10; x <= 10; x++) {
                    for (int y = -1; y <= 5; y++) {
                        ws.setBlockToAir(new net.minecraft.util.BlockPos(wallOrigin[0] + x, wallOrigin[1] + y, wallOrigin[2] + 3));
                    }
                }
            }
            if (wallTick == 540) {
                boolean shown = seen != null && !corvid.feature.Visuals.nameOnly(seen);
                for (net.minecraft.entity.Entity e : crowd) {
                    e.setDead();
                }
                crowd.clear();
                Modules.visuals.culling.set(cullWas);
                result("cull-players", wallHidden && !wallWhole && shown, String.format("named villager behind a wall drawn as its name only: %s (left out whole: %s),"
                        + " drawn again once the wall is gone: %s; 40 named villagers behind the wall: culling on, checked every frame %.0f fps,"
                        + " checked once a tick %.0f fps, off %.0f; rays a frame: every frame %.0f, once a tick %.0f",
                        wallHidden, wallWhole, shown, wallFps[0], wallFps[1], wallFps[2], wallRayNs[0], wallRayNs[1]));
                this.step++;
            }
        }
        if (step == 1616) {
            crowdTick++;
            this.step--;
            net.minecraft.world.WorldServer ws = mc.getIntegratedServer().worldServerForDimension(mc.thePlayer.dimension);
            if (crowdTick == 1) {
                if (System.getProperty("corvid.selftest.profile") != null) {
                    Config.loadProfile(System.getProperty("corvid.selftest.profile"));
                }
                // A profile like a fight's: -Dcorvid.selftest.fpsCap=260 off (0 = unlimited) and the camera turning.
                mc.gameSettings.limitFramerate = Integer.getInteger("corvid.selftest.fpsCap", 260);
                Events.spin = Boolean.getBoolean("corvid.selftest.spin") ? 3 : 0;
                mc.gameSettings.enableVsync = false;
                org.lwjgl.opengl.Display.setVSyncEnabled(false);
                mc.displayGuiScreen(null);
                mc.thePlayer.rotationPitch = 10;
                for (int i = 0; i < 40; i++) {
                    net.minecraft.entity.monster.EntityZombie z = new net.minecraft.entity.monster.EntityZombie(ws);
                    double angle = i * Math.PI / 20, r = 4 + (i % 3) * 2;
                    z.setLocationAndAngles(mc.thePlayer.posX + Math.cos(angle) * r, mc.thePlayer.posY, mc.thePlayer.posZ + Math.sin(angle) * r, 0, 0);
                    z.setCurrentItemOrArmor(0, new net.minecraft.item.ItemStack(net.minecraft.init.Items.diamond_sword));
                    z.setCurrentItemOrArmor(1, new net.minecraft.item.ItemStack(net.minecraft.init.Items.diamond_boots));
                    z.setCurrentItemOrArmor(2, new net.minecraft.item.ItemStack(net.minecraft.init.Items.diamond_leggings));
                    z.setCurrentItemOrArmor(3, new net.minecraft.item.ItemStack(net.minecraft.init.Items.diamond_chestplate));
                    z.setCurrentItemOrArmor(4, new net.minecraft.item.ItemStack(net.minecraft.init.Items.diamond_helmet));
                    for (int slot = 1; slot < 5; slot++) {
                        z.getEquipmentInSlot(slot).addEnchantment(net.minecraft.enchantment.Enchantment.protection, 1);
                    }
                    z.setNoAI(true);
                    z.setAlwaysRenderNameTag(true);
                    z.setCustomNameTag("Player" + i);
                    ws.spawnEntityInWorld(z);
                    crowd.add(z);
                }
            }
            if (crowdTick > 100 && crowdTick <= 501 && (crowdTick - 101) % 100 == 0) {
                int phase = (crowdTick - 101) / 100;
                if (phase > 0) {
                    crowdFps[phase - 1] = fpsEnd();
                }
                if (phase == 1) {
                    profileEnd(profile, "corvid-crowd.jfr");
                }
                corvid.feature.ModelBatch.together = phase % 2 == 0;
                fpsStart();
                if (phase == 0) {
                    profile = profileStart();
                }
            }
            if (crowdTick == 501) {
                Events.spin = 0;
                corvid.feature.ModelBatch.together = true;
                String glints = glintCheck();
                double fps = (crowdFps[0] + crowdFps[2]) / 2;
                for (net.minecraft.entity.Entity e : crowd) {
                    e.setDead();
                }
                crowd.clear();
                net.minecraft.item.ItemStack chest = new net.minecraft.item.ItemStack(net.minecraft.init.Items.diamond_chestplate);
                net.minecraft.item.ItemStack legs = new net.minecraft.item.ItemStack(net.minecraft.init.Items.leather_leggings);
                Object c1 = corvid.feature.ArmorTextures.cached(chest, 1, null), c2 = corvid.feature.ArmorTextures.cached(legs, 2, "overlay");
                boolean ok = c1 != null && c1.toString().equals("minecraft:textures/models/armor/diamond_layer_1.png") && c2 == null && glints.startsWith("same");
                result("crowd-fps", ok, String.format("40 armored, named mobs around the player: %.0f fps (all pieces' glints at once %.0f / %.0f, one by one %.0f / %.0f; %s); diamond chest texture kept: %s, unseen leather overlay: %s", fps, crowdFps[0], crowdFps[2], crowdFps[1], crowdFps[3], glints, c1, c2));
                this.step++;
            }
        }
        if (step == 1615) {
            fsTick++;
            this.step--;
            if (fsTick == 1) {
                mc.gameSettings.limitFramerate = 260;
                mc.gameSettings.enableVsync = false;
                org.lwjgl.opengl.Display.setVSyncEnabled(false);
            }
            int phase = (fsTick - 1) / 160, at = (fsTick - 1) % 160;
            if (at == 0 && phase > 0) {
                fsFps[phase - 1] = fpsEnd();
            }
            try {
                if (phase >= 4) {
                    org.lwjgl.opengl.Display.setFullscreen(false);
                    org.lwjgl.opengl.Display.setFullscreen(true);
                    result("fullscreen-fps", true, String.format("borderless %.0f, exclusive %.0f, borderless %.0f, exclusive %.0f fps (fullscreen at start: %s)",
                            fsFps[0], fsFps[1], fsFps[2], fsFps[3], fsWas));
                    this.step++;
                } else if (at == 0) {
                    if (phase == 0) {
                        fsWas = org.lwjgl.opengl.Display.isFullscreen();
                        org.lwjgl.opengl.Display.setFullscreen(true);
                    }
                    Class<?> glfw = Class.forName("org.lwjgl.glfw.GLFW");
                    if (phase % 2 == 1) {
                        long window = (long) org.lwjgl.opengl.Display.class.getMethod("getHandle").invoke(null);
                        long monitor = (long) glfw.getMethod("glfwGetPrimaryMonitor").invoke(null);
                        Object vm = glfw.getMethod("glfwGetVideoMode", long.class).invoke(null, monitor);
                        int w = (int) vm.getClass().getMethod("width").invoke(vm), h = (int) vm.getClass().getMethod("height").invoke(vm);
                        int hz = (int) vm.getClass().getMethod("refreshRate").invoke(vm);
                        glfw.getMethod("glfwSetWindowMonitor", long.class, long.class, int.class, int.class, int.class, int.class, int.class)
                                .invoke(null, window, monitor, 0, 0, w, h, hz);
                    } else if (phase > 0) {
                        org.lwjgl.opengl.Display.setFullscreen(false);
                        org.lwjgl.opengl.Display.setFullscreen(true);
                    }
                    glfw.getMethod("glfwSwapInterval", int.class).invoke(null, 0);
                } else if (at == 60) {
                    fpsStart();
                }
            } catch (Exception | LinkageError e) {
                result("fullscreen-fps", false, e.toString());
                this.step++;
            }
        }
        if (step == 1614) {
            f1Tick++;
            this.step--;
            if (f1Tick == 1) {
                mc.gameSettings.limitFramerate = 260;
                mc.gameSettings.enableVsync = false;
                org.lwjgl.opengl.Display.setVSyncEnabled(false);
            }
            int phase = (f1Tick - 1) / 120, at = (f1Tick - 1) % 120;
            if (at == 0 && phase > 0) {
                f1Fps[phase - 1] = fpsEnd();
                profileEnd(profile, phase % 2 == 1 ? "corvid-hud.jfr" : "corvid-f1.jfr");
            }
            if (phase >= 4) {
                mc.gameSettings.hideGUI = false;
                result("f1-fps", true, String.format("HUD shown %.0f, F1 %.0f, shown %.0f, F1 %.0f fps", f1Fps[0], f1Fps[1], f1Fps[2], f1Fps[3]));
                this.step++;
            } else if (at == 0) {
                mc.gameSettings.hideGUI = phase % 2 == 1;
            } else if (at == 30) {
                fpsStart();
                profile = profileStart();
            }
        }
        if (step == 1613) {
            settingTick++;
            this.step--;
            String[] names = {"Custom Sky", "Stars", "Fog", "Render Distance 16 -> 8", "Fancy -> Fast Graphics", "Smooth Lighting",
                    "Connected Textures", "Custom Colors", "Fancy -> Fast Trees", "HUD hidden (F1)"};
            int each = 100, toggle = (settingTick - 1) / (4 * each), phase = (settingTick - 1) / each % 4, at = (settingTick - 1) % each;
            try {
                if (settingTick == 1) {
                    mc.gameSettings.limitFramerate = 260;
                    mc.gameSettings.enableVsync = false;
                    org.lwjgl.opengl.Display.setVSyncEnabled(false);
                    mc.thePlayer.rotationPitch = 0;
                }
                if (toggle >= names.length) {
                    StringBuilder sb = new StringBuilder();
                    for (int i = 0; i < names.length; i++) {
                        double on = (costs[i][0] + costs[i][2]) / 2, off = (costs[i][1] + costs[i][3]) / 2;
                        sb.append(String.format("; %s: %.0f -> %.0f fps (%+.1f%%)", names[i], on, off, (off - on) * 100 / on));
                    }
                    result("setting-costs", true, "yours -> changed" + sb);
                    this.step++;
                } else {
                if (at == 0) {
                    if (phase > 0) {
                        costs[toggle][phase - 1] = fpsEnd();
                    } else if (toggle > 0) {
                        costs[toggle - 1][3] = fpsEnd();
                        costSet(toggle - 1, false);
                    }
                    costSet(toggle, phase % 2 == 1);
                }
                if (at == 40) {
                    fpsStart();
                }
                }
            } catch (ReflectiveOperationException e) {
                result("setting-costs", false, e.toString());
                this.step++;
            }
        }
        if (step == 1612) {
            hudTick++;
            this.step--;
            if (hudTick == 1) {
                hudWas = Modules.visuals.hudCache.get();
                mc.gameSettings.limitFramerate = 260;
                mc.gameSettings.enableVsync = false;
                org.lwjgl.opengl.Display.setVSyncEnabled(false);
            }
            if (hudTick % 60 == 1 && hudTick <= 241) {
                int run = hudTick / 60;
                if (run > 0) {
                    hudFps[run - 1] = fpsEnd();
                }
                if (run < 4) {
                    Modules.visuals.hudCache.set(run % 2 == 0 ? 1 : 0);
                    fpsStart();
                } else {
                    Modules.visuals.hudCache.set(hudWas);
                    result("hud-cache-fps", true, String.format("GUI Pre Render on %.0f, off %.0f, on %.0f, off %.0f fps", hudFps[0], hudFps[1], hudFps[2], hudFps[3]));
                    this.step++;
                }
            }
        }
    }

    /** Self-test 1618-1699: Entity Culling and fast shadows with 60 slimes, then a wall; out of run() to keep its jumps short. */
    private void slimes(int step) {
        switch (step) {
            case 1618: {
                final int px = (int) Math.floor(mc.thePlayer.posX), py = (int) Math.floor(mc.thePlayer.posY),
                        pz = (int) Math.floor(mc.thePlayer.posZ);
                mc.thePlayer.rotationYaw = 0;
                mc.thePlayer.rotationPitch = 0;
                slimeShadowsWas = mc.gameSettings.entityShadows;
                mc.gameSettings.entityShadows = true;
                final net.minecraft.server.MinecraftServer server = mc.getIntegratedServer();
                server.addScheduledTask(new Runnable() {
                    public void run() {
                        server.setDifficultyForAllWorlds(net.minecraft.world.EnumDifficulty.EASY);
                        net.minecraft.world.WorldServer w = server.worldServerForDimension(0);
                        net.minecraft.entity.monster.EntitySlime big = new net.minecraft.entity.monster.EntitySlime(w);
                        net.minecraft.nbt.NBTTagCompound bigTag = new net.minecraft.nbt.NBTTagCompound();
                        big.writeToNBT(bigTag);
                        bigTag.setInteger("Size", 3);
                        bigTag.setBoolean("NoAI", true);
                        bigTag.setBoolean("PersistenceRequired", true);
                        big.readFromNBT(bigTag);
                        big.setPosition(px + 0.5, py, pz + 4.5);
                        w.spawnEntityInWorld(big);
                        for (int i = 0; i < 60; i++) {
                            net.minecraft.entity.monster.EntitySlime slime = new net.minecraft.entity.monster.EntitySlime(w);
                            net.minecraft.nbt.NBTTagCompound tag = new net.minecraft.nbt.NBTTagCompound();
                            slime.writeToNBT(tag);
                            tag.setInteger("Size", 1);
                            tag.setBoolean("NoAI", true);
                            tag.setBoolean("PersistenceRequired", true);
                            slime.readFromNBT(tag);
                            slime.setPosition(px - 7 + (i % 10) * 1.5, py, pz + 8 + (i / 10) * 1.5);
                            w.spawnEntityInWorld(slime);
                        }
                    }
                });
                break;
            }
            case 1630:
                profile = profileStart();
                fpsStart();
                break;
            case 1650:
                fps[7] = fpsEnd();
                profileEnd(profile, "corvid-slimes.jfr");
                screenshot("corvid-slimes.png");
                visibleHidden = corvid.feature.Culling.hiddenCount;
                shadowQuads = corvid.feature.FastShadows.lastQuads;
                Modules.visuals.fastShadows.set(0);
                fpsStart();
                break;
            case 1670: {
                fps[10] = fpsEnd();
                Modules.visuals.fastShadows.set(1);
                final int px = (int) Math.floor(mc.thePlayer.posX), py = (int) Math.floor(mc.thePlayer.posY),
                        pz = (int) Math.floor(mc.thePlayer.posZ);
                final net.minecraft.server.MinecraftServer server = mc.getIntegratedServer();
                server.addScheduledTask(new Runnable() {
                    public void run() {
                        net.minecraft.world.WorldServer w = server.worldServerForDimension(0);
                        for (int x = px - 14; x <= px + 14; x++) {
                            for (int y = py; y <= py + 10; y++) {
                                w.setBlockState(new net.minecraft.util.BlockPos(x, y, pz + 4), net.minecraft.init.Blocks.stone.getDefaultState());
                            }
                        }
                    }
                });
                break;
            }
            case 1680:
                mc.thePlayer.rotationYaw = 0;
                mc.thePlayer.rotationPitch = 0;
                Modules.visuals.culling.set(0);
                fpsStart();
                break;
            case 1690:
                fps[8] = fpsEnd();
                mc.thePlayer.rotationYaw = 0;
                mc.thePlayer.rotationPitch = 0;
                Modules.visuals.culling.set(1);
                fpsStart();
                break;
            case 1699:
                fps[9] = fpsEnd();
                screenshot("corvid-wall.png");
                mc.gameSettings.entityShadows = slimeShadowsWas;
                result("culling", corvid.feature.Culling.hiddenCount >= 60 && visibleHidden < 10 && shadowQuads >= 61 && Failures.count == 0, String.format(
                        "no slimes %.0f fps, 60 slimes in view %.0f (%d left out, %d shadow squares in one draw; vanilla shadows %.0f), behind a wall %.0f without culling, %.0f with"
                        + " (%d left out)", fps[4], fps[7], visibleHidden, shadowQuads, fps[10], fps[8], fps[9], corvid.feature.Culling.hiddenCount));
                break;
            default:
                break;
        }
    }

    private boolean run(int step) throws Exception {
        boolean chosen = false;
        if (ONLY != null && step != 1 && step < 3360) {
            int next = 3360;
            for (int[] r : ONLY) {
                if (step >= r[0] && step <= r[1]) {
                    chosen = true;
                } else if (r[0] > step) {
                    next = Math.min(next, r[0]);
                }
            }
            if (!chosen) {
                if (next == 3360 && mc.currentScreen != null) {
                    // Save and Quit's race needs the server running, not paused behind a menu a chosen step left open.
                    mc.displayGuiScreen(null);
                }
                this.step = next - 1;
                return false;
            }
        }
        if (!PERF && !chosen) {
            for (int[] skip : PERF_STEPS) {
                if (step == skip[0]) {
                    this.step = skip[1] - 1;
                    return false;
                }
            }
        }
        if (step == 3222) {
            java.util.Arrays.fill(corvid.feature.ChunkSearch.bitsNanos, 0);
            java.util.Arrays.fill(corvid.feature.ChunkSearch.bitsFills, 0);
            java.util.Arrays.fill(corvid.feature.ChunkSearch.markNanos, 0);
            java.util.Arrays.fill(corvid.feature.ChunkSearch.markFills, 0);
            java.util.Arrays.fill(corvid.feature.ChunkSearch.hoistNanos, 0);
            java.util.Arrays.fill(corvid.feature.ChunkSearch.hoistFills, 0);
            java.util.Arrays.fill(corvid.feature.ChunkSearch.snapNanos, 0);
            java.util.Arrays.fill(corvid.feature.ChunkSearch.snapFills, 0);
        }
        if (step >= 3222 && step < 3240) {
            corvid.feature.ChunkSearch.keepBits = (step & 1) == 0;
            corvid.feature.ChunkSearch.markFrames = (step >> 1 & 1) == 0;
            corvid.feature.ChunkSearch.hoist = (step >> 2 & 1) == 0;
            corvid.feature.ChunkSearch.snapshot = (step >> 3 & 1) == 0;
        }
        if (step >= 1451 && step <= 1541) {
            filterFps(step);
        }
        if (step == 1601) {
            antialiasing();
        }
        if (step == 1602) {
            costs(true);
        }
        if (step == 1604) {
            applyWithoutRejoin();
        }
        if (step == 1603) {
            costs(false);
        }
        if (step == 1605) {
            settingTip();
        }
        if (step == 1607) {
            sectionTick++;
            this.step--;
            Module fps = Modules.get("fps");
            if (sectionTick == 1) {
                fpsWas = new double[fps.settings.size()];
                for (int i = 0; i < fpsWas.length; i++) {
                    fpsWas[i] = fps.settings.get(i).get();
                    if (fps.settings.get(i).id.matches("background|border|brackets")) {
                        fps.settings.get(i).set(1);
                    }
                    if (fps.settings.get(i).id.equals("rounded")) {
                        fps.settings.get(i).set(0);
                    }
                }
                fps.settings.stream().filter(x -> x.id.equals("textsize")).findFirst().get().set(1.5);
                mc.displayGuiScreen(new corvid.gui.SettingsScreen(null, fps));
            } else if (sectionTick == 20) {
                screenshot("corvid-fps-settings.png");
                mc.displayGuiScreen(null);
            } else if (sectionTick == 30) {
                screenshot("corvid-fps-border1.png");
                fps.settings.stream().filter(x -> x.id.equals("borderwidth")).findFirst().get().set(10);
            } else if (sectionTick == 35) {
                screenshot("corvid-fps-hud.png");
                result("fps-settings", ((HudModule) fps).height() == 16, "FPS box height at text size 1.5 (the editor's size, 16): " + ((HudModule) fps).height());
                for (int i = 0; i < fpsWas.length; i++) {
                    fps.settings.get(i).set(fpsWas[i]);
                }
                this.step++;
            }
        }
        if (step == 1608) {
            sneakTick++;
            this.step--;
            try {
                java.lang.reflect.Field eye = corvid.feature.OldAnimations.class.getDeclaredField("eye");
                eye.setAccessible(true);
                int key = mc.gameSettings.keyBindSneak.getKeyCode();
                if (sneakTick == 1) {
                    sneakWas = Modules.oldAnimations.enabled();
                    Modules.oldAnimations.setEnabled(true);
                } else if (sneakTick == 5) {
                    net.minecraft.client.settings.KeyBinding.setKeyBindState(key, true);
                } else if (sneakTick == 12) {
                    net.minecraft.client.settings.KeyBinding.setKeyBindState(key, false);
                } else if (sneakTick > 12 && sneakTick <= 16) {
                    sneakEyes.append(String.format(java.util.Locale.ROOT, " %.4f", eye.getFloat(null)));
                } else if (sneakTick == 11) {
                    sneakEyes.append(String.format(java.util.Locale.ROOT, "%.4f |", eye.getFloat(null)));
                } else if (sneakTick == 17) {
                    String[] v = sneakEyes.toString().replace("|", "").trim().split(" +");
                    float down = Float.parseFloat(v[0]), up1 = Float.parseFloat(v[2]);
                    result("old-sneak", Math.abs(down - 1.54f) < 0.001f && up1 > 1.58f, "eye while sneaking, then each tick after letting go: " + sneakEyes);
                    Modules.oldAnimations.setEnabled(sneakWas);
                    this.step++;
                }
            } catch (ReflectiveOperationException e) {
                result("old-sneak", false, e.toString());
                this.step++;
            }
        }
        perfSteps(step);
        if (step == 1611) {
            walkTick++;
            this.step--;
            if (walkTick == 1) {
                java.util.Arrays.fill(corvid.feature.ChunkSearch.BAILS, 0);
                corvid.feature.ChunkSearch.layersServed = 0;
                corvid.feature.ChunkSearch.bulkServed = 0;
                mc.thePlayer.capabilities.isFlying = true;
                profile = profileStart();
                frameAt = new long[20000];
                frameCount = 0;
                lastFrame = 0;
                frameNanos = new long[20000];
            }
            mc.thePlayer.setPosition(mc.thePlayer.posX + 0.28, Integer.getInteger("corvid.walkY", (int) mc.thePlayer.posY), mc.thePlayer.posZ + 0.1);
            mc.thePlayer.rotationYaw += 3;
            if (walkTick == 200) {
                int misplaced;
                try {
                    misplaced = corvid.feature.FrustumPositions.misplaced();
                } catch (ReflectiveOperationException e) {
                    misplaced = -2;
                }
                result("frustum-positions", misplaced == 0 && corvid.feature.FrustumPositions.columnsSkipped > 0,
                        misplaced + " sections misplaced; columns skipped " + corvid.feature.FrustumPositions.columnsSkipped
                        + ", moved " + corvid.feature.FrustumPositions.columnsMoved);
                profileEnd(profile, "corvid-walk.jfr");
                long[] times = java.util.Arrays.copyOf(frameNanos, frameCount);
                frameNanos = null;
                long[] sorted = times.clone();
                java.util.Arrays.sort(sorted);
                long median = sorted.length == 0 ? 0 : sorted[sorted.length / 2];
                StringBuilder slow = new StringBuilder();
                int over = 0;
                for (int i = 0; i < times.length; i++) {
                    if (times[i] > Math.max(4 * median, 5_000_000L)) {
                        over++;
                        if (slow.length() < 2000) {
                            slow.append(String.format(" %tT.%<tL+%.1fms", frameAt[i] - times[i] / 1_000_000, times[i] / 1e6));
                        }
                    }
                }
                System.out.println("[corvid] long frames:" + slow);
                result("frame-times", true, String.format("%d frames: median %.2f ms, 99%% %.2f ms, 99.9%% %.2f ms, longest %.1f ms, %d over max(4x median, 5 ms)",
                        times.length, median / 1e6, sorted.length == 0 ? 0 : sorted[(int) (sorted.length * 0.99)] / 1e6,
                        sorted.length == 0 ? 0 : sorted[(int) (sorted.length * 0.999)] / 1e6, sorted.length == 0 ? 0 : sorted[sorted.length - 1] / 1e6, over));
                result("walk-search", true, "frames by reason (queue, off, elsewhere, seed, version, key, settling, served): "
                        + java.util.Arrays.toString(corvid.feature.ChunkSearch.BAILS) + ", layers served " + corvid.feature.ChunkSearch.layersServed
                        + ", bulk " + corvid.feature.ChunkSearch.bulkServed + ", max section y " + corvid.feature.OptiFineCalls.maxValue);
                this.step++;
            }
        }
        if (step == 1610) {
            skinTick++;
            this.step--;
            corvid.Setting skins = Modules.oldAnimations.settings.stream().filter(x -> x.id.equals("skins18")).findFirst().get();
            switch (skinTick) {
                case 1:
                    animWas = Modules.oldAnimations.enabled();
                    Modules.oldAnimations.setEnabled(true);
                    skinOwn = mc.thePlayer.getSkinType();
                    skins.set(0);
                    skinOff = mc.thePlayer.getSkinType();
                    skins.set(1);
                    mc.displayGuiScreen(new corvid.gui.SettingsScreen(null, Modules.oldAnimations));
                    break;
                case 15:
                    screenshot("corvid-animations-settings.png");
                    break;
                case 16:
                    mc.displayGuiScreen(null);
                    Modules.oldAnimations.setEnabled(animWas);
                    result("animations-skins", "default".equals(skinOff) && skinOwn.equals(mc.thePlayer.getSkinType()),
                            "1.8 Skins off gives " + skinOff + ", on gives " + skinOwn + " (settings screenshot)");
                    this.step++;
                    break;
                default:
            }
        }
        if (step == 1609) {
            bowTick++;
            this.step--;
            net.minecraft.entity.player.EntityPlayerMP server = net.minecraft.server.MinecraftServer.getServer().getConfigurationManager()
                    .getPlayerByUsername(mc.thePlayer.getName());
            int use = mc.gameSettings.keyBindUseItem.getKeyCode(), slot = mc.thePlayer.inventory.currentItem;
            switch (bowTick) {
                case 1:
                    mc.displayGuiScreen(null);
                    mc.thePlayer.rotationPitch = -30;
                    bowWas = Modules.oldAnimations.enabled();
                    bowMode = server.theItemInWorldManager.getGameType();
                    bowStack = server.inventory.getStackInSlot(slot);
                    Modules.oldAnimations.setEnabled(true);
                    server.setGameType(net.minecraft.world.WorldSettings.GameType.SURVIVAL);
                    server.inventory.setInventorySlotContents(slot, new net.minecraft.item.ItemStack(net.minecraft.init.Items.bow));
                    server.inventory.setInventorySlotContents(slot == 8 ? 7 : 8, new net.minecraft.item.ItemStack(net.minecraft.init.Items.arrow, 64));
                    break;
                case 10: mc.displayGuiScreen(null); break;
                case 20: screenshot("corvid-bow-idle.png"); break;
                case 22: case 82: net.minecraft.client.settings.KeyBinding.setKeyBindState(use, true); break;
                case 47: screenshot("corvid-bow-draw.png"); break;
                case 48: case 108: net.minecraft.client.settings.KeyBinding.setKeyBindState(use, false); break;
                case 51:
                    bowSpeed = 0;
                    for (Object o : mc.theWorld.loadedEntityList) {
                        if (o instanceof net.minecraft.entity.projectile.EntityArrow) {
                            net.minecraft.entity.Entity e = (net.minecraft.entity.Entity) o;
                            bowSpeed = Math.max(bowSpeed, Math.sqrt(e.motionX * e.motionX + e.motionY * e.motionY + e.motionZ * e.motionZ));
                        }
                    }
                    screenshot("corvid-bow-after2.png");
                    break;
                case 54: screenshot("corvid-bow-after6.png"); break;
                case 62: screenshot("corvid-bow-after14.png"); Modules.oldAnimations.setEnabled(false); break;
                case 80: screenshot("corvid-bow-idle-off.png"); break;
                case 107: screenshot("corvid-bow-draw-off.png"); break;
                case 115:
                    Modules.oldAnimations.setEnabled(bowWas);
                    server.setGameType(bowMode);
                    server.inventory.setInventorySlotContents(slot, bowStack);
                    server.inventory.setInventorySlotContents(slot == 8 ? 7 : 8, null);
                    result("bow-shots", bowSpeed > 1, "our arrow flies on the client at " + String.format("%.2f", bowSpeed) + " blocks/tick (player id " + mc.thePlayer.getEntityId() + ")");
                    this.step++;
                    break;
                default:
            }
        }
        if (step == 1606) {
            sectionTick++;
            this.step--;
            if (sectionTick == 1) {
                mc.displayGuiScreen(new corvid.gui.SettingsScreen(null, Modules.skinLayers));
            } else if (sectionTick == 20) {
                screenshot("corvid-setting-section.png");
                result("setting-section", mc.currentScreen instanceof corvid.gui.SettingsScreen, "3D Skin settings with the Parts heading");
                mc.displayGuiScreen(null);
                this.step++;
            }
        }
        if (step >= 3240 && step < 3280) {
            // Each tick the other way, so both see the same turning camera.
            corvid.feature.ChunkSearch.whole = (step & 1) == 0;
        }
        switch (step) {
            case 1:
                mc.gameSettings.pauseOnLostFocus = false;
                for (Module module : Modules.all) {
                    module.setEnabled(true);
                }
                for (Setting s : Modules.chat.settings) {
                    if (s.kind == Setting.Kind.BOOLEAN && !s.id.contains(".")) {
                        s.set(1);
                    }
                }
                result("loaded", Modules.all.size() >= 20, Modules.all.size() + " modules, all switched on");
                if (mc.thePlayer != null) {
                    // Enchanted items in the hotbar: their glint goes through GUI Pre Render's picture.
                    net.minecraft.entity.player.InventoryPlayer inv = mc.thePlayer.inventory;
                    net.minecraft.item.ItemStack sword = new net.minecraft.item.ItemStack(net.minecraft.init.Items.diamond_sword);
                    sword.addEnchantment(net.minecraft.enchantment.Enchantment.sharpness, 1);
                    sword.setItemDamage(400);
                    inv.setInventorySlotContents(inv.currentItem, sword);
                    inv.setInventorySlotContents((inv.currentItem + 1) % 9, new net.minecraft.item.ItemStack(net.minecraft.init.Items.golden_apple, 3, 1));
                    net.minecraft.item.ItemStack bow = new net.minecraft.item.ItemStack(net.minecraft.init.Items.bow);
                    bow.addEnchantment(net.minecraft.enchantment.Enchantment.power, 1);
                    inv.setInventorySlotContents((inv.currentItem + 2) % 9, bow);
                    inv.setInventorySlotContents((inv.currentItem + 3) % 9, new net.minecraft.item.ItemStack(net.minecraft.init.Blocks.cobblestone, 64));
                    inv.setInventorySlotContents((inv.currentItem + 4) % 9, new net.minecraft.item.ItemStack(net.minecraft.init.Items.potionitem, 1, 16418));
                }
                break;
            case 20:
                screenshot("corvid-hud.png");
                result("hud", Events.hudFrames > 5 && Failures.count == 0, "HUD drawn in " + Events.hudFrames
                        + " frames with every module on, " + Failures.count + " failures");
                mc.displayGuiScreen(new HudEditorScreen(null));
                break;
            case 30:
                screenshot("corvid-editor.png");
                mc.displayGuiScreen(new MenuScreen(null));
                break;
            case 38:
                screenshot("corvid-menu.png");
                String shader = mc.entityRenderer.getShaderGroup() == null ? "none"
                        : mc.entityRenderer.getShaderGroup().getShaderGroupName();
                result("menu-blur", shader.contains("blur"), "shader behind the menu: " + shader);
                mc.displayGuiScreen(new SettingsScreen(null, Modules.get("keystrokes")));
                break;
            case 46: {
                screenshot("corvid-settings.png");
                SettingsScreen sheet = new SettingsScreen(new MenuScreen(null), Modules.get("keystrokes"));
                mc.displayGuiScreen(sheet);
                sheet.close();
                break;
            }
            case 47:
                result("settings-close", mc.currentScreen instanceof MenuScreen, "a mod's settings closed straight back to Mods, no animation: "
                        + (mc.currentScreen == null ? "none" : mc.currentScreen.getClass().getSimpleName()));
                mc.displayGuiScreen(new corvid.gui.OptionsScreen(null, false));
                break;
            case 48:
                screenshot("corvid-client-options.png");
                mc.displayGuiScreen(new net.minecraft.client.gui.GuiMultiplayer(null));
                corvid.theme.ServerSearch.type("hyp");
                break;
            case 49:
                screenshot("corvid-multiplayer.png");
                multiplayer = mc.currentScreen;
                mc.displayGuiScreen(new net.minecraft.client.gui.GuiScreenAddServer(multiplayer,
                        new net.minecraft.client.multiplayer.ServerData("Minecraft Server", "", false)));
                break;
            case 51:
                screenshot("corvid-add-server.png");
                mc.gameSettings.lastServer = "mc.hypixel.net";
                mc.displayGuiScreen(new net.minecraft.client.gui.GuiScreenServerList(multiplayer,
                        new net.minecraft.client.multiplayer.ServerData("", "", false)));
                break;
            case 53:
                screenshot("corvid-direct-connect.png");
                mc.displayGuiScreen(new net.minecraft.client.gui.GuiScreenResourcePacks(null));
                break;
            case 54: {
                screenshot("corvid-resource-packs.png");
                mc.displayGuiScreen(null);
                result("screens", Failures.count == 0, "HUD editor, menu and settings drawn, " + Failures.count + " failures");
                KeyBinding sprint = mc.gameSettings.keyBindSprint;
                int toggle = Keys.toggleSprint.getKeyCode() != 0 ? Keys.toggleSprint.getKeyCode() : sprint.getKeyCode();
                Modules.toggleSprint.pressed(toggle);
                Modules.toggleSprint.apply();
                boolean held = sprint.isKeyDown();
                Modules.toggleSprint.pressed(toggle);
                Modules.toggleSprint.apply();
                boolean released = !sprint.isKeyDown();
                result("toggle-sprint", held && released, "sprint key held after one press: " + held
                        + ", released after the second: " + released);
                Zoom.testZoom = true;
                break;
            }
            case 60: {
                float fov = Modules.zoom.fov(70f);
                Zoom.testZoom = false;
                result("zoom", fov < 30, "field of view 70 -> " + String.format("%.1f", fov) + " while zooming");
                break;
            }
            case 62: {
                Config.save();
                File file = new File(mc.mcDataDir, "config/corvid.json");
                String json = file.isFile() ? new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8) : "";
                result("config", json.contains("\"keystrokes\""), file.getName() + " " + json.length() + " bytes");
                break;
            }
            case 64: {
                GuiNewChat chat = mc.ingameGUI.getChatGUI();
                Field lines = chatLines();
                int before = ((List<?>) lines.get(chat)).size();
                for (int i = 0; i < 3; i++) {
                    Modules.compactChat.print(new ChatComponentText("corvid compact chat"));
                }
                int added = ((List<?>) lines.get(chat)).size() - before;
                result("compact-chat", added == 1, "the same message 3 times added " + added + " line(s)");
                break;
            }
            case 65: {
                boolean mention = ChatMentions.mentions("gg Tester, nice", "Tester")
                        && !ChatMentions.mentions("<Tester> hello", "Tester")
                        && !ChatMentions.mentions("[MVP+] Tester: hello", "Tester")
                        && !ChatMentions.mentions("Testers unite", "Tester");
                result("chat-mentions", mention, "your name found in others' messages only, as a whole word");
                float fov = Modules.staticFov.fov(1.3f);
                result("static-fov", fov == 1.0f, "a speed effect's field of view 1.3 -> " + fov);
                Modules.stopwatch.press();
                boolean running = Modules.stopwatch.visible();
                Modules.stopwatch.press();
                Modules.stopwatch.press();
                result("stopwatch", running, "start, stop and reset with its key");
                break;
            }
            case 67: {
                Setting words = null;
                for (Setting s : Modules.chatFilter.settings) {
                    if (s.id.equals("chatfilter.words")) {
                        words = s;
                    }
                }
                words.setText("spam, Buy Now");
                boolean hides = Modules.chatFilter.hides(new ChatComponentText("<x> BUY NOW cheap"));
                boolean keeps = !Modules.chatFilter.hides(new ChatComponentText("<x> good fight"));
                words.reset();
                for (Setting s : Modules.chatFilter.settings) {
                    if (s.id.equals("chatfilter.joinleave")) {
                        double was = s.get();
                        s.set(1);
                        hides &= Modules.chatFilter.hides(new ChatComponentText("Friend > Bob left."));
                        keeps &= !Modules.chatFilter.hides(new ChatComponentText("<x> go left")) && !Modules.chatFilter.hides(new ChatComponentText("[VIP] x: he left"));
                        s.set(was);
                    }
                }
                {
                    net.minecraft.util.IChatComponent gold = new ChatComponentText("hi ");
                    gold.getChatStyle().setColor(net.minecraft.util.EnumChatFormatting.GOLD);
                    gold.appendSibling(new ChatComponentText("from " + mc.thePlayer.getName() + " and friends"));
                    net.minecraft.util.IChatComponent marked = Modules.mentions.mark(gold);
                    boolean goldKept = false;
                    for (net.minecraft.util.IChatComponent part : marked) {
                        goldKept |= part.getUnformattedTextForChat().contains("friends") && part.getChatStyle().getColor() == net.minecraft.util.EnumChatFormatting.GOLD;
                    }
                    result("mention-colours", goldKept, "the colour a message part inherits kept around your highlighted name: " + goldKept);
                    net.minecraft.util.IChatComponent invite = new ChatComponentText(mc.thePlayer.getName() + " was invited, " + mc.thePlayer.getName() + "s too ");
                    net.minecraft.util.IChatComponent accept = new ChatComponentText("[ACCEPT]");
                    accept.getChatStyle().setChatClickEvent(new net.minecraft.event.ClickEvent(net.minecraft.event.ClickEvent.Action.RUN_COMMAND, "/party accept x"));
                    invite.appendSibling(accept);
                    net.minecraft.util.IChatComponent nick = Modules.nickHider.hide(invite);
                    boolean click = false;
                    for (net.minecraft.util.IChatComponent part : nick) {
                        click |= part.getUnformattedTextForChat().equals("[ACCEPT]") && part.getChatStyle().getChatClickEvent() != null;
                    }
                    String nickText = nick.getUnformattedText();
                    boolean renamed = nickText.startsWith("You was invited") && nickText.contains(mc.thePlayer.getName() + "s too");
                    int cpsBefore = Combat.cps(1);
                    for (int c = 0; c < 3; c++) {
                        Combat.click(1);
                    }
                    result("cps", Combat.cps(1) == cpsBefore + 3, "3 right clicks counted: " + (Combat.cps(1) - cpsBefore));
                    {
                        Module durability = Modules.get("durabilitywarn");
                        boolean durabilityOn = durability.enabled();
                        durability.setEnabled(true);
                        int slot = mc.thePlayer.inventory.currentItem;
                        net.minecraft.item.ItemStack held = mc.thePlayer.inventory.getStackInSlot(slot);
                        int warnedBefore = corvid.feature.DurabilityWarning.warnings;
                        for (int round = 0; round < 2; round++) {
                            net.minecraft.item.ItemStack worn = new net.minecraft.item.ItemStack(net.minecraft.init.Items.diamond_sword);
                            worn.setItemDamage(worn.getMaxDamage() - 5);
                            mc.thePlayer.inventory.setInventorySlotContents(slot, worn);
                            durability.tick();
                            mc.thePlayer.inventory.setInventorySlotContents(slot, null);
                            durability.tick();
                        }
                        mc.thePlayer.inventory.setInventorySlotContents(slot, held);
                        durability.setEnabled(durabilityOn);
                        int given = corvid.feature.DurabilityWarning.warnings - warnedBefore;
                        result("durability-warning", given == 2, "two worn swords, the hand empty in between: " + given + " warnings");
                    }
                    boolean scores = corvid.feature.Scoreboard.number("\u00a7c12") && corvid.feature.Scoreboard.number("\u00a7c-3")
                            && !corvid.feature.Scoreboard.number("\u00a7cR \u00a7fRed: \u00a7a\u2714");
                    result("sidebar-numbers", scores, "only a red score counts as a number; a red team line stays");
                    corvid.feature.BackgroundFps.testBackground = true;
                    long bgStart = System.nanoTime();
                    for (int f = 0; f < 4; f++) {
                        Modules.backgroundFps.frame();
                    }
                    long bgMs = (System.nanoTime() - bgStart) / 1000000L;
                    corvid.feature.BackgroundFps.testBackground = false;
                    Modules.backgroundFps.frame();
                    int optionsLimit = mc.gameSettings.limitFramerate;
                    result("background-fps", bgMs >= 150 && bgMs < 400, "4 frames in the background at 15 FPS took " + bgMs
                            + " ms; frame rate setting untouched: " + optionsLimit);
                    {
                        Module fpsHud = Modules.get("fps");
                        boolean shadowRow = false;
                        for (Setting s : fpsHud.settings) {
                            shadowRow |= s.id.equals("textshadow");
                        }
                        result("hud-style-rows", shadowRow, "the FPS display lists Text shadow: " + shadowRow);
                    }
                    java.awt.image.BufferedImage green = corvid.feature.Cape.corvid(0xFF00FF00);
                    boolean capeColour = (green.getRGB(1, 1) & 0xFFFFFF) == 0x009F00 && (green.getRGB(2, 5) & 0xFFFFFF) == 0x00FF00;
                    result("cape-colour", capeColour, "the Corvid cape drawn in a chosen colour (green): edge "
                            + Integer.toHexString(green.getRGB(1, 1) & 0xFFFFFF) + ", V " + Integer.toHexString(green.getRGB(2, 5) & 0xFFFFFF));
                    result("nick-hider", click && renamed, "your name hidden as a whole word: " + renamed + ", [ACCEPT] still clickable: " + click);
                }
                result("chat-filter", hides && keeps, "a listed phrase hidden: " + hides + ", other messages kept: " + keeps);
                int before = Modules.waypoints.list().size();
                Modules.waypoints.addHere("Self test");
                int added = Modules.waypoints.list().size();
                Modules.waypoints.removeNearest();
                int after = Modules.waypoints.list().size();
                result("waypoints", added == before + 1 && after == before,
                        "count " + before + " -> " + added + " -> " + after + ", saved per world");
                boolean fogWas = Modules.fog.enabled();
                boolean saved = Config.saveProfile("Self test");
                Modules.fog.setEnabled(!fogWas);
                boolean loaded = Config.loadProfile("Self test") && Modules.fog.enabled() == fogWas;
                boolean listed = Config.profiles().contains("Self test");
                boolean deleted = Config.deleteProfile("Self test") && !Config.profiles().contains("Self test");
                result("profiles", saved && loaded && listed && deleted, "saved " + saved + ", loaded back " + loaded
                        + ", listed " + listed + ", deleted " + deleted);
                marketCheck();
                Toasts.show("Corvid self test", "A toast over the pause menu");
                mc.displayGuiScreen(new net.minecraft.client.gui.GuiIngameMenu());
                break;
            }
            case 68:
                screenshot("corvid-buttons-appearing.png");
                break;
            case 75:
                screenshot("corvid-buttons.png");
                result("themed-buttons", corvid.theme.ThemedButtons.drawn > 0 && Failures.count == 0,
                        corvid.theme.ThemedButtons.drawn + " Minecraft buttons drawn in the theme");
                result("loading-screen", corvid.theme.LoadingScreen.frames > 5, corvid.theme.LoadingScreen.frames + " frames of Corvid's loading screen drawn while the game loaded");
                if (ONLY == null || corvid.feature.Animations.faded > 0) {
                    result("background-fade", corvid.feature.Animations.faded > 0, "the pause menu's dimming faded in over "
                            + corvid.feature.Animations.faded + " frames");
                }
                highlightMotion();
                mc.displayGuiScreen(new MenuScreen(null));
                break;
            case 79:
                if (searchWaits++ < 10) {
                    this.step--;
                    break;
                }
                searchWaits = 0;
                ((MenuScreen) mc.currentScreen).close();
                closeAsked = System.currentTimeMillis();
                break;
            case 80:
                if (mc.currentScreen instanceof MenuScreen && searchWaits++ < 20) {
                    this.step--;
                    break;
                }
                searchWaits = 0;
                result("window-close", !(mc.currentScreen instanceof MenuScreen), "the mods menu played its closing and went back after "
                        + (System.currentTimeMillis() - closeAsked) + " ms");
                mc.displayGuiScreen(new corvid.gui.FriendsScreen(null));
                break;
            case 81:
                if (searchWaits++ < 6) {
                    this.step--;
                    break;
                }
                searchWaits = 0;
                screenshot("corvid-friends.png");
                ((corvid.gui.FriendsScreen) mc.currentScreen).close(new SettingsScreen(null, Modules.theme));
                closeAsked = System.currentTimeMillis();
                break;
            case 82:
                if (mc.currentScreen instanceof corvid.gui.FriendsScreen && searchWaits++ < 20) {
                    this.step--;
                    break;
                }
                searchWaits = 0;
                result("sheet-close", mc.currentScreen instanceof SettingsScreen, "Friends played its closing and went on after "
                        + (System.currentTimeMillis() - closeAsked) + " ms");
                break;
            case 83:
                screenshot("corvid-theme.png");
                mc.displayGuiScreen(null);
                break;
            case 84: {
                net.minecraft.scoreboard.Scoreboard board = mc.theWorld.getScoreboard();
                net.minecraft.scoreboard.ScoreObjective objective = board.addScoreObjective("corvid",
                        net.minecraft.scoreboard.IScoreObjectiveCriteria.DUMMY);
                board.setObjectiveInDisplaySlot(0, objective);
                board.setObjectiveInDisplaySlot(1, objective);
                board.getValueFromObjective("SelfTest", objective).setScorePoints(7);
                mc.thePlayer.addPotionEffect(new net.minecraft.potion.PotionEffect(net.minecraft.potion.Potion.moveSpeed.id, 1200));
                net.minecraft.client.settings.KeyBinding.setKeyBindState(mc.gameSettings.keyBindPlayerList.getKeyCode(), true);
                mc.gameSettings.thirdPersonView = 1;
                break;
            }
            case 87:
                Modules.theme.hotbarNumbers.set(1);
                mc.displayGuiScreen(new net.minecraft.client.gui.GuiOptions(null, mc.gameSettings));
                break;
            case 88:
                screenshot("corvid-lock-options.png");
                result("lock-button", corvid.theme.ThemedButtons.drawn > 0 && Failures.count == 0, "Options in a world, with the Difficulty lock and hotbar numbers");
                Modules.theme.hotbarNumbers.set(0);
                mc.displayGuiScreen(null);
                break;

            case 89:
                screenshot("corvid-sidebar.png");
                net.minecraft.client.settings.KeyBinding.setKeyBindState(mc.gameSettings.keyBindPlayerList.getKeyCode(), false);
                result("scoreboard-tab", corvid.feature.Scoreboard.drawn > 0 && corvid.feature.TabList.drawn > 0,
                        "sidebar drawn " + corvid.feature.Scoreboard.drawn + " times, tab list " + corvid.feature.TabList.drawn);
                break;
            case 93: {
                net.minecraft.client.network.NetworkPlayerInfo info = mc.getNetHandler().getPlayerInfo(mc.thePlayer.getUniqueID());
                result("cape", info != null && info.getLocationCape() != null
                        && info.getLocationCape().getResourcePath().contains("corvid_cape"), "own cape " + (info == null ? null : info.getLocationCape()));
                mc.gameSettings.thirdPersonView = 0;
                break;
            }
            case 96: {
                mc.ingameGUI.getChatGUI().printChatMessage(new net.minecraft.util.ChatComponentText("Rounded chat, HD font: \u00e9\u00df\u00c7 Wj"));
                Modules.time.apply();
                result("time-slider", mc.theWorld.getWorldTime() % 24000 == 6000, "noon is tick " + mc.theWorld.getWorldTime() % 24000);
                break;
            }
            case 98:
                screenshot("corvid-font-chat.png");
                result("hd-font", corvid.feature.HdFont.drawn > 0, corvid.feature.HdFont.drawn + " characters drawn in the HD font");
                net.minecraft.client.renderer.GlStateManager.disableBlend();
                mc.fontRendererObj.drawStringWithShadow("state", 0, 0, -1);
                boolean blend = org.lwjgl.opengl.GL11.glIsEnabled(org.lwjgl.opengl.GL11.GL_BLEND);
                result("font-gl-state", !blend, "blending is " + (blend ? "left on" : "off again") + " after text drawn with it off");
                {
                    net.minecraft.client.renderer.GlStateManager.color(1, 1, 1, 1);
                    net.minecraft.client.renderer.Tessellator t = net.minecraft.client.renderer.Tessellator.getInstance();
                    net.minecraft.client.renderer.WorldRenderer w = t.getWorldRenderer();
                    w.begin(7, net.minecraft.client.renderer.vertex.DefaultVertexFormats.POSITION_COLOR);
                    for (int i = 0; i < 4; i++) {
                        w.pos(i == 1 || i == 2 ? 1 : 0, i >= 2 ? 1 : 0, 0).color(128, 64, 204, 255).endVertex();
                    }
                    t.draw();
                    java.nio.FloatBuffer gl = org.lwjgl.BufferUtils.createFloatBuffer(16);
                    org.lwjgl.opengl.GL11.glGetFloat(org.lwjgl.opengl.GL11.GL_CURRENT_COLOR, gl);
                    boolean white = gl.get(0) == 1 && gl.get(1) == 1 && gl.get(2) == 1 && gl.get(3) == 1;
                    result("colour-after-draw", white, String.format("OpenGL's colour after a quad in the glint's purple: %.2f %.2f %.2f %.2f,"
                            + " remembered white", gl.get(0), gl.get(1), gl.get(2), gl.get(3)));
                }
                result("themed-hotbar", corvid.theme.Hotbar.drawn > 0, corvid.theme.Hotbar.drawn + " themed hotbars drawn");
                result("rounded-chat", corvid.feature.RoundedChat.drawn > 0, corvid.feature.RoundedChat.drawn + " rounded chat panels");
                break;
            case 102:
                Modules.motionBlur.setEnabled(false);
                mc.gameSettings.limitFramerate = 260;
                mc.gameSettings.enableVsync = false;
                org.lwjgl.opengl.Display.setVSyncEnabled(false);
                Modules.visuals.hudCache.set(0);
                corvid.feature.HdFont.batch = false;
                fpsStart();
                break;
            case 104:
                screenshot("corvid-hud-direct.png");
                break;
            case 138:
                fps[0] = fpsEnd();
                corvid.feature.HdFont.batch = true;
                fpsStart();
                break;
            case 174:
                fps[1] = fpsEnd();
                Modules.visuals.hudCache.set(1);
                fpsStart();
                break;
            case 196: {
                corvid.HudModule keys = (corvid.HudModule) Modules.get("keystrokes");
                keys.rounded.set(3);
                keys.border.set(1);
                keys.borderWidth.set(2);
                break;
            }
            case 206:
                screenshot("corvid-hud-cache.png");
                break;
            case 209: {
                corvid.HudModule keys = (corvid.HudModule) Modules.get("keystrokes");
                keys.border.set(0);
                keys.rounded.set(0);
                break;
            }
            case 210:
                fps[2] = fpsEnd();
                for (HudModule m : Modules.HUD) {
                    m.setEnabled(false);
                }
                fpsStart();
                break;
            case 246:
                fps[3] = fpsEnd();
                for (HudModule m : Modules.HUD) {
                    m.setEnabled(true);
                }
                profile = profileStart();
                fpsStart();
                break;
            case 282:
                fps[4] = fpsEnd();
                profileEnd(profile, "corvid-on.jfr");
                for (Module module : Modules.all) {
                    module.setEnabled(false);
                }
                profile = profileStart();
                fpsStart();
                break;
            case 318: {
                fps[5] = fpsEnd();
                profileEnd(profile, "corvid-off.jfr");
                for (Module module : Modules.all) {
                    module.setEnabled(true);
                }
                Modules.motionBlur.setEnabled(false);
                System.out.println("[corvid] preset: " + Modules.visuals.applyPreset());
                break;
            }
            case 380:
                Profiler.record();
                break;
            case 420:
                fpsStart();
                break;
            case 456:
                fps[6] = fpsEnd();
                screenshot("corvid-preset.png");
                break;
            case 460:
                {
                    String replaced;
                    try {
                        java.io.File to = new java.io.File(mc.mcDataDir, "corvid-replace-test.txt"), temp = new java.io.File(to.getPath() + ".tmp");
                        java.nio.file.Files.write(to.toPath(), "old".getBytes("UTF-8"));
                        java.nio.file.Files.write(temp.toPath(), "new".getBytes("UTF-8"));
                        boolean moved = corvid.Config.replace(temp, to);
                        replaced = moved + " " + new String(java.nio.file.Files.readAllBytes(to.toPath()), "UTF-8") + " " + temp.exists();
                        to.delete();
                    } catch (java.io.IOException e) {
                        replaced = e.toString();
                    }
                    result("file-replace", replaced.equals("true new false"), "a saved file put in place of an existing one in one step: " + replaced);
                    String scores;
                    try {
                        mc.theWorld.getScoreboard().removeTeam(null);
                        mc.theWorld.getScoreboard().removeObjective(null);
                        scores = null;
                    } catch (RuntimeException e) {
                        scores = e.toString();
                    }
                    result("missing-scores", scores == null, "removing a team and an objective the scoreboard does not have: " + (scores == null ? "ignored" : scores));
                    int lightSame = 0, lightTried = 0;
                    net.minecraft.util.BlockPos at = new net.minecraft.util.BlockPos(mc.thePlayer);
                    for (int dx = -8; dx <= 8; dx++) {
                        for (int dy = -2; dy <= 4; dy++) {
                            net.minecraft.util.BlockPos lp = at.add(dx, dy, dx * 3 % 7);
                            lightTried += 2;
                            lightSame += corvid.feature.LightCache.brightness(mc.theWorld, lp) == mc.theWorld.getLightBrightness(lp) ? 1 : 0;
                            lightSame += corvid.feature.LightCache.brightness(mc.theWorld, lp) == mc.theWorld.getLightBrightness(lp) ? 1 : 0;
                        }
                    }
                    float seen = mc.thePlayer.getBrightness(1);
                    boolean playerSame = seen == mc.theWorld.getLightBrightness(new net.minecraft.util.BlockPos(mc.thePlayer.posX, mc.thePlayer.posY + mc.thePlayer.getEyeHeight(), mc.thePlayer.posZ));
                    result("light-brightness", lightSame == lightTried && playerSame, "cached block brightness the same as the world's " + lightSame + "/" + lightTried
                            + ", the player's own " + playerSame);
                    Modules.visuals.applyPreset();
                    mc.gameSettings.setOptionValue(net.minecraft.client.settings.GameSettings.Options.USE_VBO, 1);
                    boolean switchedOff = !mc.gameSettings.useVbo;
                    for (int t = 0; t < 21; t++) {
                        Modules.visuals.tickPreset();
                    }
                    boolean kept = mc.gameSettings.useVbo;
                    net.minecraft.client.gui.GuiScreen video = new net.minecraft.client.gui.GuiVideoSettings(null, mc.gameSettings);
                    video.setWorldAndResolution(mc, 427, 240);
                    StringBuilder left = new StringBuilder();
                    int shown = 0, pageCount = 0, overlaps = 0;
                    boolean weatherInDetails = false, dragged = false;
                    int gaps = 0, mainPages = 0;
                    boolean mainLaid = false;
                    String mainNames = "";
                    net.minecraft.client.gui.GuiOptionSlider slider = null;
                    for (net.minecraft.client.gui.GuiScreen page : videoPages(video)) {
                        page.setWorldAndResolution(mc, 427, 240);
                        pageCount++;
                        boolean details = page.getClass().getName().endsWith("GuiDetailSettingsOF");
                        if (page == video) {
                            java.util.Set<String> names = new java.util.LinkedHashSet<String>();
                            java.util.Set<String> labels = new java.util.HashSet<String>();
                            for (net.minecraft.client.gui.GuiButton b : screenButtons(page)) {
                                net.minecraft.client.settings.GameSettings.Options o = corvid.feature.Visuals.optionOf(b);
                                if (o != null) {
                                    names.add(o.name());
                                    if (!labels.add(b.displayString)) {
                                        mainPages++;
                                    }
                                } else if (b.displayString.startsWith(net.minecraft.client.resources.I18n.format("of.options.performance").replace("...", ""))
                                        || b.displayString.startsWith(net.minecraft.client.resources.I18n.format("of.options.other").replace("...", ""))) {
                                    mainPages++;
                                }
                            }
                            mainLaid = names.contains("FULLSCREEN_MODE") && !names.contains("GAMMA") && !names.contains("CHUNK_UPDATES") && !names.contains("FAST_RENDER");
                            mainNames = names.toString();
                        }
                        int lastOptionY = Integer.MIN_VALUE, firstOtherY = Integer.MAX_VALUE;
                        for (net.minecraft.client.gui.GuiButton b : screenButtons(page)) {
                            boolean option = b instanceof net.minecraft.client.gui.GuiOptionSlider
                                    || b instanceof net.minecraft.client.gui.GuiOptionButton && ((net.minecraft.client.gui.GuiOptionButton) b).returnEnumOptions() != null;
                            if (option) {
                                lastOptionY = Math.max(lastOptionY, b.yPosition);
                            }
                        }
                        for (net.minecraft.client.gui.GuiButton b : screenButtons(page)) {
                            if (b.yPosition > lastOptionY) {
                                firstOtherY = Math.min(firstOtherY, b.yPosition);
                            }
                        }
                        if (lastOptionY != Integer.MIN_VALUE && firstOtherY != Integer.MAX_VALUE && firstOtherY - lastOptionY > 30) {
                            gaps++;
                        }
                        java.util.Set<Long> places = new java.util.HashSet<Long>();
                        for (net.minecraft.client.gui.GuiButton b : screenButtons(page)) {
                            if (b.visible && !places.add(((long) b.xPosition << 32) | (b.yPosition & 0xFFFFFFFFL))) {
                                overlaps++;
                            }
                            if (b instanceof net.minecraft.client.gui.GuiOptionButton && ((net.minecraft.client.gui.GuiOptionButton) b).returnEnumOptions() != null) {
                                shown++;
                                String n = ((net.minecraft.client.gui.GuiOptionButton) b).returnEnumOptions().name();
                                if (details && n.equals("WEATHER")) {
                                    weatherInDetails = true;
                                } else if (corvid.feature.Visuals.kept(n)) {
                                    left.append(n).append(' ');
                                }
                            }
                            if (slider == null && b instanceof net.minecraft.client.gui.GuiOptionSlider && b.getClass() != net.minecraft.client.gui.GuiOptionSlider.class
                                    && b.displayString.startsWith(net.minecraft.client.resources.I18n.format("options.renderDistance"))) {
                                slider = (net.minecraft.client.gui.GuiOptionSlider) b;
                            }
                        }
                    }
                    // An OptiFine slider pressed near its left end, then drawn with the mouse near its right end: it follows.
                    if (slider != null) {
                        float distance = mc.gameSettings.renderDistanceChunks;
                        slider.mousePressed(mc, slider.xPosition + 10, slider.yPosition + 5);
                        float pressed = mc.gameSettings.renderDistanceChunks;
                        slider.drawButton(mc, slider.xPosition + 140, slider.yPosition + 5);
                        dragged = mc.gameSettings.renderDistanceChunks != pressed;
                        slider.mouseReleased(slider.xPosition + 140, slider.yPosition + 5);
                        mc.gameSettings.renderDistanceChunks = (int) distance;
                    }
                    Modules.dynamicLights.setEnabled(true);
                    Modules.visuals.applyPreset();
                    int lightsOn = optiFineInt("ofDynamicLights");
                    Modules.dynamicLights.setEnabled(false);
                    Modules.visuals.applyPreset();
                    int lightsOff = optiFineInt("ofDynamicLights");
                    boolean fov = optiFineInt("ofDynamicFov") == 1 && optiFineInt("ofScreenshotSize") == 1;
                    float gammaWas = mc.gameSettings.gammaSetting;
                    net.minecraft.client.gui.GuiScreen screenWas = mc.currentScreen;
                    mc.currentScreen = null;
                    Setting level = null;
                    for (Setting st : Modules.fullbright.settings) {
                        if (st.id.equals("amount")) {
                            level = st;
                        }
                    }
                    double levelWas = level.get();
                    level.set(100);
                    Modules.fullbright.setEnabled(true);
                    mc.gameSettings.gammaSetting = 0.25f;
                    Modules.fullbright.tick();
                    Modules.fullbright.beforeSave();
                    boolean gammaKept = mc.gameSettings.gammaSetting == 0.25f;
                    level.set(25);
                    Modules.fullbright.tick();
                    Modules.fullbright.beforeSave();
                    gammaKept &= mc.gameSettings.gammaSetting == 0.5f;
                    level.set(levelWas);
                    Modules.fullbright.setEnabled(false);
                    mc.gameSettings.gammaSetting = gammaWas;
                    mc.currentScreen = screenWas;
                    result("video-pages", weatherInDetails && dragged && lightsOn == 1 && lightsOff == 3 && fov && gaps == 0 && gammaKept && mainLaid && mainPages == 0,
                            "main page " + mainNames + ": Fullscreen Resolution in, Brightness, Chunk Updates and Fast Render out " + mainLaid
                            + "; Performance and Other buttons or twice-shown labels left: " + mainPages + ", Fast Render " + optiFineInt("ofFastRender")
                            + "; Weather in Details: " + weatherInDetails
                            + "; pages with an empty row before their buttons: " + gaps + "; Fullbright module: a moved slider value kept past Bright, level 25 is half brightness: " + gammaKept
                            + "; an OptiFine slider (" + (slider == null ? "none" : slider.getClass().getSimpleName()) + ") follows the mouse while held: " + dragged
                            + "; Dynamic Lights module on " + lightsOn + ", off " + lightsOff + " (1 fast, 3 off); Dynamic FOV kept on, screenshots 1x: " + fov);
                    net.minecraft.client.gui.GuiScreen skin = new net.minecraft.client.gui.GuiCustomizeSkin(mc.currentScreen);
                    skin.setWorldAndResolution(mc, video.width, video.height);
                    int capeButtons = 0;
                    for (net.minecraft.client.gui.GuiButton b : screenButtons(skin)) {
                        capeButtons += b.displayString.contains("OptiFine Cape") ? 1 : 0;
                    }
                    String gl = corvid.feature.Visuals.glLine("OpenGL: 4.6.0 Compatibility Profile Context 26.10.1.261008, ATI Technologies Inc., AMD Radeon RX 9060 XT");
                    {
                        net.minecraft.world.World w = mc.theWorld;
                        net.minecraft.util.BlockPos base = new net.minecraft.util.BlockPos(mc.thePlayer).up(30);
                        java.util.List<net.minecraft.util.BlockPos> placed = new java.util.ArrayList<net.minecraft.util.BlockPos>();
                        for (int dx = -3; dx <= 3; dx++) {
                            for (int dz = -3; dz <= 3; dz++) {
                                net.minecraft.util.BlockPos p = base.add(dx, 0, dz);
                                int flowLevel = Math.min(7, Math.abs(dx) + Math.abs(dz));
                                w.setBlockState(p, net.minecraft.init.Blocks.flowing_water.getDefaultState()
                                        .withProperty(net.minecraft.block.BlockLiquid.LEVEL, flowLevel), 0);
                                placed.add(p);
                            }
                        }
                        int same = 0;
                        long hitsBefore = corvid.feature.FlowCache.hits;
                        net.minecraft.entity.passive.EntitySquid squid = new net.minecraft.entity.passive.EntitySquid(w);
                        try {
                            for (int round = 0; round < 2; round++) {
                                for (net.minecraft.util.BlockPos p : placed) {
                                    net.minecraft.block.Block block = w.getBlockState(p).getBlock();
                                    net.minecraft.util.Vec3 direct = corvid.feature.FlowCache.direct(block, w, p);
                                    net.minecraft.util.Vec3 cached = corvid.feature.FlowCache.accelerate(block, w, p, squid, new net.minecraft.util.Vec3(0, 0, 0));
                                    same += direct.xCoord == cached.xCoord && direct.yCoord == cached.yCoord && direct.zCoord == cached.zCoord ? 1 : 0;
                                }
                            }
                        } catch (Throwable t) {
                            same = -1;
                            System.out.println("[corvid] flow-cache " + t);
                        }
                        long hits = corvid.feature.FlowCache.hits - hitsBefore;
                        for (net.minecraft.util.BlockPos p : placed) {
                            w.setBlockState(p, net.minecraft.init.Blocks.air.getDefaultState(), 0);
                        }
                        result("flow-cache", same == placed.size() * 2 && hits >= placed.size(), "water's push on mobs: "
                                + same + "/" + placed.size() * 2 + " flows the same as the block's own, " + hits + " served from the cache");
                    }
                    {
                        long hitsBefore = corvid.feature.PlayerInfos.hits;
                        net.minecraft.client.network.NetworkPlayerInfo direct = mc.getNetHandler().getPlayerInfo(mc.thePlayer.getUniqueID());
                        boolean spectator = direct != null && direct.getGameType() == net.minecraft.world.WorldSettings.GameType.SPECTATOR;
                        boolean same = true;
                        for (int i = 0; i < 100; i++) {
                            same &= mc.thePlayer.isSpectator() == spectator;
                        }
                        long hits = corvid.feature.PlayerInfos.hits - hitsBefore;
                        long missesBefore = corvid.feature.PlayerInfos.misses;
                        corvid.feature.PlayerInfos.changed();
                        same &= mc.thePlayer.isSpectator() == spectator;
                        boolean refreshed = corvid.feature.PlayerInfos.misses > missesBefore;
                        result("tab-lookups", same && direct != null && hits >= 99 && refreshed, "isSpectator 101 times the same as the tab list ("
                                + spectator + "), " + hits + " kept, looked up again after the list changed: " + refreshed);
                    }
                    {
                        String[] names = {"Steve", "\u00a7a[VIP] \u00a7fAlex", "\u00a7c\u00a7lRED \u00a77Notch", "deadmau5"};
                        boolean same = true;
                        for (int round = 0; round < 3; round++) {
                            for (String name : names) {
                                same &= corvid.feature.NametagStyle.width(mc.fontRendererObj, name) == mc.fontRendererObj.getStringWidth(name);
                            }
                        }
                        result("tag-widths", same, "name tag widths kept the same as measured: " + same);
                    }
                    {
                        boolean was = Modules.perspective.enabled();
                        Modules.perspective.setEnabled(true);
                        float playerYaw = mc.thePlayer.rotationYaw;
                        Modules.perspective.press(true);
                        corvid.feature.Perspective.turn(mc.thePlayer, 600, 0);
                        Modules.perspective.frame();
                        mc.getRenderManager().cacheActiveRenderInfo(mc.theWorld, mc.fontRendererObj, mc.thePlayer, mc.pointedEntity, mc.gameSettings, 0);
                        float view = mc.getRenderManager().playerViewY;
                        boolean third = mc.gameSettings.thirdPersonView == 1;
                        Modules.perspective.press(false);
                        Modules.perspective.setEnabled(was);
                        boolean faces = Math.abs(view - (playerYaw + 90)) < 0.01f && mc.thePlayer.rotationYaw == playerYaw;
                        result("perspective", faces && third && mc.gameSettings.thirdPersonView == 0, "camera turned 90 degrees, name tags face it: "
                                + faces + " (view " + view + ", player " + mc.thePlayer.rotationYaw + "), third person while held: " + third);
                    }
                    {
                        String head = "";
                        boolean ok = false;
                        try {
                            Class<?> textureClass = Class.forName("com.mojang.authlib.minecraft.MinecraftProfileTexture");
                            Class<?> typeClass = Class.forName("com.mojang.authlib.minecraft.MinecraftProfileTexture$Type");
                            Object texture = textureClass.getConstructor(String.class, java.util.Map.class)
                                    .newInstance("http://textures.minecraft.net/texture/corvidselftesthead", null);
                            Object skinType = typeClass.getField("SKIN").get(null);
                            long hits = corvid.feature.SkullSkins.hits;
                            net.minecraft.util.ResourceLocation first = corvid.feature.SkullSkins.loadSkin(mc.getSkinManager(), texture, skinType);
                            net.minecraft.util.ResourceLocation second = corvid.feature.SkullSkins.loadSkin(mc.getSkinManager(), texture, skinType);
                            ok = first.toString().equals("minecraft:skins/corvidselftesthead") && second == first && corvid.feature.SkullSkins.hits == hits + 1;
                            head = first + ", kept: " + (second == first);
                        } catch (Throwable t) {
                            head = t.toString();
                        }
                        result("head-skins", ok, "a head's skin name made once and kept: " + head);
                    }
                    String memory = new corvid.hud.MemoryHud().text(false);
                    long memoryMb = Long.parseLong(memory.replaceAll(".*% (\\d+)/.*", "$1"));
                    Runtime rt = Runtime.getRuntime();
                    boolean ink = corvid.feature.NametagStyle.ink(0xFFFFFFFF) == 0xFF000000 && corvid.feature.NametagStyle.ink(0x40000000) == -1
                            && corvid.feature.NametagStyle.ink(0xFF202020) == -1;
                    result("menus-cleanup", ink && capeButtons == 0 && gl.equals("OpenGL 4.6.0, AMD Radeon RX 9060 XT")
                            && memoryMb + 64 >= (rt.totalMemory() - rt.freeMemory()) >> 20 && corvid.hud.MemoryHud.fromWindows,
                            "nametag text black on an opaque white background, white otherwise: " + ink + "; OptiFine Cape buttons in Skin Customization " + capeButtons
                            + "; shader screen line \"" + gl + "\"; Memory HUD " + memory + (corvid.hud.MemoryHud.fromWindows ? " from Windows" : " NOT from Windows") + " (heap in use " + ((rt.totalMemory() - rt.freeMemory()) >> 20) + " MB)");
                    result("preset-kept", switchedOff && kept && shown > 0 && overlaps == 0 && left.length() == 0, "VBOs switched off by hand: back on within a second " + kept
                            + "; " + pageCount + " video settings pages with " + shown + " option buttons, the kept ones still there: [" + left.toString().trim() + "], buttons on top of each other: " + overlaps);
                }
                result("fps", fps[2] > 0 && Failures.count == 0, String.format("HUD drawn directly %.0f fps, letters batched %.0f,"
                        + " with GUI Pre Render %.0f, no HUD %.0f, every module on %.0f, every module off %.0f, optimized video"
                        + " settings %.0f", fps[0], fps[1], fps[2], fps[3], fps[4], fps[5], fps[6]));
                break;
            case 470:
                mc.thePlayer.rotationYaw = 0;
                mc.thePlayer.rotationPitch = 0;
                break;
            case 473: {
                net.minecraft.util.BlockPos at = new net.minecraft.util.BlockPos(mc.thePlayer.posX, mc.thePlayer.posY + 1, mc.thePlayer.posZ + 40);
                net.minecraft.util.ClassInheritanceMultiMap[] lists = mc.theWorld.getChunkFromBlockCoords(at).getEntityLists();
                entityEmpty = lists[at.getY() >> 4].isEmpty();
                entityBefore = corvid.feature.ChunkSearch.entitySections;
                net.minecraft.entity.item.EntityArmorStand stand = new net.minecraft.entity.item.EntityArmorStand(mc.theWorld);
                stand.setPosition(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
                mc.theWorld.addEntityToWorld(-8300, stand);
                break;
            }
            case 476: {
                int after = corvid.feature.ChunkSearch.entitySections;
                mc.theWorld.removeEntityFromWorld(-8300);
                result("entity-sections", entityEmpty && after == entityBefore + 1, "camera still, an entity put in an empty section 40 blocks"
                        + " ahead: sections in OptiFine's entity list " + entityBefore + " -> " + after + " (only sections holding entities;"
                        + " the section was empty before: " + entityEmpty + ")");
                break;
            }
            case 478:
                entityDistance = mc.gameSettings.renderDistanceChunks;
                mc.gameSettings.renderDistanceChunks = entityDistance > 4 ? entityDistance - 2 : entityDistance + 2;
                mc.renderGlobal.loadRenderers();
                corvid.feature.ChunkSearch.entities(false);
                break;
            case 484:
                corvid.feature.ChunkSearch.entities(false);
                result("entity-sections-reload", corvid.feature.ChunkSearch.working(), "render distance " + entityDistance + " -> "
                        + mc.gameSettings.renderDistanceChunks + ", entity list made again before and after the next search: section search still on "
                        + corvid.feature.ChunkSearch.working());
                mc.gameSettings.renderDistanceChunks = entityDistance;
                mc.renderGlobal.loadRenderers();
                break;
            case 486:
                tintAccent = Modules.theme.accentColor.argb();
                tintDecoded = corvid.theme.Tint.decoded;
                tintRecoloured = corvid.theme.Tint.recoloured;
                break;
            case 487: case 489: case 491: case 493: case 495: case 497: {
                int[] colours = {0xFF2080FF, 0xFF20D040, 0xFFE0A020};
                Modules.theme.accentColor.set(0xFFFFFFFFL & colours[(step - 487) / 2 % 3]);
                corvid.theme.Tint.of(TINT_ART);
                break;
            }
            case 488: case 490: case 492: case 494: case 496: case 498:
                corvid.theme.Tint.of(TINT_ART);
                break;
            case 400: {
                java.util.List<Module> listed = new java.util.ArrayList<>();
                for (Module m : Modules.all) {
                    if (m.listed) {
                        listed.add(m);
                    }
                }
                starred = listed.get(listed.size() - 1);
                starred.favourite = true;
                mc.displayGuiScreen(new net.minecraft.client.gui.GuiIngameMenu());
                break;
            }
            case 403:
                for (net.minecraft.client.gui.GuiButton b : screenButtons(mc.currentScreen)) {
                    if (b.id == corvid.theme.TitleScreen.MODS) {
                        call(mc.currentScreen, net.minecraft.client.gui.GuiScreen.class, 3, b.xPosition + 5, b.yPosition + 5, 0);
                    }
                }
                break;
            case 406: {
                Object first = null;
                try {
                    java.lang.reflect.Field f = MenuScreen.class.getDeclaredField("shown");
                    f.setAccessible(true);
                    first = ((java.util.List<?>) f.get(mc.currentScreen)).get(0);
                } catch (ReflectiveOperationException | RuntimeException e) {
                    System.out.println("[corvid] favourite check " + e);
                }
                screenshot("corvid-favourite.png");
                result("favourite-first", first == starred, "starred " + starred.name + ", first in the list: "
                        + (first == null ? "-" : ((Module) first).name));
                starred.favourite = false;
                menuFromPause = mc.currentScreen instanceof MenuScreen;
                call(mc.currentScreen, MenuScreen.class, 2, (char) 27, org.lwjgl.input.Keyboard.KEY_ESCAPE);
                break;
            }
            case 407:
                mc.displayGuiScreen(new net.minecraft.client.gui.GuiIngameMenu());
                break;
            case 408:
                for (net.minecraft.client.gui.GuiButton b : screenButtons(mc.currentScreen)) {
                    if (b.id == corvid.theme.TitleScreen.SERVERS) {
                        call(mc.currentScreen, net.minecraft.client.gui.GuiScreen.class, 3, b.xPosition + 5, b.yPosition + 5, 0);
                    }
                }
                break;
            case 409: {
                boolean list = mc.currentScreen instanceof net.minecraft.client.gui.GuiMultiplayer;
                ExtraEvents.escapeToPause(mc.currentScreen);
                result("servers-esc-to-pause", list && mc.currentScreen instanceof net.minecraft.client.gui.GuiIngameMenu,
                        "Server List from the pause menu " + (list ? "opened" : "did not open") + "; after Esc: "
                        + (mc.currentScreen == null ? "the game" : mc.currentScreen.getClass().getSimpleName()));
                break;
            }
            case 410:
                mc.displayGuiScreen(new MenuScreen(null));
                break;
            case 413: {
                java.util.List<?> list = menuList();
                starTarget = (Module) list.get(2);
                enabledBefore = new java.util.HashMap<>();
                for (Module m : Modules.all) {
                    enabledBefore.put(m, m.enabled());
                }
                clickStar(2);
                break;
            }
            case 416:
                starredFirst = starTarget.favourite && menuList().get(0) == starTarget;
                screenshot("corvid-star.png");
                clickStar(0);
                break;
            case 419: {
                java.util.List<String> changed = new java.util.ArrayList<>();
                for (Module m : Modules.all) {
                    if (enabledBefore.get(m) != m.enabled()) {
                        changed.add(m.name);
                    }
                }
                screenshot("corvid-unstar.png");
                result("favourite-star", starredFirst && !starTarget.favourite && changed.isEmpty(), starTarget.name + " starred and first: "
                        + starredFirst + ", unstarred: " + !starTarget.favourite + ", modules switched by the clicks: " + changed);
                mc.displayGuiScreen(null);
                break;
            }
            case 421:
                marketDeleteCheck();
                break;
            case 430:
                result("menu-esc-to-game", menuFromPause && mc.currentScreen == null, "Mods from the pause menu "
                        + (menuFromPause ? "opened" : "did not open") + "; after Esc: "
                        + (mc.currentScreen == null ? "the game" : mc.currentScreen.getClass().getSimpleName()));
                break;
            case 431:
                mc.displayGuiScreen(new MenuScreen(null));
                break;
            case 434:
                clickTab(84 + 40);
                break;
            case 436:
                switchedOpen[0] = alreadyOpen(mc.currentScreen);
                clickTab(40);
                break;
            case 438:
                switchedOpen[1] = alreadyOpen(mc.currentScreen);
                result("tab-switch", switchedOpen[0] && switchedOpen[1], "Mods to Settings "
                        + (switchedOpen[0] ? "kept the window" : "opened it again") + ", Settings to Mods "
                        + (switchedOpen[1] ? "kept the window" : "opened it again"));
                mc.displayGuiScreen(null);
                break;
            case 440:
                pauseTitlesBefore = corvid.theme.TitleScreen.pauseTitles;
                mc.displayGuiScreen(new net.minecraft.client.gui.GuiIngameMenu());
                break;
            case 443: {
                boolean hidden = true;
                int backY = 0, added = 0;
                String quit = "", options = "";
                for (net.minecraft.client.gui.GuiButton b : screenButtons(mc.currentScreen)) {
                    if (b.id == 5 || b.id == 6 || b.id == 12) {
                        hidden &= !b.visible;
                    }
                    if (b.id == 1) {
                        quit = b.displayString;
                    }
                    if (b.id == 0) {
                        options = b.displayString;
                    }
                    if (b.id == 4) {
                        backY = b.yPosition;
                    }
                    if (b.id == corvid.theme.TitleScreen.MODS || b.id == corvid.theme.TitleScreen.SERVERS || b.id == corvid.theme.TitleScreen.OPTIONS) {
                        added++;
                    }
                }
                int titles = corvid.theme.TitleScreen.pauseTitles - pauseTitlesBefore;
                screenshot("corvid-pause-menu.png");
                int wantY = Math.max(mc.currentScreen.height / 4 + 8, mc.currentScreen.height / 2 - 40);
                boolean corner = false;
                for (net.minecraft.client.gui.GuiButton b : screenButtons(mc.currentScreen)) {
                    corner |= "Corvid".equals(b.displayString);
                }
                result("pause-menu", !corner && hidden && added == 3 && options.equals("MC Options") && titles > 0 && quit.equals("Save and Quit") && backY == wantY,
                        "Achievements, Statistics, Mod Options " + (hidden ? "hidden" : "shown") + ", Mods / Server List / Corvid Options "
                        + added + " of 3, \"" + options + "\", Corvid title drawn "
                        + titles + " times, quit button \"" + quit + "\", Back to Game at y " + backY + " of " + mc.currentScreen.height
                        + " (want " + wantY + ")");
                mc.displayGuiScreen(null);
                break;
            }
            case 446: {
                java.util.Map<String, Setting> fog = new java.util.HashMap<>();
                for (Setting st : Modules.fog.settings) {
                    fog.put(st.id, st);
                }
                boolean fogWas = Modules.fog.enabled();
                double[] was = {fog.get("override").get(), fog.get("density").get(), fog.get("values").get(), fog.get("color").get()};
                Modules.fog.setEnabled(true);
                fog.get("color").set(0xFFFFFFFFL);
                int ofFogWas = optiFineInt("ofFogType");
                setOptiFineInt("ofFogType", 3);
                fog.get("override").set(1);
                Modules.fog.tick();
                boolean refused = !fog.get("override").on();
                setOptiFineInt("ofFogType", 2);
                fog.get("override").set(1);
                fog.get("density").set(100);
                Modules.fog.render(0, 100);
                float thick = org.lwjgl.opengl.GL11.glGetFloat(org.lwjgl.opengl.GL11.GL_FOG_END);
                fog.get("density").set(0);
                Modules.fog.render(0, 100);
                float thin = org.lwjgl.opengl.GL11.glGetFloat(org.lwjgl.opengl.GL11.GL_FOG_END);
                setOptiFineInt("ofFogType", ofFogWas);
                fog.get("values").set(1);
                Modules.fog.colour(0.4f, 0.5f, 0.6f, 0);
                fog.get("values").set(0);
                mc.thePlayer.addPotionEffect(new net.minecraft.potion.PotionEffect(net.minecraft.potion.Potion.nightVision.id, 400));
                float[] lifted = Modules.fog.colour(0.4f / 0.6f, 0.5f / 0.6f, 1f, 0);
                fog.get("values").set(1);
                float[] undone = Modules.fog.colour(0.4f / 0.6f, 0.5f / 0.6f, 1f, 0);
                mc.thePlayer.removePotionEffectClient(net.minecraft.potion.Potion.nightVision.id);
                fog.get("override").set(was[0]);
                fog.get("density").set(was[1]);
                fog.get("values").set(was[2]);
                fog.get("color").set(was[3]);
                Modules.fog.setEnabled(fogWas);
                boolean back = Math.abs(lifted[0] - 1) < 0.01f && Math.abs(undone[0] - 0.6f) < 0.01f;
                java.util.List<String> ids = new java.util.ArrayList<>();
                for (Setting st : Modules.fog.settings) {
                    ids.add(st.id);
                }
                result("fog-customizer", refused && thick < 15 && thin > 150 && back && fog.get("color").opaque
                        && ids.equals(java.util.Arrays.asList("override", "density", "color", "values")),
                        "settings " + ids + "; override refused with OptiFine fog off: " + refused + "; fog ends at " + thick + " (density 100) and " + thin + " (density 0) of 100; white fog with night vision "
                        + lifted[0] + ", with Override vanilla fog values " + undone[0] + " (want 1 and 0.6)");
                break;
            }
            case 449:
                mc.displayGuiScreen(new net.minecraftforge.fml.client.GuiModList(null));
                break;
            case 450:
                ((net.minecraftforge.fml.client.GuiModList) mc.currentScreen).selectModIndex(0);
                break;
            case 452: {
                boolean found = false;
                for (net.minecraft.client.gui.GuiButton b : screenButtons(mc.currentScreen)) {
                    found |= b.id == 21;
                }
                screenshot("corvid-mod-list.png");
                result("mods-no-disable", !found, "Mods list Disable button, after a mod was clicked: " + (found ? "still in the list" : "gone"));
                mc.displayGuiScreen(null);
                break;
            }
            case 612:
            case 613:
            case 614:
            case 615:
            case 616:
                worldLoad(step);
                break;
            case 618:
                resourceReload();
                break;
            case 609:
                qualityClicks();
                break;
            case 610:
                qualityCheck();
                break;
            case 611:
                blockTablesCheck();
                break;
            case 601:
                naturalAndShaders();
                break;
            case 936:
                shaderOptions();
                break;
            case 600:
                skinLayersSetup();
                break;
            case 608:
                skinLayersCheck();
                break;
            case 455: {
                if (ONLY == null) {
                    break;
                }
                // Joining a server unloads this world, so it ends a run of only the chosen steps, like Save and Quit ends a full one.
                int before = corvid.theme.Menus.worldsLeft;
                mc.displayGuiScreen(new net.minecraft.client.multiplayer.GuiConnecting(new net.minecraft.client.gui.GuiMainMenu(), mc,
                        new net.minecraft.client.multiplayer.ServerData("Self test", "127.0.0.1:1", false)));
                result("server-list-join", corvid.theme.Menus.worldsLeft - before == 1 && mc.theWorld == null && mc.getIntegratedServer() == null,
                        "joining from the world: left it first " + (corvid.theme.Menus.worldsLeft - before) + " time(s), world "
                        + (mc.theWorld == null ? "unloaded" : "still loaded") + ", integrated server " + (mc.getIntegratedServer() == null ? "stopped" : "running"));
                return true;
            }
            case 499: {
                int decoded = corvid.theme.Tint.decoded - tintDecoded, recoloured = corvid.theme.Tint.recoloured - tintRecoloured;
                Modules.theme.accentColor.set(0xFFFFFFFFL & tintAccent);
                result("art-colour-cache", decoded <= 1 && recoloured >= 3, "accent changed 6 times: the emblem decoded " + decoded
                        + " times, recoloured " + recoloured + " times");
                break;
            }
            case 1618:
            case 1630:
            case 1650:
            case 1670:
            case 1680:
            case 1690:
            case 1699:
                slimes(step);
                break;
            case 700: {
                final int px = (int) Math.floor(mc.thePlayer.posX), py = (int) Math.floor(mc.thePlayer.posY),
                        pz = (int) Math.floor(mc.thePlayer.posZ);
                final net.minecraft.server.MinecraftServer server = mc.getIntegratedServer();
                server.addScheduledTask(new Runnable() {
                    public void run() {
                        net.minecraft.world.WorldServer w = server.worldServerForDimension(0);
                        net.minecraft.item.Item[] armor = {net.minecraft.init.Items.diamond_boots, net.minecraft.init.Items.diamond_leggings,
                            net.minecraft.init.Items.diamond_chestplate, net.minecraft.init.Items.diamond_helmet};
                        for (int i = 0; i < 20; i++) {
                            net.minecraft.entity.monster.EntityZombie zombie = new net.minecraft.entity.monster.EntityZombie(w);
                            for (int slot = 0; slot < 4; slot++) {
                                net.minecraft.item.ItemStack stack = new net.minecraft.item.ItemStack(armor[slot]);
                                stack.addEnchantment(net.minecraft.enchantment.Enchantment.protection, 4);
                                zombie.setCurrentItemOrArmor(slot + 1, stack);
                            }
                            net.minecraft.nbt.NBTTagCompound tag = new net.minecraft.nbt.NBTTagCompound();
                            zombie.writeToNBT(tag);
                            tag.setBoolean("NoAI", true);
                            tag.setBoolean("PersistenceRequired", true);
                            zombie.readFromNBT(tag);
                            zombie.setPosition(px - 4.5 + (i % 10), py, pz + 2 + (i / 10) * 0.8);
                            w.spawnEntityInWorld(zombie);
                        }
                    }
                });
                break;
            }
            case 740:
                fpsStart();
                GlCount.reset();
                break;
            case 840:
            case 940:
            case 1040:
            case 1140: {
                int n = (step - 840) / 100;
                glint[n] = fpsEnd();
                if (n == 0) {
                    GlCount.dump("20 zombies in enchanted armour");
                }
                if (n == 3) {
                    Modules.visuals.fastGlint.set(0);
                    screenshot("corvid-glint.png");
                    File[] profiles = new File(mc.mcDataDir, "corvid/profiles").listFiles();
                    result("profile", Profiler.started > 0 || profiles != null && profiles.length > 0, Profiler.started + " FPS profiles started, "
                            + (profiles == null ? 0 : profiles.length) + " saved");
                    result("glint", Failures.count == 0, String.format("20 zombies in enchanted armour, 5 s each: glint twice %.0f and"
                            + " %.0f fps, once %.0f and %.0f", glint[0], glint[2], glint[1], glint[3]));
                    result("armor-textures", corvid.feature.ArmorTextures.reused > 0, corvid.feature.ArmorTextures.reused
                            + " armour texture names reused instead of formatted again");
                    result("unheard-events", corvid.feature.OptiFineCalls.unheardEvents > 0, corvid.feature.OptiFineCalls.unheardEvents
                            + " OptiFine events nobody listens to not built");
                    net.minecraft.entity.monster.EntityZombie named = new net.minecraft.entity.monster.EntityZombie(mc.theWorld);
                    String unnamed = corvid.feature.Watchers.corpseName(named);
                    named.setCustomNameTag("Dinnerbone");
                    result("dinnerbone", unnamed == null && corvid.feature.Watchers.corpseName(named).equals("Dinnerbone")
                            && corvid.feature.Watchers.corpseName(mc.thePlayer).equals(mc.thePlayer.getName()),
                            "unnamed mob skipped, a mob named Dinnerbone and the player still checked");
                    break;
                }
                Modules.visuals.fastGlint.set(n % 2 == 0 ? 1 : 0);
                fpsStart();
                break;
            }
            case 1150:
                scene(0);
                break;
            case 1200:
                profile = profileStart();
                fpsStart();
                break;
            case 1300:
                scenes[0] = fpsEnd();
                profileEnd(profile, "corvid-items.jfr");
                screenshot("corvid-items.png");
                Modules.visuals.itemCache.set(0);
                fpsStart();
                break;
            case 1340:
                screenshot("corvid-items-vanilla.png");
                break;
            case 1400:
                scenes[3] = fpsEnd();
                Modules.visuals.itemCache.set(1);
                scene(1);
                break;
            case 1450:
                profile = profileStart();
                fpsStart();
                break;
            case 1550:
                scenes[1] = fpsEnd();
                profileEnd(profile, "corvid-names.jfr");
                screenshot("corvid-names.png");
                scene(2);
                break;
            case 1600:
                fpsStart();
                GlCount.reset();
                break;
            case 1700:
                scenes[2] = fpsEnd();
                GlCount.dump("the world, no mobs");
                result("scenes", Failures.count == 0, String.format("5 s each: 100 dropped stacks %.0f fps (%.0f without"
                        + " Cached Item Models, %d models cached), 30 named mobs %.0f, nothing %.0f", scenes[0], scenes[3],
                        corvid.feature.ItemModelCache.size(), scenes[1], scenes[2]));
                scene(3);
                break;
            case 1760:
                // Minecraft's font, as most players have it: the name tags are batched from its letters.
                if (searchWaits == 0) {
                    lobbyHd = Modules.hdFont.enabled();
                    Modules.hdFont.setEnabled(false);
                    Modules.visuals.fastTags.set(1);
                    Modules.visuals.culling.set(1);
                    corvid.feature.NameTags.lastTags = 0;
                }
                // The stands' chunks are drawn some time after they are made (at once in a full run, later in a quick one).
                if (corvid.feature.NameTags.lastTags < 50 && searchWaits++ < 600) {
                    this.step--;
                    break;
                }
                searchWaits = 0;
                fpsStart();
                GlCount.reset();
                corvid.feature.NameTags.entityNanos = corvid.feature.NameTags.entityFrames = 0;
                break;
            case 1860:
                lobby[0] = fpsEnd();
                GlCount.dump("lobby, 1000 armour stands");
                lobby[2] = corvid.feature.Culling.hiddenCount;
                lobby[4] = corvid.feature.NameTags.lastTags;
                entityMs[0] = corvid.feature.NameTags.entityNanos / 1e6 / Math.max(1, corvid.feature.NameTags.entityFrames);
                corvid.feature.NameTags.entityNanos = corvid.feature.NameTags.entityFrames = 0;
                screenshot("corvid-lobby.png");
                Modules.visuals.fastTags.set(0);
                fpsStart();
                break;
            case 1900:
                screenshot("corvid-lobby-vanilla-tags.png");
                break;
            case 1960:
                lobby[3] = fpsEnd();
                entityMs[1] = corvid.feature.NameTags.entityNanos / 1e6 / Math.max(1, corvid.feature.NameTags.entityFrames);
                Modules.visuals.fastTags.set(1);
                Modules.visuals.culling.set(0);
                fpsStart();
                break;
            case 2060:
                lobby[1] = fpsEnd();
                Modules.visuals.culling.set(1);
                Modules.hdFont.setEnabled(lobbyHd);
                result("lobby", Failures.count == 0, String.format("1000 armour stands, 5 s each: %.0f fps (%.0f left out by Entity Culling,"
                        + " %.0f name tags in one batch), %.0f with vanilla name tags, %.0f without Entity Culling; worn heads' skins looked"
                        + " up off the client thread: %s; drawing the entities took %.2f ms a frame, %.2f with vanilla name tags", lobby[0], lobby[2],
                        lobby[4], lobby[3], lobby[1], corvid.feature.SkullProfiles.counts(), entityMs[0], entityMs[1]));
                String name = corvid.feature.DisplayNames.formatted(mc.thePlayer);
                result("display-names", corvid.feature.DisplayNames.reused > 0 && name.equals(mc.thePlayer.getDisplayName().getFormattedText()),
                        corvid.feature.DisplayNames.reused + " names over heads reused within their tick, the player's \"" + name + "\" as vanilla");
                scene(2);
                // The game's framebuffers off, as with Use Framebuffers off or OptiFine's Fast Render.
                mc.gameSettings.fboEnable = false;
                break;
            case 2080:
                fpsStart();
                corvid.HudCache.pictures = corvid.HudCache.frames = 0;
                break;
            case 2130:
                screenshot("corvid-hud-nofbo.png");
                break;
            case 2180:
                noFbo[0] = fpsEnd();
                pictures = corvid.HudCache.pictures + " pictures for " + corvid.HudCache.frames + " frames";
                Modules.visuals.hudCache.set(0);
                fpsStart();
                break;
            case 2280:
                noFbo[1] = fpsEnd();
                Modules.visuals.hudCache.set(1);
                mc.gameSettings.fboEnable = true;
                result("hud-no-framebuffers", Failures.count == 0, String.format("the game's framebuffers off, 5 s each: GUI Pre Render"
                        + " %.0f fps (%s), HUD drawn directly %.0f", noFbo[0], pictures, noFbo[1]));
                break;
            case 2290:
            case 2310:
            case 2330:
                mc.thePlayer.rotationYaw = 180;
                scene(4);
                break;
            case 2298:
                screenshot("corvid-eggs.png");
                projectiles("corvid-eggs.png");
                break;
            case 2300:
                Modules.visuals.itemCache.set(0);
                break;
            case 2318:
                screenshot("corvid-eggs-nocache.png");
                projectiles("corvid-eggs-nocache.png");
                break;
            case 2320:
                Modules.visuals.itemCache.set(1);
                Modules.visuals.culling.set(0);
                break;
            case 2338:
                screenshot("corvid-eggs-noculling.png");
                projectiles("corvid-eggs-noculling.png");
                break;
            case 2340:
                Modules.visuals.culling.set(1);
                mc.thePlayer.rotationYaw = 0;
                break;
            case 2350: {
                // A biome border along the player's x on the client's chunks: jungle to the left, desert to the right.
                int bx = (int) Math.floor(mc.thePlayer.posX), cx = bx >> 4, cz = (int) Math.floor(mc.thePlayer.posZ) >> 4;
                for (int x = cx - 4; x <= cx + 4; x++) {
                    for (int z = cz - 4; z <= cz + 4; z++) {
                        byte[] biomes = mc.theWorld.getChunkFromChunkCoords(x, z).getBiomeArray();
                        for (int i = 0; i < 256; i++) {
                            biomes[i] = (byte) ((x << 4) + (i & 15) < bx ? 21 : 2);
                        }
                    }
                }
                mc.thePlayer.rotationPitch = 50;
                Modules.visuals.biomeBlend.set(0);
                break;
            }
            case 2372:
                screenshot("corvid-biome-0.png");
                break;
            case 2374:
                Modules.visuals.biomeBlend.set(7);
                break;
            case 2396:
                screenshot("corvid-biome-7.png");
                break;
            case 2398:
                Modules.visuals.biomeBlend.set(2);
                mc.thePlayer.rotationPitch = 0;
                break;
            case 2410:
                // The view changes on every frame, as in a fight, so the visible sections are looked for on every frame.
                mc.displayGuiScreen(null);
                mc.thePlayer.rotationPitch = 10;
                Events.spin = 3;
                corvid.feature.OptiFineCalls.maxCache = true;
                corvid.feature.OptiFineCalls.maxScans = 0;
                fpsStart();
                cpuStart();
                break;
            case 2440:
            case 2470:
            case 2500:
                turningCpu[(step - 2440) / 30] = cpuEnd();
                turningScans[(step - 2440) / 30] = corvid.feature.OptiFineCalls.maxScans;
                corvid.feature.OptiFineCalls.maxScans = 0;
                turning[(step - 2440) / 30] = fpsEnd();
                corvid.feature.OptiFineCalls.maxCache = !corvid.feature.OptiFineCalls.maxCache;
                fpsStart();
                cpuStart();
                break;
            case 2530:
                turningCpu[3] = cpuEnd();
                turningScans[3] = corvid.feature.OptiFineCalls.maxScans;
                turning[3] = fpsEnd();
                corvid.feature.OptiFineCalls.maxCache = true;
                result("turning", Failures.count == 0 && turningScans[2] * 10 < turningScans[1], String.format("camera turning every frame,"
                        + " 1.5 s each: highest section kept 50 ms %.0f and %.0f fps (%.0f and %.0f us of client thread CPU a frame,"
                        + " %d and %d chunk scans), OptiFine's scan on every frame %.0f and %.0f (%.0f and %.0f us, %d and %d scans)",
                        turning[0], turning[2], turningCpu[0], turningCpu[2], turningScans[0], turningScans[2], turning[1], turning[3],
                        turningCpu[1], turningCpu[3], turningScans[1], turningScans[3]));
                corvid.feature.ChunkSearch.enabled = false;
                fpsStart();
                cpuStart();
                break;
            case 2560:
                searchFps[0] = fpsEnd();
                searchCpu[0] = cpuEnd();
                corvid.feature.ChunkSearch.enabled = true;
                fpsStart();
                cpuStart();
                break;
            case 2590:
                searchFps[1] = fpsEnd();
                searchCpu[1] = cpuEnd();
                corvid.feature.ChunkSearch.columns = true;
                corvid.feature.ChunkSearch.check = true;
                break;
            case 2600: {
                corvid.feature.ChunkSearch.check = false;
                Events.spin = 0;
                long checked = corvid.feature.ChunkSearch.checkedFrames, missing = corvid.feature.ChunkSearch.missing;
                result("section-search", Failures.count == 0 && checked > 0 && missing == 0 && corvid.feature.ChunkSearch.mapped == 0
                        && corvid.feature.ChunkSearch.quick > 0 && corvid.feature.ChunkSearch.layersServed > 0
                        && corvid.feature.ChunkSearch.layerMismatch == 0, String.format("camera turning every frame,"
                        + " 1.5 s each: OptiFine's search %.0f fps (%.0f us of client thread CPU a frame), sections found once per camera"
                        + " section %.0f fps (%.0f us), %d walks, %d grown from rebuilt sections (%d indexed by identity, %d sections in view without OptiFine's test);"
                        + " %d frames checked against OptiFine's search, %d sections missing; layer lists used %d times, %d differing from"
                        + " the frame's sections", searchFps[0], searchCpu[0], searchFps[1],
                        searchCpu[1], corvid.feature.ChunkSearch.walks, corvid.feature.ChunkSearch.grown, corvid.feature.ChunkSearch.mapped,
                        corvid.feature.ChunkSearch.quick,
                        checked, missing, corvid.feature.ChunkSearch.layersServed, corvid.feature.ChunkSearch.layerMismatch));
                break;
            }
            case 2602: {
                // A sign in front, and flames in front and behind: the ones behind are not drawn, the sign's text is kept.
                mc.displayGuiScreen(null);
                mc.thePlayer.rotationPitch = 0;
                net.minecraft.util.Vec3 look = mc.thePlayer.getLook(1);
                final net.minecraft.util.BlockPos sign = new net.minecraft.util.BlockPos(mc.thePlayer.posX + look.xCoord * 3, mc.thePlayer.posY, mc.thePlayer.posZ + look.zCoord * 3);
                // Turned to the player, as placing it by hand does: its text faces the camera.
                final int facing = net.minecraft.util.MathHelper.floor_double((mc.thePlayer.rotationYaw + 180.0F) * 16.0F / 360.0F + 0.5D) & 15;
                final net.minecraft.server.MinecraftServer server = mc.getIntegratedServer();
                server.addScheduledTask(new Runnable() {
                    public void run() {
                        net.minecraft.world.WorldServer w = server.worldServerForDimension(0);
                        w.setBlockState(sign, net.minecraft.init.Blocks.standing_sign.getDefaultState()
                                .withProperty(net.minecraft.block.BlockStandingSign.ROTATION, facing));
                        net.minecraft.tileentity.TileEntity te = w.getTileEntity(sign);
                        if (te instanceof net.minecraft.tileentity.TileEntitySign) {
                            ((net.minecraft.tileentity.TileEntitySign) te).signText[0] = new net.minecraft.util.ChatComponentText("Corvid");
                            ((net.minecraft.tileentity.TileEntitySign) te).signText[1] = new net.minecraft.util.ChatComponentText("\u00a7csign test");
                            w.markBlockForUpdate(sign);
                        }
                    }
                });
                net.minecraft.client.particle.IParticleFactory flame = new net.minecraft.client.particle.EntityFlameFX.Factory();
                for (int i = 0; i < 50; i++) {
                    for (int side = -1; side <= 1; side += 2) {
                        double d = side * (4 + i * 0.1);
                        mc.effectRenderer.addEffect(flame.getEntityFX(0, mc.theWorld, mc.thePlayer.posX + look.xCoord * d,
                                mc.thePlayer.posY + 1.5, mc.thePlayer.posZ + look.zCoord * d, 0, 0, 0));
                    }
                }
                corvid.feature.Particles.culled = 0;
                corvid.feature.Particles.drawn = 0;
                corvid.feature.SignText.reused = 0;
                break;
            }
            case 2610: {
                long culled = corvid.feature.Particles.culled, drawn = corvid.feature.Particles.drawn, reused = corvid.feature.SignText.reused;
                screenshot("corvid-sign-particles.png");
                result("particles-signs", Failures.count == 0 && culled > 0 && drawn > 0 && reused > 0, String.format("flames in front and"
                        + " behind: %d drawn, %d out of view not drawn; sign lines reused %d times", drawn, culled, reused));
                break;
            }
            case 2620:
                // Paused (nothing moves), looking over the world: solid and cutout drawn by distance, then grouped by region.
                mc.gameSettings.hideGUI = true;
                mc.thePlayer.rotationPitch = 20;
                mc.displayGuiScreen(new net.minecraft.client.gui.GuiScreen() {
                    @Override
                    public boolean doesGuiPauseGame() {
                        return true;
                    }
                });
                corvid.feature.ChunkSearch.regions = false;
                corvid.feature.ChunkSearch.bulk = false;
                corvid.feature.ChunkSearch.translucentBulk = false;
                break;
            case 2622:
                fpsStart();
                break;
            case 2642:
                regionFps[0] = fpsEnd();
                corvid.feature.ChunkSearch.regions = true;
                break;
            case 2644:
                fpsStart();
                break;
            case 2664:
                regionFps[1] = fpsEnd();
                corvid.feature.ChunkSearch.bulk = true;
                corvid.feature.ChunkSearch.bulkServed = 0;
                break;
            case 2666:
                fpsStart();
                break;
            case 2686:
                bulkFps = fpsEnd();
                translucentFps = 0;
                bulkFps = 0;
                break;
            case 2687: case 2688: case 2689: case 2690: case 2691: case 2692: case 2693: case 2694: case 2695: case 2696: case 2697:
                // Taking turns: the two are too close for one second each.
                if (step > 2687) {
                    if (step % 2 == 0) {
                        bulkFps += fpsEnd() / 5;
                    } else {
                        translucentFps += fpsEnd() / 5;
                    }
                }
                corvid.feature.ChunkSearch.translucentBulk = step % 2 == 0 || step == 2697;
                fpsStart();
                break;
            case 2698:
                try {
                    spritesCovered = corvid.feature.ChunkSearch.spritesCovered();
                } catch (Throwable t) {
                    spritesCovered = false;
                }
                break;
            case 2699:
                screenshot("corvid-regions.png");
                mc.displayGuiScreen(null);
                mc.gameSettings.hideGUI = false;
                mc.thePlayer.rotationPitch = 0;
                result("region-groups", Failures.count == 0 && corvid.feature.ChunkSearch.layerMismatch == 0
                        && corvid.feature.ChunkSearch.bulkServed > 0 && spritesCovered, String.format("animated sprites covered: " + spritesCovered + "; "
                        + "1 s each, paused: by distance %.0f fps, grouped by"
                        + " region %.0f fps, each layer's sections handed over at once %.0f fps, translucent too %.0f fps (%d times)", regionFps[0], regionFps[1], bulkFps, translucentFps,
                        corvid.feature.ChunkSearch.bulkServed));
                break;
            case 2700:
                scene(1);
                mc.thePlayer.rotationYaw = 0;
                mc.thePlayer.rotationPitch = 15;
                break;
            case 2730:
                // Paused, no blur: the named mobs' tags with Minecraft's font letter by letter, then batched.
                fontBlur = Modules.menuBlur.enabled();
                fontHd = Modules.hdFont.enabled();
                Modules.menuBlur.setEnabled(false);
                Modules.hdFont.setEnabled(false);
                mc.gameSettings.hideGUI = true;
                mc.displayGuiScreen(new net.minecraft.client.gui.GuiScreen() {
                    @Override
                    public boolean doesGuiPauseGame() {
                        return true;
                    }
                });
                corvid.feature.FontBatch.enabled = false;
                break;
            case 2734:
                screenshot("corvid-font-letters.png");
                fpsStart();
                break;
            case 2764:
                fontFps[0] = fpsEnd();
                corvid.feature.FontBatch.enabled = true;
                corvid.feature.FontBatch.letters = corvid.feature.FontBatch.draws = 0;
                break;
            case 2768:
                screenshot("corvid-font-batched.png");
                fpsStart();
                break;
            case 2798: {
                fontFps[1] = fpsEnd();
                mc.displayGuiScreen(null);
                mc.gameSettings.hideGUI = false;
                Modules.menuBlur.setEnabled(fontBlur);
                Modules.hdFont.setEnabled(fontHd);
                long letters = corvid.feature.FontBatch.letters, draws = corvid.feature.FontBatch.draws;
                result("font-batch", Failures.count == 0 && letters > 0 && draws > 0 && letters > draws * 2, String.format(
                        "30 named mobs, paused, 1.5 s each: letter by letter %.0f fps, batched %.0f fps (%d letters in %d draws);"
                        + " compare corvid-font-letters.png and corvid-font-batched.png", fontFps[0], fontFps[1], letters, draws));
                break;
            }
            case 2810:
                // The same 30 mobs, paused: model parts moved by 0 before and after drawing, then those calls skipped.
                mc.gameSettings.hideGUI = true;
                mc.displayGuiScreen(new net.minecraft.client.gui.GuiScreen() {
                    @Override
                    public boolean doesGuiPauseGame() {
                        return true;
                    }
                });
                Modules.menuBlur.setEnabled(false);
                corvid.feature.SkipIdentity.enabled = false;
                break;
            case 2814:
                screenshot("corvid-identity-off.png");
                fpsStart();
                break;
            case 2844:
                identityFps[0] = fpsEnd();
                corvid.feature.SkipIdentity.enabled = true;
                corvid.feature.SkipIdentity.skipped = 0;
                break;
            case 2848:
                screenshot("corvid-identity-on.png");
                fpsStart();
                break;
            case 2878: {
                identityFps[1] = fpsEnd();
                mc.displayGuiScreen(null);
                mc.gameSettings.hideGUI = false;
                Modules.menuBlur.setEnabled(fontBlur);
                long skipped = corvid.feature.SkipIdentity.skipped;
                result("skip-identity", Failures.count == 0 && skipped > 0, String.format("30 mobs, paused, 1.5 s each: every move"
                        + " %.0f fps, moves by nothing skipped %.0f fps (%d skipped)", identityFps[0], identityFps[1], skipped));
                scene(2);
                break;
            }
            case 2884: {
                // 100 players the tab list does not have (like lobby NPCs), in front, client side only; paused.
                int px = (int) Math.floor(mc.thePlayer.posX), py = (int) Math.floor(mc.thePlayer.posY), pz = (int) Math.floor(mc.thePlayer.posZ);
                for (int i = 0; i < 100; i++) {
                    net.minecraft.client.entity.EntityOtherPlayerMP npc = new net.minecraft.client.entity.EntityOtherPlayerMP(mc.theWorld,
                            new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "Npc" + i));
                    npc.setPositionAndRotation(px - 4.5 + (i % 10), py, pz + 2 + (i / 10) * 0.8, 180, 0);
                    if (i % 2 == 0) {
                        net.minecraft.item.Item[] armor = {net.minecraft.init.Items.diamond_boots, net.minecraft.init.Items.diamond_leggings,
                            net.minecraft.init.Items.diamond_chestplate, net.minecraft.init.Items.diamond_helmet};
                        for (int slot = 0; slot < 4; slot++) {
                            net.minecraft.item.ItemStack piece = new net.minecraft.item.ItemStack(armor[slot]);
                            piece.addEnchantment(net.minecraft.enchantment.Enchantment.protection, 1);
                            npc.setCurrentItemOrArmor(slot + 1, piece);
                        }
                    }
                    mc.theWorld.addEntityToWorld(-5000 - i, npc);
                }
                mc.thePlayer.rotationYaw = 0;
                mc.thePlayer.rotationPitch = 15;
                mc.gameSettings.hideGUI = true;
                mc.displayGuiScreen(new net.minecraft.client.gui.GuiScreen() {
                    @Override
                    public boolean doesGuiPauseGame() {
                        return true;
                    }
                });
                Modules.menuBlur.setEnabled(false);
                corvid.feature.PlayerInfoTick.enabled = false;
                corvid.feature.ModelBatch.enabled = false;
                break;
            }
            case 2888:
                screenshot("corvid-npcs.png");
                fpsStart();
                break;
            case 2918:
                npcFps[0] = fpsEnd();
                corvid.feature.PlayerInfoTick.enabled = true;
                corvid.feature.PlayerInfoTick.skipped = 0;
                break;
            case 2922:
                fpsStart();
                break;
            case 2952:
                npcFps[1] = fpsEnd();
                corvid.feature.ModelBatch.enabled = true;
                corvid.feature.ModelBatch.draws = 0;
                corvid.feature.ModelBatch.parts = 0;
                break;
            case 2954:
                screenshot("corvid-npcs-batched.png");
                fpsStart();
                break;
            case 2984: {
                npcFps[2] = fpsEnd();
                long draws = corvid.feature.ModelBatch.draws, parts = corvid.feature.ModelBatch.parts;
                mc.displayGuiScreen(null);
                mc.gameSettings.hideGUI = false;
                Modules.menuBlur.setEnabled(fontBlur);
                for (int i = 0; i < 100; i++) {
                    mc.theWorld.removeEntityFromWorld(-5000 - i);
                }
                long skipped = corvid.feature.PlayerInfoTick.skipped;
                result("npc-lookups", Failures.count == 0 && skipped > 0, String.format("100 players without a tab entry, paused, 1.5 s"
                        + " each: looked up every call %.0f fps, once a tick %.0f fps (%d lookups skipped)", npcFps[0], npcFps[1], skipped));
                result("model-batch", Failures.count == 0 && draws > 0, String.format("same players, half in enchanted armour: model"
                        + " parts one by one %.0f fps, in one draw each %.0f fps (%d parts in %d draws)", npcFps[1], npcFps[2], parts, draws));
                break;
            }
            case 2986: {
                // A world border on every side, 150 blocks long walls in view as on Bed Wars maps, the nearest 12 blocks
                // ahead over open ground; first drawn block by block.
                net.minecraft.world.border.WorldBorder border = mc.theWorld.getWorldBorder();
                border.setCenter(Math.floor(mc.thePlayer.posX), Math.floor(mc.thePlayer.posZ) - 138);
                border.setTransition(300);
                mc.thePlayer.rotationYaw = 180;
                mc.thePlayer.rotationPitch = 0;
                corvid.feature.BorderQuads.step = 1;
                break;
            }
            case 2990:
                screenshot("corvid-border-vanilla.png");
                fpsStart();
                break;
            case 3020:
                borderFps[0] = fpsEnd();
                corvid.feature.BorderQuads.step = Double.POSITIVE_INFINITY;
                break;
            case 3022:
                screenshot("corvid-border.png");
                fpsStart();
                break;
            case 3052: {
                borderFps[1] = fpsEnd();
                mc.theWorld.getWorldBorder().setCenter(0, 0);
                mc.theWorld.getWorldBorder().setTransition(6.0E7);
                result("border-quads", Failures.count == 0, String.format("world border 12 blocks ahead, 1.5 s each: block by block"
                        + " %.0f fps, one quad a wall %.0f fps; compare corvid-border-vanilla.png and corvid-border.png", borderFps[0], borderFps[1]));
                break;
            }
            case 3053: {
                corvid.feature.CorvidUsers.testRoundTrip();
                // Three players ahead: alonee (developer), a Corvid user and someone without Corvid; the tab list held open.
                int px = (int) Math.floor(mc.thePlayer.posX), py = (int) Math.floor(mc.thePlayer.posY), pz = (int) Math.floor(mc.thePlayer.posZ);
                String[] names = {"alonee", "CorvidFriend", "Stranger"};
                java.util.UUID[] ids = {java.util.UUID.fromString("3f6a0e0c-dba4-4f95-8446-4fd124e13749"), java.util.UUID.randomUUID(),
                    java.util.UUID.randomUUID()};
                corvid.feature.CorvidUsers.addForTest(ids[1], 0x33AAFF);
                // The stranger was given a rank, known only by Mojang's UUID; the unknown rank and the taken one show nothing.
                corvid.feature.Ranks.offer("[{\"name\":\"Someone\",\"rank\":\"tester\",\"uuid\":\"" + ids[2].toString().replace("-", "")
                        + "\"},{\"name\":\"Gone\",\"rank\":\"none\"},{\"name\":\"Later\",\"rank\":\"king\"},{\"name\":\"Lucky\",\"rank\":\"vip\"}]");
                result("ranks", corvid.feature.CorvidUsers.tabSuffix(ids[2]).equals(" \u00a7b(tester)") && corvid.feature.CorvidUsers.isDev(ids[0])
                        && corvid.feature.CorvidUsers.rank(ids[1]) == null && "vip".equals(corvid.feature.CorvidUsers.rank(offlineId("Lucky")))
                        && corvid.feature.CorvidUsers.rank(offlineId("Gone")) == null && corvid.feature.CorvidUsers.rank(offlineId("Later")) == null,
                        "alonee dev, the stranger tester, Lucky vip by name, a taken and an unknown rank nothing");
                for (int i = 0; i < 3; i++) {
                    net.minecraft.client.entity.EntityOtherPlayerMP npc = new net.minecraft.client.entity.EntityOtherPlayerMP(mc.theWorld,
                            new com.mojang.authlib.GameProfile(ids[i], names[i]));
                    npc.setPositionAndRotation(px - 1.5 + i * 1.5, py, pz + 4, 180, 0);
                    mc.theWorld.addEntityToWorld(-6000 - i, npc);
                }
                mc.thePlayer.rotationYaw = 0;
                mc.thePlayer.rotationPitch = 10;
                net.minecraft.scoreboard.Scoreboard board = mc.theWorld.getScoreboard();
                board.setObjectiveInDisplaySlot(0, board.addScoreObjective("corvidtest", net.minecraft.scoreboard.IScoreObjectiveCriteria.DUMMY));
                // A Bed Wars sidebar: team rows that end in a letter from a unicode page (beds alive and lost).
                net.minecraft.scoreboard.ScoreObjective side = board.addScoreObjective("corvidside", net.minecraft.scoreboard.IScoreObjectiveCriteria.DUMMY);
                side.setDisplayName("\u00a7e\u00a7lBED WARS");
                String[] rows = {"\u00a7cR \u00a7fRed: \u00a7a\u2714", "\u00a79B \u00a7fBlue: \u00a7c\u2718", "\u00a7fW \u00a7fWhite: \u00a7a\u2714 \u00a77(You)",
                    "Kills: \u00a7a0"};
                for (int i = 0; i < rows.length; i++) {
                    board.getValueFromObjective(rows[i], side).setScorePoints(rows.length - i);
                }
                board.setObjectiveInDisplaySlot(1, side);
                corvid.feature.FontBatch.enabled = false;
                net.minecraft.client.settings.KeyBinding.setKeyBindState(mc.gameSettings.keyBindPlayerList.getKeyCode(), true);
                corvid.feature.CorvidUsers.tabBadges = corvid.feature.CorvidUsers.tagBadges = corvid.feature.CorvidUsers.devBadges = 0;
                break;
            }
            case 3055:
                screenshot("corvid-sidebar-vanilla.png");
                break;
            case 3056:
                corvid.feature.FontBatch.enabled = true;
                break;
            case 3058:
                screenshot("corvid-users.png");
                break;
            case 3059: {
                if (corvid.feature.CorvidUsers.roundTrip == null && searchWaits++ < 400) {
                    this.step--;
                    break;
                }
                searchWaits = 0;
                net.minecraft.client.settings.KeyBinding.setKeyBindState(mc.gameSettings.keyBindPlayerList.getKeyCode(), false);
                net.minecraft.scoreboard.Scoreboard board = mc.theWorld.getScoreboard();
                board.removeObjective(board.getObjective("corvidtest"));
                board.removeObjective(board.getObjective("corvidside"));
                for (int i = 0; i < 3; i++) {
                    mc.theWorld.removeEntityFromWorld(-6000 - i);
                }
                long tab = corvid.feature.CorvidUsers.tabBadges, tags = corvid.feature.CorvidUsers.tagBadges, dev = corvid.feature.CorvidUsers.devBadges;
                Boolean trip = corvid.feature.CorvidUsers.roundTrip;
                result("corvid-users", Failures.count == 0 && tab > 0 && tags > 0 && dev > 0 && Boolean.TRUE.equals(trip), String.format(
                        "badges drawn: %d in the tab list, %d on name tags, %d of them gold; post to the ntfy test topic came back: %s;"
                        + " see corvid-users.png", tab, tags, dev, trip));
                break;
            }
            case 3061: {
                // As on a Bed Wars map: render distance 12, the camera turning among the blocks.
                skyDistance = mc.gameSettings.renderDistanceChunks;
                mc.gameSettings.renderDistanceChunks = Integer.getInteger("corvid.selftest.distance", 12);
                mc.thePlayer.rotationPitch = 10;
                Events.spin = 3;
                break;
            }
            case 3240:
                skyWalks = corvid.feature.ChunkSearch.walks;
                java.util.Arrays.fill(corvid.feature.ChunkSearch.fillNanos, 0);
                java.util.Arrays.fill(corvid.feature.ChunkSearch.fills, 0);
                corvid.feature.ChunkSearch.keepBits = true;
                corvid.feature.ChunkSearch.markFrames = false;
                corvid.feature.ChunkSearch.hoist = true;
                corvid.feature.ChunkSearch.snapshot = true;
                long[] sn = corvid.feature.ChunkSearch.snapNanos.clone(), sf = corvid.feature.ChunkSearch.snapFills.clone();
                result("section-snapshot", sf[0] > 0 && sf[1] > 0, String.format("ticks taking turns: each section's object read every"
                        + " frame %.1f us a frame (%d), its info and compiled chunk kept until a rebuild %.1f us (%d)",
                        sn[0] / 1e3 / Math.max(1, sf[0]), sf[0], sn[1] / 1e3 / Math.max(1, sf[1]), sf[1]));
                int hoistWrong = corvid.feature.ChunkSearch.hoistMismatches(1000000);
                long[] hn = corvid.feature.ChunkSearch.hoistNanos.clone(), hf = corvid.feature.ChunkSearch.hoistFills.clone();
                result("column-planes", hf[0] > 0 && hf[1] > 0 && hoistWrong == 0, String.format("ticks taking turns: each section's"
                        + " planes worked out whole %.0f us a frame (%d), x and z once per column %.0f us (%d); answers differing in 1000000 random cases %d",
                        hf[0] == 0 ? 0 : hn[0] / 1e3 / hf[0], hf[0], hf[1] == 0 ? 0 : hn[1] / 1e3 / hf[1], hf[1], hoistWrong));
                long[] mn = corvid.feature.ChunkSearch.markNanos.clone(), mf = corvid.feature.ChunkSearch.markFills.clone();
                result("frame-marks", mf[0] > 0 && mf[1] > 0, String.format("ticks taking turns: sections marked with the frame %.0f us a frame (%d),"
                        + " not marked %.0f us (%d)", mf[1] == 0 ? 0 : mn[1] / 1e3 / mf[1], mf[1], mf[0] == 0 ? 0 : mn[0] / 1e3 / mf[0], mf[0]));
                long[] bn = corvid.feature.ChunkSearch.bitsNanos.clone(), bf = corvid.feature.ChunkSearch.bitsFills.clone();
                result("compiled-bits", bf[0] > 0 && bf[1] > 0 && bn[1] / (double) bf[1] < bn[0] / (double) bf[0], String.format(
                        "render distance %d, camera turning, ticks taking turns for 0.9 s: compiled chunks read every frame %.1f us a frame (%d frames), kept by section %.1f us (%d frames)",
                        mc.gameSettings.renderDistanceChunks, bn[0] / 1000.0 / Math.max(1, bf[0]), bf[0], bn[1] / 1000.0 / Math.max(1, bf[1]), bf[1]));
                break;
            case 3280: {
                corvid.feature.ChunkSearch.whole = true;
                Events.spin = 0;
                long[] nanos = corvid.feature.ChunkSearch.fillNanos.clone(), fills = corvid.feature.ChunkSearch.fills.clone();
                mc.gameSettings.renderDistanceChunks = skyDistance;
                result("column-skip", Failures.count == 0 && fills[0] > 0 && fills[1] > 0 && corvid.feature.ChunkSearch.wholeColumns > 0
                        && nanos[1] / (double) fills[1] < nanos[0] / (double) fills[0], String.format(
                        "render distance " + mc.gameSettings.renderDistanceChunks + ", at the ground, camera turning, 8 s to settle, then ticks taking turns for 2 s: sections of"
                        + " columns in view tested one by one %.1f us a frame (%d frames), columns wholly in view taken whole %.1f us (%d frames,"
                        + " %d columns), %d walks", nanos[0] / 1000.0 / Math.max(1, fills[0]), fills[0], nanos[1] / 1000.0 / Math.max(1, fills[1]),
                        fills[1], corvid.feature.ChunkSearch.wholeColumns, corvid.feature.ChunkSearch.walks - skyWalks));
                break;
            }
            case 3282: {
                mc.displayGuiScreen(null);
                corvid.feature.AutoGG gg = Modules.autoGG;
                for (Setting setting : gg.settings) {
                    setting.reset();
                }
                boolean ends = gg.ends("                 1st Killer - Tester - 12") && gg.ends("Winner: Red team")
                        && !gg.ends("<Bob> 1st Killer lol") && !gg.ends("[MVP+] Bob: you won the game?") && !gg.ends("Bob joined the lobby");
                result("autogg", ends, "game end lines found, players' chat and other lines left alone");
                Modules.autoText.setText(0, "Corvid auto text test");
                boolean sent = Modules.autoText.send(0) && mc.ingameGUI.getChatGUI().getSentMessages().contains("Corvid auto text test");
                Modules.autoText.setText(0, "");
                result("auto-text", sent, "message 1 sent and kept in the chat history: " + sent);
                result("chunk-borders", corvid.feature.ChunkBorders.lines > 0, corvid.feature.ChunkBorders.lines + " lines in the last frame");
                Modules.cooldowns.threwPearl();
                Modules.cooldowns.ateApple();
                result("cooldowns", Modules.cooldowns.visible(), "a pearl thrown shows its timer");
                result("shiny-pots", corvid.feature.ShinyPots.drawn > 0, corvid.feature.ShinyPots.drawn + " potion slots drawn with the 1.7 glow");
                boolean visualsOn = Modules.visuals.enabled();
                Modules.visuals.setEnabled(true);
                for (Setting setting : Modules.visuals.settings) {
                    if (setting.id.equals("glass")) {
                        setting.set(1);
                        boolean hidden = corvid.feature.Visuals.block(net.minecraft.init.Blocks.glass.getDefaultState())
                                && corvid.feature.Visuals.block(net.minecraft.init.Blocks.glass_pane.getDefaultState())
                                && !corvid.feature.Visuals.block(net.minecraft.init.Blocks.stained_glass.getDefaultState());
                        setting.set(0);
                        boolean shown = !corvid.feature.Visuals.block(net.minecraft.init.Blocks.glass.getDefaultState());
                        result("clear-glass", hidden && shown, "glass and panes left out when on, team coloured glass kept, all drawn when off");
                    }
                }
                Modules.visuals.setEnabled(visualsOn);
                result("friend-invites", corvid.feature.FriendInvites.check(), "friends kept as name:code, invites from strangers, bad addresses dropped,"
                        + " a friend's invite taken, a post with another code for a friend dropped; a join request and its answer read"
                        + " (a world not open turns the request into an ask)");
                break;
            }
            case 3283:
                if (!moduleTest()) {
                    this.step--;
                    break;
                }
                result("modules", moduleFailed.isEmpty() && moduleRuns > 100, moduleRuns / 3 + " modules, each with every setting at"
                        + " its low end, its high end and default, a frame drawn each time; failed: "
                        + (moduleFailed.isEmpty() ? "none" : String.join(", ", moduleFailed)));
                break;
            case 3284: {
                if (autoTextWait++ < 12) {
                    this.step--;
                    break;
                }
                final boolean[] ran = {false};
                net.minecraftforge.client.ClientCommandHandler.instance.registerCommand(new net.minecraft.command.CommandBase() {
                    @Override
                    public String getCommandName() {
                        return "corvidtestcmd";
                    }

                    @Override
                    public String getCommandUsage(net.minecraft.command.ICommandSender sender) {
                        return "/corvidtestcmd";
                    }

                    @Override
                    public int getRequiredPermissionLevel() {
                        return 0;
                    }

                    @Override
                    public void processCommand(net.minecraft.command.ICommandSender sender, String[] args) {
                        ran[0] = true;
                    }
                });
                Modules.autoText.setText(0, "/corvidtestcmd");
                Modules.autoText.send(0);
                Modules.autoText.setText(0, "");
                result("auto-text-command", ran[0], "a client-side command from another mod run by an Auto Text key: " + ran[0]);
                corvid.feature.FriendInvites.testPost();
                break;
            }
            case 3287:
                if ((corvid.feature.FriendInvites.received == 0 || !corvid.feature.FriendInvites.nameRequestArrived()) && searchWaits++ < 500) {
                    this.step--;
                    break;
                }
                searchWaits = 0;
                result("friend-inbox", corvid.feature.FriendInvites.received > 0, corvid.feature.FriendInvites.received
                        + " messages read back from the player's ntfy inbox");
                break;
            case 3288:
                corvid.feature.FriendInvites.testScreen();
                break;
            case 3289:
                screenshot("corvid-friends.png");
                corvid.gui.FriendsScreen.showTab(1);
                break;
            case 3290:
                screenshot("corvid-friends-messages.png");
                corvid.gui.FriendsScreen.showTab(2);
                break;
            case 3291:
                if (!corvid.feature.FriendInvites.groupHeard() && searchWaits++ < 900) {
                    this.step--;
                    break;
                }
                searchWaits = 0;
                screenshot("corvid-friends-requests.png");
                corvid.gui.FriendsScreen.showTab(3);
                break;
            case 3292:
                screenshot("corvid-friends-groups.png");
                corvid.gui.FriendsScreen.showTab(0);
                result("group-chat", corvid.feature.FriendInvites.groupsMade() && corvid.feature.FriendInvites.groupHeard(), "group made with"
                        + " friends only (strangers, bad ids and a second group of the same name refused), a message posted to its room read back");
                result("messages", corvid.feature.FriendInvites.chatSaved(), "a conversation kept in config/corvid-chats.txt, unread"
                        + " counted until the Messages tab opens it");
                long p2pStart = System.currentTimeMillis();
                boolean clean = corvid.feature.FriendInvites.p2pCheck(0), lossy = corvid.feature.FriendInvites.p2pCheck(0.1);
                String stun = corvid.feature.FriendInvites.stunCheck();
                result("p2p", clean && lossy && stun.startsWith("parsed public"), "2 MB through a punched UDP tunnel came back"
                        + " unchanged with no loss: " + clean + ", with 10% of packets lost: " + lossy + " (" + (System.currentTimeMillis() - p2pStart)
                        + " ms both); STUN: " + stun);
                long holdStart = System.currentTimeMillis();
                result("p2p-hold", corvid.feature.FriendInvites.p2pHoldCheck(), "2 MB through the tunnel to a game that starts reading"
                        + " 3 s late: all of it came back, packets held back meanwhile (" + (System.currentTimeMillis() - holdStart) + " ms)");
                result("chat-compact", corvid.feature.Chats.compactCheck(), "700 saved lines of one conversation shrink to the 200 kept");
                result("ask-and-add", corvid.feature.FriendInvites.askCheck(), "a friend's ask to join is listed and an invite clears it;"
                        + " a stranger's is dropped; a friend added to a group joins its members; a group muted and unmuted; last seen kept"
                        + " and shown as 5 min ago; a cleared conversation is gone");
                result("world-gate", corvid.feature.FriendInvites.worldGate(), "only friends, invited players and you may join your world");
                boolean namer = corvid.feature.FriendInvites.nameRequestArrived();
                result("friends-screen", corvid.feature.FriendInvites.screenDone(), "Friends screen open with a friend's invite to join");
                result("friend-by-name", namer, "a request sent to the player's own name came back through ntfy and Mojang's check");
                result("friend-requests", corvid.feature.FriendInvites.nameCheck(), "codes sealed for one key open only with it; an answer"
                        + " to your request makes a friend, one you did not ask for does not; blocked players dropped; Do not disturb keeps requests");
                break;
            case 3293: {
                // Mobs of every model kind, wolves in each state, paused so both pictures see the same frame.
                net.minecraft.world.World w = mc.theWorld;
                java.util.List<net.minecraft.entity.Entity> mobs = new java.util.ArrayList<net.minecraft.entity.Entity>();
                for (int i = 0; i < 10; i++) {
                    net.minecraft.entity.passive.EntityWolf wolf = new net.minecraft.entity.passive.EntityWolf(w);
                    if (i == 1 || i == 2 || i == 9) {
                        wolf.setTamed(true);
                        wolf.setCollarColor(net.minecraft.item.EnumDyeColor.RED);
                    }
                    wolf.setSitting(i == 2);
                    wolf.setAngry(i == 3);
                    wolf.setGrowingAge(i == 4 ? -24000 : 0);
                    if (i == 5) {
                        wolf.deathTime = 12;
                    }
                    if (i == 6) {
                        wolf.hurtTime = 6;
                        wolf.maxHurtTime = 10;
                    }
                    wolf.setBegging(i == 7);
                    if (i >= 8) {
                        wolf.handleStatusUpdate((byte) 8);
                    }
                    mobs.add(wolf);
                }
                mobs.add(new net.minecraft.entity.passive.EntitySheep(w));
                mobs.add(new net.minecraft.entity.passive.EntityCow(w));
                mobs.add(new net.minecraft.entity.passive.EntityPig(w));
                mobs.add(new net.minecraft.entity.passive.EntityChicken(w));
                mobs.add(new net.minecraft.entity.passive.EntityHorse(w));
                mobs.add(new net.minecraft.entity.passive.EntityOcelot(w));
                mobs.add(new net.minecraft.entity.passive.EntityRabbit(w));
                mobs.add(new net.minecraft.entity.passive.EntityVillager(w));
                mobs.add(new net.minecraft.entity.monster.EntityZombie(w));
                mobs.add(new net.minecraft.entity.monster.EntitySkeleton(w));
                mobs.add(new net.minecraft.entity.monster.EntityCreeper(w));
                mobs.add(new net.minecraft.entity.monster.EntitySpider(w));
                mobs.add(new net.minecraft.entity.monster.EntityEnderman(w));
                mobs.add(new net.minecraft.entity.monster.EntityIronGolem(w));
                mobs.add(new net.minecraft.entity.monster.EntityBlaze(w));
                mobs.add(new net.minecraft.entity.monster.EntitySlime(w));
                double px = mc.thePlayer.posX, py = mc.thePlayer.posY, pz = mc.thePlayer.posZ;
                for (int i = 0; i < mobs.size(); i++) {
                    net.minecraft.entity.Entity e = mobs.get(i);
                    e.setLocationAndAngles(px - 6 + (i % 6) * 2.4, py, pz + 5 + (i / 6) * 3.5, 200 + i * 23, 0);
                    if (e instanceof net.minecraft.entity.EntityLivingBase) {
                        ((net.minecraft.entity.EntityLivingBase) e).rotationYawHead = e.rotationYaw + 25;
                        ((net.minecraft.entity.EntityLivingBase) e).renderYawOffset = e.rotationYaw;
                        ((net.minecraft.entity.EntityLivingBase) e).prevRenderYawOffset = e.rotationYaw;
                        ((net.minecraft.entity.EntityLivingBase) e).prevRotationYawHead = e.rotationYaw + 25;
                    }
                    mc.theWorld.addEntityToWorld(-7000 - i, e);
                }
                mobCount = mobs.size();
                mc.thePlayer.rotationYaw = 0;
                mc.thePlayer.rotationPitch = 20;
                mc.gameSettings.hideGUI = true;
                mc.displayGuiScreen(new net.minecraft.client.gui.GuiScreen() {
                    @Override
                    public boolean doesGuiPauseGame() {
                        return true;
                    }
                });
                mobBlur = Modules.menuBlur.enabled();
                Modules.menuBlur.setEnabled(false);
                corvid.feature.ModelBatch.enabled = false;
                break;
            }
            case 3294:
                screenshot("corvid-mobs-plain.png");
                mobPixels = pixels();
                corvid.feature.ModelBatch.enabled = true;
                corvid.feature.ModelBatch.parts = 0;
                break;
            case 3295: {
                screenshot("corvid-mobs-batched.png");
                int[] plain = mobPixels, drawn = pixels();
                long batched = corvid.feature.ModelBatch.parts;
                mc.displayGuiScreen(null);
                mc.gameSettings.hideGUI = false;
                Modules.menuBlur.setEnabled(mobBlur);
                for (int i = 0; i < mobCount; i++) {
                    mc.theWorld.removeEntityFromWorld(-7000 - i);
                }
                int width = mc.getFramebuffer().framebufferTextureWidth, height = plain.length / Math.max(1, width);
                long differ = 0, total = 0;
                // The band where the mobs stand (rows from the bottom): the minimap, HUD and notices change on their own.
                for (int y = height * 2 / 5; y < height * 2 / 3; y++) {
                    for (int x = width / 7; x < width * 4 / 5 && plain.length == drawn.length; x++) {
                        if (Math.abs(x - width / 2) < 24 && Math.abs(y - height / 2) < 24) {
                            continue;
                        }
                        int p = plain[y * width + x], q = drawn[y * width + x];
                        int d = Math.abs((p >> 16 & 255) - (q >> 16 & 255)) + Math.abs((p >> 8 & 255) - (q >> 8 & 255)) + Math.abs((p & 255) - (q & 255));
                        differ += d > 24 ? 1 : 0;
                        total++;
                    }
                }
                double share = total > 0 ? 100.0 * differ / total : 100;
                result("mob-models", Failures.count == 0 && batched > 0 && share < 0.2, String.format("%d mobs (wolves tame, sitting, angry,"
                        + " young, dying, hurt, begging, shaking; 17 kinds) drawn part by part and in one draw: %.3f%% of pixels differ (%d parts batched); see"
                        + " corvid-mobs-plain.png and corvid-mobs-batched.png", mobCount, share, batched));
                break;
            }
            case 3296: {
                mc.displayGuiScreen(null);
                boolean xaero = net.minecraftforge.fml.common.Loader.isModLoaded("XaeroMinimap");
                result("hud-binds", corvid.HudCache.leaks == 0 && (!xaero || corvid.HudCache.redirects > 0), corvid.HudCache.leaks
                        + " HUD pictures ended outside their framebuffer, " + corvid.HudCache.redirects + " binds back to the screen kept in the picture"
                        + (xaero ? " (Xaero's Minimap loaded)" : ""));
                result("client-texture", corvid.GlCache.clientTextureSkipped > 0, String.format("%.1f glClientActiveTexture calls a frame skipped"
                        + " (unit already chosen)", corvid.GlCache.clientTextureSkipped / (double) Math.max(1, Events.renderFrames)));
                if (corvid.feature.SmoothColors.hits + corvid.feature.SmoothColors.misses > 0) {
                    result("smooth-colors", corvid.feature.SmoothColors.hits > 0, corvid.feature.SmoothColors.hits + " sky and fog colours reused, "
                            + corvid.feature.SmoothColors.misses + " worked out");
                }
                Modules.fullbright.setEnabled(true);
                setting("fullbright", "amount", 100);
                Modules.fullbright.tick();
                float bright = mc.gameSettings.gammaSetting;
                java.util.List<Module> wereOn = new java.util.ArrayList<Module>();
                for (Module module : Modules.all) {
                    if (module.enabled()) {
                        wereOn.add(module);
                    }
                    module.setEnabled(false);
                }
                float back = mc.gameSettings.gammaSetting;
                for (Module module : wereOn) {
                    module.setEnabled(true);
                }
                result("fullbright", bright >= 100 && back <= 1, "gamma " + bright + " on, " + back + " off");
                corvid.feature.Scoreboard.note("\u00a79B \u00a7k\u00a7fBlue: \u00a7a\u2714");
                corvid.feature.Scoreboard.note("\u00a7aG \u00a7fGreen: \u00a7");
                corvid.feature.Scoreboard.note("\u00a7aPlain line");
                result("sidebar-notes", corvid.feature.Scoreboard.odd == 2, corvid.feature.Scoreboard.odd + " odd sidebar lines written to the log");
                result("no-failures", Failures.count == 0, Failures.count + " module failures");
                // As the player had it: the world open to LAN and a P2P join that found no path, then Save and Quit.
                String port = mc.getIntegratedServer().shareToLAN(net.minecraft.world.WorldSettings.GameType.SURVIVAL, false);
                corvid.feature.FriendInvites.failedHost(port == null ? -1 : Integer.parseInt(port));
                break;
            }
            case 3297: {
                // A lobby's name tags: 40 names, each drawn twice as RendererLivingEntity does (see-through, then solid),
                // plus a HUD line with shadow; laid out every time, then drawn from the kept layout.
                String[] tags = new String[40];
                for (int i = 0; i < tags.length; i++) {
                    tags[i] = (i % 3 == 0 ? "\u00a7a[VIP] \u00a7f" : i % 3 == 1 ? "\u00a7b[MVP\u00a7c+\u00a7b] " : "\u00a77") + "Player_" + (1000 + i * 37);
                }
                mc.entityRenderer.setupOverlayRendering();
                net.minecraft.client.renderer.GlStateManager.enableTexture2D();
                net.minecraft.client.gui.FontRenderer f = mc.fontRendererObj;
                boolean hdWas = Modules.hdFont.enabled();
                Modules.hdFont.setEnabled(false);
                long[] took = new long[3];
                int[][] shot = new int[3][];
                int w = Math.min(512, mc.displayWidth), h = 64, top = mc.displayHeight - h;
                for (int pass = 0; pass < 3; pass++) {
                    corvid.feature.FontBatch.replay = pass >= 1;
                    corvid.feature.FontBatch.bulk = pass == 1;
                    corvid.feature.FontBatch.clear();
                    for (int r = 0; r < 203; r++) {
                        if (r == 3) {
                            org.lwjgl.opengl.GL11.glFinish();
                            took[pass] = System.nanoTime();
                        }
                        for (int i = 0; i < tags.length; i++) {
                            int x = -f.getStringWidth(tags[i]) / 2 + 200;
                            f.drawString(tags[i], x, 30, 0x20FFFFFF);
                            f.drawString(tags[i], x, 30, -1);
                        }
                        f.drawStringWithShadow("\u00a7eCoins: \u00a7f12,345  \u00a77Kills: \u00a7c17", 4, 60, -1);
                    }
                    org.lwjgl.opengl.GL11.glFinish();
                    took[pass] = System.nanoTime() - took[pass];
                    org.lwjgl.opengl.GL11.glEnable(org.lwjgl.opengl.GL11.GL_SCISSOR_TEST);
                    org.lwjgl.opengl.GL11.glScissor(0, top, w, h);
                    org.lwjgl.opengl.GL11.glClearColor(0, 0, 0, 1);
                    org.lwjgl.opengl.GL11.glClear(org.lwjgl.opengl.GL11.GL_COLOR_BUFFER_BIT);
                    org.lwjgl.opengl.GL11.glDisable(org.lwjgl.opengl.GL11.GL_SCISSOR_TEST);
                    for (int k = 0; k < 2; k++) {
                        f.drawString(tags[0], 2, 2, -1);
                        f.drawStringWithShadow(tags[1], 2, 12, -1);
                    }
                    java.nio.IntBuffer buf = org.lwjgl.BufferUtils.createIntBuffer(w * h);
                    org.lwjgl.opengl.GL11.glReadPixels(0, top, w, h, org.lwjgl.opengl.GL12.GL_BGRA, org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE, buf);
                    shot[pass] = new int[w * h];
                    buf.get(shot[pass]);
                }
                corvid.feature.FontBatch.replay = true;
                corvid.feature.FontBatch.bulk = true;
                int differ = 0, lit = 0, bulkDiffer = 0;
                for (int i = 0; i < shot[0].length; i++) {
                    bulkDiffer += shot[1][i] != shot[2][i] ? 1 : 0;
                }
                result("text-bulk", bulkDiffer == 0 && took[1] < took[2], String.format("kept strings put down vertex by vertex %.2f ms,"
                        + " as whole vertex data %.2f ms; %d pixels differ", took[2] / 1e6, took[1] / 1e6, bulkDiffer));
                for (int i = 0; i < shot[0].length; i++) {
                    differ += shot[0][i] != shot[1][i] ? 1 : 0;
                    lit += (shot[0][i] & 0xFFFFFF) != 0 ? 1 : 0;
                }
                Modules.hdFont.setEnabled(hdWas);
                int strings = 200 * (tags.length * 2 + 1);
                result("text-kept", differ == 0 && lit > 100 && corvid.feature.FontBatch.replays > 0 && took[1] < took[0], String.format(
                        "%d strings like a lobby's name tags: laid out every time %.2f ms (%.1f us each), from the kept layout %.2f ms"
                        + " (%.1f us each), %.1fx; two names drawn both ways: %d of %d lit pixels differ", strings, took[0] / 1e6,
                        took[0] / 1e3 / strings, took[1] / 1e6, took[1] / 1e3 / strings, took[0] / (double) Math.max(1, took[1]), differ, lit));
                // The player's model through the model batch, the old way and the new, timed (drawing included) and compared.
                net.minecraft.client.model.ModelBase model = ((net.minecraft.client.renderer.entity.RenderPlayer) (Object) mc.getRenderManager()
                        .getEntityRenderObject(mc.thePlayer)).getMainModel();
                net.minecraft.client.model.ModelBiped armor = new net.minecraft.client.model.ModelBiped(1.0F);
                long[] modelTook = new long[3];
                float[][] made = new float[3][];
                corvid.feature.ModelBatch.enter();
                for (int pass = 0; pass < 3; pass++) {
                    corvid.feature.ModelBatch.fast = pass > 0;
                    corvid.feature.ModelBatch.shared = pass == 2;
                    for (int r = 0; r < 5200; r++) {
                        if (r == 200) {
                            org.lwjgl.opengl.GL11.glFinish();
                            modelTook[pass] = System.nanoTime();
                        }
                        model.render(mc.thePlayer, 0.3f, 0.5f, 10f, 20f, 5f, 0.0625f);
                        armor.render(mc.thePlayer, 0.3f, 0.5f, 10f, 20f, 5f, 0.0625f);
                        corvid.feature.ModelBatch.flush();
                        if (r == 5198) {
                            corvid.feature.ModelBatch.captured = new java.util.ArrayList<float[]>();
                        } else if (r == 5199) {
                            int size = 0;
                            for (float[] a : corvid.feature.ModelBatch.captured) {
                                size += a.length;
                            }
                            made[pass] = new float[size];
                            size = 0;
                            for (float[] a : corvid.feature.ModelBatch.captured) {
                                System.arraycopy(a, 0, made[pass], size, a.length);
                                size += a.length;
                            }
                            corvid.feature.ModelBatch.captured = null;
                        }
                    }
                    org.lwjgl.opengl.GL11.glFinish();
                    modelTook[pass] = System.nanoTime() - modelTook[pass];
                }
                corvid.feature.ModelBatch.exit();
                corvid.feature.ModelBatch.fast = true;
                corvid.feature.ModelBatch.shared = true;
                boolean same = made[0].length > 0 && java.util.Arrays.equals(made[0], made[1]) && made[0].length == made[2].length;
                float apart = 0;
                for (int i = 0; same && i < made[0].length; i++) {
                    apart = Math.max(apart, Math.abs(made[0][i] - made[2][i]));
                }
                // Turned in floats: a few units in the last place, far under a pixel.
                same &= apart < 1e-6f;
                result("model-batch-speed", same && modelTook[2] < modelTook[0] && modelTook[2] < modelTook[1], String.format("the player's"
                        + " model and an armour model 5000 times: as before %.1f us each, mesh by identity and one normal per quad %.1f us,"
                        + " each box's corners turned once %.1f us (%.2fx the first); %d vertices, the same: %s, at most %.2g blocks apart", modelTook[0] / 1e3 / 5000,
                        modelTook[1] / 1e3 / 5000, modelTook[2] / 1e3 / 5000, modelTook[0] / (double) Math.max(1, modelTook[2]), made[2].length / 8, same, apart));
                break;
            }
            case 3298: {
                // Item Physics: stacks of 1, 2 and 64 flat items and a block lying on the ground, seen from above.
                Modules.itemPhysics.setEnabled(true);
                mc.gameSettings.hideGUI = true;
                mc.thePlayer.rotationPitch = 55;
                double yaw = Math.toRadians(mc.thePlayer.rotationYaw);
                net.minecraft.item.Item[] kinds = {net.minecraft.init.Items.diamond, net.minecraft.init.Items.stick, net.minecraft.init.Items.gold_ingot,
                        net.minecraft.item.Item.getItemFromBlock(net.minecraft.init.Blocks.stone)};
                int[] sizes = {1, 2, 64, 8};
                for (int i = 0; i < kinds.length; i++) {
                    double ax = mc.thePlayer.posX - Math.sin(yaw) * 2.5 + Math.cos(yaw) * (i - 1.5) * 0.8;
                    double az = mc.thePlayer.posZ + Math.cos(yaw) * 2.5 + Math.sin(yaw) * (i - 1.5) * 0.8;
                    net.minecraft.util.BlockPos top = mc.theWorld.getHeight(new net.minecraft.util.BlockPos(ax, 0, az));
                    net.minecraft.entity.item.EntityItem item = new net.minecraft.entity.item.EntityItem(mc.theWorld, ax, top.getY(), az,
                            new net.minecraft.item.ItemStack(kinds[i], sizes[i]));
                    item.onGround = true;
                    item.motionX = item.motionY = item.motionZ = 0;
                    mc.theWorld.addEntityToWorld(-8000 - i, item);
                }
                itemFrames = Events.renderFrames;
                break;
            }
            case 3299: {
                // After a slow step ticks catch up without a frame: wait for frames with the items drawn.
                if (Events.renderFrames < itemFrames + 10 && searchWaits++ < 200) {
                    this.step--;
                    break;
                }
                searchWaits = 0;
                screenshot("corvid-item-physics.png");
                for (int i = 0; i < 4; i++) {
                    mc.theWorld.removeEntityFromWorld(-8000 - i);
                }
                Modules.itemPhysics.setEnabled(false);
                mc.gameSettings.hideGUI = false;
                break;
            }
            case 3320: {
                java.awt.image.BufferedImage logo = new java.awt.image.BufferedImage(40, 40, java.awt.image.BufferedImage.TYPE_INT_ARGB);
                java.awt.image.BufferedImage made = corvid.feature.Cape.shape(logo);
                result("cape-shape", made.getWidth() == 2 * made.getHeight(), "a 40x40 picture made into a " + made.getWidth() + "x" + made.getHeight() + " cape");
                corvid.feature.SharedCapes.offer(mc.thePlayer.getUniqueID().toString(), "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
                        corvid.feature.Cape.shape(logo));
                Modules.get("cape").setEnabled(false);
                Modules.corvidUsers.setEnabled(true);
            }
                Modules.get("pack").setEnabled(true);
                Modules.get("memory").setEnabled(true);
                break;
            case 3322:
                screenshot("corvid-pack-memory.png");
                result("shared-cape", corvid.feature.SharedCapes.applied > 0, corvid.feature.SharedCapes.applied + " shared capes put on players (yours, from a test entry)");
                result("pack-icon", Failures.count == 0, "Pack Display with its icon and the steady memory reading");
                break;
            case 3324: {
                net.minecraft.item.ItemStack sword = new net.minecraft.item.ItemStack(net.minecraft.init.Items.diamond_sword);
                sword.addEnchantment(net.minecraft.enchantment.Enchantment.sharpness, 1);
                mc.thePlayer.inventory.mainInventory[mc.thePlayer.inventory.currentItem] = sword;
                Modules.glintColour.setEnabled(true);
                Modules.itemSize.setEnabled(true);
                for (corvid.Setting setting : Modules.itemSize.settings) {
                    if (setting.id.equals("size")) {
                        setting.set(150);
                    }
                }
                mc.gameSettings.thirdPersonView = 0;
                break;
            }
            case 3325:
                if (searchWaits++ < 20) {
                    this.step--;
                    break;
                }
                searchWaits = 0;
                break;
            case 3326:
                screenshot("corvid-glint-size.png");
                {
                    net.minecraft.item.ItemStack shiny = new net.minecraft.item.ItemStack(net.minecraft.init.Items.diamond_sword);
                    shiny.addEnchantment(net.minecraft.enchantment.Enchantment.sharpness, 1);
                    net.minecraft.client.renderer.GlStateManager.color(1, 1, 1, 1);
                    net.minecraft.client.renderer.RenderHelper.enableGUIStandardItemLighting();
                    for (int i = 0; i < 3; i++) {
                        mc.getRenderItem().renderItemAndEffectIntoGUI(shiny, 0, 0);
                    }
                    net.minecraft.client.renderer.RenderHelper.disableStandardItemLighting();
                    java.nio.FloatBuffer gl = org.lwjgl.BufferUtils.createFloatBuffer(16);
                    org.lwjgl.opengl.GL11.glGetFloat(org.lwjgl.opengl.GL11.GL_CURRENT_COLOR, gl);
                    int known = corvid.GlCache.color(), have = Math.round(gl.get(3) * 255) << 24 | Math.round(gl.get(0) * 255) << 16
                            | Math.round(gl.get(1) * 255) << 8 | Math.round(gl.get(2) * 255);
                    result("glint-colour-leak", known == have, String.format("after enchanted items OpenGL has %08X, Minecraft remembers %08X; cached models %d",
                            have, known, corvid.feature.ItemModelCache.size()));
                    net.minecraft.client.renderer.GlStateManager.color(1, 1, 1, 1);
                    org.lwjgl.opengl.GL11.glColor4f(0.38f, 0.19f, 0.61f, 1);
                    corvid.theme.Hotbar.draw(new net.minecraft.client.gui.ScaledResolution(mc), 0, false);
                    gl.clear();
                    org.lwjgl.opengl.GL11.glGetFloat(org.lwjgl.opengl.GL11.GL_CURRENT_COLOR, gl);
                    result("hotbar-white", gl.get(0) == 1 && gl.get(1) == 1 && gl.get(2) == 1,
                            "a purple OpenGL colour that Minecraft did not know about, then the plain hotbar: " + gl.get(0) + ", " + gl.get(1) + ", " + gl.get(2));
                }
                result("glint-size", corvid.feature.OldAnimations.glintColor(-8372020) == Modules.glintColour.colour() && Failures.count == 0,
                        "an enchanted sword held at 150% with a coloured glint");
                for (corvid.Setting setting : Modules.itemSize.settings) {
                    if (setting.id.equals("size")) {
                        setting.set(100);
                    }
                }
                Modules.glintColour.setEnabled(false);
                Modules.itemSize.setEnabled(false);
                break;
            case 3300:
            case 3302:
            case 3304:
            case 3306:
            case 3308:
            case 3310:
            case 3312:
            case 3314:
            case 3316:
            case 3318:
            case 3319:
            case 3321:
            case 3323:
            case 3331:
            case 3333:
            case 3335:
            case 3095: case 3097: case 3099: case 3101:
            case 3103:
            case 3107:
            case 3105:
            case 3343:
            case 3345:
            case 3309:
            case 3347:
            case 3353:
            case 3354:
            case 3355:
            case 3356:
            case 3357:
            case 3358:
            case 3352:
            case 3359:
            case 3342:
            case 3344:
            case 3346:
            case 3348:
            case 3349:
            case 3351:
                menuSteps(step);
                break;
            case 3328: {
                mc.playerController.setGameType(WorldSettings.GameType.SURVIVAL);
                Modules.pickups.setEnabled(true);
                Modules.killEffects.setEnabled(true);
                net.minecraft.client.entity.EntityOtherPlayerMP target = new net.minecraft.client.entity.EntityOtherPlayerMP(mc.theWorld,
                        new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "KillTarget"));
                target.setPosition(mc.thePlayer.posX + 3, mc.thePlayer.posY, mc.thePlayer.posZ + 3);
                Modules.killEffects.attacked(target);
                target.setHealth(0);
                break;
            }
            case 3329:
                mc.thePlayer.inventory.addItemStackToInventory(new net.minecraft.item.ItemStack(net.minecraft.init.Items.iron_ingot, 3));
                break;
            case 3332:
                screenshot("corvid-pickups.png");
                result("pickups", corvid.hud.PickupHud.seen > 0, corvid.hud.PickupHud.seen + " pickups shown (3 iron ingots put in the inventory)");
                result("kill-effects", corvid.feature.KillEffects.kills > 0, corvid.feature.KillEffects.kills + " kill effects for a hit player at 0 health");
                mc.playerController.setGameType(WorldSettings.GameType.CREATIVE);
                Modules.killEffects.setEnabled(false);
                break;
            case 3334: {
                StringBuilder seen = new StringBuilder();
                boolean ok = true;
                String[][] checks = {{"speed", "unit", "1", "km/h"}, {"memory", "show", "1", "%"},
                        {"day", "clock", "1", ":"}, {"reach", "decimals", "3", "blocks"}, {"saturation", "show", "2", "Food"}, {"session", "seconds", "0", "Session"}, {"stopwatch", "hundredths", "1", ".00"}, {"players", "count", "2", "near)"}};
                for (String[] c : checks) {
                    Module m = Modules.get(c[0]);
                    for (Setting st : m.settings) {
                        if (st.id.equals(c[1])) {
                            st.set(Double.parseDouble(c[2]));
                        }
                    }
                    String text;
                    try {
                        java.lang.reflect.Method t = corvid.TextHud.class.getDeclaredMethod("text", boolean.class);
                        t.setAccessible(true);
                        text = String.valueOf(t.invoke(m, c[0].equals("reach")));
                    } catch (ReflectiveOperationException e) {
                        text = e.toString();
                    }
                    ok &= text.contains(c[3]) && !(c[0].equals("memory") && text.contains("MB")) && !(c[0].equals("light") && text.contains("sky"))
                            && !(c[0].equals("saturation") && text.contains("Saturation")) && !(c[0].equals("session") && text.matches(".*:.*:.*"));
                    seen.append(c[0]).append('=').append(text).append("; ");
                }
                result("hud-options", ok, seen.toString());
                break;
            }
            case 3336:
                mc.displayGuiScreen(new corvid.gui.MenuScreen(null));
                break;
            case 3337:
                clickTab(84 + 40);
                break;
            case 3338:
                screenshot("corvid-tab-switch.png");
                result("tab-switch", mc.currentScreen instanceof corvid.gui.OptionsScreen, "Mods -> Settings by clicking the tab: " + mc.currentScreen);
                clickTab(40);
                break;
            case 3339:
                result("tab-back", mc.currentScreen instanceof corvid.gui.MenuScreen, "Settings -> Mods: " + mc.currentScreen);
                mc.displayGuiScreen(null);
                break;
            case 3100: {
                corvid.Modules.nametags.setEnabled(false);
                corvid.Modules.hdFont.setEnabled(false);
                int px = (int) Math.floor(mc.thePlayer.posX), py = (int) Math.floor(mc.thePlayer.posY), pz = (int) Math.floor(mc.thePlayer.posZ);
                for (int i = 0; i < 150; i++) {
                    net.minecraft.client.entity.EntityOtherPlayerMP npc = new net.minecraft.client.entity.EntityOtherPlayerMP(mc.theWorld,
                            new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "FarName" + i));
                    npc.setPositionAndRotation(px - 15 + (i % 15) * 2, py, pz + 20 + (i / 15) * 2, 180, 0);
                    mc.theWorld.addEntityToWorld(-8000 - i, npc);
                }
                net.minecraft.client.entity.EntityOtherPlayerMP close = new net.minecraft.client.entity.EntityOtherPlayerMP(mc.theWorld,
                        new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "CloseTag"));
                close.setPositionAndRotation(px, py, pz + 4, 180, 0);
                mc.theWorld.addEntityToWorld(-8200, close);
                mc.thePlayer.rotationYaw = 0;
                mc.thePlayer.rotationPitch = 5;
                setting("graphics", "namedistance", 64);
                namesLimit = mc.gameSettings.limitFramerate;
                namesVsync = mc.gameSettings.enableVsync;
                mc.gameSettings.limitFramerate = 260;
                mc.gameSettings.enableVsync = false;
                break;
            }
            case 3102:
                screenshot("corvid-names-all.png");
                fpsStart();
                cpuStart();
                break;
            case 3142:
                namesFps[0] = fpsEnd();
                namesCpu[0] = cpuEnd();
                setting("graphics", "namedistance", 16);
                break;
            case 3144:
                screenshot("corvid-names-near.png");
                fpsStart();
                cpuStart();
                break;
            case 3184: {
                corvid.Modules.nametags.setEnabled(true);
                corvid.Modules.hdFont.setEnabled(true);
                namesFps[1] = fpsEnd();
                namesCpu[1] = cpuEnd();
                mc.gameSettings.limitFramerate = namesLimit;
                mc.gameSettings.enableVsync = namesVsync;
                net.minecraft.client.particle.EntityFX far = new net.minecraft.client.particle.EntityFX(mc.theWorld, mc.thePlayer.posX + 12, mc.thePlayer.posY, mc.thePlayer.posZ) {
                }, near = new net.minecraft.client.particle.EntityFX(mc.theWorld, mc.thePlayer.posX + 2, mc.thePlayer.posY, mc.thePlayer.posZ) {
                };
                setting("graphics", "particledistance", 8);
                boolean dropped = corvid.feature.Visuals.particle(far), kept = !corvid.feature.Visuals.particle(near);
                setting("graphics", "particledistance", 16);
                setting("graphics", "namedistance", 64);
                for (int i = 0; i < 150; i++) {
                    mc.theWorld.removeEntityFromWorld(-8000 - i);
                }
                mc.theWorld.removeEntityFromWorld(-8200);
                result("name-distance", namesCpu[1] < namesCpu[0], String.format("150 players 20-38 blocks away, 2 s each: all name tags %.0f fps (%.0f us CPU a frame),"
                        + " tags within 16 blocks %.0f fps (%.0f us); OptiFine events not built %d", namesFps[0], namesCpu[0], namesFps[1], namesCpu[1],
                        corvid.feature.OptiFineCalls.unheardEvents));
                result("particle-distance", dropped && kept, "at 8 blocks a particle 12 blocks away is dropped " + dropped + ", one 2 blocks away kept " + kept);
                break;
            }
            case 3200:
                try {
                    java.io.File choice = new java.io.File(mc.mcDataDir, "config/corvid/cape-choice");
                    choice.getParentFile().mkdirs();
                    java.nio.file.Files.write(choice.toPath(), "optifine".getBytes("UTF-8"));
                } catch (java.io.IOException e) {
                    result("cape-choice", false, e.toString());
                }
                break;
            case 3260 - 40 - 10:
                // The game looks for the file every two seconds.
                if (++capeWait < 60 && new java.io.File(mc.mcDataDir, "config/corvid/cape-choice").exists()) {
                    this.step--;
                    break;
                }
                {
                    java.awt.image.BufferedImage of = corvid.feature.Cape.optifineLayout(new java.awt.image.BufferedImage(92, 44, java.awt.image.BufferedImage.TYPE_INT_ARGB));
                    boolean fileGone = !new java.io.File(mc.mcDataDir, "config/corvid/cape-choice").exists();
                    result("cape-choice", Modules.cape.choice() == 2 && Modules.cape.enabled() && fileGone && of.getWidth() == 128 && of.getHeight() == 64,
                            "launcher wrote optifine: choice " + Modules.cape.choice() + ", on " + Modules.cape.enabled() + ", file taken " + fileGone
                            + "; a 92x44 OptiFine cape goes on a " + of.getWidth() + "x" + of.getHeight() + " canvas");
                }
                Modules.cape.setEnabled(false);
                break;
            case 3212: {
                net.minecraft.client.entity.EntityOtherPlayerMP npc = new net.minecraft.client.entity.EntityOtherPlayerMP(mc.theWorld,
                        new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "TagTest"));
                npc.setPositionAndRotation(mc.thePlayer.posX, mc.thePlayer.posY, mc.thePlayer.posZ + 4, 180, 0);
                mc.theWorld.addEntityToWorld(-9001, npc);
                mc.thePlayer.rotationYaw = 0;
                mc.thePlayer.rotationPitch = 0;
                Modules.nametags.setEnabled(true);
                setting("nametags", "size", 150);
                setting("nametags", "health", 1);
                setting("nametags", "rounded", 1);
                tagBlur = Modules.backgroundBlur.enabled();
                Modules.backgroundBlur.setEnabled(false);
                setting("nametags", "shadow", 1);
                Modules.visuals.fastTags.set(1);
                break;
            }
            case 3214:
                screenshot("corvid-nametags.png");
                heartTag = corvid.feature.NametagStyle.last;
                setting("nametags", "health", 0);
                plainBatched = corvid.feature.NametagStyle.batched;
                break;
            case 3216:
                setting("nametags", "rounded", 0);
                Modules.backgroundBlur.setEnabled(tagBlur);
                result("nametags", corvid.feature.NametagStyle.drawn > 0 && corvid.feature.NametagStyle.batched > plainBatched && heartTag != null
                        && heartTag.contains("\u2764"), corvid.feature.NametagStyle.drawn + " tags drawn, with health " + plainBatched + " batched (last: "
                        + heartTag + "), without " + (corvid.feature.NametagStyle.batched - plainBatched) + " batched");
                mc.theWorld.removeEntityFromWorld(-9001);
                Modules.nametags.setEnabled(false);
                break;
            case 2604:
                result("chunk-reuse", Failures.count == 0, corvid.feature.ChunkSearch.chunkLookups + " chunk lookups in " + Events.renderFrames
                        + " frames (a column's chunk is kept while loaded)");
                break;
            case 3220: {
                net.minecraft.scoreboard.Scoreboard board = mc.theWorld.getScoreboard();
                net.minecraft.scoreboard.ScoreObjective side = board.getObjective("colours") != null ? board.getObjective("colours")
                        : board.addScoreObjective("colours", net.minecraft.scoreboard.IScoreObjectiveCriteria.DUMMY);
                side.setDisplayName("Corvid Title");
                board.setObjectiveInDisplaySlot(1, side);
                board.getValueFromObjective("Red line", side).setScorePoints(2);
                board.getValueFromObjective("Second line", side).setScorePoints(1);
                Modules.scoreboard.setEnabled(true);
                setting("scoreboard", "textcolor", 1);
                setting("scoreboard", "titlecolor", 2);
                setting("scoreboard", "numbers", 1);
                break;
            }
            case 3224:
                screenshot("corvid-scoreboard-colours.png");
                result("scoreboard-colours", (corvid.feature.Scoreboard.lastColor >>> 24) == 0xFF && corvid.feature.Scoreboard.drawn > 0,
                        String.format("lines drawn solid: last colour %08X", corvid.feature.Scoreboard.lastColor));
                setting("scoreboard", "textcolor", 0);
                setting("scoreboard", "titlecolor", 0);
                setting("scoreboard", "numbers", 0);
                mc.theWorld.getScoreboard().setObjectiveInDisplaySlot(1, null);
                break;
            case 2190: {
                int px = (int) Math.floor(mc.thePlayer.posX), py = (int) Math.floor(mc.thePlayer.posY), pz = (int) Math.floor(mc.thePlayer.posZ);
                net.minecraft.world.storage.MapData wall = new net.minecraft.world.storage.MapData("map_7000");
                for (int i = 0; i < wall.colors.length; i++) {
                    wall.colors[i] = (byte) (4 + (i / 128 + i % 128) % 120);
                }
                mc.theWorld.setItemData("map_7000", wall);
                mc.entityRenderer.getMapItemRenderer().updateMapTexture(wall);
                for (int i = 0; i < 200; i++) {
                    net.minecraft.entity.item.EntityItemFrame frame = new net.minecraft.entity.item.EntityItemFrame(mc.theWorld,
                            new net.minecraft.util.BlockPos(px - 10 + i % 20, py + i / 20, pz + 8), net.minecraft.util.EnumFacing.NORTH);
                    frame.setDisplayedItem(i % 2 == 0 ? new net.minecraft.item.ItemStack(net.minecraft.init.Items.filled_map, 1, 7000)
                            : new net.minecraft.item.ItemStack(i % 4 == 1 ? net.minecraft.init.Items.diamond_sword : net.minecraft.init.Items.apple));
                    mc.theWorld.addEntityToWorld(-9100 - i, frame);
                }
                net.minecraft.world.WorldServer level = mc.getIntegratedServer().worldServerForDimension(0);
                mc.getIntegratedServer().addScheduledTask(() -> {
                    for (int i = 0; i < 10; i++) {
                        level.setBlockState(new net.minecraft.util.BlockPos(px - 5 + i, py, pz + 6), net.minecraft.init.Blocks.chest.getDefaultState());
                    }
                });
                corvid.feature.TileLight.skipped = 0;
                corvid.feature.TileLight.sameChunk = 0;
                corvid.feature.FrameItems.reused = 0;
                mc.thePlayer.rotationYaw = 0;
                mc.thePlayer.rotationPitch = -15;
                namesLimit = mc.gameSettings.limitFramerate;
                namesVsync = mc.gameSettings.enableVsync;
                mc.gameSettings.limitFramerate = 260;
                mc.gameSettings.enableVsync = false;
                setting("graphics", "itemcache", 0);
                break;
            }
            case 2192:
                screenshot("corvid-frames.png");
                fpsStart();
                cpuStart();
                break;
            case 2222:
                namesFps[0] = fpsEnd();
                namesCpu[0] = cpuEnd();
                setting("graphics", "itemcache", 1);
                corvid.feature.BlockModelCache.served = 0;
                break;
            case 2224:
                screenshot("corvid-frames-cached.png");
                corvid.feature.Visuals.skipMapVertices = false;
                fpsStart();
                cpuStart();
                break;
            case 2239:
                mapBuiltFps = fpsEnd();
                mapBuiltCpu = cpuEnd();
                corvid.feature.Visuals.skipMapVertices = true;
                fpsStart();
                cpuStart();
                break;
            case 2254:
                namesFps[1] = fpsEnd();
                namesCpu[1] = cpuEnd();
                mc.gameSettings.limitFramerate = namesLimit;
                mc.gameSettings.enableVsync = namesVsync;
                for (int i = 0; i < 200; i++) {
                    mc.theWorld.removeEntityFromWorld(-9100 - i);
                }
                result("frame-items", corvid.feature.FrameItems.reused > 0, corvid.feature.FrameItems.reused
                        + " item frame reads answered from the frame's first read this drawing");
                result("tile-light", corvid.feature.TileLight.skipped > 0, corvid.feature.TileLight.skipped
                        + " tile entity lighting set-ups left out (10 chests in view)");
                {
                    net.minecraft.util.BlockPos here = new net.minecraft.util.BlockPos(mc.thePlayer), far = here.add(4096, 0, 4096);
                    boolean hereRight = corvid.feature.TileLight.loaded(mc.theWorld, here, false) == mc.theWorld.isBlockLoaded(here, false);
                    boolean farRight = corvid.feature.TileLight.loaded(mc.theWorld, far, false) == mc.theWorld.isBlockLoaded(far, false);
                    {
                        net.minecraft.entity.item.EntityArmorStand[] stands = new net.minecraft.entity.item.EntityArmorStand[300];
                        for (int i = 0; i < stands.length; i++) {
                            stands[i] = new net.minecraft.entity.item.EntityArmorStand(mc.theWorld);
                            stands[i].setInvisible(true);
                            stands[i].setPosition(mc.thePlayer.posX + (i % 20) - 10, mc.thePlayer.posY, mc.thePlayer.posZ + (i / 20) - 7);
                        }
                        net.minecraft.entity.item.EntityArmorStand shown = new net.minecraft.entity.item.EntityArmorStand(mc.theWorld);
                        shown.setPosition(mc.thePlayer.posX, mc.thePlayer.posY, mc.thePlayer.posZ);
                        long[] tickTook = new long[2];
                        for (int round = 0; round < 10; round++) {
                            corvid.feature.HologramTicks.enabled = (round & 1) == 1;
                            long t0 = System.nanoTime();
                            for (int k = 0; k < 20; k++) {
                                for (net.minecraft.entity.item.EntityArmorStand st : stands) {
                                    st.onUpdate();
                                }
                            }
                            tickTook[round & 1] += System.nanoTime() - t0;
                        }
                        corvid.feature.HologramTicks.enabled = true;
                        long before = corvid.feature.HologramTicks.skipped;
                        shown.onUpdate();
                        boolean shownChecked = corvid.feature.HologramTicks.skipped == before;
                        result("hologram-ticks", corvid.feature.HologramTicks.skipped > 0 && shownChecked && tickTook[1] < tickTook[0], String.format(
                                "30000 ticks of invisible armour stands each way: checked %.0f ns each, left out %.0f ns each; a visible one still checked: %s",
                                tickTook[0] / 30000.0, tickTook[1] / 30000.0, shownChecked));
                    }
                    result("tile-chunk", corvid.feature.TileLight.sameChunk > 0 && hereRight && farRight && !mc.theWorld.isBlockLoaded(far, false),
                            corvid.feature.TileLight.sameChunk + " tile entity chunk lookups answered from the one before; a chunk 256 away right: " + farRight);
                }
                {
                    int cx = (int) Math.floor(mc.thePlayer.posX), cy = (int) Math.floor(mc.thePlayer.posY), cz = (int) Math.floor(mc.thePlayer.posZ);
                    net.minecraft.world.WorldServer level = mc.getIntegratedServer().worldServerForDimension(0);
                    mc.getIntegratedServer().addScheduledTask(() -> {
                        for (int i = 0; i < 10; i++) {
                            level.setBlockToAir(new net.minecraft.util.BlockPos(cx - 5 + i, cy, cz + 6));
                        }
                    });
                }
                net.minecraft.world.storage.MapData map = new net.minecraft.world.storage.MapData("map_corvidtest");
                java.util.Random random = new java.util.Random(1);
                for (int i = 0; i < map.colors.length; i++) {
                    map.colors[i] = (byte) (4 + random.nextInt(140));
                }
                int[] pixels = new int[16384];
                long vanilla = 0, cached = 0;
                for (int round = 0; round < 400; round++) {
                    long t = System.nanoTime();
                    for (int i = 0; i < 16384; i++) {
                        int c = map.colors[i] & 255;
                        pixels[i] = net.minecraft.block.material.MapColor.mapColorArray[c / 4].getMapColor(c & 3);
                    }
                    vanilla += System.nanoTime() - t;
                    map.colors[0] = (byte) ((round & 1) == 0 ? 4 : 8);
                    t = System.nanoTime();
                    mc.entityRenderer.getMapItemRenderer().updateMapTexture(map);
                    cached += System.nanoTime() - t;
                }
                int skippedBefore = corvid.feature.Visuals.mapsSkipped;
                long t = System.nanoTime();
                for (int round = 0; round < 400; round++) {
                    mc.entityRenderer.getMapItemRenderer().updateMapTexture(map);
                }
                long unchanged = System.nanoTime() - t;
                map.colors[5] = (byte) (map.colors[5] == 8 ? 12 : 8);
                mc.entityRenderer.getMapItemRenderer().updateMapTexture(map);
                boolean redrawn = corvid.feature.Visuals.mapsSkipped == skippedBefore + 400;
                boolean same = redrawn;
                for (int i = 0; i < 16384; i++) {
                    int c = map.colors[i] & 255;
                    net.minecraft.block.material.MapColor colour = net.minecraft.block.material.MapColor.mapColorArray[c / 4];
                    same &= corvid.feature.Visuals.mapColor(colour, c & 3) == colour.getMapColor(c & 3);
                }
                net.minecraft.item.ItemStack mapStack = new net.minecraft.item.ItemStack(net.minecraft.init.Items.filled_map, 1, 7000);
                net.minecraft.world.storage.MapData sink = null;
                long lookup = 0, kept = 0;
                for (int round = 0; round < 5; round++) {
                    long t0 = System.nanoTime();
                    for (int i = 0; i < 100000; i++) {
                        sink = net.minecraft.init.Items.filled_map.getMapData(mapStack, mc.theWorld);
                    }
                    lookup += System.nanoTime() - t0;
                    t0 = System.nanoTime();
                    for (int i = 0; i < 100000; i++) {
                        sink = corvid.feature.Visuals.frameMap(net.minecraft.init.Items.filled_map, mapStack, mc.theWorld);
                    }
                    kept += System.nanoTime() - t0;
                }
                boolean sameMap = sink != null && sink == net.minecraft.init.Items.filled_map.getMapData(mapStack, mc.theWorld);
                result("map-lookup", sameMap && kept < lookup, String.format("500000 map lookups: by name %.0f ns each, kept by number %.1f ns each; same map: %s",
                        lookup / 5e5, kept / 5e5, sameMap));
                net.minecraft.entity.item.EntityItemFrame watched = new net.minecraft.entity.item.EntityItemFrame(mc.theWorld);
                watched.setDisplayedItem(new net.minecraft.item.ItemStack(net.minecraft.init.Items.apple));
                mc.theWorld.addEntityToWorld(-9400, watched);
                boolean flags = false;
                long fromMap = 0, fromArray = 0;
                for (int round = 0; round < 10; round++) {
                    corvid.feature.Watchers.arrays = (round & 1) == 1;
                    net.minecraft.entity.item.EntityItemFrame probe = new net.minecraft.entity.item.EntityItemFrame(mc.theWorld);
                    probe.setDisplayedItem(new net.minecraft.item.ItemStack(net.minecraft.init.Items.apple));
                    long t0 = System.nanoTime();
                    for (int i = 0; i < 200000; i++) {
                        flags ^= mc.thePlayer.isSneaking() | probe.getDisplayedItem() == null;
                    }
                    if (corvid.feature.Watchers.arrays) {
                        fromArray += System.nanoTime() - t0;
                    } else {
                        fromMap += System.nanoTime() - t0;
                    }
                }
                corvid.feature.Watchers.arrays = true;
                watched.setDisplayedItem(new net.minecraft.item.ItemStack(net.minecraft.init.Items.diamond));
                boolean watchedRight = watched.getDisplayedItem() != null && watched.getDisplayedItem().getItem() == net.minecraft.init.Items.diamond;
                mc.theWorld.removeEntityFromWorld(-9400);
                result("entity-data", watchedRight && fromArray < fromMap, String.format(
                        "1000000 reads of a sneak flag and a framed item each way: from the map %.1f ns each, by id %.1f ns each; a changed item read back: %s%s",
                        fromMap / 1e6, fromArray / 1e6, watchedRight, flags ? "" : " "));
                net.minecraft.util.BlockPos signAt = new net.minecraft.util.BlockPos(mc.thePlayer.posX, mc.thePlayer.posY + 3, mc.thePlayer.posZ + 3);
                mc.theWorld.setBlockState(signAt, net.minecraft.init.Blocks.skull.getDefaultState());
                net.minecraft.tileentity.TileEntity skull = mc.theWorld.getTileEntity(signAt);
                Object boxVanilla = null, boxKept = null;
                long workNs = 0, boxNs = 0;
                for (int round = 0; round < 10 && skull != null; round++) {
                    corvid.feature.OptiFineCalls.keepBoxes = (round & 1) == 1;
                    long t0 = System.nanoTime();
                    for (int i = 0; i < 100000; i++) {
                        if (corvid.feature.OptiFineCalls.keepBoxes) {
                            boxKept = corvid.feature.OptiFineCalls.tileBox(skull, null, null);
                        } else {
                            boxVanilla = corvid.feature.OptiFineCalls.tileBox(skull, null, null);
                        }
                    }
                    if (corvid.feature.OptiFineCalls.keepBoxes) {
                        boxNs += System.nanoTime() - t0;
                    } else {
                        workNs += System.nanoTime() - t0;
                    }
                }
                corvid.feature.OptiFineCalls.keepBoxes = true;
                mc.theWorld.setBlockToAir(signAt);
                boolean sameBox = boxVanilla != null && String.valueOf(boxVanilla).equals(String.valueOf(boxKept));
                result("tile-boxes", sameBox && boxNs < workNs, String.format("500000 skull render boxes each way: worked out %.0f ns each, kept %.1f ns each; same box: %s (%s)",
                        workNs / 5e5, boxNs / 5e5, sameBox, boxKept));
                result("map-colours", same, String.format("400 map texture updates: vanilla colour loop %.0f us each, whole update with the table %.0f us each (upload included);"
                        + " 400 updates with the same pixels %.1f us each (skipped); a changed pixel redrawn: %s",
                        vanilla / 400e3, cached / 400e3, unchanged / 400e3, redrawn));
                result("map-vertices", Failures.count == 0 && corvid.feature.Visuals.mapQuads > 0, String.format("100 maps in frames, display lists on, 0.75 s each: square's vertices built and thrown away %.0f fps (%.0f us CPU a frame), skipped %.0f fps (%.0f us)",
                        mapBuiltFps, mapBuiltCpu, namesFps[1], namesCpu[1]));
                result("frame-cache", corvid.feature.BlockModelCache.served > 0 && corvid.feature.Visuals.mapQuads > 0 && corvid.feature.Visuals.mapInstancesKept > 0 && namesCpu[1] < namesCpu[0], String.format(
                        "200 item frames, 100 with maps, %d map squares from the list, %d map drawers kept, 1.5 s each:", corvid.feature.Visuals.mapQuads, corvid.feature.Visuals.mapInstancesKept) + String.format(" built every frame %.0f fps (%.0f us CPU a frame), from display lists %.0f fps (%.0f us); %d models built, %d replays",
                        namesFps[0], namesCpu[0], namesFps[1], namesCpu[1], corvid.feature.BlockModelCache.built, corvid.feature.BlockModelCache.served));
                break;
            case 3340:
                mc.displayGuiScreen(corvid.gui.OptionsScreen.market(null));
                break;
            case 3341:
                if (corvid.feature.ProfileMarket.status.startsWith("Loading") && searchWaits++ < 300) {
                    this.step--;
                    break;
                }
                searchWaits = 0;
                marketStatus = corvid.feature.ProfileMarket.status;
                // How a listed profile looks, shown on this screen only: nothing is shared.
                java.util.List<corvid.feature.ProfileMarket.Entry> shown = new java.util.ArrayList<>(corvid.feature.ProfileMarket.entries);
                com.google.gson.JsonObject message = new com.google.gson.JsonObject();
                message.addProperty("event", "message");
                message.addProperty("id", "Selftest2");
                message.addProperty("time", System.currentTimeMillis() / 1000 - 7200);
                message.addProperty("message", corvid.feature.ProfileMarket.body("Bedwars Clean", new com.google.gson.JsonObject()));
                shown.add(0, corvid.feature.ProfileMarket.fromMessage(message.toString()));
                corvid.feature.ProfileMarket.entries = shown;
                break;
            case 3350:
                screenshot("corvid-marketplace.png");
                String status = marketStatus;
                result("marketplace-online", status.endsWith("shared profiles") || status.startsWith("Nobody"), "the marketplace read: " + status);
                mc.displayGuiScreen(null);
                break;
            case 3360: {
                net.minecraft.server.MinecraftServer saving = mc.getIntegratedServer();
                long start = System.currentTimeMillis();
                // The race that froze Save and Quit, made certain: the server runs its queued tasks (held 300 ms here) while
                // the player's leaving arrives and the game asks it to log the players out; that request is queued after
                // the server emptied its queue, the leaving stops the server in the same tick, and the request is never run.
                mc.getIntegratedServer().addScheduledTask(() -> {
                    try {
                        Thread.sleep(300);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                });
                Thread.sleep(50);
                mc.theWorld.sendQuittingDisconnectingPacket();
                mc.loadWorld(null);
                mc.displayGuiScreen(new net.minecraft.client.gui.GuiMainMenu());
                long took = System.currentTimeMillis() - start;
                net.minecraft.server.MinecraftServer server = saving;
                boolean early = !server.isServerStopped();
                corvid.feature.ServerStop.finish();
                result("save-later", early && server.isServerStopped() && corvid.feature.ServerStop.left > 0, "the menu came after " + took
                        + " ms with the world still being saved: " + early + "; saved " + corvid.feature.ServerStop.waited + " ms later");
                result("save-quit", took < 20_000 && mc.theWorld == null && Watchdog.dumps == 0
                        && (ONLY != null || corvid.feature.ServerStop.abandoned > 0), "Save and Quit with the world open to LAN and"
                        + " a failed P2P join: done in " + took + " ms; freezes written by the watchdog: " + Watchdog.dumps
                        + "; waits given up on a server already stopped: " + corvid.feature.ServerStop.abandoned);
                result("world-gc", corvid.feature.ServerStop.worldGcSkipped > 0, corvid.feature.ServerStop.worldGcSkipped
                        + " full garbage collections skipped on world changes");
                return true;
            }
            default:
                break;
        }
        return false;
    }

    private static Field chatLines() throws NoSuchFieldException {
        for (String name : new String[] {"field_146252_h", "chatLines"}) {
            try {
                Field field = GuiNewChat.class.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException e) {
                continue;
            }
        }
        throw new NoSuchFieldException("GuiNewChat.chatLines");
    }

    private static void delete(File file) {
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) {
                delete(child);
            }
        }
        file.delete();
    }

    /** Menu backgrounds, Controls without Corvid's keys, the centred crosshair: out of run, which is at the size limit of one method. */
    private int fogTypeWas;

    /** Mean brightness of a screenshot's left strip (x below 150, from y 60 to 40 above the bottom), top half and bottom half. */
    private double[] strip(String name) {
        try {
            java.awt.image.BufferedImage im = javax.imageio.ImageIO.read(new File(mc.mcDataDir, "screenshots/" + name));
            double[] sum = new double[2];
            int[] n = new int[2];
            int bottom = im.getHeight() - 40;
            for (int y = 60; y < bottom; y++) {
                int half = y < (60 + bottom) / 2 ? 0 : 1;
                for (int x = 0; x < 150; x++) {
                    int c = im.getRGB(x, y);
                    sum[half] += ((c >> 16 & 255) + (c >> 8 & 255) + (c & 255)) / 3.0;
                    n[half]++;
                }
            }
            return new double[] {sum[0] / n[0], sum[1] / n[1]};
        } catch (java.io.IOException | RuntimeException e) {
            return new double[] {-100, -100};
        }
    }

    private void menuSteps(int step) {
        switch (step) {
            case 3300:
                corvid.theme.Menus.lastBackground = "";
                mc.displayGuiScreen(new net.minecraft.client.gui.GuiIngameMenu());
                break;
            case 3302:
                screenshot("corvid-pause-clear.png");
                menuBackgrounds = "pause " + corvid.theme.Menus.lastBackground;
                corvid.theme.Menus.lastBackground = "";
                mc.displayGuiScreen(new net.minecraft.client.gui.GuiOptions(new net.minecraft.client.gui.GuiIngameMenu(), mc.gameSettings));
                break;
            case 3304:
                screenshot("corvid-options-lock.png");
                menuBackgrounds += ", options " + corvid.theme.Menus.lastBackground;
                corvid.theme.Menus.lastBackground = "";
                mc.displayGuiScreen(new net.minecraft.client.gui.GuiControls(null, mc.gameSettings));
                break;
            case 3306: {
                screenshot("corvid-controls-panorama.png");
                menuBackgrounds += ", controls " + corvid.theme.Menus.lastBackground;
                int rows = -1, expected = 0;
                java.util.Set<String> categories = new java.util.HashSet<String>();
                for (net.minecraft.client.settings.KeyBinding k : mc.gameSettings.keyBindings) {
                    if (!"Corvid".equals(k.getKeyCategory())) {
                        expected++;
                        categories.add(k.getKeyCategory());
                    }
                }
                expected += categories.size();
                try {
                    for (java.lang.reflect.Field f : net.minecraft.client.gui.GuiControls.class.getDeclaredFields()) {
                        if (f.getType() == net.minecraft.client.gui.GuiKeyBindingList.class) {
                            f.setAccessible(true);
                            Object list = f.get(mc.currentScreen);
                            for (java.lang.reflect.Field e : net.minecraft.client.gui.GuiKeyBindingList.class.getDeclaredFields()) {
                                if (e.getType().isArray()) {
                                    e.setAccessible(true);
                                    rows = java.lang.reflect.Array.getLength(e.get(list));
                                }
                            }
                        }
                    }
                } catch (ReflectiveOperationException | RuntimeException e) {
                    rows = -2;
                }
                boolean kept = java.util.Arrays.asList(mc.gameSettings.keyBindings).contains(Keys.menu)
                        && net.minecraft.client.settings.KeyBinding.getKeybinds().contains("Corvid");
                result("controls-keys", rows == expected && kept, String.format("Controls rows %d, expected without Corvid's keys %d; Corvid's keys still saved: %s",
                        rows, expected, kept));
                corvid.theme.Menus.lastBackground = "";
                mc.displayGuiScreen(new net.minecraft.client.gui.GuiScreenResourcePacks(null));
                break;
            }
            case 3308:
                menuBackgrounds += ", resource packs " + corvid.theme.Menus.lastBackground;
                mc.displayGuiScreen(null);
                customCrosshair = Modules.crosshair.enabled();
                Modules.crosshair.setEnabled(false);
                result("menu-backgrounds", menuBackgrounds.equals("pause clear, options clear, controls panorama, resource packs panorama")
                        && corvid.theme.Frost.menuBlurred > 0, menuBackgrounds + "; frames over the blurred game: " + corvid.theme.Frost.menuBlurred);
                break;
            case 3310:
                screenshot("corvid-crosshair.png");
                break;
            case 3312: {
                Modules.crosshair.setEnabled(customCrosshair);
                net.minecraft.client.gui.ScaledResolution res = new net.minecraft.client.gui.ScaledResolution(mc);
                int scale = res.getScaleFactor();
                float dx = mc.displayWidth / (2f * scale) - (res.getScaledWidth() / 2 + 0.5f);
                float dy = mc.displayHeight / (2f * scale) - (res.getScaledHeight() / 2 + 0.5f);
                // Odd windows, as after leaving fullscreen: the middle falls between two screen pixels.
                StringBuilder odd = new StringBuilder();
                boolean whole = true;
                for (int[] w : new int[][] {{1023, 765, 2}, {1017, 1017, 3}, {853, 479, 2}, {1001, 1009, 4}}) {
                    int scaled = (w[0] + w[2] - 1) / w[2];
                    float got = Events.centreShift(w[0], scaled, w[2]) * w[2];
                    float exact = (w[0] / (2f * w[2]) - (scaled / 2 + 0.5f)) * w[2];
                    whole &= got == Math.round(got) && Math.abs(got - exact) <= 0.5f;
                    odd.append(String.format(" %d/%d: %.2f (exact %.2f)", w[0], w[2], got, exact));
                }
                result("crosshair-centre", Events.crosshairDx == dx && Events.crosshairDy == dy && whole, String.format(
                        "window %dx%d, GUI scale %d: moved %.2f, %.2f GUI pixels; odd sizes, screen pixels:%s", mc.displayWidth, mc.displayHeight,
                        scale, Events.crosshairDx, Events.crosshairDy, odd));
                break;
            }
            case 3321:
                mc.displayGuiScreen(new net.minecraft.client.gui.GuiFlatPresets(new net.minecraft.client.gui.GuiCreateFlatWorld(
                        new net.minecraft.client.gui.GuiCreateWorld(null), "")));
                break;
            case 3323:
                screenshot("corvid-presets.png");
                break;
            case 3101: {
                String bare = "";
                for (Module m : Modules.all) {
                    if (m.listed && !corvid.gui.Icons.has(m.id)) {
                        bare += m.id + " ";
                    }
                }
                result("mod-icons", bare.isEmpty(), "mods without an icon: " + (bare.isEmpty() ? "none" : bare));
                String square = "";
                int rounded = 0;
                for (Module m : Modules.all) {
                    java.util.Set<String> ids = new java.util.HashSet<String>();
                    for (Setting s : m.settings) {
                        ids.add(s.id.substring(s.id.indexOf('.') + 1));
                    }
                    if (m == Modules.theme || !ids.contains("bgcolor") && !ids.contains("blur")) {
                        continue;
                    }
                    rounded++;
                    String part = m == Modules.chat ? "roundedchat." : "";
                    if (!ids.contains("rounded") || !ids.contains("radius")) {
                        square += m.id + " ";
                        continue;
                    }
                    Setting on = setting(m, part + "rounded"), size = setting(m, part + "radius");
                    double was = on.get();
                    on.set(1);
                    boolean shown = size.shown();
                    on.set(0);
                    if (on.shown() && !shown || size.shown()) {
                        square += m.id + "(slider) ";
                    }
                    on.set(was);
                }
                result("corners-everywhere", square.isEmpty() && rounded > 30, rounded + " modules with a background, without round corners: "
                        + (square.isEmpty() ? "none" : square));
                zoomPage(1);
                break;
            }
            case 3095:
                mc.displayGuiScreen(pageMenu = new MenuScreen(null));
                break;
            case 3097:
                // The menu slides in when it opens, and clicks are taken where it is drawn.
                if (++sizeWait < 10) {
                    this.step--;
                    break;
                }
                pressSize(0);
                break;
            case 3099:
                screenshot("corvid-mods-small.png");
                pressSize(1);
                result("mod-square-sizes", sizeColumns[1] > sizeColumns[0] && sizeColumns[2] == sizeColumns[0],
                        "squares in a row: " + java.util.Arrays.toString(sizeColumns));
                mc.displayGuiScreen(null);
                break;
            case 3103:
                screenshot("corvid-zoom-optifine.png");
                zoomPage(0);
                break;
            case 3105: {
                screenshot("corvid-zoom-corvid.png");
                Modules.zoom.setEnabled(false);
                KeyBinding of = zoomKey("optifinekey");
                result("zoom-page", zoomBad.isEmpty() && (of == null || of.getKeyCode() == of.getKeyCodeDefault()), zoomBad.isEmpty()
                        ? "OptiFine's zoom shows its key only, Corvid's its settings with OptiFine's key unbound, given back when switched off" : zoomBad);
                Modules.zoom.setEnabled(true);
                mc.displayGuiScreen(null);
                break;
            }
            case 3107:
                if (menuTools()) {
                    this.step--;
                }
                break;
            case 3335: {
                Setting override = null;
                for (Setting x : Modules.fog.settings) {
                    if (x.id.equals("override")) {
                        override = x;
                    }
                }
                boolean fogLocked = false, fogFree = false;
                try {
                    java.lang.reflect.Field type = mc.gameSettings.getClass().getDeclaredField("ofFogType");
                    type.setAccessible(true);
                    int was = type.getInt(mc.gameSettings);
                    double before = override.get();
                    override.set(0);
                    type.setInt(mc.gameSettings, 3);
                    override.cycle(false);
                    fogLocked = !override.on();
                    type.setInt(mc.gameSettings, 2);
                    override.cycle(false);
                    fogFree = override.on();
                    type.setInt(mc.gameSettings, was);
                    override.set(before);
                } catch (ReflectiveOperationException e) {
                    System.out.println("[corvid] fog type: " + e);
                }
                // The accent may pulse: the icon only has to start in it rather than in the red art.
                int accent = Modules.theme.accentColor.color() & 0xFFFFFF;
                boolean defaultAccent = accent == ((int) (long) Modules.theme.accentColor.defaultValue & 0xFFFFFF);
                boolean icon = defaultAccent || !Modules.theme.enabled() ? corvid.theme.Tint.startIcon == -1 : corvid.theme.Tint.startIcon >= 0;
                Setting one = Setting.number("t1", "t1", 3, 0, 10, 1), tenth = Setting.number("t2", "t2", 0.9, 0, 2, 0.1),
                        twentieth = Setting.number("t3", "t3", 0.25, 0, 1, 0.05);
                String shown = one.display() + " " + tenth.display() + " " + twentieth.display();
                boolean slider = shown.replace(',', '.').equals("3 0.9 0.25");
                result("fog-icon-sliders", fogLocked && fogFree && icon && slider, String.format(
                        "Override density with OptiFine fog off stays off %s, on Fancy turns on %s; window icon at start in %06X (accent %06X); sliders show %s",
                        fogLocked, fogFree, corvid.theme.Tint.startIcon & 0xFFFFFF, accent, shown));
                break;
            }
            case 3347:
                if (fonts()) {
                    this.step--;
                }
                break;
            case 3309:
                sliders();
                break;
            case 3343:
                try {
                    java.lang.reflect.Field type = mc.gameSettings.getClass().getDeclaredField("ofFogType");
                    type.setAccessible(true);
                    fogTypeWas = type.getInt(mc.gameSettings);
                    type.setInt(mc.gameSettings, 3);
                } catch (ReflectiveOperationException e) {
                    System.out.println("[corvid] fog type: " + e);
                }
                mc.displayGuiScreen(new corvid.gui.SettingsScreen(null, Modules.fog));
                break;
            case 3353:
                try {
                    java.lang.reflect.Field f = corvid.theme.Menus.class.getDeclaredField("darkPack");
                    f.setAccessible(true);
                    f.set(null, Boolean.TRUE);
                } catch (ReflectiveOperationException e) {
                    System.out.println("[corvid] dark pack: " + e);
                }
                mc.displayGuiScreen(new net.minecraft.client.gui.inventory.GuiCrafting(mc.thePlayer.inventory, mc.theWorld, new net.minecraft.util.BlockPos(mc.thePlayer)));
                break;
            case 3354:
                screenshot("corvid-crafting-dark-pack.png");
                break;
            case 3355: {
                int brightest = 0;
                try {
                    java.awt.image.BufferedImage im = javax.imageio.ImageIO.read(new File(mc.mcDataDir, "screenshots/corvid-crafting-dark-pack.png"));
                    net.minecraft.client.gui.inventory.GuiContainer gui = (net.minecraft.client.gui.inventory.GuiContainer) mc.currentScreen;
                    int scale = new net.minecraft.client.gui.ScaledResolution(mc).getScaleFactor();
                    int left = (gui.width - 176) / 2 + 28, top = (gui.height - 166) / 2 + 6;
                    for (int y = top * scale; y < (top + 8) * scale; y++) {
                        for (int x = left * scale; x < (left + 48) * scale; x++) {
                            int c = im.getRGB(x, y);
                            brightest = Math.max(brightest, ((c >> 16 & 255) + (c >> 8 & 255) + (c & 255)) / 3);
                        }
                    }
                } catch (java.io.IOException | RuntimeException e) {
                    System.out.println("[corvid] crafting label: " + e);
                }
                corvid.theme.Menus.packChanged();
                mc.displayGuiScreen(null);
                result("dark-pack-labels", brightest >= 220, "brightest pixel of the crafting table's \"Crafting\" label with a dark pack: " + brightest
                        + "; label colour with the test home's own pack: " + Integer.toHexString(corvid.theme.Menus.label(0x404040)));
                break;
            }
            case 3357:
                marketCheck();
                marketDeleteCheck();
                try {
                    boolean waits = corvid.feature.FriendInvites.waitsForAnswer(), whole = corvid.feature.FriendInvites.textCheck();
                    result("friends-join-and-text", waits && whole, "a join waits past 20 s for the answer: " + waits
                            + ", letters cut by a read come out whole: " + whole);
                } catch (Exception e) {
                    result("friends-join-and-text", false, e.toString());
                }
                break;
            case 3346:
                if (cornersZoomKey()) {
                    this.step--;
                }
                break;
            case 3348:
                if (modPage()) {
                    this.step--;
                }
                break;
            case 3351:
                if (inventoryPlayer()) {
                    this.step--;
                }
                break;
            case 3349:
                if (tabCorners()) {
                    this.step--;
                }
                break;
            case 3344:
                if (backgroundBlur()) {
                    this.step--;
                }
                break;
            case 3342:
                if (cleanLook()) {
                    this.step--;
                }
                break;
            case 3352:
                softEdgeSetUp();
                break;
            case 3359:
                softEdgeCheck();
                break;
            case 3358: {
                // ntfy that takes the connection and never answers: the read gives up after 15 s, twice.
                String topic = corvid.feature.ProfileMarket.topicRead;
                try (java.net.ServerSocket silent = new java.net.ServerSocket(0, 5, java.net.InetAddress.getLoopbackAddress())) {
                    corvid.feature.ProfileMarket.entries = java.util.Collections.emptyList();
                    corvid.feature.ProfileMarket.topicRead = "http://127.0.0.1:" + silent.getLocalPort();
                    corvid.feature.ProfileMarket.refresh();
                    long from = System.currentTimeMillis();
                    while (corvid.feature.ProfileMarket.entries.isEmpty() && System.currentTimeMillis() - from < 10_000) {
                        Thread.sleep(20);
                    }
                    long shown = System.currentTimeMillis() - from;
                    int listed = corvid.feature.ProfileMarket.entries.size();
                    while (corvid.feature.ProfileMarket.status.startsWith("Loading") && System.currentTimeMillis() - from < 40_000) {
                        Thread.sleep(50);
                    }
                    String status = corvid.feature.ProfileMarket.status;
                    result("market-ntfy-silent", listed > 0 && shown < 10_000 && status.startsWith(listed + " shared") && status.contains("newest")
                            && corvid.feature.ProfileMarket.pickCheck(), listed + " kept profiles shown after " + shown + " ms, then after "
                            + (System.currentTimeMillis() - from) + " ms: " + status + "; keys picked by owner: " + corvid.feature.ProfileMarket.pickCheck());
                } catch (Exception e) {
                    result("market-ntfy-silent", false, e.toString());
                } finally {
                    corvid.feature.ProfileMarket.topicRead = topic;
                }
                break;
            }
            case 3356: {
                KeyBinding corvidKey = Keys.menu;
                int corvidWas = corvidKey.getKeyCode();
                corvidKey.setKeyCode(org.lwjgl.input.Keyboard.KEY_F7);
                mc.gameSettings.keyBindJump.setKeyCode(org.lwjgl.input.Keyboard.KEY_F8);
                net.minecraft.client.gui.GuiControls controls = new net.minecraft.client.gui.GuiControls(null, mc.gameSettings);
                mc.displayGuiScreen(controls);
                try {
                    java.lang.reflect.Field listField = null;
                    for (String n : new String[] {"field_146292_n", "buttonList"}) {
                        try {
                            listField = net.minecraft.client.gui.GuiScreen.class.getDeclaredField(n);
                        } catch (NoSuchFieldException e) {
                            continue;
                        }
                    }
                    listField.setAccessible(true);
                    @SuppressWarnings("unchecked")
                    java.util.List<net.minecraft.client.gui.GuiButton> buttons = (java.util.List<net.minecraft.client.gui.GuiButton>) listField.get(controls);
                    net.minecraft.client.gui.GuiButton reset = null;
                    for (net.minecraft.client.gui.GuiButton b : buttons) {
                        if (b.id == 201) {
                            reset = b;
                        }
                    }
                    java.lang.reflect.Method click = null;
                    for (String n : new String[] {"func_146284_a", "actionPerformed"}) {
                        try {
                            click = net.minecraft.client.gui.GuiScreen.class.getDeclaredMethod(n, net.minecraft.client.gui.GuiButton.class);
                        } catch (NoSuchMethodException e) {
                            continue;
                        }
                    }
                    click.setAccessible(true);
                    if (!net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.client.event.GuiScreenEvent.ActionPerformedEvent.Pre(controls, reset, buttons))) {
                        click.invoke(controls, reset);
                        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.client.event.GuiScreenEvent.ActionPerformedEvent.Post(controls, reset, buttons));
                    }
                } catch (ReflectiveOperationException | RuntimeException e) {
                    System.out.println("[corvid] reset keys: " + e);
                }
                boolean kept = corvidKey.getKeyCode() == org.lwjgl.input.Keyboard.KEY_F7, jumpReset = mc.gameSettings.keyBindJump.getKeyCode() == mc.gameSettings.keyBindJump.getKeyCodeDefault();
                boolean back = java.util.Arrays.asList(mc.gameSettings.keyBindings).contains(corvidKey);
                corvidKey.setKeyCode(corvidWas);
                KeyBinding.resetKeyBindingArrayAndHash();
                mc.displayGuiScreen(null);
                result("reset-keys-skips-corvid", kept && jumpReset && back, "Corvid's " + corvidKey.getKeyDescription() + " kept: " + kept
                        + ", jump reset: " + jumpReset + ", Corvid keys back in the list: " + back);
                break;
            }
            case 3345:
                screenshot("corvid-fog-locked.png");
                try {
                    java.lang.reflect.Field type = mc.gameSettings.getClass().getDeclaredField("ofFogType");
                    type.setAccessible(true);
                    type.setInt(mc.gameSettings, fogTypeWas);
                } catch (ReflectiveOperationException e) {
                    System.out.println("[corvid] fog type: " + e);
                }
                mc.displayGuiScreen(null);
                break;
            case 3331:
                mc.displayGuiScreen(new corvid.gui.SettingsScreen(null, Modules.get("fps")));
                break;
            case 3333: {
                screenshot("corvid-fps-settings.png");
                Module fps = Modules.get("fps");
                java.util.Map<String, Setting> by = new java.util.HashMap<String, Setting>();
                for (Setting x : fps.settings) {
                    by.put(x.id, x);
                }
                boolean ok = by.get("background").defaultValue == 1 && by.get("reversed").defaultValue == 1
                        && (long) by.get("bgcolor").defaultValue == 0x80000000L && by.get("textcolor").hideCode;
                result("fps-defaults", ok, String.format("FPS defaults: background %s, reversed %s, background colour %08X, text colour code hidden %s",
                        by.get("background").defaultValue, by.get("reversed").defaultValue, (long) by.get("bgcolor").defaultValue, by.get("textcolor").hideCode));
                mc.displayGuiScreen(null);
                break;
            }
            case 3316: {
                net.minecraft.client.gui.GuiCreateWorld create = new net.minecraft.client.gui.GuiCreateWorld(null);
                mc.displayGuiScreen(create);
                break;
            }
            case 3318:
                screenshot("corvid-create-world.png");
                try {
                    java.lang.reflect.Method more = net.minecraft.client.gui.GuiCreateWorld.class.getDeclaredMethod("func_146316_a", boolean.class);
                    more.setAccessible(true);
                    more.invoke(mc.currentScreen, true);
                } catch (ReflectiveOperationException | RuntimeException e) {
                    System.out.println("[corvid] more world options: " + e);
                }
                break;
            case 3319: {
                screenshot("corvid-create-world-more.png");
                mc.displayGuiScreen(null);
                // The player's chunk taken away for a moment: the player stays put instead of falling, then goes on.
                int before = corvid.feature.WorldLoad.heldTicks;
                net.minecraft.client.multiplayer.WorldClient w = mc.theWorld;
                double y = mc.thePlayer.posY;
                int cx = net.minecraft.util.MathHelper.floor_double(mc.thePlayer.posX) >> 4, cz = net.minecraft.util.MathHelper.floor_double(mc.thePlayer.posZ) >> 4;
                w.doPreChunk(cx, cz, false);
                for (int i = 0; i < 5; i++) {
                    mc.thePlayer.onUpdate();
                }
                boolean stayed = Math.abs(mc.thePlayer.posY - y) < 1e-6;
                result("player-waits-for-chunk", stayed && corvid.feature.WorldLoad.heldTicks - before == 5, String.format(
                        "player's chunk not there: held %d of 5 ticks, moved %.3f blocks down", corvid.feature.WorldLoad.heldTicks - before, y - mc.thePlayer.posY));
                break;
            }
            case 3314: {
                corvid.theme.Theme theme = Modules.theme;
                double was = theme.accentColor.get();
                theme.accentColor.set(0xFF8C70F3L);
                net.minecraft.util.ResourceLocation art = new net.minecraft.util.ResourceLocation("corvid", "textures/gui/background.png");
                long t0 = System.nanoTime();
                net.minecraft.util.ResourceLocation first = corvid.theme.Tint.of(art);
                long took = System.nanoTime() - t0;
                theme.accentColor.set(was);
                result("art-first-frame", first != art && corvid.theme.Tint.waited > 0, String.format(
                        "background picture in a new accent: the first frame already has it: %s (waited %.1f ms)", first != art, took / 1e6));
                break;
            }
            default:
                break;
        }
    }
}
