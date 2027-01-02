# Builds build/forge-1.8.9-11.15.1.2318-1.8.9-universal.jar: Forge from its official source plus forge/patches.
# Work folder: a short path (Forge's tree is too deep for the repo's location on Windows), override with -Work.
param([string]$Work = (Join-Path $env:LOCALAPPDATA "m189forge"))
$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$commit = (Get-Content (Join-Path $root "forge\FORGE_COMMIT") -Raw).Trim()
$src = Join-Path $Work "src"
$jdkDir = Join-Path $Work "jdk8"
$gradleHome = Join-Path $Work "gradle"
New-Item -ItemType Directory -Force $Work | Out-Null

# ForgeGradle 2.1 and Gradle 2.7 run only on Java 8.
$javaHome = Get-ChildItem $jdkDir -Directory -ErrorAction SilentlyContinue | Where-Object { Test-Path (Join-Path $_.FullName "bin\javac.exe") } | Select-Object -First 1
if (-not $javaHome) {
    $zip = Join-Path $Work "jdk8.zip"
    $ProgressPreference = "SilentlyContinue"
    Invoke-WebRequest "https://api.adoptium.net/v3/binary/latest/8/ga/windows/x64/jdk/hotspot/normal/eclipse" -OutFile $zip
    Expand-Archive $zip $jdkDir -Force
    Remove-Item $zip
    $javaHome = Get-ChildItem $jdkDir -Directory | Select-Object -First 1
}

if (-not (Test-Path (Join-Path $src ".git"))) {
    git -c core.longpaths=true clone -q --branch 1.8.9 https://github.com/MinecraftForge/MinecraftForge.git $src
    if ($LASTEXITCODE -ne 0) { throw "clone failed" }
}
git -C $src -c core.longpaths=true checkout -q -f $commit
if ($LASTEXITCODE -ne 0) { throw "commit $commit not found" }
git -C $src clean -q -fd src patches
foreach ($patch in Get-ChildItem (Join-Path $root "forge\patches") -Filter *.patch | Sort-Object Name) {
    git -C $src apply --whitespace=nowarn $patch.FullName
    if ($LASTEXITCODE -ne 0) { throw "patch $($patch.Name) does not apply" }
}

# Files that replace Forge's own (the loading screen's corner logo, tools/SplashLogo.java).
Copy-Item -Recurse -Force (Join-Path $root "forge\resources\*") (Join-Path $src "src\main\resources")

# Translations: in the official jar (from Crowdin), not in git. en_US stays the one from git.
$official = Get-ChildItem (Join-Path $root "run\libraries") -Recurse -Filter "forge-1.8.9-11.15.1.2318-1.8.9-universal.jar" | Select-Object -First 1
if (-not $official) { throw "official Forge jar missing under run/libraries: run tools/setup.py first" }
Add-Type -AssemblyName System.IO.Compression.FileSystem
$langDir = Join-Path $src "src\main\resources\assets\forge\lang"
$z = [IO.Compression.ZipFile]::OpenRead($official.FullName)
try {
    foreach ($e in $z.Entries | Where-Object { $_.FullName -like "assets/forge/lang/*.lang" -and $_.Name -ne "en_US.lang" }) {
        $reader = New-Object IO.StreamReader($e.Open(), [Text.Encoding]::UTF8)
        $text = $reader.ReadToEnd().Replace("\:", ":").Replace("\=", "=")
        $reader.Close()
        [IO.File]::WriteAllText((Join-Path $langDir $e.Name), $text, (New-Object Text.UTF8Encoding $false))
    }
} finally { $z.Dispose() }

# The version json Mojang no longer serves where ForgeGradle 2.1 looks for it.
$jsonDir = Join-Path $gradleHome "caches\minecraft\versionJsons"
if (-not (Test-Path (Join-Path $jsonDir "1.8.9.json"))) {
    New-Item -ItemType Directory -Force $jsonDir | Out-Null
    $manifest = Invoke-RestMethod "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"
    Invoke-WebRequest ($manifest.versions | Where-Object id -eq "1.8.9").url -OutFile (Join-Path $jsonDir "1.8.9.json")
}

