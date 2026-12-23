# Corvid

The client mod (`mod/`, `corvid-<version>.jar`) on top of modern189, installed and kept up to date by
[the launcher](LAUNCHER.md).

**Right Shift** opens the menu: the Mods, Settings and Profiles tabs at the top with a search box (just start
typing), categories on the left, every module as a square with its name, an item as its icon and its switch. A click on the
switch turns it on or off, anywhere else on the square opens its options; the lines button beside the search makes
the squares small. **Theme** opens the look of the client, **Profiles** opens Corvid Options on its Profiles tab. With **Enhanced mod sorting** on,
switched-on modules come first. The pause menu has a **Corvid** button too.

**Corvid Options** (on the title screen) has two tabs. **Settings**: pages General, Graphics and Menus (switches,
sliders, choices and keys for the client's own options, such as the menu key, the font, menu blur, menu animations and
their speed) with a search box. **Profiles**: your saved setups as cards (load, copy, delete after a second click), New Profile saves every
module, HUD place and option under a name, Open Folder opens `config/corvid-profiles`, and Profile Settings sets the
look of every HUD module at once (text colour and shadow, background, its colour, opacity, corners, border). Short
notices (a waypoint added, a profile loaded, a module that switched itself off) show as toasts in the bottom-right
corner. **Edit HUD Layout** shows every HUD module: drag them where you want, scroll over one to resize it,
right-click for its options; they snap to the screen's edges and centre (hold Shift not to snap). Everything is saved
in `config/corvid.json`. The keys are under **Corvid** in Controls.

## Modules

