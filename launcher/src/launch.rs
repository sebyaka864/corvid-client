use std::fs::{self, File};
use std::path::{Path, PathBuf};
use std::process::{Child, Command, Stdio};

use anyhow::{Context, Result};
use serde::{Deserialize, Serialize};

use crate::auth::Account;
use crate::install::{Home, Plan};

/// The garbage collector. ZGC by default: sub-millisecond pauses, so no stutter from collections
/// (https://exa.y2k.diy/newsitetmp/jvm-args).
#[derive(Clone, Copy, PartialEq, Default, Serialize, Deserialize)]
pub enum Gc {
    #[default]
    Zgc,
    Shenandoah,
    G1,
}

impl Gc {
    pub const ALL: [Gc; 3] = [Gc::Zgc, Gc::Shenandoah, Gc::G1];

    pub fn flag(self) -> &'static str {
        match self {
            Gc::Zgc => "-XX:+UseZGC",
            Gc::Shenandoah => "-XX:+UseShenandoahGC",
            Gc::G1 => "-XX:+UseG1GC",
        }
    }

    pub fn label(self) -> &'static str {
        match self {
            Gc::Zgc => "ZGC (recommended)",
            Gc::Shenandoah => "Shenandoah",
            Gc::G1 => "G1",
        }
    }

    pub fn about(self) -> &'static str {
        match self {
            Gc::Zgc => "Pauses under a millisecond at any memory size: no stutter from garbage collection.",
            Gc::Shenandoah => "Similar to ZGC; Temurin has it. Worth a try if ZGC stutters on this computer.",
            Gc::G1 => "Older; does a bit more work per CPU but pauses longer, which shows as stutter.",
        }
    }
}

/// How the JVM starts. The defaults are the recommended ones for Java 25; `Settings.extra_jvm_args` comes after.
#[derive(Clone, PartialEq, Serialize, Deserialize)]
#[serde(default)]
pub struct LaunchOptions {
    pub gc: Gc,
    /// -XX:+UseCompactObjectHeaders: smaller objects, less memory and faster (Java 25).
    pub compact_headers: bool,
    /// -XX:+UseStringDeduplication: equal strings share memory.
    pub string_dedup: bool,
    /// -Xms the same as -Xmx, so the heap never resizes; with little free memory it starts small anyway.
    pub same_start: bool,
}

impl Default for LaunchOptions {
    fn default() -> LaunchOptions {
        LaunchOptions { gc: Gc::Zgc, compact_headers: true, string_dedup: true, same_start: true }
    }
}

/// Flags in the extra arguments that do harm or do nothing useful for the game, with why.
pub fn warnings(extra: &str) -> Vec<String> {
    let bad: [(&str, &str); 9] = [
        ("UnlockExperimentalVMOptions", "experimental options: crashes that are very hard to find"),
        ("UseConcMarkSweepGC", "an old collector, removed from modern Java"),
        ("UseParNewGC", "an old collector, removed from modern Java"),
        ("CMSIncrementalMode", "for old collectors only; harmful now"),
        ("AggressiveOpts", "removed from modern Java"),
        ("MaxGCPauseMillis", "makes G1 fall behind until it freezes the game for over a second"),
        ("DisableExplicitGC", "breaks Minecraft's out-of-memory recovery"),
        ("AlwaysPreTouch", "only useful with huge heaps; slower start"),
        ("ZGenerational", "ZGC is always generational on Java 25; the flag is gone"),
    ];
    let mut out = Vec::new();
    for arg in extra.split_whitespace() {
        if let Some((_, why)) = bad.iter().find(|(name, _)| arg.contains(name)) {
            out.push(format!("{arg}: {why}"));
        } else if arg.starts_with("-Xmx") || arg.starts_with("-Xms") {
            out.push(format!("{arg}: replaces the memory setting above"));
        } else if arg.starts_with("-XX:+Use") && arg.ends_with("GC") {
            out.push(format!("{arg}: replaces the collector chosen above"));
        }
    }
    out
}

