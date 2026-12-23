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

pub fn default_dir() -> Option<PathBuf> {
    std::env::var("LOCALAPPDATA").ok().map(|d| PathBuf::from(d).join("Programs").join("Corvid"))
}

/// The folder chosen at install, or the default one.
pub fn dir_of(chosen: &str) -> Option<PathBuf> {
    if chosen.trim().is_empty() { default_dir() } else { Some(PathBuf::from(chosen.trim())) }
}

pub fn exe_in(dir: &std::path::Path) -> PathBuf {
    dir.join(EXE)
}

pub fn running_from(dir: &std::path::Path) -> bool {
    let Ok(exe) = std::env::current_exe() else { return false };
    let canonical = |p: PathBuf| fs::canonicalize(&p).unwrap_or(p);
    canonical(exe) == canonical(dir.join(EXE))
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

/// A canonical path without Windows' \\?\ prefix, which shortcuts do not understand.
fn plain(path: PathBuf) -> PathBuf {
    let text = path.display().to_string();
    text.strip_prefix(r"\\?\").map(PathBuf::from).unwrap_or(path)
}

/// Copies this launcher to `dir`, adds the shortcuts and the Apps entry; returns the installed launcher.
pub fn install(dir: &std::path::Path) -> Result<PathBuf> {
    fs::create_dir_all(dir)?;
    let dir = &plain(fs::canonicalize(dir)?);
    let target = dir.join(EXE);
    let exe = std::env::current_exe()?;
    if !running_from(dir) {
        fs::copy(&exe, &target).context("copying the launcher")?;
    }
    let size_kb = fs::metadata(&target).map(|m| m.len() / 1024).unwrap_or(0);
    powershell(&install_script(&target, dir, size_kb))?;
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
    if let Some(dir) = std::env::current_exe().ok().and_then(|e| e.parent().map(|p| p.to_path_buf())) {
        // Only the launcher's own files go: if the folder holds anything else, it is not Corvid's to delete.
        // An update leaves its lock file there.
        let ours = |n: &str| n.starts_with("corvid-launcher") && (n.ends_with(".exe") || n.ends_with(".lock"));
        let only_ours = fs::read_dir(&dir)?.flatten().all(|e| ours(&e.file_name().to_string_lossy()));
        let target = if only_ours { format!("rmdir /s /q \"{}\"", dir.display()) }
                     else { format!("del /q \"{0}\\corvid-launcher*.exe\" \"{0}\\corvid-launcher*.lock\"", dir.display()) };
        let mut command = Command::new("cmd");
        command.args(["/c", &format!("ping -n 3 127.0.0.1 >nul & {target}")]);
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

/// An .ico of PNG images (Windows Vista and later read those), at the sizes Explorer and the taskbar pick from.
pub fn ico(image: &image::RgbaImage) -> Vec<u8> {
    let sizes = [256u32, 48, 32, 16];
    let pngs: Vec<Vec<u8>> = sizes.iter().map(|&s| png(image, s)).collect();
    let mut out = vec![0, 0, 1, 0, sizes.len() as u8, 0];
    let mut offset = 6 + 16 * sizes.len() as u32;
    for (s, p) in sizes.iter().zip(&pngs) {
        let side = if *s >= 256 { 0 } else { *s as u8 };
        out.extend_from_slice(&[side, side, 0, 0, 1, 0, 32, 0]);
        out.extend_from_slice(&(p.len() as u32).to_le_bytes());
        out.extend_from_slice(&offset.to_le_bytes());
        offset += p.len() as u32;
    }
    pngs.iter().for_each(|p| out.extend_from_slice(p));
    out
}

fn png(image: &image::RgbaImage, side: u32) -> Vec<u8> {
    let small = image::imageops::resize(image, side, side, image::imageops::FilterType::Lanczos3);
    let mut bytes = std::io::Cursor::new(Vec::new());
    let _ = small.write_to(&mut bytes, image::ImageFormat::Png);
    bytes.into_inner()
}

/// The theme's icon on this launcher's own shortcuts (Start menu, desktop, pinned to the taskbar): only shortcuts to
/// this very exe, so a second copy never changes the installed one's. Runs PowerShell, so call it off the UI thread.
pub fn theme_shortcuts(ico: &std::path::Path) -> Result<()> {
    let exe = plain(fs::canonicalize(std::env::current_exe()?)?);
    powershell(&format!(
        "$ws = New-Object -ComObject WScript.Shell; \
         $pinned = Join-Path $env:APPDATA 'Microsoft\\Internet Explorer\\Quick Launch\\User Pinned\\TaskBar'; \
         $files = @((Join-Path ([Environment]::GetFolderPath('Programs')) {name}), (Join-Path ([Environment]::GetFolderPath('Desktop')) {name})) \
           + @(Get-ChildItem -ErrorAction SilentlyContinue -LiteralPath $pinned -Filter *.lnk | ForEach-Object {{ $_.FullName }}); \
         $changed = $false; \
         foreach ($f in $files) {{ if (Test-Path -LiteralPath $f) {{ $s = $ws.CreateShortcut($f); \
           if ($s.TargetPath -eq {t} -and $s.IconLocation -ne {i}) {{ $s.IconLocation = {i}; $s.Save(); $changed = $true }} }} }}; \
         if ($changed) {{ ie4uinit.exe -show }}",
        name = quoted(&format!("{NAME}.lnk")), t = quoted(&exe.display().to_string()),
        i = quoted(&format!("{},0", ico.display()))))
}

/// The window's big icon, the one the taskbar shows: winit sets only the small one (the title bar's).
#[cfg(windows)]
pub fn taskbar_icon(title: &str, image: &image::RgbaImage) -> bool {
    #[link(name = "user32")]
    unsafe extern "system" {
        fn FindWindowW(class: *const u16, title: *const u16) -> *mut std::ffi::c_void;
        fn GetWindowThreadProcessId(window: *mut std::ffi::c_void, process: *mut u32) -> u32;
        fn CreateIconFromResourceEx(bits: *const u8, size: u32, icon: i32, version: u32, cx: i32, cy: i32, flags: u32) -> *mut std::ffi::c_void;
        fn SendMessageW(window: *mut std::ffi::c_void, message: u32, w: usize, l: isize) -> isize;
        fn DestroyIcon(icon: *mut std::ffi::c_void) -> i32;
    }
    let title: Vec<u16> = title.encode_utf16().chain(Some(0)).collect();
    let bits = png(image, 64);
    unsafe {
        let window = FindWindowW(std::ptr::null(), title.as_ptr());
        let mut process = 0;
        if window.is_null() || (GetWindowThreadProcessId(window, &mut process) != 0 && process != std::process::id()) {
            return false;
        }
        let icon = CreateIconFromResourceEx(bits.as_ptr(), bits.len() as u32, 1, 0x0003_0000, 0, 0, 0);
        if icon.is_null() {
            return false;
        }
        // WM_SETICON, ICON_BIG; the big icon before it was ours, if any (winit sets only the small one).
        SendMessageW(window, 0x80, 1, icon as isize);
        let previous = PREVIOUS.swap(icon as usize, std::sync::atomic::Ordering::Relaxed);
        if previous != 0 {
            DestroyIcon(previous as *mut std::ffi::c_void);
        }
    }
    true
}

#[cfg(windows)]
static PREVIOUS: std::sync::atomic::AtomicUsize = std::sync::atomic::AtomicUsize::new(0);

#[cfg(not(windows))]
pub fn taskbar_icon(_title: &str, _image: &image::RgbaImage) -> bool {
    true
}

#[cfg(test)]
mod ico_tests {
    #[test]
    fn ico_has_four_png_images() {
        let ico = super::ico(&image::RgbaImage::new(64, 64));
        assert_eq!(&ico[..6], &[0, 0, 1, 0, 4, 0]);
        let offset = u32::from_le_bytes(ico[18..22].try_into().unwrap()) as usize;
        assert_eq!(&ico[offset..offset + 4], &[0x89, b'P', b'N', b'G']);
    }
}
