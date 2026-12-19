//! The launcher keeps itself up to date from the site, where its installer is (the installer is the launcher itself,
//! acting as one when run from outside the install folder): it downloads it next to itself, swaps the two (Windows lets
//! a running program be renamed, not overwritten) and starts the new one. GitHub releases carry only the client mod.

use std::fs;
use std::sync::atomic::{AtomicBool, AtomicU64, Ordering};
use std::sync::OnceLock;

use anyhow::{Context, Result};

use crate::install::{self, Release};
use crate::net::{self, Job};

pub const VERSION: &str = env!("CARGO_PKG_VERSION");
const NEW: &str = "corvid-launcher.new.exe";
const OLD: &str = "corvid-launcher.old.exe";
/// One update at a time: two writing the same download made a broken launcher of the right size.
static UPDATING: AtomicBool = AtomicBool::new(false);
/// The new launcher once it is in place; the running one is then the file aside and must not be moved again.
static STAGED: OnceLock<std::path::PathBuf> = OnceLock::new();
static DONE: AtomicU64 = AtomicU64::new(0);
static TOTAL: AtomicU64 = AtomicU64::new(0);
/// A slow connection per download: the file comes in this many pieces at once.
const PIECES: u64 = 8;
/// The site's download folder: the installer, and launcher.json saying its version, size and SHA-256.
pub const SITE: &str = "https://sebyaka864.github.io/corvid-client/download/";
pub const SETUP: &str = "CorvidSetup.exe";

/// The newest launcher, if it is newer than this one.
pub fn check(agent: &ureq::Agent) -> Result<Option<Release>> {
    let release = on_site(agent)?;
    Ok(install::newer(&release.version, VERSION).then_some(release))
}

