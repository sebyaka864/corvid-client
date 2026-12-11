use std::fs::{self, File};
use std::io::{self, Read, Write};
use std::path::{Path, PathBuf};
use std::sync::Mutex;
use std::sync::atomic::{AtomicUsize, Ordering};
use std::time::Duration;

use anyhow::{Context, Result, anyhow, bail};
use serde_json::Value;
use sha1::{Digest, Sha1};

pub type Progress<'a> = &'a (dyn Fn(&str, f32) + Sync);

pub fn agent() -> ureq::Agent {
    let config = ureq::Agent::config_builder()
        .http_status_as_error(false)
        .user_agent(concat!("corvid-launcher/", env!("CARGO_PKG_VERSION")))
        .timeout_connect(Some(Duration::from_secs(20)))
        .build();
    ureq::Agent::new_with_config(config)
}

pub fn get_json(agent: &ureq::Agent, url: &str) -> Result<Value> {
    let mut response = agent.get(url).header("Accept", "application/json").call().with_context(|| url.to_string())?;
    if response.status().as_u16() != 200 {
        bail!("{url}: HTTP {}", response.status().as_u16());
    }
    Ok(response.body_mut().read_json::<Value>()?)
}

pub fn sha1_of(path: &Path) -> Result<String> {
    let mut file = File::open(path)?;
    let mut hasher = Sha1::new();
    let mut buffer = vec![0u8; 1 << 16];
    loop {
        let n = file.read(&mut buffer)?;
        if n == 0 {
            break;
        }
        hasher.update(&buffer[..n]);
    }
    Ok(hex(&hasher.finalize()))
}

pub fn hex(bytes: &[u8]) -> String {
    bytes.iter().map(|b| format!("{b:02x}")).collect()
}

/// A file to fetch: the first URL that answers 200 wins. With a checksum, a file already there is checked against it;
/// with only a size, the size is enough (asset files are named after their checksum).
pub struct Job {
    pub urls: Vec<String>,
    pub dest: PathBuf,
    pub sha1: Option<String>,
    pub size: Option<u64>,
}

impl Job {
    pub fn new(url: impl Into<String>, dest: PathBuf, sha1: Option<String>) -> Job {
        Job { urls: vec![url.into()], dest, sha1, size: None }
    }

    fn present(&self) -> bool {
        let Ok(meta) = fs::metadata(&self.dest) else { return false };
        match (&self.sha1, self.size) {
            (_, Some(size)) if meta.len() != size => false,
            (Some(sha1), None) => sha1_of(&self.dest).map(|s| s.eq_ignore_ascii_case(sha1)).unwrap_or(false),
            _ => true,
        }
    }
}

pub fn download(agent: &ureq::Agent, job: &Job) -> Result<()> {
    if job.present() {
        return Ok(());
    }
    if let Some(parent) = job.dest.parent() {
        fs::create_dir_all(parent)?;
    }
    let mut last = anyhow!("no URL for {}", job.dest.display());
    for url in &job.urls {
        let response = match agent.get(url).call() {
            Ok(r) => r,
            Err(e) => {
                last = anyhow!("{url}: {e}");
                continue;
            }
        };
        if response.status().as_u16() != 200 {
            last = anyhow!("{url}: HTTP {}", response.status().as_u16());
            continue;
        }
        let part = job.dest.with_extension("part");
        let mut out = File::create(&part)?;
        let mut reader = response.into_body().into_reader();
        let mut hasher = Sha1::new();
        let mut buffer = vec![0u8; 1 << 16];
        loop {
            let n = reader.read(&mut buffer).with_context(|| url.clone())?;
            if n == 0 {
                break;
            }
            hasher.update(&buffer[..n]);
            out.write_all(&buffer[..n])?;
        }
        drop(out);
        let got = hex(&hasher.finalize());
        if let Some(sha1) = &job.sha1 {
            if !got.eq_ignore_ascii_case(sha1) {
                let _ = fs::remove_file(&part);
                bail!("{url}: checksum {got}, expected {sha1}");
            }
        }
        fs::rename(&part, &job.dest)?;
        return Ok(());
    }
    Err(last)
}

/// Eight downloads at a time; stops at the first failure.
pub fn download_all(agent: &ureq::Agent, jobs: &[Job], label: &str, progress: Progress) -> Result<()> {
    let mut seen = std::collections::HashSet::new();
    let jobs: Vec<&Job> = jobs.iter().filter(|j| seen.insert(j.dest.clone())).collect();
    let next = AtomicUsize::new(0);
    let done = AtomicUsize::new(0);
    let failure: Mutex<Option<anyhow::Error>> = Mutex::new(None);
    std::thread::scope(|scope| {
        for _ in 0..8 {
            scope.spawn(|| {
                loop {
                    let i = next.fetch_add(1, Ordering::SeqCst);
                    if i >= jobs.len() || failure.lock().unwrap().is_some() {
                        break;
                    }
                    if let Err(e) = download(agent, jobs[i]).with_context(|| jobs[i].dest.display().to_string()) {
                        failure.lock().unwrap().get_or_insert(e);
                        break;
                    }
                    let n = done.fetch_add(1, Ordering::SeqCst) + 1;
                    progress(label, n as f32 / jobs.len() as f32);
                }
            });
        }
    });
    match failure.into_inner().unwrap() {
        Some(e) => Err(e),
        None => Ok(()),
    }
}

/// Unpacks a zip below `dest`, skipping entries `keep` refuses; entry names that would leave `dest` are refused.
pub fn unzip(archive: &Path, dest: &Path, keep: impl Fn(&str) -> Option<PathBuf>) -> Result<()> {
    let mut zip = zip::ZipArchive::new(File::open(archive)?).with_context(|| archive.display().to_string())?;
    for i in 0..zip.len() {
        let mut entry = zip.by_index(i)?;
        if entry.is_dir() || entry.enclosed_name().is_none() {
            continue;
        }
        let Some(relative) = keep(entry.name()) else { continue };
        if relative.components().any(|c| !matches!(c, std::path::Component::Normal(_))) {
            continue;
        }
        let target = dest.join(relative);
        if let Some(parent) = target.parent() {
            fs::create_dir_all(parent)?;
        }
        io::copy(&mut entry, &mut File::create(&target)?)?;
    }
    Ok(())
}
