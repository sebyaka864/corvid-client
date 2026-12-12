# Builds build/corvid-<version>.jar, the client mod (Java 8 bytecode, like every 1.8.9 mod).
# The code uses Minecraft's readable (MCP) names; it is compiled against a Minecraft jar with those names, then
# reobfuscated to the names the game has at runtime (SRG), as ForgeGradle would.
# Minecraft, Forge and the libraries come from a modern189 checkout that has run its tools/setup.py (default: ..).
param([string] $Modern189 = (Split-Path -Parent (Split-Path -Parent $PSScriptRoot)))
$ErrorActionPreference = "Continue"
$root = Split-Path -Parent $PSScriptRoot
$L = Join-Path $Modern189 "run\libraries"
if (-not (Test-Path (Join-Path $Modern189 "run\versions\1.8.9\1.8.9.jar"))) { throw "no modern189 checkout with run/ at $Modern189 (run its tools/setup.py, or pass -Modern189 PATH)" }
$build = Join-Path $root "build"
New-Item -ItemType Directory -Force $build | Out-Null
$forge = "$L\net\minecraftforge\forge\1.8.9-11.15.1.2318-1.8.9\forge-1.8.9-11.15.1.2318-1.8.9-universal.jar"
$asm = "$L\org\ow2\asm\asm-all\5.0.3\asm-all-5.0.3.jar"
$srg = Join-Path $build "srg-1.8.9.srg"
$mcpDir = Join-Path $build "mcp"
$mcpJar = Join-Path $build "minecraft-1.8.9-mcp.jar"
$forgeMcp = Join-Path $build "forge-1.8.9-mcp.jar"
$tools = Join-Path $root "tools\McpTools.java"
if (-not (Test-Path $srg)) {
  python -c "import zipfile,lzma,sys; open(sys.argv[2],'wb').write(lzma.decompress(zipfile.ZipFile(sys.argv[1]).read('deobfuscation_data-1.8.9.lzma'),format=lzma.FORMAT_ALONE))" $forge $srg
}
if (-not (Test-Path "$mcpDir\methods.csv")) {
  python -c "import urllib.request,zipfile,io,sys; r=urllib.request.Request('https://maven.minecraftforge.net/de/oceanlabs/mcp/mcp_stable/22-1.8.9/mcp_stable-22-1.8.9.zip',headers={'User-Agent':'modern189-build'}); zipfile.ZipFile(io.BytesIO(urllib.request.urlopen(r,timeout=60).read())).extractall(sys.argv[1])" $mcpDir
}
if (-not (Test-Path $mcpJar) -or (Get-Item $tools).LastWriteTime -gt (Get-Item $mcpJar).LastWriteTime) {
  java -cp $asm $tools mcpjar (Join-Path $Modern189 "run\versions\1.8.9\1.8.9.jar") $srg $mcpDir $mcpJar
  if ($LASTEXITCODE -ne 0) { throw "mcp jar failed" }
  java -cp $asm $tools mcpjar $forge $srg $mcpDir $forgeMcp
  if ($LASTEXITCODE -ne 0) { throw "forge mcp jar failed" }
}
$launchwrapper = (Get-ChildItem -Recurse $L -Filter "launchwrapper-1.12.jar")[0].FullName
$cp = @($mcpJar, $forgeMcp, $asm, $launchwrapper,
  "$L\org\lwjgl\lwjgl\lwjgl\2.9.4-nightly-20150209\lwjgl-2.9.4-nightly-20150209.jar",
  "$L\com\google\code\gson\gson\2.2.4\gson-2.2.4.jar",
  "$L\com\google\guava\guava\17.0\guava-17.0.jar",
  "$L\org\apache\logging\log4j\log4j-api\2.0-beta9\log4j-api-2.0-beta9.jar",
  "$L\com\mojang\authlib\1.5.21\authlib-1.5.21.jar",
  "$L\io\netty\netty-all\4.0.23.Final\netty-all-4.0.23.Final.jar") -join ";"
$classes = Join-Path $build "mod-mcp"
$out = Join-Path $build "mod"
Remove-Item -Recurse -Force $classes, $out -ErrorAction SilentlyContinue
$version = (Get-Content (Join-Path $root "VERSION") -Raw).Trim()
$gen = Join-Path $build "mod-gen\corvid"
New-Item -ItemType Directory -Force $gen | Out-Null
[IO.File]::WriteAllText((Join-Path $gen "Version.java"), "package corvid;`n`n/** Written by tools/build.ps1 from VERSION. */`npublic final class Version {`n    public static final String VALUE = `"$version`";`n`n    private Version() {`n    }`n}`n", (New-Object Text.UTF8Encoding $false))
$srcs = @(Get-ChildItem -Recurse (Join-Path $root "mod\src") -Filter *.java | ForEach-Object FullName) + @(Join-Path $gen "Version.java")
javac --release 8 -nowarn -Xlint:-options -encoding UTF-8 -cp $cp -d $classes $srcs
if ($LASTEXITCODE -ne 0) { throw "javac failed" }
java -cp $asm $tools reobf $classes $srg $mcpDir $out $mcpJar $forgeMcp
if ($LASTEXITCODE -ne 0) { throw "reobf failed" }
Copy-Item -Recurse (Join-Path $root "mod\resources\*") $out
# The Discord application ID, for games not started by the launcher (which hands it over itself).
$secrets = Join-Path $root "secrets.env"
if (Test-Path $secrets) {
    $id = (Get-Content $secrets | Where-Object { $_ -match '^CORVID_DISCORD_APP_ID=\d+' } | Select-Object -First 1) -replace '^[^=]*=', ''
    if ($id) {
        [IO.File]::WriteAllText((Join-Path $out "assets\corvid\discord.txt"), $id.Trim(), (New-Object Text.UTF8Encoding $false))
    }
}
$info = Join-Path $out "mcmod.info"
[IO.File]::WriteAllText($info, ([IO.File]::ReadAllText($info) -replace '\$\{version\}', $version), (New-Object Text.UTF8Encoding $false))
[IO.File]::WriteAllText((Join-Path $out "corvid.version"), $version, (New-Object Text.UTF8Encoding $false))
Remove-Item (Join-Path $build "corvid-*.jar") -ErrorAction SilentlyContinue
$jar = Join-Path $build "corvid-$version.jar"
# A coremod too: corvid.core.CorvidPlugin themes Minecraft's buttons; FML still finds the mod in the jar.
$manifest = Join-Path $build "corvid-manifest.txt"
[IO.File]::WriteAllText($manifest, "FMLCorePlugin: corvid.core.CorvidPlugin`nFMLCorePluginContainsFMLMod: true`n", (New-Object Text.UTF8Encoding $false))
jar --create --file $jar --manifest $manifest -C $out .
if ($LASTEXITCODE -ne 0) { throw "jar failed" }
"built $jar"
