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
            Gc::Zgc => crate::i18n::tr("ZGC (recommended)"),
            Gc::Shenandoah => "Shenandoah",
            Gc::G1 => "G1",
        }
    }

    pub fn about(self) -> &'static str {
        match self {
            Gc::Zgc => crate::i18n::tr("Pauses under a millisecond at any memory size: no stutter from garbage collection."),
            Gc::Shenandoah => crate::i18n::tr("Similar to ZGC; Temurin has it. Worth a try if ZGC stutters on this computer."),
            Gc::G1 => crate::i18n::tr("Older; does a bit more work per CPU but pauses longer, which shows as stutter."),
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
    /// -Xms the same as -Xmx: all of the memory taken at start, so the heap never resizes. On by default; a new name so the
    /// "full_start" that 0.11.115 to 0.11.122 saved off is not carried over.
    pub all_memory: bool,
}

impl Default for LaunchOptions {
    fn default() -> LaunchOptions {
        LaunchOptions { gc: Gc::Zgc, compact_headers: true, string_dedup: true, all_memory: true }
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
            out.push(format!("{arg}: {}", crate::i18n::tr(why)));
        } else if arg.starts_with("-Xmx") || arg.starts_with("-Xms") {
            out.push(crate::i18n::trf("{0}: replaces the memory setting above", &[&arg]));
        } else if arg.starts_with("-XX:+Use") && arg.ends_with("GC") {
            out.push(crate::i18n::trf("{0}: replaces the collector chosen above", &[&arg]));
        }
    }
    out
}

const SOFT_HEAP_MB: u32 = 3072;

/// Memory, collector and options, then the player's own arguments (which win where they overlap).
pub fn jvm_flags(settings: &Settings, memory: crate::system::Memory) -> Vec<String> {
    let options = &settings.launch;
    let extra: Vec<String> = settings.extra_jvm_args.split_whitespace().map(String::from).collect();
    let has = |prefix: &str| extra.iter().any(|a| a.starts_with(prefix));
    let heap = settings.memory_mb.max(1024);
    let start = if !options.all_memory || memory.constrained(heap) { heap.min(512) } else { heap };
    let mut flags = Vec::new();
    // An -Xms above the player's own -Xmx would stop the JVM from starting.
    if !has("-Xms") && !has("-Xmx") {
        flags.push(format!("-Xms{start}M"));
    }
    if !has("-Xmx") {
        flags.push(format!("-Xmx{heap}M"));
    }
    let own_gc = extra.iter().any(|a| a.starts_with("-XX:+Use") && a.ends_with("GC"));
    if !own_gc {
        flags.push(options.gc.flag().into());
    }
    // ZGC keeps the heap near 3 GB (all 1.8.9 needs) and goes above only when it must, up to -Xmx; memory it no longer
    // uses goes back to Windows after 30 s instead of 5 minutes.
    if !own_gc && options.gc == Gc::Zgc && start < heap && !has("-Xmx") && !has("-XX:SoftMaxHeapSize") {
        if heap > SOFT_HEAP_MB {
            flags.push(format!("-XX:SoftMaxHeapSize={SOFT_HEAP_MB}M"));
        }
        flags.push("-XX:ZUncommitDelay=30".into());
    }
    if options.compact_headers {
        flags.push("-XX:+UseCompactObjectHeaders".into());
    }
    if options.string_dedup {
        flags.push("-XX:+UseStringDeduplication".into());
    }
    // The in-game FPS profile then names the line that costs, not the nearest call (no change to compiled code).
    flags.push("-XX:+UnlockDiagnosticVMOptions".into());
    flags.push("-XX:+DebugNonSafepoints".into());
    flags.extend(extra);
    flags
}

/// Corvid's own Discord application and CurseForge key, built in from secrets.env.
pub const DISCORD_APP_ID: &str = match option_env!("CORVID_DISCORD_APP_ID") { Some(v) => v, None => "" };
pub const CURSEFORGE_KEY: &str = match option_env!("CORVID_CURSEFORGE_KEY") { Some(v) => v, None => "" };

#[derive(Clone, Serialize, Deserialize)]
#[serde(default)]
pub struct Settings {
    /// Offline names and Microsoft accounts; `selected` is the one Play uses.
    pub accounts: Vec<Account>,
    pub selected: usize,
    pub memory_mb: u32,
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
    /// The launcher version that last ran: a newer one says it was updated.
    pub seen_launcher: String,
    /// The launcher's light look instead of the dark one.
    pub light: bool,
    pub maximized: bool,
    /// Hide the launcher while the game runs (else it stays open).
    pub hide_on_launch: bool,
    pub quit_on_close: bool,
    pub show_on_close: bool,
    pub hardware_acceleration: bool,
    pub animations: bool,
    pub auto_update_launcher: bool,
    pub auto_update_game: bool,
    pub discord: bool,
    pub presence: crate::discord::Activity,
    pub servers: Vec<crate::servers::Server>,
    /// The server joined last from the launcher, for Rejoin.
    pub last_server: String,
    /// The launcher's colour (one of main.rs THEMES), which also tints the logo.
    pub theme: String,
    /// The cape the game shows (corvid, yours, optifine or minecraft) and the Corvid cape's colour (RRGGBB).
    pub cape: String,
    pub cape_color: String,
    /// The license key typed in (ranks.rs); a developer's holds their signing key.
    pub license: String,
    /// Before accounts: a single offline name, moved into `accounts` on load.
    #[serde(skip_serializing)]
    name: Option<String>,
    #[serde(skip_serializing)]
    account: Option<Account>,
}

