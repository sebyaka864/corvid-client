# Builds the launcher (which is also its own installer) into build/corvid-launcher.exe, with the keys from secrets.env.
$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root
# Keys built into the launcher (CurseForge, Discord), kept out of git.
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
New-Item -ItemType Directory -Force (Join-Path $root "build") | Out-Null
Copy-Item (Join-Path $env:CARGO_TARGET_DIR "release/corvid-launcher.exe") (Join-Path $root "build/corvid-launcher.exe") -Force
"built build/corvid-launcher.exe"
