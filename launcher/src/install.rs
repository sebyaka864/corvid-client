use std::collections::HashMap;
use std::fs;
use std::path::{Path, PathBuf};

use anyhow::{Context, Result, anyhow, bail};
use serde_json::Value;

use crate::net::{self, Job, Progress};

/// modern189, the base: Forge 1.8.9 on Java 25, released as an instance zip.
pub const BASE_REPO: &str = "sebyaka864/modern189";
/// The client: its mod and this launcher.
pub const CLIENT_REPO: &str = "sebyaka864/corvid-client";
const CLIENT_MOD: &str = "corvid";
const MANIFEST: &str = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";
const RESOURCES: &str = "https://resources.download.minecraft.net/";
/// Where a library listed by name only is looked for, as Prism Launcher does.
const MAVENS: [&str; 3] = ["https://libraries.minecraft.net/", "https://maven.minecraftforge.net/", "https://repo1.maven.org/maven2/"];
const MINECRAFT: &str = "1.8.9";
/// The components of a modern189 instance, in classpath order.
const PATCHES: [&str; 3] = ["org.lwjgl", "net.minecraftforge", "dev.modern189"];

/// The launcher's folder: settings, the instance, shared libraries and assets, the game folder.
#[derive(Clone)]
pub struct Home(pub PathBuf);

impl Home {
    pub fn locate() -> Home {
        if let Ok(dir) = std::env::var("CORVID_HOME") {
            return Home(PathBuf::from(dir));
        }
        let base = std::env::var("APPDATA")
            .map(PathBuf::from)
            .or_else(|_| std::env::var("HOME").map(|h| PathBuf::from(h).join(".local/share")))
            .unwrap_or_else(|_| PathBuf::from("."));
        Home(base.join("corvid"))
    }
    pub fn path(&self, relative: &str) -> PathBuf {
        self.0.join(relative)
    }
    pub fn game(&self) -> PathBuf {
        self.path("minecraft")
    }
    pub fn installed_version(&self) -> Option<String> {
        fs::read_to_string(self.path("instance/version.txt")).ok().map(|s| s.trim().to_string())
    }
}

/// A release and the one asset of it that the launcher wants.
#[derive(Clone)]
pub struct Release {
    pub version: String,
    pub file: String,
    pub url: String,
    pub notes: String,
    /// The asset's size and SHA-256 as GitHub gives them, to check the download against.
    pub size: Option<u64>,
    pub sha256: Option<String>,
}

/// The newest release of `repo` (prereleases included: every release so far is an alpha) with an asset `wanted`.
pub fn latest(agent: &ureq::Agent, repo: &str, wanted: impl Fn(&str) -> bool) -> Result<Release> {
    let releases = net::get_json(agent, &format!("https://api.github.com/repos/{repo}/releases?per_page=10"))?;
    for release in releases.as_array().into_iter().flatten() {
        if release["draft"].as_bool() == Some(true) {
            continue;
        }
        let asset = release["assets"].as_array().into_iter().flatten()
            .find(|a| a["name"].as_str().is_some_and(&wanted));
        if let (Some(tag), Some(asset)) = (release["tag_name"].as_str(), asset) {
            return Ok(Release {
                version: tag.trim_start_matches('v').to_string(),
                file: asset["name"].as_str().unwrap_or_default().to_string(),
                url: asset["browser_download_url"].as_str().unwrap_or_default().to_string(),
                notes: release["body"].as_str().unwrap_or_default().to_string(),
                size: asset["size"].as_u64(),
                sha256: asset["digest"].as_str().and_then(|d| d.strip_prefix("sha256:")).map(str::to_ascii_lowercase),
            });
        }
    }
    bail!("no release of {repo} to download")
}

/// The newest modern189 instance zip.
pub fn latest_base(agent: &ureq::Agent) -> Result<Release> {
    latest(agent, BASE_REPO, |n| n.ends_with("-prism.zip"))
}

/// The newest client mod.
pub fn latest_client(agent: &ureq::Agent) -> Result<Release> {
    latest(agent, CLIENT_REPO, |n| n.starts_with(&format!("{CLIENT_MOD}-")) && n.ends_with(".jar"))
}

