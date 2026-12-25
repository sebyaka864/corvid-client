//! Mods, resource packs and shaders for 1.8.9: the ones in the game folder, files dropped on the window sorted into
//! the right folder, and search and install from Modrinth (open API) and CurseForge (needs an API key from
//! console.curseforge.com).

use std::fs;
use std::io::Read;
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
    let (url, name, sha1) = match source {
        Source::Modrinth => {
            let mut url = format!("https://api.modrinth.com/v2/project/{id}/version?game_versions={}", encode("[\"1.8.9\"]"));
            if kind == Kind::Mod {
                url.push_str(&format!("&loaders={}", encode("[\"forge\"]")));
            }
            let versions = net::get_json(agent, &url)?;
            let files = &versions[0]["files"];
            let file = files.as_array().into_iter().flatten().find(|f| f["primary"] == true)
                .or_else(|| files.get(0)).context("no 1.8.9 file of it")?;
            (file["url"].as_str().unwrap_or_default().to_string(), file["filename"].as_str().unwrap_or_default().to_string(),
             file["hashes"]["sha1"].as_str().map(String::from))
        }
        Source::CurseForge => {
            let mut url = format!("https://api.curseforge.com/v1/mods/{id}/files?gameVersion=1.8.9&pageSize=1");
            if kind == Kind::Mod {
                url.push_str("&modLoaderType=1");
            }
            let file = &curseforge_json(agent, key, &url)?["data"][0];
            let download = file["downloadUrl"].as_str()
                .context("its author does not allow downloads outside CurseForge's own app")?;
            // CurseForge's algo 1 is SHA-1 (2 is MD5).
            let sha1 = file["hashes"].as_array().into_iter().flatten().find(|h| h["algo"] == 1);
            (download.to_string(), file["fileName"].as_str().unwrap_or_default().to_string(),
             sha1.and_then(|h| h["value"].as_str()).map(String::from))
        }
    };
    if url.is_empty() || name.is_empty() || name.contains(['/', '\\']) {
        bail!("no file to download");
    }
    let dest = home.game().join(kind.folder()).join(&name);
    let had = dest.exists();
    net::download(agent, &net::Job::new(url, dest.clone(), sha1))?;
    replace_old(kind, &dest, had)?;
    Ok(name)
}

/// The mod ids a jar's mcmod.info names; none when it has no readable one. "examplemod" is the template's, left in by
/// authors who never filled it in.
fn mod_ids(jar: &Path) -> Vec<String> {
    let read = || -> Option<Value> {
        let mut text = String::new();
        zip::ZipArchive::new(fs::File::open(jar).ok()?).ok()?.by_name("mcmod.info").ok()?.read_to_string(&mut text).ok()?;
        serde_json::from_str(text.trim_start_matches('\u{feff}')).ok()
    };
    let info = read().unwrap_or_default();
    info.as_array().or(info["modList"].as_array()).into_iter().flatten()
        .filter_map(|m| m["modid"].as_str()).filter(|id| *id != "examplemod").map(String::from).collect()
}

/// Forge does not start with the same mod twice: other versions of the mod in `new` are renamed to .jar.old, which it
/// does not read. A jar that also holds another mod stays. When one cannot be renamed (the game is open and uses it),
/// `new` goes away again unless it was there before.
/// shortcut: a mod without a readable mcmod.info is not recognised, remove its old jar by hand.
fn replace_old(kind: Kind, new: &Path, had: bool) -> Result<()> {
    let ids = if kind == Kind::Mod { mod_ids(new) } else { Vec::new() };
    let folder = new.parent().context("folder")?;
    for path in fs::read_dir(folder)?.flatten().map(|e| e.path()) {
        // Windows keeps the first spelling of a name: FOO.jar written over Foo.jar is listed as Foo.jar.
        let itself = path.file_name().zip(new.file_name()).is_some_and(|(a, b)| a.eq_ignore_ascii_case(b));
        if itself || path.extension().is_none_or(|e| !e.eq_ignore_ascii_case("jar")) {
            continue;
        }
        let old = mod_ids(&path);
        if old.is_empty() || !old.iter().all(|id| ids.contains(id)) {
            continue;
        }
        if fs::rename(&path, path.with_extension("jar.old")).is_err() {
            if !had {
                let _ = fs::remove_file(new);
            }
            bail!("{} is in use: close the game and try again", path.file_name().unwrap_or_default().to_string_lossy());
        }
    }
    Ok(())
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
    let dest = folder.join(&name);
    let had = dest.exists();
    fs::copy(path, &dest)?;
    replace_old(kind, &dest, had)?;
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

#[cfg(test)]
mod tests {
    use super::*;
    use std::io::Write;

    #[test]
    fn a_new_version_puts_the_old_jar_aside() {
        let folder = std::env::temp_dir().join(format!("corvid-browse-test-{}", std::process::id()));
        fs::create_dir_all(&folder).unwrap();
        let jar = |name: &str, info: &str| {
            let mut zip = zip::ZipWriter::new(fs::File::create(folder.join(name)).unwrap());
            zip.start_file("mcmod.info", zip::write::SimpleFileOptions::default()).unwrap();
            zip.write_all(info.as_bytes()).unwrap();
            zip.finish().unwrap();
        };
        jar("a-1.jar", r#"[{"modid": "a"}]"#);
        jar("a-2.jar", r#"{"modListVersion": 2, "modList": [{"modid": "a"}, {"modid": "examplemod"}]}"#);
        jar("bundle.jar", r#"[{"modid": "a"}, {"modid": "b"}]"#);
        jar("template.jar", r#"[{"modid": "examplemod"}]"#);
        jar("unknown.jar", "not json");
        replace_old(Kind::Mod, &folder.join("A-2.jar"), false).unwrap();
        let mut left: Vec<String> = fs::read_dir(&folder).unwrap().flatten().map(|e| e.file_name().to_string_lossy().to_string()).collect();
        left.sort();
        fs::remove_dir_all(&folder).unwrap();
        assert_eq!(left, ["a-1.jar.old", "a-2.jar", "bundle.jar", "template.jar", "unknown.jar"]);
    }
}
