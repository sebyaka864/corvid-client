//! The launcher keeps itself up to date from the client's releases: it downloads the new corvid-launcher.exe next to
//! itself, swaps the two (Windows lets a running program be renamed, not overwritten) and starts the new one.

use std::fs;
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::OnceLock;

use anyhow::{Context, Result};

use crate::install::{self, Release};
use crate::net::{self, Job};

pub const VERSION: &str = env!("CARGO_PKG_VERSION");
const EXE: &str = "corvid-launcher.exe";
const NEW: &str = "corvid-launcher.new.exe";
const OLD: &str = "corvid-launcher.old.exe";
/// One update at a time: two writing the same download made a broken launcher of the right size.
static UPDATING: AtomicBool = AtomicBool::new(false);
/// The new launcher once it is in place; the running one is then the file aside and must not be moved again.
static STAGED: OnceLock<std::path::PathBuf> = OnceLock::new();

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
    if let Some(exe) = STAGED.get() {
        return Ok(exe.clone());
    }
    if UPDATING.swap(true, Ordering::SeqCst) {
        anyhow::bail!("the launcher is already updating");
    }
    let result = swap_in(agent, release);
    if let Ok(exe) = &result {
        let _ = STAGED.set(exe.clone());
    }
    UPDATING.store(false, Ordering::SeqCst);
    result
}

/// An update is downloading now.
pub fn updating() -> bool {
    UPDATING.load(Ordering::SeqCst)
}

/// Starts the launcher put in place by an update; this one should close right after.
pub fn restart() -> Result<()> {
    let exe = STAGED.get().context("no new launcher in place")?;
    std::process::Command::new(exe).spawn().context("starting the new launcher")?;
    Ok(())
}

fn swap_in(agent: &ureq::Agent, release: &Release) -> Result<std::path::PathBuf> {
    let exe = std::env::current_exe().context("where the launcher is")?;
    let new = exe.with_file_name(NEW);
    let old = exe.with_file_name(OLD);
    let _ = fs::remove_file(&new);
    net::download(agent, &Job::new(release.url.clone(), new.clone(), None))?;
    if let Err(e) = verify(&new, release) {
        let _ = fs::remove_file(&new);
        return Err(e);
    }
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

/// The download is the release's file: its size and, when GitHub gives one, its SHA-256.
fn verify(file: &std::path::Path, release: &Release) -> Result<()> {
    let bytes = fs::read(file).context("reading the new launcher")?;
    if let Some(size) = release.size {
        anyhow::ensure!(bytes.len() as u64 == size, "the new launcher is {} bytes, not {size}", bytes.len());
    }
    if let Some(want) = &release.sha256 {
        let got = crate::net::hex(aws_lc_rs::digest::digest(&aws_lc_rs::digest::SHA256, &bytes).as_ref());
        anyhow::ensure!(&got == want, "the new launcher's SHA-256 is {got}, not {want}");
    }
    Ok(())
}

#[cfg(test)]
mod tests {
    #[test]
    fn verify_rejects_a_changed_download() {
        let file = std::env::temp_dir().join("corvid-verify-test.bin");
        std::fs::write(&file, b"corvid").unwrap();
        let sha = "6d8b4bd7cd4a9df4a0f8b2b6ad0b4a7d0e5e3ab8fd5de86a7ec5fbe2ab3bd2bc".to_string();
        let mut release = crate::install::Release { version: "1".into(), file: String::new(), url: String::new(), notes: String::new(),
            size: Some(6), sha256: None };
        assert!(super::verify(&file, &release).is_ok());
        release.size = Some(7);
        assert!(super::verify(&file, &release).is_err());
        release.size = Some(6);
        release.sha256 = Some(sha);
        assert!(super::verify(&file, &release).is_err());
        let real = crate::net::hex(aws_lc_rs::digest::digest(&aws_lc_rs::digest::SHA256, b"corvid").as_ref());
        release.sha256 = Some(real);
        assert!(super::verify(&file, &release).is_ok());
        let _ = std::fs::remove_file(&file);
    }
}
