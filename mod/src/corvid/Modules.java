package corvid;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import corvid.feature.BackgroundFps;
import corvid.feature.BossBar;
import corvid.feature.Cape;
import corvid.feature.HdFont;
import corvid.feature.HideAchievements;
import corvid.feature.LowFire;
import corvid.feature.OldAnimations;
import corvid.feature.RoundedChat;
import corvid.feature.Chat;
import corvid.feature.ChatAnimations;
import corvid.feature.Scoreboard;
import corvid.feature.TabList;
import corvid.feature.BlockOutline;
import corvid.feature.ChatCopy;
import corvid.feature.ChatFilter;
import corvid.feature.DurabilityWarning;
import corvid.feature.Fog;
import corvid.feature.FoodTooltip;
import corvid.feature.Friends;
import corvid.feature.HitSounds;
import corvid.feature.OwnNametag;
import corvid.feature.Reconnect;
import corvid.feature.SoundFilter;
import corvid.feature.ChatMentions;
import corvid.feature.ChatTimestamps;
import corvid.feature.ChatToggle;
import corvid.feature.CleanScreen;
import corvid.feature.CompactChat;
import corvid.feature.Crosshair;
import corvid.feature.DamageTint;
import corvid.feature.DeathPosition;
import corvid.feature.DiscordPresence;
import corvid.feature.DurabilityTooltip;
import corvid.feature.Fullbright;
import corvid.feature.HitParticles;
import corvid.feature.MenuBlur;
import corvid.feature.MotionBlur;
import corvid.feature.NickHider;
import corvid.feature.ScreenshotClipboard;
import corvid.feature.ShareCoordinates;
import corvid.feature.StaticFov;
import corvid.feature.TimeChanger;
import corvid.feature.TntTimer;
import corvid.feature.ToggleSprint;
import corvid.feature.Waypoints;
import corvid.feature.WeatherChanger;
import corvid.feature.Zoom;
import corvid.hud.ArmorHud;
import corvid.hud.BlockInfoHud;
import corvid.hud.CustomTextHud;
import corvid.hud.EntityCountHud;
import corvid.hud.FrameGraphHud;
import corvid.hud.HealthHud;
import corvid.hud.LightLevelHud;
import corvid.hud.BowHud;
import corvid.hud.ClockHud;
import corvid.hud.ComboHud;
import corvid.hud.CompassHud;
import corvid.hud.CoordinatesHud;
import corvid.hud.CpsHud;
import corvid.hud.DayHud;
import corvid.hud.FpsHud;
import corvid.hud.InventoryHud;
import corvid.hud.ItemCounterHud;
import corvid.hud.KeystrokesHud;
import corvid.hud.MemoryHud;
import corvid.hud.PackHud;
import corvid.hud.PingHud;
import corvid.hud.PlayerCountHud;
import corvid.hud.PotionHud;
import corvid.hud.ReachHud;
import corvid.hud.SaturationHud;
import corvid.hud.ServerHud;
import corvid.hud.SessionHud;
import corvid.hud.SpeedHud;
import corvid.hud.StopwatchHud;
import corvid.theme.Theme;

