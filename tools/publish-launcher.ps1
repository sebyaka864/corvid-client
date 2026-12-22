# Puts a new launcher on the site: builds it with this version, copies it to site/download/CorvidSetup.exe (run from
# anywhere but the install folder it is the installer, with Repair and Uninstall once installed), writes
# site/download/launcher.json (version, size, SHA-256: installed launchers update from it), commits and pushes; the
# Site workflow deploys it. GitHub releases never carry the launcher.
# Usage: ./tools/publish-launcher.ps1 -Version 1.0.0 -Message "Short summary" [-DryRun]
param(
    [Parameter(Mandatory)] [string] $Version,
    [Parameter(Mandatory)] [string] $Message,
    [switch] $DryRun
)
$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root
$utf8 = New-Object Text.UTF8Encoding $false
# A native command's failure does not stop PowerShell by itself.
function Check([string] $What) { if ($LASTEXITCODE -ne 0) { throw "$What failed ($LASTEXITCODE)" } }

$cargo = Join-Path $root "launcher/Cargo.toml"
[IO.File]::WriteAllText($cargo, ([IO.File]::ReadAllText($cargo) -replace '(?m)^version = ".*"', "version = `"$Version`""), $utf8)
$env:CARGO_TARGET_DIR = Join-Path $env:TEMP "corvid-launcher"
cargo test --quiet --manifest-path launcher/Cargo.toml; Check "cargo test"
./tools/build-launcher.ps1 | Out-Null; Check "launcher build"

$download = Join-Path $root "site/download"
New-Item -ItemType Directory -Force $download | Out-Null
$setup = Join-Path $download "CorvidSetup.exe"
Copy-Item (Join-Path $root "build/corvid-launcher.exe") $setup -Force
$info = [ordered]@{
    version = $Version
    size = (Get-Item $setup).Length
    sha256 = (Get-FileHash $setup -Algorithm SHA256).Hash.ToLowerInvariant()
    notes = $Message
}
[IO.File]::WriteAllText((Join-Path $download "launcher.json"), ($info | ConvertTo-Json) + "`n", $utf8)
if ($DryRun) { "dry run: $setup and launcher.json ready"; return }

git add -A; Check "git add"
$msgFile = Join-Path $env:TEMP "corvid-launcher-msg.txt"
[IO.File]::WriteAllText($msgFile, "Launcher ${Version}: $Message`n`nCo-Authored-By: Claude Opus 5.6 <noreply@anthropic.com>`n", $utf8)
git commit -q -F $msgFile; Check "git commit"
$env:GIT_TERMINAL_PROMPT = "0"
git push -q -u origin HEAD; Check "git push"
"launcher $Version on the site: https://sebyaka864.github.io/corvid-client/download/CorvidSetup.exe"