/// The launcher the site offers.
fn on_site(agent: &ureq::Agent) -> Result<Release> {
    let info = net::get_json(agent, &format!("{SITE}launcher.json"))?;
    Ok(Release {
        version: info["version"].as_str().context("launcher.json has no version")?.to_string(),
        file: SETUP.to_string(),
        url: format!("{SITE}{SETUP}"),
        notes: info["notes"].as_str().unwrap_or_default().to_string(),
        size: info["size"].as_u64(),
        sha256: info["sha256"].as_str().map(str::to_ascii_lowercase),
    })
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

/// How much of the update is downloaded, 0 to 1.
pub fn progress() -> f32 {
    let total = TOTAL.load(Ordering::Relaxed);
    if total == 0 { 0.0 } else { DONE.load(Ordering::Relaxed) as f32 / total as f32 }
}

/// The release's file in pieces downloaded side by side; one plain download when the size is unknown or a piece fails.
fn fetch(agent: &ureq::Agent, release: &Release, dest: &std::path::Path) -> Result<()> {
    DONE.store(0, Ordering::Relaxed);
    let Some(size) = release.size.filter(|s| *s > PIECES) else {
        return net::download(agent, &Job::new(release.url.clone(), dest.to_path_buf(), None));
    };
    TOTAL.store(size, Ordering::Relaxed);
    let step = size.div_ceil(PIECES);
    let pieces: Vec<Result<Vec<u8>>> = std::thread::scope(|scope| {
        let handles: Vec<_> = (0..PIECES).map(|i| {
            let (from, to) = (i * step, ((i + 1) * step).min(size) - 1);
            scope.spawn(move || -> Result<Vec<u8>> {
                let response = agent.get(&release.url).header("Range", format!("bytes={from}-{to}")).call()?;
                anyhow::ensure!(response.status().as_u16() == 206, "HTTP {} for a piece", response.status().as_u16());
                let mut reader = response.into_body().into_reader();
                let mut piece = Vec::with_capacity((to - from + 1) as usize);
                let mut buffer = [0u8; 1 << 15];
                loop {
                    let n = std::io::Read::read(&mut reader, &mut buffer)?;
                    if n == 0 {
                        break;
                    }
                    piece.extend_from_slice(&buffer[..n]);
                    DONE.fetch_add(n as u64, Ordering::Relaxed);
                }
                anyhow::ensure!(piece.len() as u64 == to - from + 1, "a piece is {} bytes short", to - from + 1 - piece.len() as u64);
                Ok(piece)
            })
        }).collect();
        handles.into_iter().map(|h| h.join().unwrap_or_else(|_| Err(anyhow::anyhow!("a piece failed")))).collect()
    });
    match pieces.into_iter().collect::<Result<Vec<_>>>() {
        Ok(pieces) => fs::write(dest, pieces.concat()).context("writing the new launcher"),
        Err(_) => {
            TOTAL.store(0, Ordering::Relaxed);
            net::download(agent, &Job::new(release.url.clone(), dest.to_path_buf(), None))
        }
    }
}

/// Only one launcher updates the file at a time, also across launchers open together; Windows frees the lock when the
/// holder ends, even by a crash.
fn lock(exe: &std::path::Path) -> Result<fs::File> {
    use std::os::windows::fs::OpenOptionsExt;
    fs::OpenOptions::new().write(true).create(true).truncate(false).share_mode(0)
        .open(exe.with_file_name("corvid-launcher.update.lock")).context("another Corvid launcher is updating")
}

/// The name for the running launcher moved aside: the usual one, or a free one when a launcher still open runs from it.
fn aside(exe: &std::path::Path) -> std::path::PathBuf {
    let old = exe.with_file_name(OLD);
    if fs::remove_file(&old).is_ok() || !old.exists() {
        return old;
    }
    (1..).map(|i| exe.with_file_name(format!("corvid-launcher.old{i}.exe")))
        .find(|p| fs::remove_file(p).is_ok() || !p.exists()).unwrap()
}

/// Starts the launcher put in place by an update; this one should close right after.
pub fn restart() -> Result<()> {
    let exe = STAGED.get().context("no new launcher in place")?;
    std::process::Command::new(exe).spawn().context("starting the new launcher")?;
    Ok(())
}

fn swap_in(agent: &ureq::Agent, release: &Release) -> Result<std::path::PathBuf> {
    let exe = std::env::current_exe().context("where the launcher is")?;
    let _lock = lock(&exe)?;
    let new = exe.with_file_name(NEW);
    let _ = fs::remove_file(&new);
    fetch(agent, release, &new)?;
    if let Err(e) = verify(&new, release) {
        let _ = fs::remove_file(&new);
        return Err(e);
    }
    let old = aside(&exe);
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
        for i in 1..10 {
            let _ = fs::remove_file(exe.with_file_name(format!("corvid-launcher.old{i}.exe")));
        }
    }
}

/// The download is the release's file: its size and, when GitHub gives one, its SHA-256.
pub fn verify(file: &std::path::Path, release: &Release) -> Result<()> {
    let bytes = fs::read(file).with_context(|| format!("reading {}", release.file))?;
    if let Some(size) = release.size {
        anyhow::ensure!(bytes.len() as u64 == size, "the download of {} is {} bytes, not {size}", release.file, bytes.len());
    }
    if let Some(want) = &release.sha256 {
        let got = crate::net::hex(aws_lc_rs::digest::digest(&aws_lc_rs::digest::SHA256, &bytes).as_ref());
        anyhow::ensure!(&got == want, "the download of {} has SHA-256 {got}, not {want}", release.file);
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

    #[test]
    #[ignore = "network"]
    fn pieces_make_the_release_file() {
        let agent = crate::net::agent();
        let release = super::on_site(&agent).unwrap();
        let dest = std::env::temp_dir().join("corvid-pieces-test.exe");
        let started = std::time::Instant::now();
        super::fetch(&agent, &release, &dest).unwrap();
        assert!(super::TOTAL.load(std::sync::atomic::Ordering::Relaxed) > 0, "fell back to one download");
        super::verify(&dest, &release).unwrap();
        eprintln!("{} bytes in {:?}", release.size.unwrap(), started.elapsed());
        let _ = std::fs::remove_file(dest);
    }
}
