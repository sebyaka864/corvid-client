package corvid.feature;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import com.google.common.collect.Ordering;
import com.mojang.authlib.GameProfile;

import corvid.Failures;
import corvid.Module;
import corvid.Modules;
import corvid.Render;
import corvid.Setting;
import corvid.theme.Menus;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiPlayerTabOverlay;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EnumPlayerModelParts;
import net.minecraft.scoreboard.IScoreObjectiveCriteria;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IChatComponent;
import net.minecraft.world.WorldSettings;

/**
 * The player list (Tab), drawn by Corvid while this is on (see corvid.core.ScreenTransformer): header and footer,
 * heads, ping as bars or numbers, fonts, shadows, your own row first and marked, and the panel's look.
 */
public final class TabList extends Module {
    /** Lists drawn so far; the self test checks it works. */
    public static int drawn;
    private final Setting noHeader = add(Setting.bool("noheader", "Disable header", false));
    private final Setting noFooter = add(Setting.bool("nofooter", "Disable footer", false));
    private final Setting noHeads = add(Setting.bool("noheads", "Disable player heads", false));
    private final Setting headerShadow = add(Setting.bool("headershadow", "Header and footer text shadow", true));
    private final Setting numbers = add(Setting.bool("numbers", "Show ping numbers", false));
    private final Setting hidePing = add(Setting.bool("hideping", "Hide ping", false));
    private final Setting dynamic = add(Setting.bool("dynamicping", "Dynamic ping color", true).showIf(() -> numbers.on()));
    private final Setting nameShadow = add(Setting.bool("nameshadow", "Name text shadow", true));
    private final Setting pingShadow = add(Setting.bool("pingshadow", "Ping text shadow", true).showIf(() -> numbers.on()));
    private final Setting font = add(HdFont.own());
    private final Setting selfTop = add(Setting.bool("selftop", "Move self to top", false));
    private final Setting borderWidth = add(Setting.number("borderwidth", "Border width", 0, 0, 10, 1));
    private final Setting scale = add(Setting.choice("scale", "Scale", 0, "Auto", "Small", "Normal", "Large", "Extra Large"));
    {
        addCorners(0);
    }
    private final Setting background = add(Setting.colorArgb("bgcolor", "Background color", 0x80000000));
    {
        addSoftEdge(() -> true);
        addBlur(() -> background.argb() >>> 24 != 0);
    }
    private final Setting borderColor = add(Setting.colorArgb("bordercolor", "Border color", 0xFFE8303A).showIf(() -> borderWidth.get() > 0));
    private final Setting rowColor = add(Setting.colorArgb("rowcolor", "Rows color", 0x20FFFFFF));
    private final Setting highlight = add(Setting.bool("highlight", "Highlight own name", false));
    private final Setting highlightColor = add(Setting.color("highlightcolor", "Own name color", 3).showIf(() -> highlight.on()));
    private boolean pushed, held;
    /** What the game last drew the list with, for the way back up after the key is let go. */
    private GuiPlayerTabOverlay lastTab;
    private int lastWidth, bottom;
    private Scoreboard lastScores;
    private ScoreObjective lastObjective;
    private static Field headerField, footerField, orderField;
    private static Method scores, ping;

    public TabList() {
        super("tablist", "Tab List", "The player list: header, footer, heads, ping, fonts, shadows and its look", false);
        category = "Visual";
    }

    /** Before 0.11: header and footer were "show" switches. */
    @Override
    protected void migrate(com.google.gson.JsonObject settings) {
        cornersToSwitch(settings);
        com.google.gson.JsonElement corvid = settings.remove("corvidfont"), vanilla = settings.remove("vanillafont");
        if (vanilla != null && vanilla.getAsDouble() > 0) {
            settings.addProperty("font", 1);
        } else if (corvid != null && corvid.getAsDouble() > 0) {
            settings.addProperty("font", 2);
        }
        if (settings.has("header") && !settings.has("noheader")) {
            settings.addProperty("noheader", settings.get("header").getAsDouble() == 0 ? 1 : 0);
        }
        if (settings.has("footer") && !settings.has("nofooter")) {
            settings.addProperty("nofooter", settings.get("footer").getAsDouble() == 0 ? 1 : 0);
        }
    }

