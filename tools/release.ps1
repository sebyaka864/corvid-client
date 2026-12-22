# Builds the client mod, commits, tags, pushes and publishes a GitHub prerelease with the mod jar only. The launcher is
# not in releases: tools/publish-launcher.ps1 puts its installer on the site.
# Usage: ./tools/release.ps1 -Version 0.2.0 -Message "Short summary" [-Modern189 PATH] [-DryRun]
param(
    [Parameter(Mandatory)] [string] $Version,
    [Parameter(Mandatory)] [string] $Message,
    [string] $Modern189 = (Split-Path -Parent (Split-Path -Parent $PSScriptRoot)),
    [switch] $DryRun
)
$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root
$utf8 = New-Object Text.UTF8Encoding $false
$gh = "C:\Program Files\GitHub CLI\gh.exe"
# A native command's failure does not stop PowerShell by itself.
function Check([string] $What) { if ($LASTEXITCODE -ne 0) { throw "$What failed ($LASTEXITCODE)" } }

$changelog = [IO.File]::ReadAllText((Join-Path $root "CHANGELOG.md"))
if ($changelog -notmatch "(?m)^## $([regex]::Escape($Version))\s*$") { throw "CHANGELOG.md has no '## $Version' section" }
if (git tag --list "v$Version") { throw "tag v$Version exists" }
[IO.File]::WriteAllText((Join-Path $root "VERSION"), $Version, $utf8)

./tools/build.ps1 -Modern189 $Modern189 | Out-Null
$jar = Join-Path $root "build/corvid-$Version.jar"
if (-not (Test-Path $jar)) { throw "mod build failed" }
python tools/test_market.py; Check "test_market.py"
python tools/test_capes.py; Check "test_capes.py"
python tools/test_ranks.py; Check "test_ranks.py"

$notes = $changelog -replace "(?s)^.*?\n## $([regex]::Escape($Version))\s*\n", "" -replace "(?s)\n## .*$", ""
$notesFile = Join-Path $root "build/release-notes.md"
[IO.File]::WriteAllText($notesFile, $notes.Trim() + "`n", $utf8)
if ($DryRun) { "dry run: $jar and build/release-notes.md ready"; return }

git add -A; Check "git add"
$msgFile = Join-Path $env:TEMP "corvid-msg.txt"
[IO.File]::WriteAllText($msgFile, "${Version}: $Message`n`nCo-Authored-By: Claude Opus 5.6 <noreply@anthropic.com>`n", $utf8)
git commit -q -F $msgFile; Check "git commit"
git tag -a "v$Version" -m "Corvid $Version"; Check "git tag"
$env:GIT_TERMINAL_PROMPT = "0"
git push -q -u origin HEAD; Check "git push"
git push -q origin "v$Version"; Check "git push of the tag"
& $gh release create "v$Version" $jar --title "Corvid $Version" --notes-file $notesFile --prerelease; Check "gh release"