impl Default for Settings {
    fn default() -> Settings {
        Settings {
            cape: "corvid".into(),
            cape_color: "E0303C".into(),
            accounts: Vec::new(),
            selected: 0,
            memory_mb: 4096,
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
            seen_launcher: String::new(),
            light: false,
            maximized: false,
            hide_on_launch: true,
            quit_on_close: false,
            show_on_close: true,
            hardware_acceleration: true,
            animations: true,
            auto_update_launcher: true,
            auto_update_game: true,
            discord: true,
            presence: crate::discord::Activity::default(),
            servers: crate::servers::defaults(),
            last_server: String::new(),
            theme: "Red".into(),
            license: String::new(),
            name: None,
            account: None,
        }
    }
}

impl Settings {
    pub fn load(home: &Home) -> Settings {
        let file = home.path("launcher.json");
        let mut settings: Settings = fs::read_to_string(&file).ok()
            .and_then(|t| serde_json::from_str(&t).ok()).unwrap_or_else(|| {
                if file.exists() {
                    // The next save writes the defaults over it, accounts and all.
                    let _ = fs::copy(&file, home.path("launcher.json.broken"));
                }
                Settings::default()
            });
        if let Some(account) = settings.account.take() {
            settings.accounts.push(account);
        } else if let Some(name) = settings.name.take().filter(|n| !n.trim().is_empty()) {
            settings.accounts.push(Account::offline(name.trim()));
        }
        settings
    }

    pub fn save(&self, home: &Home) -> Result<()> {
        fs::create_dir_all(&home.0)?;
        let mut saved = self.clone();
        for account in &mut saved.accounts {
            account.access_token.clear();
        }
        // Written beside it first: a crash or a full disk mid-write would lose the accounts.
        let temp = home.path("launcher.json.tmp");
        fs::write(&temp, serde_json::to_string_pretty(&saved)?)?;
        fs::rename(&temp, home.path("launcher.json"))?;
        Ok(())
    }

    pub fn account(&self) -> Option<&Account> {
        self.accounts.get(self.selected).or(self.accounts.first())
    }

    /// Mojang's rules for an approved launcher: the game starts only for someone who owns it, so offline names play
    /// only next to a Microsoft account, whose sign-in checks it owns the game.
    pub fn offline_allowed(&self) -> bool {
        self.accounts.iter().any(|a| a.microsoft())
    }

    /// Takes an account off the list; the chosen one stays chosen.
    pub fn remove_account(&mut self, i: usize) {
        self.accounts.remove(i);
        if i < self.selected {
            self.selected -= 1;
        }
        self.selected = self.selected.min(self.accounts.len().saturating_sub(1));
    }

