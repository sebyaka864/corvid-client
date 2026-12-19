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

$cargo = Join-Path $root "launcher/Cargo.toml"
[IO.File]::WriteAllText($cargo, ([IO.File]::ReadAllText($cargo) -replace '(?m)^version = ".*"', "version = `"$Version`""), $utf8)
./tools/build-launcher.ps1 | Out-Null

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

git add -A
$msgFile = Join-Path $env:TEMP "corvid-launcher-msg.txt"
[IO.File]::WriteAllText($msgFile, "Launcher ${Version}: $Message`n`nCo-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`n", $utf8)
git commit -q -F $msgFile
$env:GIT_TERMINAL_PROMPT = "0"
git push -q -u origin HEAD
"launcher $Version on the site: https://sebyaka864.github.io/corvid-client/download/CorvidSetup.exe"
