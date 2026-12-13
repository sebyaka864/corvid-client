# The launcher

The launcher of Corvid, written in Rust (`launcher/`): one `.exe`, nothing else needed; it installs itself. A sidebar
on the left: **Home**, **Quick play** (servers), **Mods**, **Accounts** and **Settings**. In 15 languages.

## First start

An installer, before anything else:

1. **Welcome**: the language at the bottom left (English, Romanian, Russian, Ukrainian, Spanish, Portuguese, French,
   German, Italian, Polish, Czech, Dutch, Turkish, Hungarian, Swedish), **Next** at the bottom right.
2. **Installation folder**: `%LOCALAPPDATA%\Programs\Corvid` unless you pick another.
3. **Installing Corvid Client**: the launcher copies itself there, adds Corvid Client to the Start menu, the desktop
   and Windows Settings → Apps (for this user, no administrator), and downloads modern189, the client, Minecraft and
   Java 25. Then it opens on **Settings**, started from the installed copy.

## Home

**Launch game**, the news and changelog (the client's last releases) under it, and the servers on the right with
their player count and **Play**, which starts the game straight onto that server.

## Quick play

Add servers (name and address, `host` or `host:port`) or remove them. The player count and ping come from the
server itself (the server list ping, as in the game's server list). Hypixel, Minemen Club and PvP Legacy are there
at first.

## Mods

- **Installed**: mods, resource packs and shader packs, each with its folder and **Remove**. Drop files on the window
  to add them: jars go to `mods`, zips to `resourcepacks`, or to `shaderpacks` when they hold a `shaders` folder.
  OptiFine goes through its own check (below).
- **Discover**: search **Modrinth** or **CurseForge**, only what is made for 1.8.9 (and Forge, for mods): mods,
  resource packs or shaders, by category, sorted by popularity, downloads, date published or date updated;
  **Install** puts the newest 1.8.9 file in its folder. CurseForge needs an API key (free, from
  console.curseforge.com): **Settings → Advanced**.

## Settings

**Game settings**

- **Allocated memory**: the computer's memory in use, and a recommendation (what is free minus room for the rest of
  the computer, between 1 and 4 GB; Minecraft 1.8.9 with Corvid runs well with 2 to 4 GB).
- **Game resolution**: width and height, presets, launch in fullscreen, start maximized (the size of the screen,
  without fullscreen), lock aspect ratio.
- **Launcher visibility on game launch**: keep open, or hide (default); quit Corvid Client once the game closes;
  show the launcher again when the game closes.

**General settings**: language, hardware acceleration (off draws the launcher in software, after a restart),
launcher animations, automatic updates for the launcher and for the game, Discord Rich Presence, reset all settings
(accounts stay; press twice).

**Advanced**: Java path, Microsoft app ID, CurseForge API key, Discord application ID, launch options, folders, log.

**Discord Rich Presence** (General settings, when it is on): the first line, the line in the menus and the line on a
server (`{server}`, `{name}` and `{version}` are filled in), whether to show the server, the time played and the logo,
the logo's tooltip, and a button with a link. A preview shows how it looks; **Show in Discord for 15 s** tries it. The game itself shows the presence (it knows when you join a server), with these texts.
It needs a Discord application: create one at discord.com/developers and paste its application ID in **Advanced** (or
build with `CORVID_DISCORD_APP_ID`); the logo is linked from this repository, so nothing needs uploading. It is
shown while the game runs and Discord is open.

The launcher's art (`launcher/art/background.png`) is drawn by `tools/Art.java`: `java tools/Art.java out.png 1600 900`.

## Launch options

**Settings → Launch options**, with the recommended values for Java 25 by default
([why](https://exa.y2k.diy/newsitetmp/jvm-args)):

| Option | Default | Flag |
|---|---|---|
| Garbage collector | ZGC (or Shenandoah, G1) | `-XX:+UseZGC` |
| Compact object headers | on | `-XX:+UseCompactObjectHeaders` |
| String deduplication | on | `-XX:+UseStringDeduplication` |
| Start with all of the memory | on | `-Xms` = `-Xmx` (512 MB start when memory is short) |

**Extra arguments** come last and win where they overlap: an `-Xmx` or a `-XX:+Use...GC` there replaces the setting
above. Flags known to do harm (`UnlockExperimentalVMOptions`, `MaxGCPauseMillis`, `DisableExplicitGC`, old
collectors ...) are named in red with the reason. Below, the exact flags the game will start with.
**Back to recommended** restores the defaults.

## What Play does

1. Asks GitHub for the newest releases of the base, [modern189](https://github.com/sebyaka864/modern189) (its
   instance zip, the same one Prism Launcher imports), and of the client (`corvid-<version>.jar`, from this project),
   and installs whichever is newer than the installed one: the base's jars, component files and mods, and the client
   mod in `mods` in place of its older version. Without a connection the installed versions start.
2. Fetches what is missing, each file checked against its SHA-1: Minecraft 1.8.9 and its libraries from Mojang, Forge's
   libraries, LWJGL 3, the sounds and languages. Libraries listed twice keep the newer version, as in Prism.
3. Finds a Java 25 (its own download, `JAVA_HOME`, the usual install folders, `java` on the PATH) or downloads
   Eclipse Temurin 25 from adoptium.net.
4. Starts the game with the same arguments as the Prism instance: ZGC, compact object headers, the modern189 agent
   ([why these](https://exa.y2k.diy/newsitetmp/jvm-args)). Start and maximum memory are the same; with under 6 GB in
   the computer, or less free than asked for, the game starts with 512 MB and grows up to the limit.
   The JVM options go in `instance/launch-args.txt`; the account's token stays on the command line only.

## Folders

Everything is in `%APPDATA%\corvid` (`CORVID_HOME` picks another folder):

| Folder | What |
|---|---|
| `minecraft` | The game folder: `mods`, `saves`, `config`, `options.txt`, `screenshots` |
| `instance` | The installed modern189 release (the base) |
| `libraries`, `assets`, `versions`, `natives` | Minecraft, its libraries and sounds |
| `runtime` | Java 25, when the launcher downloaded it |
| `logs/game.log` | The last game's output |
| `launcher.json` | Accounts, memory, settings (no access tokens) |

## Accounts

- **Offline name**: singleplayer and offline-mode servers. The UUID is the one vanilla gives the name.
- **Microsoft**: online servers need a Microsoft sign-in, which needs an Azure application that Mojang has approved
  for Minecraft. Paste its ID in **Settings → Advanced → Microsoft app ID** (or build with `M189_MS_CLIENT_ID`); the
  button then shows a code to enter at microsoft.com/link. The refresh token is saved in `launcher.json` so later
  starts need no sign-in (Microsoft gives a new one each time, and the launcher saves it). The client has no approved
  application yet, so the button is off by default. To get one: register an application at portal.azure.com (App
  registrations → New registration, accounts: personal Microsoft accounts, then Authentication → Allow public client
  flows: Yes), then ask Mojang to allow it for the Minecraft API with the form linked from
  https://aka.ms/mce-reviewappid. Approval can take days.
- **Offline names and Microsoft**: Mojang approves only launchers that start the game for players who own it. So once a
  Microsoft app ID is set, an offline name can be added and played only when a Microsoft account is signed in too
  (signing in checks that the account owns Minecraft: Java Edition). Without an app ID, offline names work as before.

## Install and updates

The installer (above) puts the launcher in its folder. Removing it in Windows Settings → Apps keeps `%APPDATA%\corvid`
(worlds, settings, accounts).

At every start the launcher looks for a newer `corvid-launcher.exe` in the client's releases and, with automatic
updates on, puts it in place of the running one and restarts (off: an **Update now** bar). The client mod and
modern189 update when the game is launched; with game updates off, the installed versions start.

## OptiFine

OptiFine's license does not let other programs include it or download it for you, so Corvid does neither. **Get OptiFine** (Home) opens OptiFine's download page; download OptiFine for 1.8.9 (HD U M5), and the launcher
adds it by itself (it watches Downloads for it), or drop the jar on the window. The launcher checks it is OptiFine for 1.8.9
and copies it to the mods folder in place of any other OptiFine; **Remove** takes it out again. OptiFine is not
tested with modern189 and Java 25: if the game does not start with it, remove it.

## Command line

`corvid-launcher.exe --play [--name NAME] [--zip modern189-X-prism.zip] [--client corvid-X.jar] [--jvm-args "ARGS"]`
installs and starts without a window and waits for the game to end. `--zip` and `--client` install local files instead
of the newest releases (used to test a build before releasing it); `--jvm-args "-Dcorvid.selftest=true"` runs the
client's self test. `--uninstall` removes the installed launcher (what Settings → Apps runs).

## Building

`cargo build --release --manifest-path launcher/Cargo.toml`. In a folder whose path is long, set `CARGO_TARGET_DIR`
to a short one: the MSVC linker cannot write past Windows' 260-character limit.