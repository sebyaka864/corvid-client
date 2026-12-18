//! Mods, resource packs and shaders for 1.8.9: the ones in the game folder, files dropped on the window sorted into
//! the right folder, and search and install from Modrinth (open API) and CurseForge (needs an API key from
//! console.curseforge.com).

use std::fs;
use std::path::{Path, PathBuf};

use anyhow::{Context, Result, bail};
use serde_json::Value;

use crate::install::Home;
use crate::net;

#[derive(Clone, Copy, PartialEq)]
pub enum Kind {
    Mod,
    ResourcePack,
    Shader,
}

impl Kind {
    pub const ALL: [Kind; 3] = [Kind::Mod, Kind::ResourcePack, Kind::Shader];

    pub fn folder(self) -> &'static str {
        match self {
            Kind::Mod => "mods",
            Kind::ResourcePack => "resourcepacks",
            Kind::Shader => "shaderpacks",
        }
    }

    fn modrinth(self) -> &'static str {
        match self {
            Kind::Mod => "mod",
            Kind::ResourcePack => "resourcepack",
            Kind::Shader => "shader",
        }
    }

    fn curseforge_class(self) -> u32 {
        match self {
            Kind::Mod => 6,
            Kind::ResourcePack => 12,
            Kind::Shader => 6552,
        }
    }
}

#[derive(Clone, Copy, PartialEq)]
pub enum Source {
    CurseForge,
    Modrinth,
}

#[derive(Clone, Copy, PartialEq)]
pub enum Sort {
    Popularity,
    Downloads,
    Published,
    Updated,
}

impl Sort {
    pub const ALL: [Sort; 4] = [Sort::Popularity, Sort::Downloads, Sort::Published, Sort::Updated];

    pub fn key(self) -> &'static str {
        match self {
            Sort::Popularity => "sort_popularity",
            Sort::Downloads => "sort_downloads",
            Sort::Published => "sort_published",
            Sort::Updated => "sort_updated",
        }
    }
}

#[derive(Clone)]
pub struct Category {
    pub id: String,
    pub name: String,
}

#[derive(Clone)]
pub struct Hit {
    pub id: String,
    pub title: String,
    pub author: String,
    pub description: String,
    pub downloads: u64,
}

fn encode(text: &str) -> String {
    text.bytes().map(|b| match b {
        b'A'..=b'Z' | b'a'..=b'z' | b'0'..=b'9' | b'-' | b'_' | b'.' | b'~' => (b as char).to_string(),
        _ => format!("%{b:02X}"),
    }).collect()
}

fn curseforge_json(agent: &ureq::Agent, key: &str, url: &str) -> Result<Value> {
    if key.trim().is_empty() {
        bail!("{}", crate::i18n::tr("CurseForge needs an API key: Settings → Advanced"));
    }
    let mut response = agent.get(url).header("Accept", "application/json").header("x-api-key", key.trim()).call()?;
    if response.status().as_u16() != 200 {
        bail!("CurseForge: HTTP {}", response.status().as_u16());
    }
    Ok(response.body_mut().read_json::<Value>()?)
}

pub fn categories(agent: &ureq::Agent, source: Source, kind: Kind, key: &str) -> Result<Vec<Category>> {
    let mut list = Vec::new();
    match source {
        Source::Modrinth => {
            for c in net::get_json(agent, "https://api.modrinth.com/v2/tag/category")?.as_array().into_iter().flatten() {
                if c["project_type"] == kind.modrinth() && c["header"] == "categories" {
                    let id = c["name"].as_str().unwrap_or_default().to_string();
                    let mut name = id.replace('-', " ");
                    if let Some(first) = name.get_mut(0..1) {
                        first.make_ascii_uppercase();
                    }
                    list.push(Category { id, name });
                }
            }
        }
        Source::CurseForge => {
            let url = format!("https://api.curseforge.com/v1/categories?gameId=432&classId={}", kind.curseforge_class());
            for c in curseforge_json(agent, key, &url)?["data"].as_array().into_iter().flatten() {
                list.push(Category {
                    id: c["id"].as_i64().unwrap_or_default().to_string(),
                    name: c["name"].as_str().unwrap_or_default().to_string(),
                });
            }
        }
    }
    list.sort_by(|a, b| a.name.cmp(&b.name));
    Ok(list)
}