/// Puts a release's instance zip in place: its component files and jars, and its mods (an older copy of a mod goes).
pub fn install_zip(home: &Home, zip: &Path, version: &str) -> Result<()> {
    let instance = home.path("instance");
    let _ = fs::remove_dir_all(instance.join("libraries"));
    let _ = fs::remove_dir_all(instance.join("patches"));
    let mods = home.game().join("mods");
    fs::create_dir_all(&mods)?;
    let new_mods = std::cell::RefCell::new(Vec::new());
    net::unzip(zip, &instance, |name| {
        let name = name.strip_prefix("modern189/")?;
        if name.starts_with("patches/") || name.starts_with("libraries/") {
            return Some(PathBuf::from(name));
        }
        None
    })?;
    net::unzip(zip, &mods, |name| {
        let file = name.strip_prefix("modern189/minecraft/mods/")?;
        new_mods.borrow_mut().push(file.to_string());
        Some(PathBuf::from(file))
    })?;
    for file in new_mods.borrow().iter() {
        let stem = file.split('-').next().unwrap_or(file);
        for old in fs::read_dir(&mods)?.flatten() {
            let name = old.file_name().to_string_lossy().to_string();
            if name != *file && name.starts_with(&format!("{stem}-")) && name.ends_with(".jar") {
                fs::remove_file(old.path())?;
            }
        }
    }
    fs::write(instance.join("version.txt"), version)?;
    Ok(())
}

/// Removes every copy of a mod (files named `<stem>-<version>.jar`) from the mods folder but `keep`.
fn remove_mod(mods: &Path, stem: &str, keep: Option<&str>) -> Result<()> {
    if let Ok(entries) = fs::read_dir(mods) {
        for entry in entries.flatten() {
            let name = entry.file_name().to_string_lossy().to_string();
            if name.starts_with(&format!("{stem}-")) && name.ends_with(".jar") && Some(name.as_str()) != keep {
                fs::remove_file(entry.path())?;
            }
        }
    }
    Ok(())
}

/// Puts the client mod in the mods folder, in place of any other version of it.
pub fn install_client(home: &Home, jar: &Path) -> Result<()> {
    let mods = home.game().join("mods");
    fs::create_dir_all(&mods)?;
    let name = jar.file_name().and_then(|n| n.to_str()).context("client mod file name")?;
    fs::copy(jar, mods.join(name))?;
    remove_mod(&mods, CLIENT_MOD, Some(name))
}

/// The client version in the mods folder.
pub fn client_installed(home: &Home) -> Option<String> {
    fs::read_dir(home.game().join("mods")).ok()?.flatten()
        .map(|e| e.file_name().to_string_lossy().to_string())
        .find_map(|n| Some(n.strip_prefix(&format!("{CLIENT_MOD}-"))?.strip_suffix(".jar")?.to_string()))
}

/// Everything a start needs, once the files are in place.
pub struct Plan {
    pub classpath: Vec<PathBuf>,
    pub agents: Vec<PathBuf>,
    pub jvm_args: Vec<String>,
    pub main_class: String,
    pub tweakers: Vec<String>,
    pub natives: PathBuf,
    pub assets: PathBuf,
    pub asset_index: String,
}

struct Library {
    key: String,
    version: String,
    file: PathBuf,
    job: Option<Job>,
}

/// The rule name of this system, as launchers write it.
fn os_name() -> &'static str {
    match (std::env::consts::OS, std::env::consts::ARCH) {
        ("windows", "aarch64") => "windows-arm64",
        ("windows", "x86") => "windows-x86",
        ("windows", _) => "windows",
        ("macos", "aarch64") => "osx-arm64",
        ("macos", _) => "osx",
        _ => "linux",
    }
}

fn allowed(rules: &Value) -> bool {
    let Some(rules) = rules.as_array() else { return true };
    let mut allow = false;
    for rule in rules {
        let applies = match rule["os"]["name"].as_str() {
            None => true,
            Some(name) => name == os_name(),
        };
        if applies {
            allow = rule["action"].as_str() == Some("allow");
        }
    }
    allow
}