    public void begin(ScaledResolution res) {
        drawn++;
        held = true;
        place(res, Animations.tabList(true, System.nanoTime()));
    }

    /** After the whole overlay: the list goes back up once the key is let go. */
    public void leaving(ScaledResolution res) {
        boolean now = held;
        held = false;
        if (now || lastTab == null) {
            return;
        }
        float open = Animations.tabList(false, System.nanoTime());
        if (open <= 0 || !enabled() || mc.thePlayer == null) {
            lastTab = null;
            lastScores = null;
            lastObjective = null;
            return;
        }
        GlStateManager.disableLighting();
        GlStateManager.enableAlpha();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        place(res, open);
        try {
            render(lastTab, lastWidth, lastScores, lastObjective);
        } finally {
            end();
        }
    }

    private void place(ScaledResolution res, float open) {
        float f = scale.index() == 0 ? 1 : scale.index() / (float) res.getScaleFactor();
        GlStateManager.pushMatrix();
        GlStateManager.translate(res.getScaledWidth() / 2f, (open - 1) * (bottom == 0 ? res.getScaledHeight() : bottom * f), 0);
        GlStateManager.scale(f, f, 1);
        GlStateManager.translate(-res.getScaledWidth() / 2f, 0, 0);
        pushed = true;
    }

    public void end() {
        if (pushed) {
            pushed = false;
            GlStateManager.popMatrix();
        }
    }

    private static Field field(String... names) throws NoSuchFieldException {
        for (String name : names) {
            try {
                Field f = GuiPlayerTabOverlay.class.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException e) {
                continue;
            }
        }
        throw new NoSuchFieldException("GuiPlayerTabOverlay." + names[1]);
    }

    private static Method method(String srg, String name, Class<?>... types) throws NoSuchMethodException {
        Method m;
        try {
            m = GuiPlayerTabOverlay.class.getDeclaredMethod(srg, types);
        } catch (NoSuchMethodException e) {
            m = GuiPlayerTabOverlay.class.getDeclaredMethod(name, types);
        }
        m.setAccessible(true);
        return m;
    }

    /** GuiPlayerTabOverlay.renderPlayerlist: true when the list was drawn here (vanilla then returns at once). */
    public static boolean render(GuiPlayerTabOverlay tab, int width, Scoreboard scoreboard, ScoreObjective objective) {
        TabList m = Modules.tabList;
        if (!Menus.ready || !m.enabled() || mc.thePlayer == null) {
            return false;
        }
        int was = HdFont.use(m.font);
        try {
            m.lastTab = tab;
            m.lastWidth = width;
            m.lastScores = scoreboard;
            m.lastObjective = objective;
            m.draw(tab, width, scoreboard, objective);
        } catch (ReflectiveOperationException | RuntimeException e) {
            Failures.report(m, e);
        } finally {
            HdFont.back(was);
        }
        return true;
    }

