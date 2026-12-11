# Corvid Client

A Minecraft 1.8.9 PvP client built on [modern189](https://github.com/sebyaka864/modern189) (Forge 1.8.9 on Java 25),
with its own launcher. modern189 is the base and stays a plain base for mods; everything a PvP client adds lives here.

- **The client** (`mod/`, `corvid-<version>.jar`): 70 modules. HUD mods you place with a HUD editor (FPS, CPS,
  keystrokes, armour, potions, coordinates, ping, combo, reach display, item counter, compass and more), toggle sprint,
  zoom, fullbright, custom crosshair and block outline, one Chat module (rounded, timestamps, compact, mentions, filter, copy), a custom font and more. **Right Shift** in game.
  Visual and client side only. See [docs/FEATURES.md](docs/FEATURES.md).
- **The launcher** (`launcher/`, `corvid-launcher.exe`, Rust): an installer, then Home (launch, news, servers with
  their player count), Quick play, Mods (drag and drop, or search Modrinth and CurseForge for 1.8.9), Accounts and
  Settings (memory, resolution, launcher behaviour, Discord Rich Presence); 15 languages; installs and updates
  modern189, the client, itself, Minecraft and Java 25; adds OptiFine you download. See [docs/LAUNCHER.md](docs/LAUNCHER.md).

## Install

Download `corvid-launcher.exe` from the [latest release](https://github.com/sebyaka864/corvid-client/releases), start it and
follow the installer (language, folder). It downloads about 200 MB (and Java 25 if it is missing) and installs Corvid
as a program: Start menu and desktop shortcuts, updated by itself, removable in Windows Settings → Apps. Then add a
name under **Accounts** and press **Launch game**.

Microsoft accounts (needed for online servers such as Hypixel) need an Azure application approved by Mojang; until
the client has one, it starts with offline names only. [docs/LAUNCHER.md](docs/LAUNCHER.md#accounts) says how to get one.

## Building

You need a [modern189](https://github.com/sebyaka864/modern189) checkout that has run its `tools/setup.py` (it
provides Minecraft, Forge and the libraries); by default the client looks for it in the parent folder.

- The mod: `./tools/build.ps1 [-Modern189 PATH]` → `build/corvid-<version>.jar`. The code uses Minecraft's readable
  (MCP stable_22) names: the script makes a Minecraft and a Forge jar with those names to compile against
  (`tools/McpTools.java mcpjar`, from the mappings inside Forge's jar and the MCP names from Forge's Maven), then
  renames every Minecraft reference to the names the game has at runtime (`reobf`), as ForgeGradle would.
  `tools/srgname.py` looks up runtime names for code that needs reflection.
- The launcher: `cargo build --release --manifest-path launcher/Cargo.toml` (in a long folder path, set
  `CARGO_TARGET_DIR` to a short one: the MSVC linker cannot write past 260 characters).
- A release: `./tools/release.ps1 -Version X -Message "..."` (needs a `## X` section in CHANGELOG.md).

## License

MIT, like modern189. The bundled Montserrat font (`mod/resources/assets/corvid/fonts`) is under the SIL Open Font
License 1.1, included next to it.