/// group:artifact:version[:classifier] to its path in a Maven repository.
fn maven_path(name: &str) -> Result<(String, String, String)> {
    let parts: Vec<&str> = name.split(':').collect();
    if parts.len() < 3 {
        bail!("library name {name}");
    }
    let classifier = parts.get(3).map(|c| format!("-{c}")).unwrap_or_default();
    let file = format!("{}-{}{}.jar", parts[1], parts[2], classifier);
    let path = format!("{}/{}/{}/{}", parts[0].replace('.', "/"), parts[1], parts[2], file);
    let key = format!("{}:{}{}", parts[0], parts[1], classifier);
    Ok((path, file, key))
}

fn library(home: &Home, lib: &Value) -> Result<Option<Library>> {
    let name = lib["name"].as_str().ok_or_else(|| anyhow!("library without a name"))?;
    if !allowed(&lib["rules"]) || lib.get("natives").is_some() || name.starts_with("org.lwjgl.lwjgl:") {
        return Ok(None);
    }
    let (path, file, key) = maven_path(name)?;
    let version = name.split(':').nth(2).unwrap_or_default().to_string();
    if lib["MMC-hint"].as_str() == Some("local") {
        let file = home.path("instance/libraries").join(file);
        if !file.is_file() {
            bail!("{} missing from the instance", file.display());
        }
        return Ok(Some(Library { key, version, file, job: None }));
    }
    let dest = home.path("libraries").join(&path);
    let artifact = &lib["downloads"]["artifact"];
    let job = match artifact["url"].as_str() {
        Some(url) => Job::new(url, dest.clone(), artifact["sha1"].as_str().map(String::from)),
        None => Job { urls: MAVENS.iter().map(|m| format!("{m}{path}")).collect(), dest: dest.clone(), sha1: None, size: None },
    };
    Ok(Some(Library { key, version, file: dest, job: Some(job) }))
}

/// Numeric parts first, so 2.11.12 is newer than 2.11.1 and 33.4.0-jre than 17.0.
pub fn newer(a: &str, b: &str) -> bool {
    let parts = |v: &str| v.split(|c: char| !c.is_ascii_digit()).filter(|p| !p.is_empty())
        .map(|p| p.parse::<u64>().unwrap_or(0)).collect::<Vec<_>>();
    parts(a) > parts(b)
}

fn read_json(path: &Path) -> Result<Value> {
    let text = fs::read_to_string(path).with_context(|| path.display().to_string())?;
    Ok(serde_json::from_str(&text).with_context(|| path.display().to_string())?)
}

fn minecraft_json(home: &Home, agent: &ureq::Agent) -> Result<Value> {
    let path = home.path(&format!("versions/{MINECRAFT}/{MINECRAFT}.json"));
    if !path.is_file() {
        let manifest = net::get_json(agent, MANIFEST)?;
        let entry = manifest["versions"].as_array().into_iter().flatten()
            .find(|v| v["id"].as_str() == Some(MINECRAFT))
            .ok_or_else(|| anyhow!("Minecraft {MINECRAFT} not in Mojang's version list"))?;
        net::download(agent, &Job::new(entry["url"].as_str().unwrap_or_default(), path.clone(),
            entry["sha1"].as_str().map(String::from)))?;
    }
    read_json(&path)
}

