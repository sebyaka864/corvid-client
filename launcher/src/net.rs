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
        // A server that stops sending mid-file must not hang the launcher.
        .timeout_per_read(Some(Duration::from_secs(30)))
        .build();
    ureq::Agent::new_with_config(config)
}

pub fn get_json(agent: &ureq::Agent, url: &str) -> Result<Value> {
    if url.starts_with("https://api.github.com/") {
        return github_json(agent, url);
    }
    let mut response = agent.get(url).header("Accept", "application/json").call().with_context(|| url.to_string())?;
    if response.status().as_u16() != 200 {
        bail!("{url}: HTTP {}", response.status().as_u16());
    }
    Ok(response.body_mut().read_json::<Value>()?)
}

/// GitHub answers 60 API calls an hour for each address, and every start and every Play asks it, so the launcher ran out
/// and left updates for the next hour. The last answer is kept: for a minute it is used without asking (GitHub's own
/// answers are cached that long, so nothing newer is missed), then asked again with its ETag. Out of calls, it stands in.
fn github_json(agent: &ureq::Agent, url: &str) -> Result<Value> {
    let dir = std::env::temp_dir().join("corvid-launcher-github");
    let key = hex(&Sha1::digest(url.as_bytes()));
    let (body_path, tag_path) = (dir.join(format!("{key}.json")), dir.join(format!("{key}.etag")));
    let kept = fs::read(&body_path).ok().and_then(|b| serde_json::from_slice::<Value>(&b).ok());
    let fresh = fs::metadata(&body_path).and_then(|m| m.modified()).ok()
        .and_then(|t| t.elapsed().ok()).is_some_and(|age| age < Duration::from_secs(60));
    if let (true, Some(kept)) = (fresh, &kept) {
        return Ok(kept.clone());
    }
    let mut request = agent.get(url).header("Accept", "application/json");
    if let (Some(tag), true) = (fs::read_to_string(&tag_path).ok(), kept.is_some()) {
        request = request.header("If-None-Match", tag.trim());
    }
    let mut response = request.call().with_context(|| url.to_string())?;
    match (response.status().as_u16(), kept) {
        (200, _) => {
            let etag = response.headers().get("etag").and_then(|v| v.to_str().ok()).map(str::to_string);
            let text = response.body_mut().read_to_string()?;
            let value = serde_json::from_str::<Value>(&text)?;
            if let Some(etag) = etag {
                let _ = fs::create_dir_all(&dir);
                let _ = fs::write(&body_path, &text);
                let _ = fs::write(&tag_path, etag);
            }
            Ok(value)
        }
        (304, Some(kept)) => {
            let _ = fs::write(&body_path, serde_json::to_vec(&kept)?);
            Ok(kept)
        }
        (403 | 429, Some(kept)) => Ok(kept),
        (status, _) => bail!("{url}: HTTP {status}"),
    }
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
        // A dropped connection among a thousand files must not stop Play: each address gets three tries.
        for wait in [0, 1, 3] {
            std::thread::sleep(Duration::from_secs(wait));
            match agent.get(url).call() {
                Ok(response) if response.status().as_u16() == 200 => match save(response, job) {
                    Ok(()) => return Ok(()),
                    Err(e) => last = e.context(url.clone()),
                },
                Ok(response) => {
                    let status = response.status().as_u16();
                    last = anyhow!("{url}: HTTP {status}");
                    if status < 500 && status != 429 {
                        break;
                    }
                }
                Err(e) => last = anyhow!("{url}: {e}"),
            }
        }
    }
    Err(last)
}

/// Writes an answer to the job's file, once it is whole and its checksum is right.
fn save(response: ureq::http::Response<ureq::Body>, job: &Job) -> Result<()> {
    let part = job.dest.with_extension("part");
    let mut out = File::create(&part)?;
    let mut reader = response.into_body().into_reader();
    let mut hasher = Sha1::new();
    let mut buffer = vec![0u8; 1 << 16];
    loop {
        let n = reader.read(&mut buffer)?;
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
            bail!("checksum {got}, expected {sha1}");
        }
    }
    fs::rename(&part, &job.dest)?;
    Ok(())
}