    @SuppressWarnings("unchecked")
    private void draw(GuiPlayerTabOverlay tab, int width, Scoreboard scoreboard, ScoreObjective objective) throws ReflectiveOperationException {
        if (headerField == null) {
            headerField = field("field_175256_i", "header");
            footerField = field("field_175255_h", "footer");
            orderField = field("field_175252_a", "field_175252_a");
            scores = method("func_175247_a", "drawScoreboardValues", ScoreObjective.class, int.class, String.class, int.class, int.class,
                    NetworkPlayerInfo.class);
            ping = method("func_175245_a", "drawPing", int.class, int.class, int.class, NetworkPlayerInfo.class);
        }
        FontRenderer fr = mc.fontRendererObj;
        List<NetworkPlayerInfo> list = ((Ordering<NetworkPlayerInfo>) orderField.get(null)).sortedCopy(mc.thePlayer.sendQueue.getPlayerInfoMap());
        if (selfTop.on()) {
            for (int i = 0; i < list.size(); i++) {
                if (list.get(i).getGameProfile().getId().equals(mc.thePlayer.getUniqueID())) {
                    list.add(0, list.remove(i));
                    break;
                }
            }
        }
        int nameW = 0, scoreW = 0, badgeW = 0;
        for (NetworkPlayerInfo info : list) {
            nameW = Math.max(nameW, fr.getStringWidth(tab.getPlayerName(info) + CorvidUsers.tabSuffix(info.getGameProfile().getId())));
            if (badgeW == 0 && CorvidUsers.tabBadge(info.getGameProfile().getId()) != null) {
                badgeW = 9;
            }
            if (objective != null && objective.getRenderType() != IScoreObjectiveCriteria.EnumRenderType.HEARTS) {
                scoreW = Math.max(scoreW, fr.getStringWidth(" " + scoreboard.getValueFromObjective(info.getGameProfile().getName(), objective).getScorePoints()));
            }
        }
        list = list.subList(0, Math.min(list.size(), 80));
        int count = list.size(), rows = count, cols = 1;
        while (rows > 20) {
            cols++;
            rows = (count + cols - 1) / cols;
        }
        boolean heads = (mc.isIntegratedServerRunning() || mc.getNetHandler().getNetworkManager().getIsencrypted()) && !noHeads.on();
        int scoreCol = objective == null ? 0 : objective.getRenderType() == IScoreObjectiveCriteria.EnumRenderType.HEARTS ? 90 : scoreW;
        int pingW = hidePing.on() ? 0 : numbers.on() ? fr.getStringWidth("999ms") + 2 : 10;
        int colW = Math.min(cols * ((heads ? 9 : 0) + badgeW + nameW + scoreCol + 3 + pingW), width - 50) / cols;
        int left = width / 2 - (colW * cols + (cols - 1) * 5) / 2, top = 10, boxW = colW * cols + (cols - 1) * 5;
        List<String> header = lines(noHeader.on() ? null : (IChatComponent) headerField.get(tab), width);
        List<String> footer = lines(noFooter.on() ? null : (IChatComponent) footerField.get(tab), width);
        for (String s : header) {
            boxW = Math.max(boxW, fr.getStringWidth(s));
        }
        for (String s : footer) {
            boxW = Math.max(boxW, fr.getStringWidth(s));
        }
        // Round corners need room, or the first and last rows stick out of them.
        int pad = (int) Math.ceil(roundness() * 0.3);
        panel(width / 2 - boxW / 2 - 1 - pad, top - 1 - pad, width / 2 + boxW / 2 + 1 + pad, top + rows * 9 + pad
                + (header.isEmpty() ? 0 : header.size() * fr.FONT_HEIGHT + 1) + (footer.isEmpty() ? 0 : footer.size() * fr.FONT_HEIGHT + 1));
        if (!header.isEmpty()) {
            for (String s : header) {
                fr.drawString(s, width / 2 - fr.getStringWidth(s) / 2, top, -1, headerShadow.on());
                top += fr.FONT_HEIGHT;
            }
            top++;
        }
        for (int k = 0; k < count; k++) {
            int x = left + k / rows * (colW + 5), y = top + k % rows * 9;
            Gui.drawRect(x, y, x + colW, y + 8, rowColor.color());
            GlStateManager.color(1, 1, 1, 1);
            GlStateManager.enableAlpha();
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
            NetworkPlayerInfo info = list.get(k);
            GameProfile profile = info.getGameProfile();
            int nameX = x;
            if (heads) {
                head(info, profile, x, y);
                nameX += 9;
            }
            if (badgeW > 0) {
                net.minecraft.util.ResourceLocation badge = CorvidUsers.tabBadge(profile.getId());
                if (badge != null) {
                    CorvidUsers.drawTab(badge, profile.getId(), nameX, y);
                }
                nameX += badgeW;
            }
            String name = tab.getPlayerName(info);
            boolean spectator = info.getGameType() == WorldSettings.GameType.SPECTATOR;
            int color = spectator ? -1862270977 : -1;
            if (highlight.on() && profile.getId().equals(mc.thePlayer.getUniqueID())) {
                name = EnumChatFormatting.getTextWithoutFormattingCodes(name);
                color = highlightColor.color();
            }
            name += CorvidUsers.tabSuffix(profile.getId());
            fr.drawString(spectator ? EnumChatFormatting.ITALIC + name : name, nameX, y, color, nameShadow.on());
            if (objective != null && !spectator) {
                int from = nameX + nameW + 1, to = from + scoreCol;
                if (to - from > 5) {
                    scores.invoke(tab, objective, y, profile.getName(), from, to, info);
                }
            }
            if (!hidePing.on()) {
                if (numbers.on()) {
                    int ms = info.getResponseTime();
                    String text = ms + "ms";
                    fr.drawString(text, x + colW - fr.getStringWidth(text) - 1, y, dynamic.on() ? pingColor(ms) : -1, pingShadow.on());
                } else {
                    ping.invoke(tab, colW, x, y, info);
                }
            }
        }
        if (!footer.isEmpty()) {
            top += rows * 9 + 1;
            for (String s : footer) {
                fr.drawString(s, width / 2 - fr.getStringWidth(s) / 2, top, -1, headerShadow.on());
                top += fr.FONT_HEIGHT;
            }
        }
        GlStateManager.color(1, 1, 1, 1);
    }