pub fn search(agent: &ureq::Agent, source: Source, kind: Kind, query: &str, sort: Sort, category: Option<&str>, key: &str)
              -> Result<Vec<Hit>> {
    let mut hits = Vec::new();
    match source {
        Source::Modrinth => {
            let mut facets = vec![format!("[\"versions:1.8.9\"]"), format!("[\"project_type:{}\"]", kind.modrinth())];
            if kind == Kind::Mod {
                facets.push("[\"categories:forge\"]".into());
            }
            if let Some(c) = category {
                facets.push(format!("[\"categories:{c}\"]"));
            }
            let index = match sort {
                Sort::Popularity => "follows",
                Sort::Downloads => "downloads",
                Sort::Published => "newest",
                Sort::Updated => "updated",
            };
            let url = format!("https://api.modrinth.com/v2/search?limit=30&index={index}&query={}&facets={}",
                              encode(query), encode(&format!("[{}]", facets.join(","))));
            for h in net::get_json(agent, &url)?["hits"].as_array().into_iter().flatten() {
                hits.push(Hit {
                    id: h["project_id"].as_str().unwrap_or_default().into(),
                    title: h["title"].as_str().unwrap_or_default().into(),
                    author: h["author"].as_str().unwrap_or_default().into(),
                    description: h["description"].as_str().unwrap_or_default().into(),
                    downloads: h["downloads"].as_u64().unwrap_or(0),
                });
            }
        }
        Source::CurseForge => {
            let field = match sort {
                Sort::Popularity => 2,
                Sort::Downloads => 6,
                Sort::Published => 11,
                Sort::Updated => 3,
            };
            let mut url = format!("https://api.curseforge.com/v1/mods/search?gameId=432&classId={}&gameVersion=1.8.9\
                                   &sortField={field}&sortOrder=desc&pageSize=30&searchFilter={}",
                                  kind.curseforge_class(), encode(query));
            if kind == Kind::Mod {
                url.push_str("&modLoaderType=1");
            }
            if let Some(c) = category {
                url.push_str(&format!("&categoryId={c}"));
            }
            for h in curseforge_json(agent, key, &url)?["data"].as_array().into_iter().flatten() {
                hits.push(Hit {
                    id: h["id"].as_i64().unwrap_or_default().to_string(),
                    title: h["name"].as_str().unwrap_or_default().into(),
                    author: h["authors"][0]["name"].as_str().unwrap_or_default().into(),
                    description: h["summary"].as_str().unwrap_or_default().into(),
                    downloads: h["downloadCount"].as_f64().unwrap_or(0.0) as u64,
                });
            }
        }
    }
    Ok(hits)
}

/// Downloads the newest 1.8.9 file of a project into its folder; returns the file name.
pub fn install(home: &Home, agent: &ureq::Agent, source: Source, kind: Kind, id: &str, key: &str) -> Result<String> {
    let (url, name) = match source {
        Source::Modrinth => {
            let mut url = format!("https://api.modrinth.com/v2/project/{id}/version?game_versions={}", encode("[\"1.8.9\"]"));
            if kind == Kind::Mod {
                url.push_str(&format!("&loaders={}", encode("[\"forge\"]")));
            }
            let versions = net::get_json(agent, &url)?;
            let files = &versions[0]["files"];
            let file = files.as_array().into_iter().flatten().find(|f| f["primary"] == true)
                .or_else(|| files.get(0)).context("no 1.8.9 file of it")?;
            (file["url"].as_str().unwrap_or_default().to_string(), file["filename"].as_str().unwrap_or_default().to_string())
        }
        Source::CurseForge => {
            let mut url = format!("https://api.curseforge.com/v1/mods/{id}/files?gameVersion=1.8.9&pageSize=1");
            if kind == Kind::Mod {
                url.push_str("&modLoaderType=1");
            }
            let file = &curseforge_json(agent, key, &url)?["data"][0];
            let download = file["downloadUrl"].as_str()
                .context("its author does not allow downloads outside CurseForge's own app")?;
            (download.to_string(), file["fileName"].as_str().unwrap_or_default().to_string())
        }
    };
    if url.is_empty() || name.is_empty() || name.contains(['/', '\\']) {
        bail!("no file to download");
    }
    let dest = home.game().join(kind.folder()).join(&name);
    net::download(agent, &net::Job::new(url, dest, None))?;
    Ok(name)
}

/// Which folder a dropped file belongs in: jars are mods, zips with a shaders folder shaders, other zips resource packs.
pub fn kind_of(path: &Path) -> Option<Kind> {
    let name = path.file_name()?.to_string_lossy().to_ascii_lowercase();
    if name.ends_with(".jar") {
        return Some(Kind::Mod);
    }
    if !name.ends_with(".zip") {
        return None;
    }
    let archive = zip::ZipArchive::new(fs::File::open(path).ok()?).ok()?;
    let shader = archive.file_names().any(|n| n.starts_with("shaders/"));
    Some(if shader { Kind::Shader } else { Kind::ResourcePack })
}

pub fn add_file(home: &Home, path: &Path) -> Result<(Kind, String)> {
    let kind = kind_of(path).context("only .jar and .zip files")?;
    let name = path.file_name().context("file name")?.to_string_lossy().to_string();
    let folder = home.game().join(kind.folder());
    fs::create_dir_all(&folder)?;
    fs::copy(path, folder.join(&name))?;
    Ok((kind, name))
}

pub fn list(home: &Home, kind: Kind) -> Vec<String> {
    let mut names: Vec<String> = fs::read_dir(home.game().join(kind.folder())).ok().into_iter().flatten().flatten()
        .map(|e| e.file_name().to_string_lossy().to_string())
        .filter(|n| n.ends_with(".jar") || n.ends_with(".zip"))
        .collect();
    names.sort();
    names
}

pub fn remove(home: &Home, kind: Kind, name: &str) -> Result<()> {
    let path: PathBuf = home.game().join(kind.folder()).join(name);
    fs::remove_file(path)?;
    Ok(())
}
