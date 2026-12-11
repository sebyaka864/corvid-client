//! OptiFine for Minecraft 1.8.9. Its license does not let other programs ship it or download it for you, so the
//! launcher opens OptiFine's own download page and puts the jar you downloaded into the mods folder.

use std::fs;
use std::path::{Path, PathBuf};

use anyhow::{Context, Result, bail};

use crate::install::Home;

pub const PAGE: &str = "https://optifine.net/downloads";

fn is_optifine_name(name: &str) -> bool {
    let lower = name.to_ascii_lowercase();
    lower.contains("optifine") && lower.ends_with(".jar")
}

/// The OptiFine jar in the mods folder.
pub fn installed(home: &Home) -> Option<String> {
    fs::read_dir(home.game().join("mods")).ok()?.flatten()
        .map(|e| e.file_name().to_string_lossy().to_string())
        .find(|n| is_optifine_name(n))
}

/// The newest OptiFine for 1.8.9 in the Downloads folder.
pub fn in_downloads() -> Option<PathBuf> {
    let downloads = PathBuf::from(std::env::var("USERPROFILE").ok()?).join("Downloads");
    fs::read_dir(downloads).ok()?.flatten()
        .filter(|e| {
            let name = e.file_name().to_string_lossy().to_string();
            is_optifine_name(&name) && name.contains("1.8.9")
        })
        .max_by_key(|e| e.metadata().and_then(|m| m.modified()).ok())
        .map(|e| e.path())
}

/// Checks that the jar is OptiFine for 1.8.9 and puts it in the mods folder in place of any other OptiFine.
pub fn add(home: &Home, jar: &Path) -> Result<String> {
    let name = jar.file_name().and_then(|n| n.to_str()).context("OptiFine file name")?.to_string();
    if !is_optifine_name(&name) {
        bail!("{name} is not an OptiFine jar");
    }
    if !name.contains("1.8.9") {
        bail!("{name} is for another Minecraft version: download OptiFine for 1.8.9");
    }
    let archive = zip::ZipArchive::new(fs::File::open(jar)?).context("reading the OptiFine jar")?;
    if !archive.file_names().any(|n| n.starts_with("optifine/") || n.starts_with("net/optifine/")) {
        bail!("{name} does not look like OptiFine");
    }
    remove(home)?;
    let mods = home.game().join("mods");
    fs::create_dir_all(&mods)?;
    fs::copy(jar, mods.join(&name)).context("copying OptiFine to the mods folder")?;
    Ok(name)
}

pub fn remove(home: &Home) -> Result<()> {
    if let Ok(entries) = fs::read_dir(home.game().join("mods")) {
        for entry in entries.flatten() {
            if is_optifine_name(&entry.file_name().to_string_lossy()) {
                fs::remove_file(entry.path())?;
            }
        }
    }
    Ok(())
}
