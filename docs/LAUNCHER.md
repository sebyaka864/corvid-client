# The launcher

The launcher of Corvid, written in Rust (`launcher/`): one `.exe`, nothing else needed; it installs itself. Tabs: **Play**, **Accounts** (several offline names and Microsoft accounts, one selected), **Settings**
(memory, Java, JVM arguments, Microsoft application ID, close when the game starts, folders) and **News** (the newest
release's notes).

## First start

A short setup, before the tabs:

1. **Memory**: this computer's memory, how much is in use and free right now, and the memory the game will get. The
   recommendation is what is free minus room for the rest of the computer, between 1 and 4 GB: Minecraft 1.8.9 with
   Corvid runs well with 2 to 4 GB, and more does not make it faster. Asking for more than is free shows a warning.
2. **Java**: the Java 25 it found, or a button to download Eclipse Temurin 25 (the JRE, into the launcher's folder,
   nothing installed system-wide). Skipped, it is downloaded at the first Play.
3. **Name**: an offline name; Microsoft accounts are under Accounts.

**Settings → Run the setup again** shows it again.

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
  for Minecraft. Paste its ID in **Settings → Microsoft app ID** (or build with `M189_MS_CLIENT_ID`); the
  button then shows a code to enter at microsoft.com/link. The refresh token is saved in `launcher.json` so later
  starts need no sign-in (Microsoft gives a new one each time, and the launcher saves it). The client has no approved
  application yet, so the button is off by default. To get one: register an application at portal.azure.com (App
  registrations → New registration, accounts: personal Microsoft accounts, then Authentication → Allow public client
  flows: Yes), then ask Mojang to allow it for the Minecraft API with the form linked from
  https://aka.ms/mce-reviewappid. Approval can take days.

## Install and updates

The bar at the top offers **Install** (also in Settings → Launcher): the launcher copies itself to
`%LOCALAPPDATA%\Programs\Corvid`, adds Corvid Client to the Start menu and the desktop and to Windows Settings → Apps,
for this user only (no administrator), then starts from there. Removing it there asks first and keeps
`%APPDATA%\corvid` (worlds, settings, accounts).

At every start the launcher looks for a newer `corvid-launcher.exe` in the client's releases; **Update now** downloads
it, puts it in place of the running one and restarts. The launcher's version is the release's. The client mod and
modern189 still update at **Play**.

## OptiFine

OptiFine's license does not let other programs include it or download it for you, so Corvid does neither. Settings →
OptiFine opens OptiFine's download page; download OptiFine for 1.8.9 (HD U M5), then press **Add … from Downloads**
(the launcher finds the newest one there) or drop the jar on the window. The launcher checks it is OptiFine for 1.8.9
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