/// Eight downloads at a time; stops at the first that fails all its tries.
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

#[cfg(test)]
mod tests {
    use std::io::{Read, Write};

    /// A server on this computer gives one answer to each connection; returns its address.
    fn server(answers: Vec<&'static str>) -> (String, std::thread::JoinHandle<()>) {
        let listener = std::net::TcpListener::bind("127.0.0.1:0").unwrap();
        let url = format!("http://{}/a.jar", listener.local_addr().unwrap());
        (url, std::thread::spawn(move || {
            for answer in answers {
                let (mut stream, _) = listener.accept().unwrap();
                let _ = stream.read(&mut [0u8; 4096]);
                stream.write_all(answer.as_bytes()).unwrap();
            }
        }))
    }

    #[test]
    fn a_cut_download_is_tried_again() {
        let dest = std::env::temp_dir().join(format!("corvid-net-test-{}.jar", std::process::id()));
        let _ = std::fs::remove_file(&dest);
        let sha1 = Some(super::hex(&<sha1::Sha1 as sha1::Digest>::digest(b"hello")));
        let (url, done) = server(vec!["HTTP/1.1 200 OK\r\nContent-Length: 5\r\nConnection: close\r\n\r\nhe",
                                      "HTTP/1.1 200 OK\r\nContent-Length: 5\r\nConnection: close\r\n\r\nhello"]);
        super::download(&super::agent(), &super::Job::new(url, dest.clone(), sha1.clone())).unwrap();
        done.join().unwrap();
        assert_eq!(std::fs::read(&dest).unwrap(), b"hello");
        std::fs::remove_file(&dest).unwrap();
        // Not there is an answer, not a dropped connection: asked once, and the next address is used.
        let (missing, first) = server(vec!["HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"]);
        let (url, second) = server(vec!["HTTP/1.1 200 OK\r\nContent-Length: 5\r\nConnection: close\r\n\r\nhello"]);
        super::download(&super::agent(), &super::Job { urls: vec![missing, url], dest: dest.clone(), sha1, size: None }).unwrap();
        first.join().unwrap();
        second.join().unwrap();
        std::fs::remove_file(&dest).unwrap();
    }

    /// Needs the network: a second ask within the minute is answered from the kept copy, without a call.
    #[test]
    #[ignore]
    fn github_answer_kept() {
        let agent = super::agent();
        let url = "https://api.github.com/repos/sebyaka864/corvid-client/releases?per_page=10";
        let first = super::github_json(&agent, url).unwrap();
        let remaining = |agent: &ureq::Agent| agent.get("https://api.github.com/rate_limit").call().unwrap()
            .body_mut().read_json::<serde_json::Value>().unwrap()["resources"]["core"]["remaining"].as_i64().unwrap();
        let before = remaining(&agent);
        let second = super::github_json(&agent, url).unwrap();
        assert_eq!(first, second);
        assert_eq!(remaining(&agent), before);
    }
}

/// Corvid games open now: the different ids they posted to ntfy.sh in the last eleven minutes (each posts every ten).
pub fn online_players(agent: &ureq::Agent) -> anyhow::Result<usize> {
    let mut response = agent.get("https://ntfy.sh/corvid-client-online-v1/json?poll=1&since=11m").call()?;
    Ok(count_online(&response.body_mut().read_to_string()?))
}

fn count_online(lines: &str) -> usize {
    lines.lines().filter_map(|l| serde_json::from_str::<serde_json::Value>(l).ok())
        .filter(|e| e["event"] == "message")
        .filter_map(|e| e["message"].as_str().map(str::to_owned))
        .collect::<std::collections::HashSet<_>>().len()
}

#[cfg(test)]
mod online_tests {
    #[test]
    fn counts_each_game_once() {
        let lines = "{\"event\":\"open\"}\n{\"event\":\"message\",\"message\":\"a\"}\n{\"event\":\"message\",\"message\":\"b\"}\n{\"event\":\"message\",\"message\":\"a\"}\nnot json";
        assert_eq!(super::count_online(lines), 2);
    }
}
