//! Installing the launcher like any Windows program, for this user only (no administrator needed): it goes to
//! %LOCALAPPDATA%\Programs\Corvid, with Start menu and desktop shortcuts and an entry in Settings → Apps to remove it.
//! Removing it keeps the game folder, worlds and settings (%APPDATA%\corvid).

use std::fs;
use std::path::PathBuf;
use std::process::Command;

use anyhow::{Context, Result, bail};

use crate::selfupdate::VERSION;

const EXE: &str = "corvid-launcher.exe";
const NAME: &str = "Corvid Client";
const KEY: &str = r"HKCU:\Software\Microsoft\Windows\CurrentVersion\Uninstall\CorvidClient";

pub fn dir() -> Option<PathBuf> {
    std::env::var("LOCALAPPDATA").ok().map(|d| PathBuf::from(d).join("Programs").join("Corvid"))
}

/// Whether this copy of the launcher is the installed one.
pub fn running_installed() -> bool {
    let (Some(dir), Ok(exe)) = (dir(), std::env::current_exe()) else { return false };
    let canonical = |p: PathBuf| fs::canonicalize(&p).unwrap_or(p);
    canonical(exe) == canonical(dir.join(EXE))
}

pub fn is_installed() -> bool {
    dir().is_some_and(|d| d.join(EXE).is_file())
}

/// PowerShell's single-quoted text.
fn quoted(text: &str) -> String {
    format!("'{}'", text.replace('\'', "''"))
}

fn powershell(script: &str) -> Result<()> {
    let mut command = Command::new("powershell");
    command.args(["-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-Command", script]);
    #[cfg(windows)]
    {
        use std::os::windows::process::CommandExt;
        command.creation_flags(0x0800_0000);
    }
    let status = command.status().context("running PowerShell")?;
    if !status.success() {
        bail!("PowerShell failed ({status})");
    }
    Ok(())
}

/// Copies this launcher to its folder, adds the shortcuts and the Apps entry; returns the installed launcher.
pub fn install() -> Result<PathBuf> {
    let dir = dir().context("no LOCALAPPDATA folder")?;
    fs::create_dir_all(&dir)?;
    let target = dir.join(EXE);
    let exe = std::env::current_exe()?;
    if !running_installed() {
        fs::copy(&exe, &target).context("copying the launcher")?;
    }
    let size_kb = fs::metadata(&target).map(|m| m.len() / 1024).unwrap_or(0);
    powershell(&install_script(&target, &dir, size_kb))?;
    Ok(target)
}

fn install_script(target: &std::path::Path, dir: &std::path::Path, size_kb: u64) -> String {
    let t = quoted(&target.display().to_string());
    format!(
        "$ws = New-Object -ComObject WScript.Shell; \
         foreach ($folder in @([Environment]::GetFolderPath('Programs'), [Environment]::GetFolderPath('Desktop'))) {{ \
           $s = $ws.CreateShortcut((Join-Path $folder {name})); $s.TargetPath = {t}; \
           $s.WorkingDirectory = {d}; $s.IconLocation = {t}; $s.Description = 'Corvid Client launcher'; $s.Save() }}; \
         New-Item -Path {key} -Force | Out-Null; \
         $p = @{{ DisplayName = {n}; DisplayVersion = {v}; Publisher = 'Corvid'; DisplayIcon = {t}; \
           InstallLocation = {d}; UninstallString = ('\"' + {t} + '\" --uninstall'); \
           URLInfoAbout = 'https://github.com/sebyaka864/corvid-client' }}; \
         foreach ($k in $p.Keys) {{ Set-ItemProperty -Path {key} -Name $k -Value $p[$k] }}; \
         Set-ItemProperty -Path {key} -Name NoModify -Value 1 -Type DWord; \
         Set-ItemProperty -Path {key} -Name NoRepair -Value 1 -Type DWord; \
         Set-ItemProperty -Path {key} -Name EstimatedSize -Value {size_kb} -Type DWord",
        name = quoted(&format!("{NAME}.lnk")), d = quoted(&dir.display().to_string()), key = quoted(KEY),
        n = quoted(NAME), v = quoted(VERSION))
}

/// Asks, then removes the shortcuts, the Apps entry and the launcher's folder (once this launcher has closed).
pub fn uninstall() -> Result<()> {
    if !ask("Remove Corvid Client?\n\nYour worlds, settings and the game folder stay in %APPDATA%\\corvid.") {
        return Ok(());
    }
    powershell(&uninstall_script())?;
    if let Some(dir) = dir() {
        let mut command = Command::new("cmd");
        command.args(["/c", &format!("ping -n 3 127.0.0.1 >nul & rmdir /s /q \"{}\"", dir.display())]);
        #[cfg(windows)]
        {
            use std::os::windows::process::CommandExt;
            command.creation_flags(0x0800_0000);
        }
        command.spawn().context("removing the launcher's folder")?;
    }
    Ok(())
}

fn uninstall_script() -> String {
    format!(
        "foreach ($folder in @([Environment]::GetFolderPath('Programs'), [Environment]::GetFolderPath('Desktop'))) {{ \
           Remove-Item -Force -ErrorAction SilentlyContinue (Join-Path $folder {name}) }}; \
         Remove-Item -Recurse -Force -ErrorAction SilentlyContinue {key}",
        name = quoted(&format!("{NAME}.lnk")), key = quoted(KEY))
}

#[cfg(windows)]
fn ask(text: &str) -> bool {
    #[link(name = "user32")]
    unsafe extern "system" {
        fn MessageBoxW(window: *mut std::ffi::c_void, text: *const u16, caption: *const u16, kind: u32) -> i32;
    }
    let wide = |s: &str| s.encode_utf16().chain(Some(0)).collect::<Vec<u16>>();
    let (text, caption) = (wide(text), wide(NAME));
    // MB_YESNO | MB_ICONQUESTION; IDYES is 6.
    unsafe { MessageBoxW(std::ptr::null_mut(), text.as_ptr(), caption.as_ptr(), 0x4 | 0x20) == 6 }
}

#[cfg(not(windows))]
fn ask(_text: &str) -> bool {
    false
}

#[cfg(test)]
mod tests {
    use super::*;

    fn parses(script: &str) -> bool {
        let check = format!("$e = $null; [void][System.Management.Automation.Language.Parser]::ParseInput({}, \
                             [ref]$null, [ref]$e); if ($e.Count) {{ $e | Out-String | Write-Error; exit 1 }}", quoted(script));
        powershell(&check).is_ok()
    }

    #[test]
    fn scripts_are_valid_powershell() {
        let dir = std::path::Path::new(r"C:\Users\O'Neil\AppData\Local\Programs\Corvid");
        assert!(parses(&install_script(&dir.join(EXE), dir, 9000)));
        assert!(parses(&uninstall_script()));
    }
}
