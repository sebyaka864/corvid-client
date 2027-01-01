# Compile the compatibility shims that go on the game classpath:
#   lwjgl2shim/ -> build/lwjgl2shim.jar  (LWJGL 2 API on LWJGL 3)
#   log4jshim/  -> build/log4jshim.jar   (Log4j 2.0-beta9 API on modern Log4j 2)
#   guavashim/  -> build/guavashim.jar   (Guava 17 API removed from modern Guava)
#   fmlplugin/  -> build/fmlplugin.jar   (modern189 entry in the mod list, main menu tweaks)
# Java 8 bytecode: FML scans classpath jars with ASM 5, which cannot read newer class files.
$root = Split-Path -Parent $PSScriptRoot
$L = Join-Path $root "run\libraries"
# LWJGL 2's own utility classes (Quaternion, Sphere, Color...): plain Java that LWJGL 3 left out.
$lwjglUtil = "$L\org\lwjgl\lwjgl\lwjgl_util\2.9.4-nightly-20150209\lwjgl_util-2.9.4-nightly-20150209.jar"
$shims = @(
  @{ name = "lwjgl2shim"; cp = (Get-Content (Join-Path $root "run\lwjgl3-compile.txt") -Raw).Trim() + ";$lwjglUtil" },
  @{ name = "log4jshim"; cp = (@("$L\org\apache\logging\log4j\log4j-api\2.24.3\log4j-api-2.24.3.jar",
                                "$L\org\apache\logging\log4j\log4j-core\2.24.3\log4j-core-2.24.3.jar") -join ";") },
  @{ name = "guavashim"; cp = "$L\com\google\guava\guava\33.4.0-jre\guava-33.4.0-jre.jar" },
  @{ name = "fmlplugin"; cp = (@("$L\net\minecraftforge\forge\1.8.9-11.15.1.2318-1.8.9\forge-1.8.9-11.15.1.2318-1.8.9-universal.jar",
                                (Join-Path $root "run\versions\1.8.9\1.8.9.jar"), "$L\com\google\guava\guava\17.0\guava-17.0.jar",
                                "$L\net\minecraft\launchwrapper\1.12\launchwrapper-1.12.jar", "$L\org\ow2\asm\asm-all\5.0.3\asm-all-5.0.3.jar",
                                (Join-Path $root "build\lwjgl2shim.jar")) -join ";") }
)
# fmlplugin compiles against SRG-named stubs of the game classes it uses, ahead of the
# Forge jar, whose GUI signatures name obfuscated classes; the stubs are not packaged.
$stubOut = Join-Path $root "build\fmlplugin-stubs"
Remove-Item -Recurse -Force $stubOut -ErrorAction SilentlyContinue
$stubSrcs = Get-ChildItem -Recurse (Join-Path $root "fmlplugin\stubs") -Filter *.java | ForEach-Object FullName
javac --release 8 -nowarn -cp $shims[3].cp -d $stubOut @stubSrcs
if ($LASTEXITCODE -ne 0) { throw "stubs failed" }
$shims[3].cp = "$stubOut;" + $shims[3].cp
foreach ($s in $shims) {
  $out = Join-Path $root "build\$($s.name)"
  Remove-Item -Recurse -Force $out -ErrorAction SilentlyContinue
  New-Item -ItemType Directory -Force $out | Out-Null
  $srcs = Get-ChildItem -Recurse (Join-Path $root "$($s.name)\src") -Filter *.java | ForEach-Object FullName
  $argfile = Join-Path $root "build\$($s.name)-javac.args"
  (@("--release", "8", "-nowarn", "-Xlint:none", "-XDsuppressNotes", "-encoding", "UTF-8", "-cp", $s.cp, "-d", $out) + $srcs) |
    ForEach-Object { '"' + ($_ -replace '\\', '/') + '"' } | Set-Content -Encoding ascii $argfile
  javac "@$argfile" 2>&1 | Where-Object { $_ -notmatch "^(warning|Note|\d+ warning)" }
  if ($LASTEXITCODE -ne 0) { throw "javac failed for $($s.name)" }
  $res = Join-Path $root "$($s.name)\resources"
  if (Test-Path $res) { Copy-Item -Recurse -Force "$res\*" $out }
  if ($s.name -eq "fmlplugin") { Copy-Item (Join-Path $root "VERSION") (Join-Path $out "modern189.version") }
  if ($s.name -eq "lwjgl2shim") {
    $util = Join-Path $root "build\lwjgl-util"
    Remove-Item -Recurse -Force $util -ErrorAction SilentlyContinue
    New-Item -ItemType Directory -Force $util | Out-Null
    Push-Location $util
    jar xf $lwjglUtil org/lwjgl/util
    Pop-Location
    # Not the ones that need more of LWJGL 2 than the shim has: mapped objects and game controllers.
    "mapped", "jinput", "input" | ForEach-Object { Remove-Item -Recurse -Force "$util\org\lwjgl\util\$_" }
    Get-ChildItem -Recurse -File $util | ForEach-Object {
      $to = $_.FullName.Replace($util, $out)
      if (-not (Test-Path $to)) { New-Item -ItemType Directory -Force (Split-Path $to) | Out-Null; Copy-Item $_.FullName $to }
    }
  }
  if ($s.name -eq "log4jshim") { python (Join-Path $root "tools\log4j_plugins.py") $out }
  jar --create --file (Join-Path $root "build\$($s.name).jar") -C $out .
  "built build/$($s.name).jar"
}
