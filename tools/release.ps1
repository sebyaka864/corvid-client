# Builds the client mod and the launcher, commits, tags, pushes and publishes a GitHub prerelease with both.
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

$changelog = [IO.File]::ReadAllText((Join-Path $root "CHANGELOG.md"))
if ($changelog -notmatch "(?m)^## $([regex]::Escape($Version))\s*$") { throw "CHANGELOG.md has no '## $Version' section" }
if (git tag --list "v$Version") { throw "tag v$Version exists" }
[IO.File]::WriteAllText((Join-Path $root "VERSION"), $Version, $utf8)
# The launcher carries the release's version: it compares it with the newest release to update itself.
$cargo = Join-Path $root "launcher/Cargo.toml"
[IO.File]::WriteAllText($cargo, ([IO.File]::ReadAllText($cargo) -replace '(?m)^version = ".*"', "version = `"$Version`""), $utf8)

./tools/build.ps1 -Modern189 $Modern189 | Out-Null
$jar = Join-Path $root "build/corvid-$Version.jar"
if (-not (Test-Path $jar)) { throw "mod build failed" }

# Keys built into the launcher (CurseForge, Discord, Microsoft), kept out of git.
$secrets = Join-Path $root "secrets.env"
if (Test-Path $secrets) {
    foreach ($line in Get-Content $secrets) {
        if ($line -match '^\s*([A-Z0-9_]+)\s*=\s*(.+?)\s*$') { Set-Item "env:$($Matches[1])" $Matches[2] }
    }
}
# A short target folder: the MSVC linker cannot write past Windows' 260 characters.
$env:CARGO_TARGET_DIR = Join-Path $env:TEMP "corvid-launcher"
cargo build --release --quiet --manifest-path launcher/Cargo.toml
if ($LASTEXITCODE -ne 0) { throw "launcher build failed" }
$exe = Join-Path $root "build/corvid-launcher.exe"
Copy-Item (Join-Path $env:CARGO_TARGET_DIR "release/corvid-launcher.exe") $exe -Force

$notes = $changelog -replace "(?s)^.*?\n## $([regex]::Escape($Version))\s*\n", "" -replace "(?s)\n## .*$", ""
$notesFile = Join-Path $root "build/release-notes.md"
[IO.File]::WriteAllText($notesFile, $notes.Trim() + "`n", $utf8)
if ($DryRun) { "dry run: $jar, $exe and build/release-notes.md ready"; return }

git add -A
$msgFile = Join-Path $env:TEMP "corvid-msg.txt"
[IO.File]::WriteAllText($msgFile, "${Version}: $Message`n`nCo-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`n", $utf8)
git commit -q -F $msgFile
git tag -a "v$Version" -m "Corvid $Version"
$env:GIT_TERMINAL_PROMPT = "0"
git push -q -u origin HEAD
git push -q origin "v$Version"
& $gh release create "v$Version" $exe $jar --title "Corvid $Version" --notes-file $notesFile --prerelease