    private static List<String> lines(IChatComponent text, int width) {
        return text == null ? new ArrayList<String>() : mc.fontRendererObj.listFormattedStringToWidth(text.getFormattedText(), width - 50);
    }

    /** The background and border of the whole list: header, players and footer are one shape. */
    private void panel(int x1, int y1, int x2, int y2) {
        bottom = y2 + edge();
        float r = roundness();
        blur(x1, y1, x2, y2, r, r, edge(), true);
        Render.softEdge(x1, y1, x2, y2, r, r, edge(), background.color());
        if (r > 0 && edge() == 0) {
            Render.smoothBox(x1, y1, x2, y2, r, background.color(), 0, 0);
        } else {
            Render.roundRect(x1, y1, x2, y2, r, background.color());
        }
        int b = (int) borderWidth.get();
        if (b > 0 && r > 0) {
            Render.roundOutline(x1, y1, x2, y2, r, b, borderColor.color());
        } else {
            for (int i = 0; i < b; i++) {
                Render.outline(x1 - i, y1 - i, x2 + i, y2 + i, borderColor.color(), false);
            }
        }
    }

    /** The player's face (and hat), upside down for Dinnerbone and Grumm, as vanilla draws it. */
    private static void head(NetworkPlayerInfo info, GameProfile profile, int x, int y) {
        EntityPlayer player = mc.theWorld.getPlayerEntityByUUID(profile.getId());
        boolean flip = player != null && player.isWearing(EnumPlayerModelParts.CAPE)
                && ("Dinnerbone".equals(profile.getName()) || "Grumm".equals(profile.getName()));
        mc.getTextureManager().bindTexture(info.getLocationSkin());
        int v = 8 + (flip ? 8 : 0), h = 8 * (flip ? -1 : 1);
        Gui.drawScaledCustomSizeModalRect(x, y, 8, v, 8, h, 8, 8, 64, 64);
        if (player != null && player.isWearing(EnumPlayerModelParts.HAT)) {
            Gui.drawScaledCustomSizeModalRect(x, y, 40, v, 8, h, 8, 8, 64, 64);
        }
    }

    private static int pingColor(int ms) {
        return ms <= 0 ? 0xFFAAAAAA : ms <= 75 ? 0xFF55FF55 : ms <= 150 ? 0xFFFFFF55 : ms <= 250 ? 0xFFFFAA00 : 0xFFFF5555;
    }
}
