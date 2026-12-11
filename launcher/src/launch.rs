use std::fs::{self, File};
use std::path::{Path, PathBuf};
use std::process::{Child, Command, Stdio};

use anyhow::{Context, Result};
use serde::{Deserialize, Serialize};

use crate::auth::Account;
use crate::install::{Home, Plan};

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
    /// A java (or javaw) of the player's choice instead of the one found or downloaded.
    pub java_path: String,
    pub close_on_start: bool,
    /// The first-start setup (memory, Java, account) was finished or skipped.
    pub setup_done: bool,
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
            java_path: String::new(),
            close_on_start: false,
            setup_done: false,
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
pub fn start(home: &Home, java: &Path, plan: &Plan, settings: &Settings, account: &Account) -> Result<Child> {
    let game = home.game();
    fs::create_dir_all(&game)?;
    let separator = if cfg!(windows) { ";" } else { ":" };
    let heap = settings.memory_mb.max(1024);
    let start = if crate::system::memory().constrained(heap) { heap.min(512) } else { heap };
    let mut args: Vec<String> = vec![
        format!("-Xms{start}M"), format!("-Xmx{heap}M"),
        "-XX:+UseZGC".into(), "-XX:+UseCompactObjectHeaders".into(), "-XX:+UseStringDeduplication".into(),
        format!("-Djava.library.path={}", path(&plan.natives)),
        "-Dmodern189.launcher=rust".into(),
    ];
    args.extend(plan.agents.iter().map(|a| format!("-javaagent:{}", path(a))));
    args.extend(plan.jvm_args.iter().cloned());
    args.extend(settings.extra_jvm_args.split_whitespace().map(String::from));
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
