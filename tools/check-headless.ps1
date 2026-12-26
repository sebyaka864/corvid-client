# Checks changes to the built-in server's classes (and the game over screen) without starting the game: loads them as Forge does, with Corvid and
# without, runs tools/headless/Check.java in both and compares. Run tools/build.ps1 and the launcher or launch.ps1 once first.
param([string]$Modern189 = (Split-Path -Parent (Split-Path -Parent $PSScriptRoot)))
$root = Split-Path -Parent $PSScriptRoot
$build = Join-Path $root "build"
$work = Join-Path $build "headless"
$cp = (Get-Content (Join-Path $Modern189 "build\classpath-launch.txt") -Raw).Trim()
$asm = @($cp -split ";" | Where-Object { $_ -like "*asm-all*" })[0]
# Players have NineFix next to Corvid, and both change some of the same classes.
$ninefix = @(Get-ChildItem (Join-Path $Modern189 "build\ninefix-*.jar"))[-1].FullName
$game = "$build\minecraft-1.8.9-mcp.jar;$build\forge-1.8.9-mcp.jar"
Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
"mcp", "srg", "head" | ForEach-Object { New-Item -ItemType Directory -Force (Join-Path $work $_) | Out-Null }
javac -source 8 -target 8 -nowarn -Xlint:none -cp "$game;$build\mod-mcp;$cp" -d "$work\mcp" "$PSScriptRoot\headless\Check.java"
if ($LASTEXITCODE -ne 0) { throw "Check.java failed to compile" }
java -cp $asm "$PSScriptRoot\McpTools.java" reobf "$work\mcp" "$build\srg-1.8.9.srg" "$build\mcp" "$work\srg" "$build\minecraft-1.8.9-mcp.jar" "$build\forge-1.8.9-mcp.jar" | Out-Null
javac -nowarn -cp $cp -d "$work\head" "$PSScriptRoot\headless\Head.java"
if ($LASTEXITCODE -ne 0) { throw "Head.java failed to compile" }
$opens = "java.lang", "java.lang.reflect", "java.lang.invoke", "java.util", "java.io", "java.nio", "java.net", "java.security", "jdk.internal.misc",
  "jdk.internal.loader" | ForEach-Object { "--add-opens=java.base/$_=ALL-UNNAMED" }
