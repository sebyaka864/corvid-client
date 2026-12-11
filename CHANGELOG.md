# Changelog

## 0.2.0

### Install

Already have Corvid: the launcher updates it at the next **Play**. New: download `corvid-launcher.exe` below and start
it. It uses modern189 1.0.0, the base's first stable release.

### Added

- **Old Animations**: 1.7's block hit, your sword keeps swinging while you block. Only the look changes; nothing more
  is sent to the server.

- **Scoreboard**: hide the sidebar or only its red numbers, change its size and background.
- **Tab List**: change the player list's size or move it down.
- **Boss Bar**: hide, resize or move the boss bar.
- **Low Fire**: the fire on your screen sits lower when you burn.
- **Cape**: a cape on yourself, Corvid's or your own picture; only you see it.
- **Hide Achievements**: no achievement pop-ups.

### Changed

- A new logo on the title screen: CORVID in rounded red letters, with a shadowy black crow inside the O, backlit in
  red, its eye glowing. The Mods list shows it too.
- The window is called Corvid Client 1.8.9 and has a crow icon; the title screen has Corvid's own splash texts.

Ping in milliseconds in the tab list and an inventory that stays centred with potion effects are not added: modern189's
NineFix already does both (`pingNumbers`, `noPotionShift`).

## 0.1.1

### Install

Already have Corvid: the launcher updates it at the next **Play**. New: download `corvid-launcher.exe` below and start it.

### Changed

- Minecraft's sliders (options, sounds, world settings) and the language button use the theme too. Sliders move as
  before; only their look is Corvid's.
- Menus have Corvid's art: a night panorama with a red moon and the CORVID logo on the title screen, a background
  picture instead of dirt in menus outside a world, a dark weave behind lists. Theme → "Corvid panorama, logo and menu
  backgrounds" switches it off.

### Fixed

- Controls crashed when scrolled to the bottom: modern189 up to 0.12.1 left the Twitch keys' category with no keys,
  an empty row. Fixed in modern189 0.12.2, and Corvid tidies the list itself for older versions.

## 0.1.0

### Install

Download `corvid-launcher.exe` below, start it, add a name under **Accounts**, press **Play**. It downloads modern189
(the base), the client, Minecraft 1.8.9 and, if missing, Java 25, and keeps them updated. In game, **Right Shift** opens
the menu.

### The client

67 modules (`corvid-0.1.0.jar`, on modern189):

- **HUD**: FPS, CPS, keystrokes, armour status, potion effects, coordinates, ping, clock, server address, combo
  counter, reach display, speed, memory, item counter, compass, inventory, bow charge, hunger, session time,
  stopwatch, day counter, pack display, block info, player count, custom text, light level, entity count, frame graph, health; shared style (colour, background, shadow,
  brackets).
- **Theme**: black with a glowing red outline, a gradient and a pulse by default; accent colour, background,
  gradient, glow, outline, animation (pulse, rainbow, wave) and rounded corners are all settings. Minecraft's own
  buttons can use it too.
- **HUD editor**: drag, snap to edges and centre, scroll to resize, right-click for options.
- **Menu** (Right Shift): tabs by category, search, every module and its options (switches, choices, colours,
  sliders, text), scrolling, an opening animation.
- **Toggle sprint** (and sneak), **zoom** (scroll to zoom further), **static FOV**, **fullbright**, **custom
  crosshair**, **block outline**, **clean screen** (fire, pumpkin and other overlays), **chat timestamps**, **compact
  chat**, **chat mentions**, **durability tooltips**, **screenshots to the clipboard**, **time** and **weather
  changer**, **hit particles**, **nick hider**, **death position**, **background FPS**, **menu blur**, **motion blur**, **damage tint**, **TNT timer**,
  **chat filter**, **toggle chat**, **share coordinates**, **waypoints**, **fog** (less, none or tinted), **hurt
  cam** (less or no shake), **hit sounds**, **sound filter** (rain, thunder, explosions, mobs ...), **friends** (a
  mark in chat), **own nametag** in third person, **reconnect** button, **durability warning**, **food tooltips**, **chat copy** (Ctrl + click a line).
- **Profiles**: save every module, HUD place and option under a name and load it back (PvP, Bedwars, building ...).
- **Toasts**: short notices in the corner (waypoints, profiles, a module that switched itself off).
- A **Corvid** button in the main menu and the pause menu opens the menu too.
- **Compact chat** lives here now (on by default): modern189's NineFix no longer has it.
- Visual and client side only; a module that fails switches itself off instead of crashing the game.
- Self test: `-Dcorvid.selftest=true`.

### The launcher

- **First-start setup**: shows the computer's memory (total, in use, free), recommends the game's memory (2 to 4 GB
  for 1.8.9, never more than is free), finds Java 25 or downloads Eclipse Temurin 25 (JRE) on the spot, asks for a
  name. Run it again from Settings.
- **Launch options** in Settings: garbage collector (ZGC by default, Shenandoah, G1), compact object headers, string
  deduplication, start with all of the memory; defaults `-XX:+UseZGC -XX:+UseCompactObjectHeaders
  -XX:+UseStringDeduplication` with `-Xms` = `-Xmx` (small start on computers with little free memory). Extra
  arguments win where they overlap; harmful flags get a warning; the exact flags are shown. **Back to recommended**.
- Tabs: Play, Accounts (several offline names and Microsoft accounts), Settings (memory, Java, JVM arguments,
  Microsoft application ID, close on start), News.
- Installs and updates modern189 from its releases and the client from this project's.
- Microsoft sign-in saves the new refresh token after every start; access tokens are never written to disk.
  It needs an Azure application approved by Mojang: see docs/LAUNCHER.md.
