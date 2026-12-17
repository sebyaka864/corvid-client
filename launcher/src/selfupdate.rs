//! The launcher keeps itself up to date from the client's releases: it downloads the new corvid-launcher.exe next to
//! itself, swaps the two (Windows lets a running program be renamed, not overwritten) and starts the new one.

use std::fs;

use anyhow::{Context, Result};

use crate::install::{self, Release};
use crate::net::{self, Job};

pub const VERSION: &str = env!("CARGO_PKG_VERSION");
const EXE: &str = "corvid-launcher.exe";
const NEW: &str = "corvid-launcher.new.exe";
const OLD: &str = "corvid-launcher.old.exe";

/// The newest launcher, if it is newer than this one.
pub fn check(agent: &ureq::Agent) -> Result<Option<Release>> {
    let release = install::latest(agent, install::CLIENT_REPO, |n| n == EXE)?;
    Ok(install::newer(&release.version, VERSION).then_some(release))
}

/// Puts the new launcher in this one's place and starts it; this one should close right after.
pub fn apply(agent: &ureq::Agent, release: &Release) -> Result<()> {
    let exe = stage(agent, release)?;
    std::process::Command::new(&exe).spawn().context("starting the new launcher")?;
    Ok(())
}

/// Downloads the new launcher and puts it in this one's place while this one keeps running: the next start is the new one.
pub fn stage(agent: &ureq::Agent, release: &Release) -> Result<std::path::PathBuf> {
    let exe = std::env::current_exe().context("where the launcher is")?;
    let new = exe.with_file_name(NEW);
    let old = exe.with_file_name(OLD);
    let _ = fs::remove_file(&new);
    net::download(agent, &Job::new(release.url.clone(), new.clone(), None))?;
    let _ = fs::remove_file(&old);
    fs::rename(&exe, &old).context("moving the running launcher aside")?;
    if let Err(e) = fs::rename(&new, &exe) {
        let _ = fs::rename(&old, &exe);
        return Err(e).context("putting the new launcher in place");
    }
    Ok(exe)
}

/// The launcher a finished update left behind.
pub fn cleanup() {
    if let Ok(exe) = std::env::current_exe() {
        let _ = fs::remove_file(exe.with_file_name(OLD));
        let _ = fs::remove_file(exe.with_file_name(NEW));
    }
}