/// Memory, collector and options, then the player's own arguments (which win where they overlap).
pub fn jvm_flags(settings: &Settings, memory: crate::system::Memory) -> Vec<String> {
    let options = &settings.launch;
    let extra: Vec<String> = settings.extra_jvm_args.split_whitespace().map(String::from).collect();
    let has = |prefix: &str| extra.iter().any(|a| a.starts_with(prefix));
    let heap = settings.memory_mb.max(1024);
    let start = if !options.same_start || memory.constrained(heap) { heap.min(512) } else { heap };
    let mut flags = Vec::new();
    if !has("-Xms") {
        flags.push(format!("-Xms{start}M"));
    }
    if !has("-Xmx") {
        flags.push(format!("-Xmx{heap}M"));
    }
    if !extra.iter().any(|a| a.starts_with("-XX:+Use") && a.ends_with("GC")) {
        flags.push(options.gc.flag().into());
    }
    if options.compact_headers {
        flags.push("-XX:+UseCompactObjectHeaders".into());
    }
    if options.string_dedup {
        flags.push("-XX:+UseStringDeduplication".into());
    }
    flags.extend(extra);
    flags
}

#[derive(Clone, Serialize, Deserialize)]
#[serde(default)]
pub struct Settings {
    /// Offline names and Microsoft accounts; `selected` is the one Play uses.
    pub accounts: Vec<Account>,
    pub selected: usize,
    pub memory_mb: u32,
    /// An Azure application ID that Mojang allows to sign in to Minecraft; without one, offline names only.
    pub microsoft_client_id: String,
    pub extra_jvm_args: String,
    pub launch: LaunchOptions,
    /// A java (or javaw) of the player's choice instead of the one found or downloaded.
    pub java_path: String,
    /// The installer (language, folder, first download) was finished.
    pub setup_done: bool,
    pub language: String,
    pub install_dir: String,
    /// Open on the settings page once, right after installing.
    pub open_settings: bool,
    pub width: u32,
    pub height: u32,
    pub fullscreen: bool,
    pub maximized: bool,
    pub lock_aspect: bool,
    /// Hide the launcher while the game runs (else it stays open).
    pub hide_on_launch: bool,
    pub quit_on_close: bool,
    pub show_on_close: bool,
    pub hardware_acceleration: bool,
    pub animations: bool,
    pub auto_update_launcher: bool,
    pub auto_update_game: bool,
    pub discord: bool,
    pub discord_app_id: String,
    pub presence: crate::discord::Activity,
    pub curseforge_api_key: String,
    pub servers: Vec<crate::servers::Server>,
    /// Before accounts: a single offline name, moved into `accounts` on load.
    #[serde(skip_serializing)]
    name: Option<String>,
    #[serde(skip_serializing)]
    account: Option<Account>,
}

impl Default for Settings {
    fn default() -> Settings {
        Settings {
            accounts: Vec::new(),
            selected: 0,
            memory_mb: 4096,
            microsoft_client_id: option_env!("M189_MS_CLIENT_ID").unwrap_or_default().into(),
            extra_jvm_args: String::new(),
            launch: LaunchOptions::default(),
            java_path: String::new(),
            setup_done: false,
            language: "en".into(),
            install_dir: String::new(),
            open_settings: false,
            width: 1280,
            height: 720,
            fullscreen: false,
            maximized: false,
            lock_aspect: false,
            hide_on_launch: true,
            quit_on_close: false,
            show_on_close: true,
            hardware_acceleration: true,
            animations: true,
            auto_update_launcher: true,
            auto_update_game: true,
            discord: true,
            discord_app_id: option_env!("CORVID_DISCORD_APP_ID").unwrap_or_default().into(),
            presence: crate::discord::Activity::default(),
            curseforge_api_key: option_env!("CORVID_CURSEFORGE_KEY").unwrap_or_default().into(),
            servers: crate::servers::defaults(),
            name: None,
            account: None,
        }
    }
}

