# modern189 Forge

Forge 1.8.9-11.15.1.2318 built from its official source (MinecraftForge `1.8.9` branch, commit in `FORGE_COMMIT`) with
the patches in `patches/`. Same API and same Minecraft patches as the official jar, so mods see no difference.

| Patch | Why |
| --- | --- |
| `0001-no-security-manager-on-java-18` | Java 18+ refuses `System.setSecurityManager`, which FML used to trap `System.exit` from mods. |
| `0002-skip-library-jars-in-mod-scan` | FML's list of known libraries dates from 2015; jars under a `libraries/` folder and the modern189 jars are no longer scanned for mods. |
| `0003-modern189-branding` | The main menu says `modern189 <version>` instead of `Powered by Forge`, when modern189 is present. |
| `0004-config-element-set-value` | `DummyConfigElement.set()` wrote the default value, so config screens built on it saved nothing. |
| `0005-unsigned-build-is-not-an-error` | A Forge built from source has no signature; FML logged that as an error at every start. |
| `0006-log4j-config-without-package-scan` | The client log configuration found Mojang's appender by package scanning, which Log4j 2.24 warns about; log4jshim now carries its plugin index. |
| `0007-modern189-names-in-screens` | Forge's error screens and server list tooltips say modern189 instead of Forge Mod Loader / FML. |
| `0008-dark-loading-screen` | Forge's loading screen in dark colours (`darkLoadingScreen`); the logos keep their colours, and its text uses the font colour from `splash.properties`, which Forge ignored. |
| `0009-sky-colour-cache` | `ForgeHooksClient.getSkyBlendColour` stored the position's Y where the Z belongs, so its cache never matched and the sky colour was blended from the surrounding biomes on every call. |
| `0010-event-listeners` | A listener registered late on a parent event was never seen by its child events once the parent's own list had rebuilt: they all shared the parent's one flag. Each list has its own now, set for its children too; checking it no longer walks up the parents on every post. `@SubscribeEvent` handlers keep `receiveCanceled` in a field. |
| `0011-vertex-attributes` | `ForgeHooksClient.preDraw`/`postDraw`: `GENERIC` fell through to the default case and logged an unimplemented attribute on every draw. The texture unit is no longer set again when it is already the right one. |
| `0012-item-transform-kept` | `TRSRTransformation.blockCornerToCenter` keeps its result; it was worked out again for every item drawn, every frame. |
| `0013-tile-entity-unload` | `World.updateEntities` removes unloaded tile entities through an identity set, as later Forge versions do, instead of comparing two lists with each other. |
| `0014-food-finished-by-the-server` | With some ping the client finished eating by itself one tick after its count ran out, began the next piece, and the server's answer then finished that one: food and potions came out wrong for a moment. As in vanilla, the client waits for the server. |
| `0015-head-above-low-water` | `ForgeHooks.isInsideOfMaterial` counted the head as under water anywhere in a block of flowing water, also above its surface: overlay, slow digging, drowning. |
| `0016-data-for-a-missing-tile-entity` | `NetHandlerPlayClient.handleUpdateTileEntity`: data for a place without a tile entity was a `NullPointerException`. |
| `0017-worlds-as-in-vanilla` | Things Forge's own patches changed by mistake: caves and ravines (lava one block low, no grass put back at openings), dead bushes, savanna trees, fire spreading by the wrong number, the spawn point always north-west of the middle, mob groups counted by their Z coordinate, furnace minecarts, bone meal particles, beds left occupied, `ChunkCache.isSideSolid`. |
| `0018-creative-tab-pages` | The Survival Inventory tab had no name on later pages, and 22, 32... tabs made an empty last page. |
| `0019-old-world-freed` | The cache of chunk regions kept the last world in memory after leaving it. |
| `0020-listener-lock` | Event listeners can be added on one thread while another posts. |
| `0021-large-mod-packets` | A mod's packet over 1 MB never arrived: its parts were 16 MB, more than the game sends, and the last byte of each was lost. |
| `0022-broken-mcmod-info` | An `mcmod.info` that is valid JSON but not what FML expects made it skip the whole mod; it is ignored now, as with invalid JSON. |
| `0023-small-fixes` | Mod list logos freed; profiler section of a cancelled chat event; red and blue swapped on tinted `IColoredBakedQuad`s; `ItemTextureQuadConverter` reading past the texture; `BlockSnapshot` losing tile entity data when read back; `PotionBrewEvent.Pre` changes noticed; `/forge track` running for its whole time. |
| `0024-models-from-mods` | OBJ models: blocks built on several threads at once got only part of the model (or crashed); faces written as plain or negative numbers used the wrong corners; a lone `g` or an indented line broke the model; the model cache missed models asked for with a variant. B3D models keep `smooth_lighting` and `gui3d`. Blockstates may leave a texture empty. The missing mods screen no longer crashes for `mod@1.2`, and a `%` in a log message no longer crashes the game. |
| `0025-launch-arguments` | A launch option without a value lost the option after it, or itself when it was the last: `--fullscreen --server host` started in a window, in the main menu |
| `0026-start-on-a-server` | `--server`: the window stood still for 30 seconds when the server hides its status; mods got the address with `:25565` added, or none at all when the first connection failed |
| `0027-startup-log` | `fml-junk-earlystartup.log` only ever grew; it starts over each time |
| `0028-chunks-saved-twice` | A chunk saved again while its older save was being written lost the newer one, one loaded then came back old, and `/save-all flush` never ended |
| `0029-faster-start` | Forge's binary patches unpacked from a slow double compression, every class of the game read for the types of its fields, every method of every mod read to find the mods |
| `0030-faster-class-loading` | Java's own classes looked up among the renamed ones, whole classes read to learn their parent |
| `0031-config-screens` | Mods' settings screens lost what was typed on a resize; Undo left a right value red; the restart question came the wrong way round |
| `0032-classes-for-newer-java` | The remapper read classes made for newer Javas and stopped the game |
| `0033-known-bugs-of-the-game` | Minecraft's own: clicks made while loading pressed main menu buttons; a spectated mob's shader in third person; a new world made over one with a damaged `level.dat`; Steve for everyone in the spectator menu; Controls crashed with two categories of one name; mobs inside the fence they touched after a load; no arm swing from Haste V; slimes healed by a load; no hunger bar in boats and minecarts; the action bar's last flash |
| `0034-one-config-api` | `@Config` and `ConfigManager` with the names of Forge 1.12, written anew: one class is the file, the limits and the screen. Changes in the screen reach the fields by themselves, wrong values fall back. Mods without a settings screen get one made from their `@Config` classes or their `Configuration` files. Checked by `tools/ConfigCheck.java` |
| `0035-bugs-later-versions-fixed` | Bugs of Minecraft and Forge that stayed in 1.8.9, found in the tree of Cleanroom, most of them put right by Forge for later versions; written for 1.8.9 here. An item taken from a stack by the enchanting table lost its name and data; a named book and quill could not be written in; the main menu after a death in hardcore left the world running; red sand falling while a world is made became sand; light checked from the bottom of the world in loaded chunks; beacons drawn twice; heads of riding mobs; fog dark on soul sand, and no colour at all with night vision where it is black; maps, the last fight and worlds with redstone torches kept in memory; every mod's annotations looked up among everyone's |
| `0036-closing-and-forge-log` | After a world that did not start (`crashed(null)`) or a crash while closing, the game skipped `System.exit`, and a mod's thread kept it running without a window; now it always leaves, through `handleExit`, which waits for the world to be saved. Mixin 0.7 adds a logger for `FML`; current Log4j takes its `additivity` from the root's, which is off unless written, so Forge's lines went nowhere |
| `0037-less-memory` | What FoamFix is known for, written anew from the game's and Forge's own code. The states of a block share one list and find a neighbour by its place in it, instead of a table in each state; the table is still made for a mod that asks. `ItemLayerModel` makes the 3D quads of a flat item when they are first asked for. LaunchWrapper's copies of class files are let go once the mods are loaded, except those that cannot be read again |

`forge/test/GameCheck.java` checks what it can of them at the end of the build, in the game's own classes and without a window.

`forge/resources/` replaces files in Forge's jar: `assets/fml/textures/gui/forge.gif` is the loading screen's corner logo,
drawn by `tools/SplashLogo.java`. The path stays the same because every instance's `config/splash.properties` names it.

Translations come from the official jar (Forge took them from Crowdin at build time, they are not in git), with
`\:` and `\=` unescaped, since Minecraft's lang loader does not unescape.

The modern189 agent keeps the same fixes for the official Forge jar and skips them when it sees this one
(`FMLTweaker.MODERN189_FORK`); those from 0014 on are only in this Forge. Fixes that depend on the Java 25 runtime (EnumHelper, `@ObjectHolder`, `@ItemStackHolder`) stay in the agent.

Build: `tools/build-forge.ps1` (downloads JDK 8 and the Forge source on first use, about 5 minutes; afterwards about
1 minute) writes `build/forge-1.8.9-11.15.1.2318-1.8.9-universal.jar`. Forge is LGPL 2.1; see the license files in its
source.