/// Fetches what is missing (Minecraft, libraries, natives, assets) and returns how to start the game.
pub fn prepare(home: &Home, agent: &ureq::Agent, progress: Progress) -> Result<Plan> {
    progress(crate::i18n::tr("Reading the instance"), 0.0);
    let mut patches = Vec::new();
    for uid in PATCHES {
        patches.push(read_json(&home.path(&format!("instance/patches/{uid}.json")))
            .context("modern189 is not installed yet")?);
    }
    let minecraft = minecraft_json(home, agent)?;

    let mut libraries: Vec<Library> = Vec::new();
    let mut index: HashMap<String, usize> = HashMap::new();
    let all = patches.iter().chain(std::iter::once(&minecraft))
        .flat_map(|p| p["libraries"].as_array().cloned().unwrap_or_default());
    for lib in all {
        let Some(lib) = library(home, &lib)? else { continue };
        match index.get(&lib.key) {
            Some(&i) => {
                if newer(&lib.version, &libraries[i].version) {
                    libraries[i] = lib;
                }
            }
            None => {
                index.insert(lib.key.clone(), libraries.len());
                libraries.push(lib);
            }
        }
    }

    let client = home.path(&format!("versions/{MINECRAFT}/{MINECRAFT}.jar"));
    let download = &minecraft["downloads"]["client"];
    let mut jobs = vec![Job::new(download["url"].as_str().unwrap_or_default(), client.clone(),
        download["sha1"].as_str().map(String::from))];
    jobs.extend(libraries.iter_mut().filter_map(|l| l.job.take()));

    let native_os = match std::env::consts::OS { "windows" => "windows", "macos" => "osx", _ => "linux" };
    let mut natives = Vec::new();
    for lib in minecraft["libraries"].as_array().into_iter().flatten() {
        let name = lib["name"].as_str().unwrap_or_default();
        if name.starts_with("org.lwjgl.lwjgl:") || !allowed(&lib["rules"]) {
            continue;
        }
        let Some(classifier) = lib["natives"][native_os].as_str() else { continue };
        let classifier = classifier.replace("${arch}", "64");
        let artifact = &lib["downloads"]["classifiers"][classifier.as_str()];
        let Some(url) = artifact["url"].as_str() else { continue };
        let (path, _, _) = maven_path(&format!("{name}:{classifier}"))?;
        let dest = home.path("libraries").join(path);
        natives.push(dest.clone());
        jobs.push(Job::new(url, dest, artifact["sha1"].as_str().map(String::from)));
    }
    net::download_all(agent, &jobs, crate::i18n::tr("Downloading Minecraft and libraries"), progress)?;

    let natives_dir = home.path("natives");
    let _ = fs::remove_dir_all(&natives_dir);
    fs::create_dir_all(&natives_dir)?;
    for jar in &natives {
        net::unzip(jar, &natives_dir, |name| {
            (!name.starts_with("META-INF/") && !name.contains('/')).then(|| PathBuf::from(name))
        })?;
    }

    let asset_index = minecraft["assetIndex"]["id"].as_str().unwrap_or("1.8").to_string();
    let assets = home.path("assets");
    let index_file = assets.join(format!("indexes/{asset_index}.json"));
    net::download(agent, &Job::new(minecraft["assetIndex"]["url"].as_str().unwrap_or_default(), index_file.clone(),
        minecraft["assetIndex"]["sha1"].as_str().map(String::from)))?;
    let objects = read_json(&index_file)?;
    let asset_jobs: Vec<Job> = objects["objects"].as_object().into_iter().flatten().filter_map(|(_, o)| {
        let hash = o["hash"].as_str()?;
        let path = format!("{}/{hash}", &hash[..2]);
        Some(Job { urls: vec![format!("{RESOURCES}{path}")], dest: assets.join("objects").join(&path),
            sha1: Some(hash.to_string()), size: o["size"].as_u64() })
    }).collect();
    net::download_all(agent, &asset_jobs, crate::i18n::tr("Downloading sounds and languages"), progress)?;

    let modern189 = &patches[2];
    let locals = |key: &str| -> Vec<PathBuf> {
        modern189[key].as_array().into_iter().flatten()
            .filter_map(|l| library(home, l).ok().flatten()).map(|l| l.file).collect()
    };
    let mut classpath: Vec<PathBuf> = libraries.into_iter().map(|l| l.file).collect();
    classpath.push(client);
    let strings = |v: &Value| -> Vec<String> {
        v.as_array().into_iter().flatten().filter_map(|s| s.as_str().map(String::from)).collect()
    };
    Ok(Plan {
        classpath,
        agents: locals("+agents"),
        jvm_args: strings(&modern189["+jvmArgs"]),
        main_class: modern189["mainClass"].as_str().unwrap_or("dev.modern189.boot.Boot").to_string(),
        tweakers: strings(&patches[1]["+tweakers"]),
        natives: natives_dir,
        assets,
        asset_index,
    })
}