$env:JAVA_HOME = $javaHome.FullName
$env:GRADLE_USER_HOME = $gradleHome
$env:BUILD_NUMBER = "2318"
$env:GIT_BRANCH = "origin/1.8.9"
$log = Join-Path $Work "build.log"
$java = Join-Path $javaHome.FullName "bin\java.exe"
$wrapper = @("-cp", "`"$(Join-Path $src 'gradle\wrapper\gradle-wrapper.jar')`"", "org.gradle.wrapper.GradleWrapperMain")
# After the first build everything is here, and ForgeGradle fails when one of its sites is down.
if (Test-Path (Join-Path $gradleHome "caches\minecraft\de\oceanlabs\mcp\mcp_stable\20")) { $wrapper += "--offline" }
# Gradle 2.7 hands the build to a daemon process that outlives it: wait for the client only, then stop the daemon.
$p = Start-Process $java -ArgumentList ($wrapper + @("ciWriteBuildNumber", "setupForge", "outputJar")) `
    -WorkingDirectory $src -NoNewWindow -PassThru -RedirectStandardOutput $log -RedirectStandardError "$log.err"
$null = $p.Handle # without it, ExitCode stays empty after WaitForExit
$p.WaitForExit()
$code = $p.ExitCode
$stop = Start-Process $java -ArgumentList ($wrapper + @("--stop")) -WorkingDirectory $src -NoNewWindow -PassThru `
    -RedirectStandardOutput "$log.stop" -RedirectStandardError "$log.stop.err"
$stop.WaitForExit()
if ($code -ne 0) { Get-Content "$log.err" -Tail 30; throw "Forge build failed, see $log" }
$jar = Join-Path $src "build\distributions\forge-1.8.9-11.15.1.2318-1.8.9-universal.jar"
$out = Join-Path $root "build\forge-1.8.9-11.15.1.2318-1.8.9-universal.jar"
New-Item -ItemType Directory -Force (Split-Path $out) | Out-Null
Copy-Item $jar $out -Force
$lzma = Join-Path $root "run\libraries\lzma\lzma\0.0.1\lzma-0.0.1.jar"
$tools = Join-Path $Work "tools"
New-Item -ItemType Directory -Force $tools | Out-Null
& (Join-Path $javaHome.FullName "bin\javac.exe") -nowarn "-XDignore.symbol.file" -cp $lzma -d $tools (Join-Path $PSScriptRoot "PlainPatches.java")
if ($LASTEXITCODE -ne 0) { throw "PlainPatches does not compile" }
& $java -cp "$tools;$lzma" PlainPatches $out
if ($LASTEXITCODE -ne 0) { throw "The patches were not unpacked" }
$check = java -cp "$out;$((Get-Content (Join-Path $root 'run\classpath.txt') -Raw).Trim())" (Join-Path $PSScriptRoot "ForgeCheck.java")
if ("$check" -notlike "*RESULT forge PASS*") { throw "The patched Forge failed its check: $check" }
# The guava the game came with: without the agent nothing replaces what newer ones left out.
$guava = Get-ChildItem $gradleHome -Recurse -Filter guava-17.0.jar | Select-Object -First 1
$check = java -cp "$($guava.FullName);$out;$((Get-Content (Join-Path $root 'run\classpath.txt') -Raw).Trim())" (Join-Path $PSScriptRoot "ConfigCheck.java")
if ("$check" -notlike "*RESULT config PASS*") { throw "The config classes failed their check: $check" }
# The same source as in the jar, with readable names, on the Java and the libraries the game came with.
$classes = Join-Path $tools "game"
Remove-Item -Recurse -Force $classes -ErrorAction SilentlyContinue
$named = @((Join-Path $src "build\localCache\Forge\recompiled.jar"), (Join-Path $root "run\libraries\commons-io\commons-io\2.4\commons-io-2.4.jar"),
    (Join-Path $root "run\libraries\com\google\guava\guava\17.0\guava-17.0.jar")) + @(Get-ChildItem (Join-Path $gradleHome "caches\modules-2") -Recurse -Filter *.jar |
    Where-Object Name -notmatch "sources|gradle|ForgeGradle" | ForEach-Object FullName)
$env:CLASSPATH = (@($classes) + $named + @(Join-Path $root "run\versions\1.8.9\1.8.9.jar")) -join ";"
& (Join-Path $javaHome.FullName "bin\javac.exe") -nowarn -encoding UTF-8 -d (New-Item -ItemType Directory -Force $classes).FullName (Join-Path $root "forge\test\GameCheck.java") (Join-Path $root "ports\test\modern189\ports\Headless.java")
if ($LASTEXITCODE -ne 0) { throw "GameCheck does not compile" }
# On the boot path: LWJGL 2's jar is sealed and takes no other class in its package.
$noWindow = Join-Path $tools "nowindow"
& (Join-Path $javaHome.FullName "bin\javac.exe") -nowarn -encoding UTF-8 -d (New-Item -ItemType Directory -Force $noWindow).FullName (Join-Path $root "forge\test\org\lwjgl\opengl\Display.java")
if ($LASTEXITCODE -ne 0) { throw "The check's Display does not compile" }
$check = & $java "-Xbootclasspath/p:$noWindow" "-Djava.awt.headless=true" GameCheck
$env:CLASSPATH = $null
$check | Where-Object { $_ -match "(FAIL|RESULT|annotations) " }
if ("$check" -notlike "*RESULT game PASS*") { throw "The patched game failed its check" }
"built $out"