| Module | What | On at first start |
|---|---|---|
| HUD | Shows the HUD modules, hidden with F3. Each HUD module has its own look in its settings: text colour and shadow, background on or off, its colour, opacity, a rounded corners switch with its corner size, an accent border (and brackets for one-line modules) | yes |
| FPS | Frames per second | yes |
| CPS | Left, right or both buttons' clicks per second, with decimals, cancelled clicks left out, text order | yes |
| Keystrokes | W A S D, mouse buttons with their CPS, space bar; pressed keys light up | yes |
| Armor Status | Armour and held item with durability (number or %), coloured by what is left | yes |
| Potion Effects | Active effects with icon, level and time; blinks in the last 10 seconds | yes |
| Coordinates | X Y Z, direction, biome | yes |
| Ping | Latency to the server (hidden in singleplayer) | yes |
| Clock | Your computer's time, 24 or 12 hours | |
| Server Address | The server you are on | |
| Combo Counter | Hits landed in a row; resets when you are hit | |
| Reach Display | Distance of your last hit. A display only: reach stays vanilla | |
| Speed | Blocks per second | |
| Memory | Memory the game uses | |
| Item Counter | Healing splash potions, golden apples, ender pearls, arrows | |
| Compass | A compass strip with degrees | |
| Inventory | The 27 inventory slots on the HUD | |
| Hunger | Food level and saturation | |
| Session Time | Time in this world or on this server | |
| Stopwatch | Started, stopped and reset with its key (Controls → Corvid) | |
| Day Counter | Days passed in the world | |
| Pack Display | The resource pack you use | |
| Player Count | Players on the server | |
| Custom Text | Any text you write (`&` colour codes work) | |
| Toggle Sprint | Press sprint once to keep sprinting; optionally toggle sneak; status text | yes |
| Zoom | Corvid's zoom on a key you choose (held or toggled, scroll to zoom further, default zoom, smooth camera, mouse sensitivity), or OptiFine's zoom on its own key (C) | yes |
| Static FOV | Speed effects and sprinting no longer change the field of view (the bow's zoom stays, if you want) | |
| Fullbright | Full brightness everywhere; replaces the video settings slider (Level 0 Moody, 50 Bright, 100 Fullbright, where it starts), with a toggle key, none at first. options.txt never keeps a value past Bright | |
| Dynamic Lights | OptiFine's Dynamic Lights (fast, or fancy): held and dropped light sources light up the blocks around them | |
| Custom Crosshair | Three tabs: Custom (type, width, height, gap, thickness, colour, outline, dot), Preset (36 crosshairs, scale and extra scaling), Canvas (draw your own with a mirror; right click erases). Saved ones are in `config/corvid-crosshairs` | |
| Block Overlay | Colour, opacity, width, fill of the selected block's outline | |
| Clean Screen | Hides fire on screen (or only lowers it) and the pumpkin overlay; optionally the underwater and portal/nausea overlays and the achievement pop-ups | |
| Durability Tooltip | Durability left in item tooltips | yes |
| Time Changer | Your own time of day (a preset, or a time and its speed) and sky type, on your screen only | |
| Hit Particles | Sharpness and critical particles on every hit, up to 5 times | |
| Nick Hider | Your name in chat shows as You, Player or Me | |
| Background FPS | Lower frame rate while the game window is in the background (15 by default) | yes |
| Theme | The look of the menus and of Minecraft's buttons; see below | yes |
| Background Blur | Blurs the game behind every background: HUD, scoreboard, chat, tab list, F3 and name tags | Blur strength |
| Menu Blur | Blurs the world behind menus and the inventory (not chat) | |
| Motion Blur | A short trail behind what moves on screen | |
| Damage Tint | Red screen edges when your health is low; where it starts and how strong | |
| TNT Timer | Seconds until lit TNT explodes, above it, green to red | yes |
| Share Coordinates | A key opens chat with your coordinates typed in, ready to send | yes |
| Waypoints | B marks where you stand; a label with the distance, seen through walls; one where you die. Per server or world and dimension, in `config/corvid-waypoints.json`; another key removes the nearest | yes |
| Fog Customizer | Fog starts further away (75 to 200%), or no fog, or in a colour you pick; water, lava and blindness keep theirs | |
| Hit Sounds | A sound for every hit you land: ding, tick, pling, click or arrow hit, with pitch | |
| Sound Filter | Mutes rain, thunder, nether portals (on), and if you want explosions, pistons, mobs, note blocks | |
| Friends | Messages from or about the names you list get a coloured star | |
| Own Nametag | Your name above your head in third person | |
| Reconnect | A Reconnect button on the disconnected screen (you press it) | yes |
| Food Tooltip | Hunger and saturation food gives, in its tooltip | yes |
| Durability Warning | A warning above the hotbar and a sound when armour or the held item is about to break | yes |
| Scoreboard | Hide the sidebar, hide its red numbers (hidden by default), size 50 to 150%, background 0 to 300%, rounded corners | |
| Tab List | The player list 50 to 150% in size, moved down, background opacity 0 to 200%, rounded corners, the server's header and footer hidden | |
| Boss Bar | Hide the boss bar (servers often use it for adverts), resize it or move it down | |
| Cape | A cape on yourself that only you see: Corvid's, or your own `config/corvid/cape.png` (64x32). Needs Skin Customization → Cape on | |
| Cooldowns | Seconds until you can throw a pearl or eat a golden apple again | |
| Mouse Strokes | A dot showing how you move the mouse | |
| Item Pickups | "+3 Iron Ingot" when items come into your inventory | |
| Perspective | Look around your player in third person while it keeps facing ahead. Off on Hypixel and Gamster, which forbid it | |
| Hitbox | F3 + B hitboxes: colour and size for each kind of entity | |
| Hit Color | The colour an entity flashes when it is hit | |
| Kill Effects | A sound and lightning when someone you hit dies | |
| Item Physics | Dropped items lie on the ground, turning, and tumble while they fall | |
| Item Size | Size and place of the item in your hand | |
| Glint Color | Enchantment glint in your own colour | |
| Shiny Pots | Potions glow over their whole slot, as in 1.7 | |
| 3D Skin | Your skin's outer layer in 3D | |
| Nametags | Size, background, shadow and more for the names above players | |
| Chunk Borders | Lines on chunk edges, with a key | |
| F3 Menu | The F3 screen: its size, colours, key and place over the mods | |
| AutoGG | Says gg in chat when a game ends | |
| Auto Text | Keys that send a chat message or a command | yes |
| Corvid Users | A badge on players who use Corvid (tab list and name tags), and their ranks | yes |
| Friend Invites | Friends by code and world invites: /cfriend, /cinvite | yes |
| Animations | 1.7's look, each a switch: item and fishing rod positions, block hitting, swinging while eating, drinking or drawing a bow, always swing (punch while using an item), item switching, the third-person sword blocking pose, thrown potions, pearls and snowballs as flat pictures, hit tint on armour, the enchant glint's colour, smooth sneaking, hitboxes without the eye and look lines, a centered inventory with effects, hearts that blink only when hurt, and hurt shake (none, or 0 to 200%). Holding items in the left hand too. Only what you see; nothing extra is sent | |
| Smooth Font | Smooth text everywhere Minecraft writes (menus, chat, HUD, name tags, holograms, signs, books), in Corvid's font (Montserrat, a clean rounded sans), Segoe UI, Arial, Verdana, Tahoma, Calibri or Consolas. Bold, size. Each HUD module, the scoreboard, chat, tab list, F3 and name tags can have its own font, or Minecraft's. The Unicode font option, blocks and box lines stay Minecraft's | yes |
| Chat | Everything for chat in one place, each part a switch with its options: **Rounded** (one panel with rounded corners: opacity, corner size, padding, accent line, text shadow; on), **Timestamps** (`[HH:mm]`, optionally seconds), **Compact** (the same message again shows as (x2), (x3); on), **Mentions** (your name gets a coloured mark and a sound), **Filter** (hides messages with words you list; optionally join and leave messages), **Toggle** (a key hides chat and shows it again; on), **Copy** (with chat open, Ctrl + left click copies a line; on) | yes |

## Theme

By default: see-through buttons, sliders and panels with a thin outline and rounded corners, and an accent colour with a slow
pulse. Settings: accent colour; button colour, outline and text, also under the mouse; outline width; corner roundness; background
brightness; panel and menu opacity; animation (none, pulse, rainbow, wave) and its speed; a themed hotbar;
whether Minecraft's own buttons and sliders (title screen, pause menu, options, the language button) use it
too, and whether the menus get Corvid's art: a night panorama with a red moon on the title screen, the CORVID logo,
a background picture instead of dirt in menus outside a world, and a dark weave instead of dirt behind lists. The
art is drawn by `tools/MenuArt.java` (`java tools/MenuArt.java mod/resources/assets/corvid/textures/gui`); a resource
pack can replace it (`assets/corvid/textures/gui/`). With the menu art on, the title screen gets Corvid's layout: the crow emblem,
the CORVID wordmark and a Corvid splash line under it, Singleplayer, Multiplayer, Corvid Options beside Mods, Options
beside Quit, your head and name top right and "Corvid Client 1.8.9" bottom left instead of the version lines and the
copyright. Buttons and text other mods add stay. Loading a world shows the background picture instead of dirt, and
buttons lose Minecraft's trailing "...".
Menus and inventories open and close with a short animation (Settings, Animations).

The multiplayer screen gets a **server search** box under its title (or just start typing): the list keeps only the
servers whose name or address has the text; Esc clears it. Delete and moving servers wait until it is cleared.
Add Server, Edit Server Info and Direct Connect are Corvid's own (Direct Connect previews the server as you type),
and the local network scan line is gone.

Every colour setting opens a **colour picker**: saturation and brightness, hue, opacity, ready colours, a hex field,
and an effect: Static, Breathing (fades in and out), Rainbow (cycles from the colour you picked) or Chroma, with its
speed from 0 (still) to 1.

**Chat Animations** (part of Chat): messages rise in with a spring and fade in while older ones slide up (with
Rounded Chat), the chat bar slides up, typed letters pop in, the caret glides and blinks softly, "Message" in an
empty bar; each can be off, and the speed set.

**Discord Presence**: your Discord profile shows Corvid Client, the time played, and whether you are in the menus,
in singleplayer or on a server (the server can be hidden). The game does it, so it works with any launcher; the Corvid
launcher's Discord page sets the texts. The window is always called Corvid Client 1.8.9, with a crow icon.

Only Minecraft's own buttons and sliders are restyled; buttons other mods draw themselves keep their look. Sliders
still move the same way (their own code runs, only the drawing is Corvid's). The hooks are a small coremod in the
same jar (`corvid.core.ScreenTransformer`); a class that does not look as expected is left alone.

Minecraft's lists (Controls, Language, worlds, servers, statistics) and Forge's mod list scroll smoothly, unless menu
animations are off.

## Fair play

Everything is client side and visual, or does what a player could do by hand (holding the sprint key): no reach,
no aim help, no automatic clicking, no health of other players. Perspective (free look) turns itself off on Hypixel and Gamster, which
forbid it. A server sees a Forge client with one
more mod that it does not need to have (`acceptableRemoteVersions = *`). Rules differ between servers; check theirs.

## Stability

A module that throws (another mod changed what it draws on, a server sent something unusual) switches itself off with
one line and stack trace in the log; the game goes on. Removing the jar leaves modern189 exactly as before.

## Self test

`-Dcorvid.selftest=true` opens a flat world, switches every module on, opens the HUD editor, the menu, a settings
screen, the pause menu and the theme (screenshots `corvid-*.png` in `screenshots`), checks the menu blur, themed
buttons, toggle sprint, zoom, compact chat, mentions, static FOV, stopwatch, chat filter, waypoints, fullbright and
the config file, prints `[corvid] RESULT name PASS/FAIL` lines and quits.

## Graphics settings

Corvid Options → Settings → Graphics hides things only on your own screen: tall grass, double tall grass, flowers,
double tall flowers, fences and walls, fence gates, skulls, armor stands, item frames, maps in item frames, arrows stuck
in players and mobs, arrows on the ground, the mob turning in a spawner, lava particles and block break particles.
The world itself is unchanged (a hidden fence still blocks you). General has Disable Scroll Wheel, which keeps the
hotbar slot while you scroll in game.

## HUD editor

Over a module: its settings button bottom left, its switch-off button bottom right, and its corners, which resize it
from the opposite corner. Right-click opens its settings too. Armor Status in unlocked mode puts each slot on its own.