impl Settings {
    pub fn load(home: &Home) -> Settings {
        let mut settings: Settings = fs::read_to_string(home.path("launcher.json")).ok()
            .and_then(|t| serde_json::from_str(&t).ok()).unwrap_or_default();
        if let Some(account) = settings.account.take() {
            settings.accounts.push(account);
        } else if let Some(name) = settings.name.take().filter(|n| !n.trim().is_empty()) {
            settings.accounts.push(Account::offline(name.trim()));
        }
        let built = Settings::default();
        for (value, default) in [(&mut settings.microsoft_client_id, built.microsoft_client_id),
                                 (&mut settings.discord_app_id, built.discord_app_id),
                                 (&mut settings.curseforge_api_key, built.curseforge_api_key)] {
            if value.trim().is_empty() {
                *value = default;
            }
        }
        settings
    }

    pub fn save(&self, home: &Home) -> Result<()> {
        fs::create_dir_all(&home.0)?;
        let mut saved = self.clone();
        for account in &mut saved.accounts {
            account.access_token.clear();
        }
        fs::write(home.path("launcher.json"), serde_json::to_string_pretty(&saved)?)?;
        Ok(())
    }

    pub fn account(&self) -> Option<&Account> {
        self.accounts.get(self.selected).or(self.accounts.first())
    }

    /// Mojang's rules for a launcher that signs in with Microsoft: the game starts only for someone who owns it. Once a
    /// Microsoft app ID is set, offline names play only next to a Microsoft account (signing one in checks ownership).
    pub fn offline_allowed(&self) -> bool {
        self.microsoft_client_id.trim().is_empty() || self.accounts.iter().any(|a| a.microsoft())
    }

    /// Adds or replaces (same UUID) an account and selects it.
    pub fn add_account(&mut self, account: Account) {
        match self.accounts.iter().position(|a| a.uuid == account.uuid) {
            Some(i) => {
                self.accounts[i] = account;
                self.selected = i;
            }
            None => {
                self.accounts.push(account);
                self.selected = self.accounts.len() - 1;
            }
        }
    }
}

/// One argument of a Java @file: quoted, with its backslashes and quotes escaped.
fn quote(arg: &str) -> String {
    format!("\"{}\"", arg.replace('\\', "\\\\").replace('"', "\\\""))
}

fn path(p: &Path) -> String {
    p.display().to_string()
}

/// The JVM's options in an argument file, since a classpath this long would not fit Windows' command line limit; the
/// game's arguments, with the account's token, stay on the command line and are never written to disk.
pub fn start(home: &Home, java: &Path, plan: &Plan, settings: &Settings, account: &Account, extra: &[String]) -> Result<Child> {
    let game = home.game();
    fs::create_dir_all(&game)?;
    let separator = if cfg!(windows) { ";" } else { ":" };
    let mut args = jvm_flags(settings, crate::system::memory());
    args.extend([
        format!("-Djava.library.path={}", path(&plan.natives)),
        "-Dmodern189.launcher=rust".into(),
    ]);
    if settings.discord {
        args.push(format!("-Dcorvid.discord.app={}", settings.discord_app_id.trim()));
        args.push(format!("-Dcorvid.presence={}", serde_json::to_string(&settings.presence).unwrap_or_default()));
    } else {
        args.push("-Dcorvid.discord=off".into());
    }
    args.extend(plan.agents.iter().map(|a| format!("-javaagent:{}", path(a))));
    args.extend(plan.jvm_args.iter().cloned());
    args.push("-cp".into());
    args.push(plan.classpath.iter().map(|p| path(p)).collect::<Vec<_>>().join(separator));
    let mut game_args: Vec<String> = vec![plan.main_class.clone()];
    let user_type = if account.microsoft() { "msa" } else { "legacy" };
    for (key, value) in [
        ("--username", account.name.clone()), ("--version", "1.8.9".into()), ("--gameDir", path(&game)),
        ("--assetsDir", path(&plan.assets)), ("--assetIndex", plan.asset_index.clone()), ("--uuid", account.uuid.clone()),
        ("--accessToken", account.access_token.clone()), ("--userProperties", "{}".into()), ("--userType", user_type.into()),
    ] {
        game_args.push(key.into());
        game_args.push(value);
    }
    game_args.extend(extra.iter().cloned());
    for tweaker in &plan.tweakers {
        game_args.push("--tweakClass".into());
        game_args.push(tweaker.clone());
    }
    let argfile = home.path("instance/launch-args.txt");
    fs::write(&argfile, args.iter().map(|a| quote(a)).collect::<Vec<_>>().join("\n"))?;
    let logs = home.path("logs");
    fs::create_dir_all(&logs)?;
    let log = File::create(logs.join("game.log"))?;
    let mut command = Command::new(java);
    command.arg(format!("@{}", path(&argfile))).args(&game_args).current_dir(&game)
        .stdin(Stdio::null()).stdout(log.try_clone()?).stderr(log);
    let child = command.spawn().with_context(|| format!("cannot start {}", java.display()))?;
    Ok(child)
}