# Both at once, each in its own folder: the game logs into the current one.
$jobs = foreach ($plain in "true", "false") {
  $folder = Join-Path $work "run-$plain"
  New-Item -ItemType Directory -Force "$folder\home" | Out-Null
  $run = $opens + "--enable-native-access=ALL-UNNAMED", "--sun-misc-unsafe-memory-access=allow", "-javaagent:$Modern189\build\boot.jar", "-Dm189.classpath=$Modern189\build\classpath-launch.txt",
    "-Dhead.plain=$plain", "-Dhead.home=$folder\home", "-Dhead.cp=$work\srg;$build\mod;$ninefix;$Modern189\run\versions\1.8.9\1.8.9.jar;$cp", "-cp", "$work\head;$cp", "Head"
  Start-Job -ArgumentList $folder, $run { param($folder, $run) Set-Location $folder; java @run 2>$null }
}
$results = foreach ($job in $jobs) {
  , @(Receive-Job $job -Wait -AutoRemoveJob | Where-Object { $_ -cmatch "CHECK " } | ForEach-Object { $_ -replace "^.*CHECK ", "" })
}
$results[0] | ForEach-Object { "vanilla  $_" }
$results[1] | ForEach-Object { "corvid   $_" }
$saved = $results | ForEach-Object { , (@($_ | Where-Object { $_ -like "unload*" } | ForEach-Object { $_ -replace ", [\d.]+ ms", "" }) -join "|") }
if ($results[0].Count -ne 34 -or $results[1].Count -ne 34) { throw "FAIL: the check did not run to its end" }
if ($saved[0] -ne $saved[1]) { throw "FAIL: chunks saved while unloading differ" }
if ($results[1][0] -notmatch "^tick asked for \[0,0, 0,0, 2,0, 2,0, 3,0, 3,0\]") { throw "FAIL: a queued chunk was made by the block tick" }
if ($results[1][7] -ne "faces: 600 quads kept, 0 lost, skips some true") { throw "FAIL: terrain sides grouped wrong" }
if ($results[1][8] -ne "views: 0 blocks lost, some inside true, some not true") { throw "FAIL: kept sections miss blocks in view" }
if ($results[1][9] -notmatch "nothing$" -or $results[1][10] -notmatch "nothing$") { throw "FAIL: a second click on Title screen crashes" }
if (($results[0][11] -replace ", \d+ us.*") -ne ($results[1][11] -replace ", \d+ us.*")) { throw "FAIL: chunks around a crowd differ" }
if ($results[1][12] -ne "beam: 0 points in view lost, left out more than half True, some drawn True") { throw "FAIL: a beacon beam in view is not drawn" }
if ($results[1][13] -ne "tags: minecraft:unicode_page_27.png 14, lines 40, minecraft:ascii.png 26, left to the game false then true") { throw "FAIL: name tag letters sorted wrong by font picture" }
if (($results[0][14] -replace ", [\d.]+ us.*") -ne ($results[1][14] -replace ", [\d.]+ us.*")) { throw "FAIL: the sky's colour differs" }
if (($results[0][15] -replace ", \d+ us.*") -ne ($results[1][15] -replace ", \d+ us.*")) { throw "FAIL: chunks whose light is checked differ" }
if (($results[0][16] -replace ", \d+ us.*") -ne ($results[1][16] -replace ", \d+ us.*")) { throw "FAIL: blocks show their particles differently" }
if ($results[1][17] -ne "text: some drawn True, 0 pixels differ, 0 other results or states, some kept True, odd names collected True, GL error 0") { throw "FAIL: a kept string looks different, or a name with lines or scrambled letters is drawn wrong" }
if ($results[1][20] -ne "lists: hidden character 0 wide, smooth True True, at 60.0 60.0, GL error 0") { throw "FAIL: a list or a hidden character is wrong" }
if ($results[1][21] -ne "market: drawing True, own drawing kept True, saved preset True, built in True, bad pictures let in 0, texts False, fits True") { throw "FAIL: a shared profile loses its crosshair, or carries more" }
if ($results[1][22] -ne "closing: starts as the screen True, the game darkened True, over the game only when drawn True, goes back 0, in steps True, ends as the game True, dropped for another screen True, depth test True, words left null") { throw "FAIL: a closed screen, the HUD's depth test or the crosshair page is wrong" }
if ($results[1][23] -ne "near: 0 tags wrong, players around the camera true true false false itself false, sneaking name left out near true far false, skin cubes 0 wrong of some true") { throw "FAIL: a name tag or player at the camera is handled wrong" }
if ($results[1][24] -ne "again: shader loads 1 2 3 pickups 0 0 1 links true false false true loading art true end") { throw "FAIL: Motion Blur after F5, an inventory sent by the server a lifted chat's links or the loading screen's art" }
if ($results[1][25] -ne "stands: 0 flags wrong, kept in place True; visible False, invisible True, helmet False, burning False, spectator False, heard by corvid.feature.SkinLayers`$Listener True, heard by some.Mod False, a mod's layer False") { throw "FAIL: an entity's flags are read wrong, or an armour stand that shows is left out" }
if ($results[1][26] -ne "touched: hooked True, some changed True, 0 differ") { throw "FAIL: sections marked or rebuilt are not all read again" }
if ($results[1][18] -ne "arrays: True True True True True, GL error 0") { throw "FAIL: a terrain buffer is drawn with another one's layout" }
if ($results[1][19] -ne "models: 86400 vertices, 0 batches differ, GL error 0") { throw "FAIL: a model part that was kept is not where it should be" }
if ($results[1][27] -ne "kept: in the object true, 0 wrong, held and forgotten true, 180 of 180 boxes") { throw "FAIL: what is kept in an entity is not what the map holds" }
if ($results[1][28] -ne "slide: right way true, no jump true, players from inside true") { throw "FAIL: the tab list does not slide, or players around the camera are drawn from the inside" }
if ($results[1][29] -ne ($results[0][29] -replace "arrays false", "arrays true")) { throw "FAIL: vertices are not written as the game writes them" }
if ($results[1][30] -ne "boxes: 0 wrong, some in view true, some not true") { throw "FAIL: a box is in view for the game and not for Corvid, or the other way" }
if ($results[1][31] -ne "panels: a637d23ec8f13b4f, GL error 0") { throw "FAIL: rounded boxes, their edges or the blur are drawn with other vertices" }
if ($results[1][32] -ne "walk: 0 wrong, enough found true, ooosssssssoooooss") { throw "FAIL: the walk over the sections finds others, or in another order" }
if ($results[1][33] -ne "typed: typed6 true true true left0 left0 left0") { throw "FAIL: a call to Forge with its array left out answers otherwise, or one is changed that should not be" }
"PASS"
