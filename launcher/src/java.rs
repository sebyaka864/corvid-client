use std::fs;
use std::path::{Path, PathBuf};
use std::process::Command;

use anyhow::{Context, Result, bail};

use crate::install::Home;
use crate::net::{self, Job, Progress};

pub const MAJOR: u32 = 25;

#[cfg(windows)]
const JAVA: &str = "java.exe";
#[cfg(not(windows))]
const JAVA: &str = "java";

#[cfg(windows)]
fn no_window(command: &mut Command) {
    use std::os::windows::process::CommandExt;
    command.creation_flags(0x0800_0000);
}
#[cfg(not(windows))]
fn no_window(_: &mut Command) {}

/// The major version `java -version` reports, if it runs.
fn major(java: &Path) -> Option<u32> {
    let mut command = Command::new(java);
    command.arg("-version");
    no_window(&mut command);
    let output = command.output().ok()?;
    let text = String::from_utf8_lossy(&output.stderr);
    let version = text.split('"').nth(1)?;
    version.split(['.', '-', '+']).next()?.parse().ok()
}

fn candidates(home: &Home) -> Vec<PathBuf> {
    let mut dirs = Vec::new();
    if let Ok(entries) = fs::read_dir(home.path("runtime")) {
        dirs.extend(entries.flatten().map(|e| e.path()));
    }
    if let Ok(java_home) = std::env::var("JAVA_HOME") {
        dirs.push(PathBuf::from(java_home));
    }
    let mut roots: Vec<PathBuf> = ["ProgramFiles", "ProgramW6432", "LOCALAPPDATA"].iter()
        .filter_map(|v| std::env::var(v).ok()).map(PathBuf::from).collect();
    roots.push(PathBuf::from("/usr/lib/jvm"));
    for root in roots {
        for vendor in ["Eclipse Adoptium", "Java", "Microsoft", "Zulu", "BellSoft", "Amazon Corretto", "Programs\\Eclipse Adoptium", ""] {
            if let Ok(entries) = fs::read_dir(root.join(vendor)) {
                dirs.extend(entries.flatten().map(|e| e.path()));
            }
        }
    }
    let mut found: Vec<PathBuf> = dirs.into_iter().map(|d| d.join("bin").join(JAVA)).filter(|j| j.is_file()).collect();
    found.push(PathBuf::from(JAVA));
    found
}

/// The Java the game will use and its major version, if one is installed.
pub fn found(home: &Home) -> Option<(PathBuf, u32)> {
    candidates(home).into_iter().find_map(|java| major(&java).filter(|m| *m >= MAJOR).map(|m| (java, m)))
}

/// A Java 25 or newer: the launcher's own download first, then installed ones, then `java` on the PATH.
pub fn find(home: &Home) -> Option<PathBuf> {
    candidates(home).into_iter().find(|java| major(java).is_some_and(|m| m >= MAJOR))
}

/// Eclipse Temurin's Java 25 runtime from adoptium.net, unpacked in the launcher's folder.
pub fn download(home: &Home, agent: &ureq::Agent, progress: Progress) -> Result<PathBuf> {
    let (os, archive) = match std::env::consts::OS {
        "windows" => ("windows", "zip"),
        other => bail!("no Java {MAJOR} found: install one (adoptium.net); automatic download is for Windows ({other})"),
    };
    let arch = match std::env::consts::ARCH { "aarch64" => "aarch64", _ => "x64" };
    let url = format!("https://api.adoptium.net/v3/binary/latest/{MAJOR}/ga/{os}/{arch}/jre/hotspot/normal/eclipse");
    progress(crate::i18n::tr("Downloading Java 25"), 0.0);
    let file = home.path(&format!("cache/java-{MAJOR}.{archive}"));
    let _ = fs::remove_file(&file);
    net::download(agent, &Job::new(url, file.clone(), None))?;
    let runtime = home.path("runtime");
    let _ = fs::remove_dir_all(&runtime);
    progress(crate::i18n::tr("Unpacking Java 25"), 0.5);
    net::unzip(&file, &runtime, |name| Some(PathBuf::from(name)))?;
    let _ = fs::remove_file(&file);
    find(home).filter(|j| j.starts_with(&runtime)).context("the downloaded Java does not start")
}

/// javaw beside java on Windows, so the game opens no console window.
pub fn windowless(java: &Path) -> PathBuf {
    let javaw = java.with_file_name("javaw.exe");
    if cfg!(windows) && javaw.is_file() { javaw } else { java.to_path_buf() }
}