/** Every module, in the menu's order. */
public final class Modules {
    public static final Theme theme = new Theme();
    public static final ArmorHud armor = new ArmorHud();
    public static final HudStyle style = new HudStyle();
    public static final ToggleSprint toggleSprint = new ToggleSprint();
    public static final Zoom zoom = new Zoom();
    public static final Fullbright fullbright = new Fullbright();
    public static final Crosshair crosshair = new Crosshair();
    public static final BlockOutline outline = new BlockOutline();
    public static final ChatTimestamps timestamps = new ChatTimestamps();
    public static final DurabilityTooltip durability = new DurabilityTooltip();
    public static final ScreenshotClipboard clipboard = new ScreenshotClipboard();
    public static final TimeChanger time = new TimeChanger();
    public static final HitParticles particles = new HitParticles();
    public static final NickHider nickHider = new NickHider();
    public static final CompactChat compactChat = new CompactChat();
    public static final StopwatchHud stopwatch = new StopwatchHud();
    public static final StaticFov staticFov = new StaticFov();
    public static final WeatherChanger weather = new WeatherChanger();
    public static final CleanScreen cleanScreen = new CleanScreen();
    public static final ChatMentions mentions = new ChatMentions();
    public static final MenuBlur menuBlur = new MenuBlur();
    public static final MotionBlur motionBlur = new MotionBlur();
    public static final ChatFilter chatFilter = new ChatFilter();
    public static final ChatToggle chatToggle = new ChatToggle();
    public static final ShareCoordinates shareCoordinates = new ShareCoordinates();
    public static final TntTimer tntTimer = new TntTimer();
    public static final DamageTint damageTint = new DamageTint();
    public static final Waypoints waypoints = new Waypoints();
    public static final Fog fog = new Fog();
    public static final HitSounds hitSounds = new HitSounds();
    public static final SoundFilter soundFilter = new SoundFilter();
    public static final Friends friends = new Friends();
    public static final Reconnect reconnect = new Reconnect();
    public static final OwnNametag ownNametag = new OwnNametag();
    public static final FrameGraphHud frameGraph = new FrameGraphHud();
    public static final FoodTooltip foodTooltip = new FoodTooltip();
    public static final ChatCopy chatCopy = new ChatCopy();
    public static final Scoreboard scoreboard = new Scoreboard();
    public static final TabList tabList = new TabList();
    public static final corvid.feature.CorvidUsers corvidUsers = new corvid.feature.CorvidUsers();
    public static final OldAnimations oldAnimations = new OldAnimations();
    public static final RoundedChat roundedChat = new RoundedChat();
    public static final ChatAnimations chatAnimations = new ChatAnimations();
    public static final Chat chat = new Chat(roundedChat, chatAnimations, timestamps, compactChat, mentions, chatFilter, chatToggle,
            chatCopy);
    public static final DiscordPresence discord = new DiscordPresence();
    public static final HdFont hdFont = new HdFont();
    public static final LowFire lowFire = new LowFire();
    public static final BossBar bossBar = new BossBar();
    public static final corvid.feature.Visuals visuals = new corvid.feature.Visuals();
    public static final corvid.feature.NineFixOptions nineFix = new corvid.feature.NineFixOptions();
    public static final corvid.feature.HitColor hitColor = new corvid.feature.HitColor();
    public static final corvid.feature.DebugMenu debugMenu = new corvid.feature.DebugMenu();
    public static final corvid.feature.Hitboxes hitboxes = new corvid.feature.Hitboxes();
    public static final corvid.feature.ItemPhysics itemPhysics = new corvid.feature.ItemPhysics();
    public static final corvid.feature.Perspective perspective = new corvid.feature.Perspective();
    public static final corvid.feature.Animations animations = new corvid.feature.Animations();
    public static final corvid.feature.AutoGG autoGG = new corvid.feature.AutoGG();
    public static final corvid.feature.AutoText autoText = new corvid.feature.AutoText();
    public static final corvid.feature.ChunkBorders chunkBorders = new corvid.feature.ChunkBorders();
    public static final corvid.hud.CooldownsHud cooldowns = new corvid.hud.CooldownsHud();
    public static final corvid.feature.ShinyPots shinyPots = new corvid.feature.ShinyPots();
    public static final corvid.feature.InventorySearch inventorySearch = new corvid.feature.InventorySearch();
    public static final corvid.feature.FriendInvites friendInvites = new corvid.feature.FriendInvites();

    public static final List<Module> all = Collections.unmodifiableList(new ArrayList<Module>(java.util.Arrays.asList(
            style, new FpsHud(), new CpsHud(), new KeystrokesHud(), armor, armor.pieces[0], armor.pieces[1],
            armor.pieces[2], armor.pieces[3], armor.pieces[4], new PotionHud(), new CoordinatesHud(),
            new PingHud(), new ClockHud(), new ServerHud(), new ComboHud(), new ReachHud(), new SpeedHud(),
            new MemoryHud(), new ItemCounterHud(), new CompassHud(), new InventoryHud(), new BowHud(), new SaturationHud(),
            new SessionHud(), stopwatch, new DayHud(), new PackHud(), new BlockInfoHud(), new PlayerCountHud(),
            new HealthHud(), new CustomTextHud(), new LightLevelHud(), new EntityCountHud(), frameGraph, cooldowns, autoGG, autoText,
            chunkBorders, shinyPots, inventorySearch, new corvid.hud.MouseStrokesHud(), friendInvites, hitSounds, fog, ownNametag,
            soundFilter, friends, reconnect, new DurabilityWarning(), foodTooltip, scoreboard, tabList, corvidUsers, lowFire, bossBar,
            new Cape(), new HideAchievements(),
            toggleSprint, oldAnimations, hdFont, zoom, staticFov, crosshair, outline, particles, hitColor, hitboxes, itemPhysics, perspective, animations, debugMenu, theme, menuBlur, motionBlur, fullbright,
            cleanScreen, damageTint, tntTimer, time, weather, chat,
            shareCoordinates, nickHider, waypoints, durability, clipboard, new DeathPosition(), new BackgroundFps(), discord, visuals, nineFix)));

    static {
        for (HudModule h : hud()) {
            h.addStyle();
        }
        style.category = "HUD";
        style.listed = false;
        theme.listed = false;
        for (Module m : new Module[] {toggleSprint, zoom, staticFov, crosshair, outline, particles, hitColor, hitboxes, perspective}) {
            m.category = "PvP";
        }
        for (Module m : new Module[] {theme, fullbright, cleanScreen, time, weather}) {
            m.category = "Visual";
        }
        for (Module m : new Module[] {nickHider}) {
            m.category = "Chat";
        }
    }

    /** The HUD modules, for the HUD drawn every frame. */
    public static final List<HudModule> HUD = Collections.unmodifiableList(hud());

    private Modules() {
    }

    public static List<HudModule> hud() {
        List<HudModule> list = new ArrayList<HudModule>();
        for (Module module : all) {
            if (module instanceof HudModule) {
                list.add((HudModule) module);
            }
        }
        return list;
    }

    public static Module get(String id) {
        for (Module module : all) {
            if (module.id.equals(id)) {
                return module;
            }
        }
        return null;
    }
}