    /// A worker's fresh sign-in: an account already listed is only brought up to date, as another may be chosen by now.
    pub fn signed_in(&mut self, account: Account) {
        match self.accounts.iter_mut().find(|a| a.uuid == account.uuid) {
            Some(old) => *old = account,
            None => self.add_account(account),
        }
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
        args.push(format!("-Dcorvid.discord.app={}", DISCORD_APP_ID));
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

/// Seconds played in all, kept beside the settings.
pub fn played(home: &Home) -> u64 {
    std::fs::read_to_string(home.path("playtime")).ok().and_then(|s| s.trim().parse().ok()).unwrap_or(0)
}

pub fn add_played(home: &Home, seconds: u64) -> u64 {
    let total = played(home) + seconds;
    let _ = std::fs::write(home.path("playtime"), total.to_string());
    total
}

/// Why the game stopped, from the end of its log: a crash report's description, else the last exception.
pub fn crash_reason(home: &Home) -> Option<String> {
    let bytes = std::fs::read(log_file(home)).ok()?;
    let tail = String::from_utf8_lossy(&bytes[bytes.len().saturating_sub(64 * 1024)..]).into_owned();
    reason_in(&tail)
}

fn reason_in(log: &str) -> Option<String> {
    let lines: Vec<&str> = log.lines().collect();
    if let Some(i) = lines.iter().rposition(|l| l.trim_start().starts_with("Description:")) {
        let what = lines[i].trim_start().trim_start_matches("Description:").trim();
        let cause = lines[i + 1..].iter().map(|l| l.trim()).find(|l| !l.is_empty()).unwrap_or("");
        return Some(format!("{what}: {cause}").chars().take(240).collect());
    }
    let line = lines.iter().rev().find(|l| (l.contains("Exception") || l.contains("Error:")) && !l.trim_start().starts_with("at "))?;
    let line = line.rsplit("]: ").next().unwrap_or(line).trim();
    Some(line.chars().take(240).collect())
}

#[cfg(test)]
mod crash_tests {
    #[test]
    fn reasons() {
        let report = "x\n---- Minecraft Crash Report ----\nDescription: Unexpected error\n\njava.lang.OutOfMemoryError: Java heap space\n\tat a.b(c)\n";
        assert_eq!(super::reason_in(report).unwrap(), "Unexpected error: java.lang.OutOfMemoryError: Java heap space");
        let log = "[12:00:00] [Client thread/ERROR]: java.lang.IllegalStateException: bad\n\tat x.y(z)\n[12:00:01] [main/INFO]: Stopping!";
        assert_eq!(super::reason_in(log).unwrap(), "java.lang.IllegalStateException: bad");
        assert!(super::reason_in("[main/INFO]: Stopping!").is_none());
    }
}

#[cfg(test)]
mod tests {
    #[test]
    fn offline_needs_a_microsoft_account() {
        let mut s = Settings { accounts: vec![Account::offline("Steve")], ..Settings::default() };
        assert!(!s.offline_allowed());
        s.accounts.push(Account { refresh_token: Some("r".into()), ..Account::offline("Alex") });
        assert!(s.offline_allowed());
    }

    #[test]
    fn the_chosen_account_stays_chosen() {
        let mut s = Settings { accounts: ["A", "B", "C"].map(Account::offline).to_vec(), selected: 1, ..Settings::default() };
        s.signed_in(Account { refresh_token: Some("r".into()), ..Account::offline("C") });
        assert_eq!((s.account().unwrap().name.as_str(), s.accounts.len(), s.accounts[2].microsoft()), ("B", 3, true));
        s.remove_account(0);
        assert_eq!(s.account().unwrap().name, "B");
        s.remove_account(1);
        s.remove_account(0);
        assert!(s.account().is_none());
        s.signed_in(Account::offline("D"));
        assert_eq!(s.account().unwrap().name, "D");
    }

    use super::*;
    use crate::system::Memory;

    const PLENTY: Memory = Memory { total_mb: 16384, available_mb: 10000 };

    #[test]
    fn defaults_are_the_recommended_flags() {
        let settings = Settings { memory_mb: 4096, ..Settings::default() };
        assert_eq!(jvm_flags(&settings, PLENTY), ["-Xms4096M", "-Xmx4096M", "-XX:+UseZGC", "-XX:+UseCompactObjectHeaders",
            "-XX:+UseStringDeduplication", "-XX:+UnlockDiagnosticVMOptions", "-XX:+DebugNonSafepoints"]);
        let mut small = Settings { memory_mb: 4096, ..Settings::default() };
        small.launch.all_memory = false;
        assert_eq!(jvm_flags(&small, PLENTY)[..5], ["-Xms512M", "-Xmx4096M", "-XX:+UseZGC", "-XX:SoftMaxHeapSize=3072M", "-XX:ZUncommitDelay=30"]);
        let saved: LaunchOptions = serde_json::from_str(r#"{"gc":"Zgc","full_start":false}"#).unwrap();
        assert!(saved.all_memory);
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
        assert_eq!(jvm_flags(&settings, PLENTY), ["-XX:+UseCompactObjectHeaders", "-XX:+UnlockDiagnosticVMOptions",
            "-XX:+DebugNonSafepoints", "-XX:+UseG1GC", "-Xmx6G"]);
        assert_eq!(warnings(&settings.extra_jvm_args).len(), 2);
    }

    #[test]
    fn harmful_flags_are_named() {
        let w = warnings("-XX:+UnlockExperimentalVMOptions -XX:MaxGCPauseMillis=50 -Dfoo=bar");
        assert_eq!(w.len(), 2);
        assert!(w[0].contains("UnlockExperimentalVMOptions"));
    }

    #[test]
    fn unreadable_settings_are_kept() {
        let home = Home(std::env::temp_dir().join(format!("corvid-settings-test-{}", std::process::id())));
        Settings { memory_mb: 2345, ..Settings::default() }.save(&home).unwrap();
        assert_eq!(Settings::load(&home).memory_mb, 2345);
        fs::write(home.path("launcher.json"), "{\"memory_mb\": 23").unwrap();
        Settings::load(&home).save(&home).unwrap();
        assert_eq!(fs::read_to_string(home.path("launcher.json.broken")).unwrap(), "{\"memory_mb\": 23");
        fs::remove_dir_all(&home.0).unwrap();
    }

    #[test]
    fn old_settings_files_get_the_defaults() {
        let settings: Settings = serde_json::from_str(r#"{"memory_mb": 2048}"#).unwrap();
        assert!(settings.launch == LaunchOptions::default());
    }
}
