# Changelog

## 0.1.0

### Install

Download `corvid-launcher.exe` below, start it, add a name under **Accounts**, press **Play**. It downloads modern189
(the base), the client, Minecraft 1.8.9 and, if missing, Java 25, and keeps them updated. In game, **Right Shift** opens
the menu.

### The client

41 modules (`corvid-0.1.0.jar`, on modern189):

- **HUD**: FPS, CPS, keystrokes, armour status, potion effects, coordinates, ping, clock, server address, combo
  counter, reach display, speed, memory, item counter, compass, inventory, bow charge, hunger, session time,
  stopwatch, day counter, pack display; shared style (colour, background, shadow, brackets).
- **HUD editor**: drag, snap to edges and centre, scroll to resize, right-click for options.
- **Menu** (Right Shift) with every module and its options: switches, choices, colours, sliders.
- **Toggle sprint** (and sneak), **zoom** (scroll to zoom further), **static FOV**, **fullbright**, **custom
  crosshair**, **block outline**, **clean screen** (fire, pumpkin and other overlays), **chat timestamps**, **compact
  chat**, **chat mentions**, **durability tooltips**, **screenshots to the clipboard**, **time** and **weather
  changer**, **hit particles**, **nick hider**, **death position**, **background FPS**.
- Visual and client side only; a module that fails switches itself off instead of crashing the game.
- Self test: `-Dcorvid.selftest=true`.

### The launcher

- Tabs: Play, Accounts (several offline names and Microsoft accounts), Settings (memory, Java, JVM arguments,
  Microsoft application ID, close on start), News.
- Installs and updates modern189 from its releases and the client from this project's.
- Microsoft sign-in saves the new refresh token after every start; access tokens are never written to disk.
  It needs an Azure application approved by Mojang: see docs/LAUNCHER.md.