pub fn log_file(home: &Home) -> PathBuf {
    home.path("logs/game.log")
}

#[cfg(test)]
mod tests {
    #[test]
    fn offline_needs_a_microsoft_account_once_microsoft_sign_in_is_set_up() {
        let mut s = Settings { microsoft_client_id: String::new(), accounts: vec![Account::offline("Steve")], ..Settings::default() };
        assert!(s.offline_allowed());
        s.microsoft_client_id = "app".into();
        assert!(!s.offline_allowed());
        s.accounts.push(Account { refresh_token: Some("r".into()), ..Account::offline("Alex") });
        assert!(s.offline_allowed());
    }

    use super::*;
    use crate::system::Memory;

    const PLENTY: Memory = Memory { total_mb: 16384, available_mb: 10000 };

    #[test]
    fn defaults_are_the_recommended_flags() {
        let settings = Settings { memory_mb: 4096, ..Settings::default() };
        assert_eq!(jvm_flags(&settings, PLENTY), ["-Xms4096M", "-Xmx4096M", "-XX:+UseZGC",
            "-XX:+UseCompactObjectHeaders", "-XX:+UseStringDeduplication"]);
    }

    #[test]
    fn little_memory_starts_small() {
        let settings = Settings { memory_mb: 3072, ..Settings::default() };
        let flags = jvm_flags(&settings, Memory { total_mb: 4096, available_mb: 2500 });
        assert_eq!(&flags[..2], ["-Xms512M", "-Xmx3072M"]);
    }

    #[test]
    fn own_arguments_replace_ours() {
        let mut settings = Settings { memory_mb: 4096, extra_jvm_args: "-XX:+UseG1GC -Xmx6G".into(), ..Settings::default() };
        settings.launch.string_dedup = false;
        assert_eq!(jvm_flags(&settings, PLENTY), ["-Xms4096M", "-XX:+UseCompactObjectHeaders", "-XX:+UseG1GC", "-Xmx6G"]);
        assert_eq!(warnings(&settings.extra_jvm_args).len(), 2);
    }

    #[test]
    fn harmful_flags_are_named() {
        let w = warnings("-XX:+UnlockExperimentalVMOptions -XX:MaxGCPauseMillis=50 -Dfoo=bar");
        assert_eq!(w.len(), 2);
        assert!(w[0].contains("UnlockExperimentalVMOptions"));
    }

    #[test]
    fn old_settings_files_get_the_defaults() {
        let settings: Settings = serde_json::from_str(r#"{"memory_mb": 2048}"#).unwrap();
        assert!(settings.launch == LaunchOptions::default());
    }
}
