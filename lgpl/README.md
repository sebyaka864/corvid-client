# The LGPL parts of Corvid

modern189, which Corvid runs on, has two parts under the GNU Lesser General Public License 2.1
([text](lwjgl2shim/LICENSE-legacy-lwjgl3)). This is their source, as in the newest release:

- `forge/`: our patches to [Minecraft Forge](https://github.com/MinecraftForge/MinecraftForge) 1.8.9-11.15.1.2318.
  `tools/build-forge.ps1` gets Forge's own source, applies them and builds the jar. It needs the official Forge jar under
  `run/libraries`, for the translations.
- `lwjgl2shim/`: the LWJGL 2 API on LWJGL 3, based on [legacy-lwjgl3](https://github.com/Zarzelcow/legacy-lwjgl3)
  ([what is from where](lwjgl2shim/NOTICE.md)). `tools/build-shim.ps1` compiles it against the libraries of the game.

You may change them and put your own build in place of ours: the jars are in `instance/libraries` in Corvid's folder, as
`forge-*.jar` and `lwjgl2shim-*.jar`.
