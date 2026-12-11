#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

mod auth;
mod install;
mod installer;
mod java;
mod launch;
mod net;
mod optifine;
mod selfupdate;
mod system;

use std::path::{Path, PathBuf};
use std::sync::{Arc, Mutex};
use std::time::Duration;

use anyhow::{Context, Result, bail};
use eframe::egui;

use auth::Account;
use install::Home;
use launch::Settings;

const TITLE: &str = "Corvid Client";
const ACCENT: egui::Color32 = egui::Color32::from_rgb(0x8B, 0x5C, 0xF6);

/// What the worker threads report to the window.
#[derive(Default)]
struct Status {
    busy: bool,
    running: bool,
    text: String,
    progress: f32,
    error: Option<String>,
    /// A Microsoft sign-in waiting for its code: code and page.
    device: Option<(String, String)>,
    /// An account signed in (or refreshed) by a worker, for the window to save.
    account: Option<Account>,
    /// Installed versions of the client and of modern189.
    installed: (Option<String>, Option<String>),
    news: Option<String>,
    close: bool,
    /// The Java the game will use and its version; None while still looking, Some(None) when there is none.
    java: Option<Option<(PathBuf, u32)>>,
    /// A newer launcher than this one.
    launcher_update: Option<install::Release>,
    /// Close the window: a new launcher has started in this one's place.
    exit: bool,
}

type Shared = Arc<Mutex<Status>>;
type Report<'a> = &'a (dyn Fn(&str, f32) + Sync);

/// Local files instead of the newest release, to test a build before publishing it.
#[derive(Default)]
struct Local {
    zip: Option<PathBuf>,
    client: Option<PathBuf>,
}

fn version_of(zip: &Path) -> String {
    zip.file_name().and_then(|n| n.to_str()).and_then(|n| n.strip_prefix("modern189-"))
        .and_then(|n| n.strip_suffix("-prism.zip")).unwrap_or("local").to_string()
}

/// Updates the client and modern189, its base, when a newer release is out.
fn update(home: &Home, agent: &ureq::Agent, local: &Local, report: Report) -> Result<()> {
    report("Looking for updates", 0.0);
    match &local.zip {
        Some(zip) => install::install_zip(home, zip, &version_of(zip))?,
        None => match install::latest_base(agent) {
            Ok(base) => {
                if home.installed_version().as_deref() != Some(base.version.as_str()) {
                    let file = home.path(&format!("cache/{}", base.file));
                    report(&format!("Downloading modern189 {}", base.version), 0.0);
                    net::download(agent, &net::Job::new(base.url.clone(), file.clone(), None))?;
                    install::install_zip(home, &file, &base.version)?;
                    let _ = std::fs::remove_file(&file);
                }
            }
            Err(e) if home.installed_version().is_some() => report(&format!("No update check ({e})"), 0.0),
            Err(e) => return Err(e.context("cannot reach GitHub to download modern189")),
        },
    }
    match &local.client {
        Some(jar) => install::install_client(home, jar)?,
        None => match install::latest_client(agent) {
            Ok(client) => {
                if install::client_installed(home).as_deref() != Some(client.version.as_str()) {
                    let file = home.path(&format!("cache/{}", client.file));
                    report(&format!("Downloading {TITLE} {}", client.version), 0.0);
                    net::download(agent, &net::Job::new(client.url.clone(), file.clone(), None))?;
                    install::install_client(home, &file)?;
                    let _ = std::fs::remove_file(&file);
                }
            }
            Err(e) if install::client_installed(home).is_some() => report(&format!("No update check ({e})"), 0.0),
            Err(e) => return Err(e.context(format!("cannot reach GitHub to download {TITLE}"))),
        },
    }
    Ok(())
}

/// Updates, fetches what is missing, signs in again and starts the game. The account comes back refreshed: a
/// Microsoft refresh token is single use, so the new one must be saved.
fn play(home: &Home, settings: &Settings, local: &Local, report: Report) -> Result<(std::process::Child, Account)> {
    let account = settings.account().cloned().context("add an account first (Accounts tab)")?;
    let agent = net::agent();
    update(home, &agent, local, report)?;
    let plan = install::prepare(home, &agent, report)?;
    let java = if !settings.java_path.trim().is_empty() {
        PathBuf::from(settings.java_path.trim())
    } else {
        match java::find(home) {
            Some(java) => java,
            None => java::download(home, &agent, report)?,
        }
    };
    let account = if account.microsoft() {
        report("Signing in", 1.0);
        auth::refresh(&agent, &settings.microsoft_client_id, &account)?
    } else {
        account
    };
    report("Starting the game", 1.0);
    let child = launch::start(home, &java::windowless(&java), &plan, settings, &account)?;
    Ok((child, account))
}

/// `--play [--name NAME] [--zip FILE] [--client FILE] [--jvm-args "ARGS"]`: install if needed and start without a
/// window, waiting for the game to end.
fn headless(args: &[String]) -> Result<i32> {
    let home = Home::locate();
    let mut settings = Settings::load(&home);
    let value = |flag: &str| args.iter().position(|a| a == flag).and_then(|i| args.get(i + 1)).cloned();
    if let Some(name) = value("--name") {
        settings.add_account(Account::offline(&name));
    }
    if let Some(jvm) = value("--jvm-args") {
        settings.extra_jvm_args = jvm;
    }
    let local = Local { zip: value("--zip").map(PathBuf::from), client: value("--client").map(PathBuf::from) };
    let report = |text: &str, progress: f32| println!("[launcher] {text} {:.0}%", progress * 100.0);
    let (mut child, account) = play(&home, &settings, &local, &report)?;
    println!("[launcher] game started as {}, log: {}", account.name, launch::log_file(&home).display());
    Ok(child.wait()?.code().unwrap_or(1))
}

#[derive(PartialEq, Clone, Copy)]
enum Tab {
    Play,
    Accounts,
    Settings,
    News,
}

struct App {
    home: Home,
    settings: Settings,
    status: Shared,
    tab: Tab,
    new_name: String,
    /// The first-start setup's page: welcome, memory, Java, account.
    step: usize,
    /// The OptiFine jar in the mods folder, and one in Downloads ready to add.
    optifine: Option<String>,
    optifine_download: Option<PathBuf>,
    install_dismissed: bool,
    optifine_checked: std::time::Instant,
    /// Off after Remove, so a jar still in Downloads does not come straight back.
    optifine_auto: bool,
}

fn valid_name(name: &str) -> bool {
    (3..=16).contains(&name.len()) && name.chars().all(|c| c.is_ascii_alphanumeric() || c == '_')
}

impl App {
    fn new(cc: &eframe::CreationContext<'_>) -> App {
        let mut visuals = egui::Visuals::dark();
        visuals.selection.bg_fill = ACCENT;
        visuals.hyperlink_color = egui::Color32::from_rgb(0xB4, 0x9C, 0xFF);
        cc.egui_ctx.set_visuals(visuals);
        let home = Home::locate();
        let settings = Settings::load(&home);
        let installed = (install::client_installed(&home), home.installed_version());
        let status = Arc::new(Mutex::new(Status { installed, ..Default::default() }));
        let news = status.clone();
        let ctx = cc.egui_ctx.clone();
        std::thread::spawn(move || {
            let text = match install::latest_client(&net::agent()) {
                Ok(r) => format!("{TITLE} {}\n\n{}", r.version, r.notes.replace('\r', "")),
                Err(e) => format!("No news: {e}"),
            };
            news.lock().unwrap().news = Some(text);
            ctx.request_repaint();
        });
        let mut settings = settings;
        if !settings.setup_done {
            settings.memory_mb = system::memory().recommended_mb();
        }
        selfupdate::cleanup();
        let (updates, ctx) = (status.clone(), cc.egui_ctx.clone());
        std::thread::spawn(move || {
            if let Ok(Some(release)) = selfupdate::check(&net::agent()) {
                updates.lock().unwrap().launcher_update = Some(release);
                ctx.request_repaint();
            }
        });
        let tab = if settings.accounts.is_empty() { Tab::Accounts } else { Tab::Play };
        let optifine = optifine::installed(&home);
        let app = App { home, settings, status, tab, new_name: String::new(), step: 0, optifine,
            optifine_download: optifine::in_downloads(), install_dismissed: false,
            optifine_checked: std::time::Instant::now(), optifine_auto: true };
        app.check_java(&cc.egui_ctx);
        app
    }

    fn spawn(&self, ctx: &egui::Context, work: impl FnOnce(&Home, &Shared, Report) -> Result<()> + Send + 'static) {
        {
            let mut s = self.status.lock().unwrap();
            s.busy = true;
            s.error = None;
        }
        let (home, status, ctx) = (self.home.clone(), self.status.clone(), ctx.clone());
        std::thread::spawn(move || {
            let report = |text: &str, progress: f32| {
                let mut s = status.lock().unwrap();
                s.text = text.to_string();
                s.progress = progress;
                ctx.request_repaint();
            };
            let result = work(&home, &status, &report);
            let mut s = status.lock().unwrap();
            s.busy = false;
            s.running = false;
            s.device = None;
            s.installed = (install::client_installed(&home), home.installed_version());
            if let Err(e) = result {
                s.error = Some(format!("{e:#}"));
                s.text.clear();
            }
            ctx.request_repaint();
        });
    }

    fn check_java(&self, ctx: &egui::Context) {
        let (home, status, ctx) = (self.home.clone(), self.status.clone(), ctx.clone());
        status.lock().unwrap().java = None;
        std::thread::spawn(move || {
            let found = java::found(&home);
            status.lock().unwrap().java = Some(found);
            ctx.request_repaint();
        });
    }

    fn download_java(&mut self, ctx: &egui::Context) {
        let ctx2 = ctx.clone();
        self.spawn(ctx, move |home, status, report| {
            let java = java::download(home, &net::agent(), report)?;
            let version = java::found(home).map(|(_, v)| v).unwrap_or(java::MAJOR);
            status.lock().unwrap().java = Some(Some((java, version)));
            report("Java ready", 1.0);
            ctx2.request_repaint();
            Ok(())
        });
    }

    fn finish_setup(&mut self) {
        self.settings.setup_done = true;
        self.tab = if self.settings.accounts.is_empty() { Tab::Accounts } else { Tab::Play };
        let _ = self.settings.save(&self.home);
    }

    /// First start: what the computer has, what the game will take, Java, a name.
    fn setup(&mut self, ui: &mut egui::Ui, ctx: &egui::Context, busy: bool) {
        let gb = |mb: u32| format!("{:.1} GB", mb as f32 / 1024.0);
        ui.label(egui::RichText::new(format!("Setup · {} of 4", self.step + 1)).weak());
        ui.add_space(6.0);
        let mut next = false;
        match self.step {
            0 => {
                ui.label(egui::RichText::new("Welcome").size(20.0).strong());
                ui.add_space(4.0);
                ui.label("Three quick things before the first game: how much memory the game gets, Java, and your name. \
                          Everything can be changed later in Settings and Accounts.");
                ui.add_space(14.0);
                ui.horizontal(|ui| {
                    next = ui.add(egui::Button::new(egui::RichText::new("Start").color(egui::Color32::WHITE)).fill(ACCENT)
                        .min_size(egui::vec2(110.0, 30.0))).clicked();
                    if ui.button("Skip setup").clicked() {
                        self.finish_setup();
                    }
                });
            }
            1 => {
                let memory = system::memory();
                ui.label(egui::RichText::new("Memory").size(20.0).strong());
                ui.add_space(4.0);
                if memory.total_mb == 0 {
                    ui.label("Cannot read this computer's memory; 3 GB is a safe choice.");
                } else {
                    ui.label(format!("This computer has {}. In use now: {}, free: {}.", gb(memory.total_mb),
                        gb(memory.used_mb()), gb(memory.available_mb)));
                    let used = memory.used_mb() as f32 / memory.total_mb as f32;
                    ui.add(egui::ProgressBar::new(used).text(format!("{:.0}% in use", used * 100.0)).fill(
                        if used > 0.85 { egui::Color32::from_rgb(0xC0, 0x40, 0x40) } else { egui::Color32::from_rgb(0x50, 0x50, 0x5A) }));
                }
                ui.add_space(8.0);
                let top = if memory.total_mb == 0 { 8192 } else { memory.total_mb.saturating_sub(1024).clamp(1024, 16384) };
                ui.horizontal(|ui| {
                    ui.label("Game memory");
                    ui.add(egui::Slider::new(&mut self.settings.memory_mb, 1024..=top).step_by(256.0).suffix(" MB"));
                });
                let recommended = memory.recommended_mb();
                ui.horizontal(|ui| {
                    ui.label(egui::RichText::new(format!("Recommended: {}", gb(recommended))).strong());
                    if self.settings.memory_mb != recommended && ui.small_button("Use it").clicked() {
                        self.settings.memory_mb = recommended;
                    }
                });
                ui.label(egui::RichText::new("Minecraft 1.8.9 with Corvid runs well with 2 to 4 GB; more does not make it faster.").weak());
                if memory.total_mb != 0 && self.settings.memory_mb > memory.available_mb {
                    ui.colored_label(egui::Color32::from_rgb(0xF2, 0x6D, 0x6D),
                        "More than is free now: close other programs, or the computer will swap and the game will stutter.");
                } else if memory.constrained(self.settings.memory_mb) {
                    ui.label(egui::RichText::new("Little free memory: the game starts small and grows up to this limit.").weak());
                }
                ctx.request_repaint_after(Duration::from_secs(1));
                ui.add_space(10.0);
                next = ui.button("Next").clicked();
            }
            2 => {
                ui.label(egui::RichText::new("Java").size(20.0).strong());
                ui.add_space(4.0);
                let java = self.status.lock().unwrap().java.clone();
                match java {
                    None => {
                        ui.horizontal(|ui| {
                            ui.spinner();
                            ui.label("Looking for Java 25 ...");
                        });
                    }
                    Some(Some((path, version))) => {
                        ui.label(egui::RichText::new(format!("Java {version} found")).strong());
                        ui.label(egui::RichText::new(path.display().to_string()).weak().small());
                    }
                    Some(None) => {
                        ui.label(format!("No Java {} on this computer yet.", java::MAJOR));
                        ui.label(egui::RichText::new("Corvid downloads Eclipse Temurin 25 (the runtime, about 50 MB) from \
                            adoptium.net into its own folder: nothing is installed system-wide.").weak());
                        if ui.add_enabled(!busy, egui::Button::new("Download now")).clicked() {
                            self.download_java(ctx);
                        }
                        ui.label(egui::RichText::new("Or press Next: it is downloaded at the first Play.").weak().small());
                    }
                }
                ui.add_space(6.0);
                ui.label(egui::RichText::new("The game runs with ZGC and compact object headers, the recommended \
                    settings for Java 25, with the same start and maximum memory.").weak());
                ui.add_space(10.0);
                next = ui.add_enabled(!busy, egui::Button::new("Next")).clicked();
            }
            _ => {
                ui.label(egui::RichText::new("Your name").size(20.0).strong());
                ui.add_space(4.0);
                if let Some(account) = self.settings.account() {
                    ui.label(format!("Playing as {}.", account.name));
                } else {
                    ui.label("An offline name for singleplayer and offline servers. A Microsoft account (for Hypixel and \
                              other online servers) can be added in Accounts.");
                }
                ui.horizontal(|ui| {
                    ui.add(egui::TextEdit::singleline(&mut self.new_name).hint_text("Name").char_limit(16).desired_width(160.0));
                    let name = self.new_name.trim().to_string();
                    if ui.add_enabled(valid_name(&name), egui::Button::new("Add")).clicked() {
                        self.settings.add_account(Account::offline(&name));
                        self.new_name.clear();
                    }
                });
                if !self.new_name.is_empty() && !valid_name(self.new_name.trim()) {
                    ui.label(egui::RichText::new("3 to 16 letters, digits or _").weak());
                }
                ui.add_space(12.0);
                if ui.add(egui::Button::new(egui::RichText::new("Finish").color(egui::Color32::WHITE)).fill(ACCENT)
                    .min_size(egui::vec2(110.0, 30.0))).clicked() {
                    self.finish_setup();
                }
            }
        }
        if next {
            self.step += 1;
        }
        if self.step > 0 && !self.settings.setup_done && ui.small_button("Back").clicked() {
            self.step -= 1;
        }
    }

    fn start_game(&mut self, ctx: &egui::Context) {
        let _ = self.settings.save(&self.home);
        let settings = self.settings.clone();
        self.spawn(ctx, move |home, status, report| {
            let (mut child, account) = play(home, &settings, &Local::default(), report)?;
            {
                let mut s = status.lock().unwrap();
                s.account = Some(account.clone());
                s.running = true;
                s.text = format!("Playing as {}", account.name);
                s.close = settings.close_on_start;
            }
            let exit = child.wait()?;
            report("", 0.0);
            if !exit.success() {
                bail!("the game stopped with code {}; see the log", exit.code().unwrap_or(-1));
            }
            Ok(())
        });
    }

    fn sign_in(&mut self, ctx: &egui::Context) {
        let client_id = self.settings.microsoft_client_id.trim().to_string();
        self.spawn(ctx, move |_, status, report| {
            let agent = net::agent();
            report("Signing in with Microsoft", 0.0);
            let code = auth::device_code(&agent, &client_id)?;
            status.lock().unwrap().device = Some((code.user_code.clone(), code.verification_uri.clone()));
            open(&code.verification_uri);
            let account = auth::finish(&agent, &client_id, &code)?;
            report(&format!("Signed in as {}", account.name), 1.0);
            status.lock().unwrap().account = Some(account);
            Ok(())
        });
    }

    fn play_tab(&mut self, ui: &mut egui::Ui, ctx: &egui::Context, busy: bool, running: bool) {
        let installed = self.status.lock().unwrap().installed.clone();
        ui.label(egui::RichText::new(match &installed {
            (Some(client), Some(base)) => format!("{TITLE} {client} · on modern189 {base} (Forge 1.8.9, Java 25)"),
            _ => "Minecraft 1.8.9 · downloaded at the first start".into(),
        }).weak());
        ui.add_space(10.0);
        match self.settings.account().cloned() {
            Some(account) => {
                ui.horizontal(|ui| {
                    ui.label("Playing as");
                    ui.label(egui::RichText::new(&account.name).strong());
                    ui.label(egui::RichText::new(if account.microsoft() { "Microsoft" } else { "offline" }).weak());
                    if ui.add_enabled(!busy, egui::Button::new("Change")).clicked() {
                        self.tab = Tab::Accounts;
                    }
                });
            }
            None => {
                ui.label("No account yet.");
                if ui.button("Add one").clicked() {
                    self.tab = Tab::Accounts;
                }
            }
        }
        ui.add_space(4.0);
        ui.horizontal(|ui| {
            ui.label("OptiFine");
            match &self.optifine {
                Some(name) => {
                    ui.label(egui::RichText::new(name).weak());
                }
                None => {
                    ui.label(egui::RichText::new("not added").weak());
                    if ui.add_enabled(!busy, egui::Button::new("Get OptiFine").small()).clicked() {
                        self.optifine_auto = true;
                        open(optifine::PAGE);
                    }
                }
            }
        });
        ui.label(egui::RichText::new("In game, Right Shift opens the menu.").weak());
        ui.add_space(12.0);
        let label = if running { "Playing" } else if busy { "Please wait" } else { "Play" };
        let play = egui::Button::new(egui::RichText::new(label).size(22.0).color(egui::Color32::WHITE))
            .fill(ACCENT).min_size(egui::vec2(ui.available_width(), 48.0));
        if ui.add_enabled(!busy && self.settings.account().is_some(), play).clicked() {
            self.start_game(ctx);
        }
    }

    fn accounts_tab(&mut self, ui: &mut egui::Ui, ctx: &egui::Context, busy: bool) {
        let mut remove = None;
        if self.settings.accounts.is_empty() {
            ui.label("Add an offline name or a Microsoft account.");
        }
        for (i, account) in self.settings.accounts.iter().enumerate() {
            ui.horizontal(|ui| {
                ui.radio_value(&mut self.settings.selected, i, egui::RichText::new(&account.name).strong());
                ui.label(egui::RichText::new(if account.microsoft() { "Microsoft" } else { "offline" }).weak());
                if ui.add_enabled(!busy, egui::Button::new("Remove").small()).clicked() {
                    remove = Some(i);
                }
            });
        }
        if let Some(i) = remove {
            self.settings.accounts.remove(i);
            self.settings.selected = self.settings.selected.min(self.settings.accounts.len().saturating_sub(1));
            let _ = self.settings.save(&self.home);
        }
        ui.separator();
        ui.label(egui::RichText::new("Offline").strong());
        ui.label(egui::RichText::new("Singleplayer and servers in offline mode.").weak());
        ui.horizontal(|ui| {
            ui.add(egui::TextEdit::singleline(&mut self.new_name).hint_text("Name").char_limit(16).desired_width(160.0));
            let name = self.new_name.trim().to_string();
            if ui.add_enabled(valid_name(&name), egui::Button::new("Add")).clicked() {
                self.settings.add_account(Account::offline(&name));
                self.new_name.clear();
                let _ = self.settings.save(&self.home);
            }
        });
        if !self.new_name.is_empty() && !valid_name(self.new_name.trim()) {
            ui.label(egui::RichText::new("3 to 16 letters, digits or _").weak());
        }
        ui.add_space(8.0);
        ui.label(egui::RichText::new("Microsoft").strong());
        ui.label(egui::RichText::new("Online servers (Hypixel and others) need it.").weak());
        let can = !self.settings.microsoft_client_id.trim().is_empty();
        let button = ui.add_enabled(can && !busy, egui::Button::new("Sign in with Microsoft"));
        if button.clicked() {
            self.sign_in(ctx);
        }
        if !can {
            ui.label(egui::RichText::new(
                "Needs an Azure application ID that Mojang approved for Minecraft: paste it in Settings. \
                 See docs/LAUNCHER.md.").weak().small());
        }
        if let Some((code, uri)) = self.status.lock().unwrap().device.clone() {
            ui.add_space(6.0);
            ui.horizontal(|ui| {
                ui.label(format!("Open {uri} and enter"));
                ui.label(egui::RichText::new(&code).monospace().strong().size(18.0));
                if ui.small_button("Copy").clicked() {
                    ctx.copy_text(code.clone());
                }
            });
        }
    }

    fn settings_tab(&mut self, ui: &mut egui::Ui, ctx: &egui::Context, busy: bool) {
        egui::ScrollArea::vertical().max_height(ui.available_height() - 24.0).show(ui, |ui| {
            ui.add_enabled_ui(!busy, |ui| {
                self.general_settings(ui);
                ui.add_space(6.0);
                self.launch_options(ui);
                ui.add_space(6.0);
                self.launcher_settings(ui, ctx);
                ui.add_space(8.0);
                ui.horizontal(|ui| {
                    if ui.button("Save").clicked() {
                        let _ = self.settings.save(&self.home);
                    }
                    if ui.small_button("Run the setup again").clicked() {
                        self.settings.setup_done = false;
                        self.step = 0;
                    }
                });
            });
            ui.add_space(8.0);
            ui.horizontal(|ui| {
                if ui.link("Game folder").clicked() {
                    let _ = std::fs::create_dir_all(self.home.game());
                    open(&self.home.game().display().to_string());
                }
                if ui.link("Log").clicked() {
                    open(&launch::log_file(&self.home).display().to_string());
                }
                if ui.link("Launcher folder").clicked() {
                    open(&self.home.0.display().to_string());
                }
            });
        });
    }

    /// Updates the launcher itself, then closes this window: the new one has started.
    fn update_launcher(&self, ctx: &egui::Context, release: install::Release) {
        self.spawn(ctx, move |_, status, report| {
            report(&format!("Downloading launcher {}", release.version), 0.3);
            selfupdate::apply(&net::agent(), &release)?;
            status.lock().unwrap().exit = true;
            Ok(())
        });
    }

    /// Installs the launcher as a program, starts the installed one and closes this one.
    fn install_launcher(&self) {
        let result = installer::install().and_then(|exe| {
            std::process::Command::new(exe).spawn()?;
            Ok(())
        });
        let mut s = self.status.lock().unwrap();
        match result {
            Ok(()) => s.exit = true,
            Err(e) => s.error = Some(format!("Install failed: {e:#}")),
        }
    }

    fn add_optifine(&mut self, jar: &Path) {
        let result = optifine::add(&self.home, jar);
        let mut s = self.status.lock().unwrap();
        match result {
            Ok(name) => {
                s.error = None;
                s.text = format!("{name} added to the mods folder");
            }
            Err(e) => s.error = Some(format!("{e:#}")),
        }
        drop(s);
        self.optifine = optifine::installed(&self.home);
    }

    /// Banners above the tabs: a newer launcher, or this one not installed yet.
    fn banners(&mut self, ui: &mut egui::Ui, ctx: &egui::Context, busy: bool) {
        let update = self.status.lock().unwrap().launcher_update.clone();
        if let Some(release) = update {
            ui.horizontal(|ui| {
                ui.colored_label(ACCENT, format!("Launcher {} is out (you have {}).", release.version, selfupdate::VERSION));
                if ui.add_enabled(!busy, egui::Button::new("Update now")).clicked() {
                    self.update_launcher(ctx, release);
                }
            });
        }
        if !self.install_dismissed && !installer::running_installed() {
            ui.horizontal(|ui| {
                if installer::is_installed() {
                    ui.label(egui::RichText::new("Corvid is installed; this is another copy.").small());
                    if ui.small_button("Open the installed one").clicked() {
                        if let Some(dir) = installer::dir() {
                            let _ = std::process::Command::new(dir.join("corvid-launcher.exe")).spawn();
                            self.status.lock().unwrap().exit = true;
                        }
                    }
                } else {
                    ui.label(egui::RichText::new("Install it: Start menu, desktop shortcut, removable from Settings → Apps.").small());
                    if ui.small_button("Install").clicked() {
                        self.install_launcher();
                    }
                }
                if ui.small_button("Not now").clicked() {
                    self.install_dismissed = true;
                }
            });
        }
    }

    /// The launcher's version, updates and install; OptiFine.
    fn launcher_settings(&mut self, ui: &mut egui::Ui, ctx: &egui::Context) {
        ui.separator();
        ui.label(egui::RichText::new("Launcher").strong());
        ui.horizontal(|ui| {
            ui.label(format!("Version {}", selfupdate::VERSION));
            if ui.small_button("Check for updates").clicked() {
                let (status, ctx) = (self.status.clone(), ctx.clone());
                std::thread::spawn(move || {
                    let text = match selfupdate::check(&net::agent()) {
                        Ok(Some(release)) => {
                            let version = release.version.clone();
                            status.lock().unwrap().launcher_update = Some(release);
                            format!("Launcher {version} is out")
                        }
                        Ok(None) => "The launcher is up to date".to_string(),
                        Err(e) => format!("Could not check: {e}"),
                    };
                    status.lock().unwrap().text = text;
                    ctx.request_repaint();
                });
            }
        });
        if installer::running_installed() {
            ui.label(egui::RichText::new("Installed. Remove it from Windows Settings → Apps → Corvid Client                                           (your worlds and settings stay).").weak().small());
        } else if ui.small_button("Install as a program").clicked() {
            self.install_launcher();
        }
        ui.separator();
        ui.label(egui::RichText::new("OptiFine").strong());
        ui.label(egui::RichText::new("OptiFine's license does not let Corvid include it or download it for you. Download \
            OptiFine for 1.8.9 from its page: the launcher sees it in Downloads and adds it by itself (or drop the jar on \
            this window). It is not tested with modern189: if the game does not start, remove it here.").weak().small());
        ui.horizontal(|ui| {
            match &self.optifine {
                Some(name) => {
                    ui.label(format!("Installed: {name}"));
                    if ui.small_button("Remove").clicked() {
                        if let Err(e) = optifine::remove(&self.home) {
                            self.status.lock().unwrap().error = Some(format!("{e:#}"));
                        }
                        self.optifine = optifine::installed(&self.home);
                        self.optifine_auto = false;
                    }
                }
                None => {
                    if ui.small_button("Open OptiFine downloads").clicked() {
                        self.optifine_auto = true;
                        open(optifine::PAGE);
                    }
                    ui.label(egui::RichText::new("Waiting for it in Downloads: added by itself").weak().small());
                }
            }
        });
    }

    fn general_settings(&mut self, ui: &mut egui::Ui) {
        egui::Grid::new("settings").num_columns(2).spacing([12.0, 8.0]).show(ui, |ui| {
            ui.label("Memory");
            ui.vertical(|ui| {
                ui.add(egui::Slider::new(&mut self.settings.memory_mb, 1024..=16384).step_by(256.0).suffix(" MB"));
                let memory = system::memory();
                if memory.total_mb != 0 {
                    ui.label(egui::RichText::new(format!("{:.1} GB free of {:.1} GB · recommended {:.1} GB",
                        memory.available_mb as f32 / 1024.0, memory.total_mb as f32 / 1024.0,
                        memory.recommended_mb() as f32 / 1024.0)).weak().small());
                }
            });
            ui.end_row();
            ui.label("Java");
            ui.add(egui::TextEdit::singleline(&mut self.settings.java_path).hint_text("found automatically")
                .desired_width(260.0));
            ui.end_row();
            ui.label("Microsoft app ID");
            ui.add(egui::TextEdit::singleline(&mut self.settings.microsoft_client_id).hint_text("Azure client ID")
                .desired_width(260.0));
            ui.end_row();
        });
        ui.checkbox(&mut self.settings.close_on_start, "Close the launcher when the game starts");
    }

    /// The JVM's options: collector, the Java 25 options, extra arguments, and exactly what the game will get.
    fn launch_options(&mut self, ui: &mut egui::Ui) {
        ui.separator();
        ui.horizontal(|ui| {
            ui.label(egui::RichText::new("Launch options").strong());
            let recommended = launch::LaunchOptions::default();
            if (self.settings.launch != recommended || !self.settings.extra_jvm_args.trim().is_empty())
                && ui.small_button("Back to recommended").clicked() {
                self.settings.launch = recommended;
                self.settings.extra_jvm_args.clear();
            }
        });
        let options = &mut self.settings.launch;
        ui.horizontal(|ui| {
            ui.label("Garbage collector");
            egui::ComboBox::from_id_salt("gc").selected_text(options.gc.label()).show_ui(ui, |ui| {
                for gc in launch::Gc::ALL {
                    ui.selectable_value(&mut options.gc, gc, gc.label()).on_hover_text(gc.about());
                }
            });
        });
        ui.label(egui::RichText::new(options.gc.about()).weak().small());
        ui.checkbox(&mut options.compact_headers, "Compact object headers")
            .on_hover_text("Java 25: objects take less memory, and the game runs a little faster");
        ui.checkbox(&mut options.string_dedup, "String deduplication")
            .on_hover_text("Equal text in memory is kept once: less memory for a little CPU time");
        ui.checkbox(&mut options.same_start, "Start with all of the memory (-Xms = -Xmx)")
            .on_hover_text("The heap never has to grow, so no stutter from resizing. With little free memory \
                            the game starts small anyway.");
        ui.horizontal(|ui| {
            ui.label("Extra arguments");
            ui.add(egui::TextEdit::singleline(&mut self.settings.extra_jvm_args).hint_text("none needed")
                .desired_width(250.0));
        });
        for warning in launch::warnings(&self.settings.extra_jvm_args) {
            ui.colored_label(egui::Color32::from_rgb(0xF2, 0x6D, 0x6D), egui::RichText::new(warning).small());
        }
        let flags = launch::jvm_flags(&self.settings, system::memory()).join(" ");
        ui.label(egui::RichText::new("The game starts with").weak().small());
        ui.add(egui::Label::new(egui::RichText::new(flags).monospace().small()).wrap());
    }

    fn news_tab(&mut self, ui: &mut egui::Ui) {
        let news = self.status.lock().unwrap().news.clone();
        egui::ScrollArea::vertical().max_height(ui.available_height() - 30.0).show(ui, |ui| {
            ui.label(news.as_deref().unwrap_or("Loading ..."));
        });
        if ui.link("All releases").clicked() {
            open(&format!("https://github.com/{}/releases", install::CLIENT_REPO));
        }
    }
}

fn open(target: &str) {
    #[cfg(windows)]
    let _ = std::process::Command::new("explorer").arg(target).spawn();
    #[cfg(not(windows))]
    let _ = std::process::Command::new("xdg-open").arg(target).spawn();
}

impl eframe::App for App {
    fn ui(&mut self, ui: &mut egui::Ui, _frame: &mut eframe::Frame) {
        let ctx = &ui.ctx().clone();
        let (busy, running, close) = {
            let mut s = self.status.lock().unwrap();
            if let Some(account) = s.account.take() {
                self.settings.add_account(account);
                let _ = self.settings.save(&self.home);
            }
            (s.busy, s.running, s.close && s.running)
        };
        if close || self.status.lock().unwrap().exit {
            ctx.send_viewport_cmd(egui::ViewportCommand::Close);
        }
        let dropped: Vec<PathBuf> = ctx.input(|i| i.raw.dropped_files.iter().map(|f| f.path().to_path_buf()).collect());
        for jar in dropped {
            self.add_optifine(&jar);
        }
        if self.optifine.is_none() && self.optifine_auto && !running {
            if self.optifine_checked.elapsed() >= Duration::from_secs(2) {
                self.optifine_checked = std::time::Instant::now();
                self.optifine_download = optifine::in_downloads();
                if let Some(jar) = self.optifine_download.clone() {
                    self.add_optifine(&jar);
                }
            }
            ctx.request_repaint_after(Duration::from_secs(2));
        }
        egui::CentralPanel::default().show(ui, |ui| {
            ui.horizontal(|ui| {
                ui.heading(egui::RichText::new("Corvid").size(28.0).strong());
                ui.heading(egui::RichText::new("Client").size(28.0).color(ACCENT));
            });
            self.banners(ui, ctx, busy);
            if !self.settings.setup_done {
                ui.separator();
                self.setup(ui, ctx, busy);
            } else {
                ui.horizontal(|ui| {
                    for (tab, name) in [(Tab::Play, "Play"), (Tab::Accounts, "Accounts"), (Tab::Settings, "Settings"), (Tab::News, "News")] {
                        ui.selectable_value(&mut self.tab, tab, name);
                    }
                });
                ui.separator();
                match self.tab {
                    Tab::Play => self.play_tab(ui, ctx, busy, running),
                    Tab::Accounts => self.accounts_tab(ui, ctx, busy),
                    Tab::Settings => self.settings_tab(ui, ctx, busy),
                    Tab::News => self.news_tab(ui),
                }
            }
            let s = self.status.lock().unwrap();
            ui.with_layout(egui::Layout::bottom_up(egui::Align::LEFT), |ui| {
                if let Some(error) = &s.error {
                    ui.colored_label(egui::Color32::from_rgb(0xF2, 0x6D, 0x6D), error);
                }
                if busy && !running && !s.text.is_empty() {
                    ui.add(egui::ProgressBar::new(s.progress).text(&s.text));
                } else if !s.text.is_empty() {
                    ui.label(&s.text);
                }
            });
        });
        if busy {
            ctx.request_repaint_after(Duration::from_millis(200));
        }
    }

    fn on_exit(&mut self) {
        let _ = self.settings.save(&self.home);
    }
}

fn main() -> Result<()> {
    let args: Vec<String> = std::env::args().collect();
    if args.iter().any(|a| a == "--uninstall") {
        return installer::uninstall();
    }
    if args.iter().any(|a| a == "--play") {
        std::process::exit(headless(&args)?);
    }
    let options = eframe::NativeOptions {
        viewport: egui::ViewportBuilder::default().with_title(TITLE).with_inner_size([520.0, 430.0]).with_resizable(false),
        ..Default::default()
    };
    eframe::run_native(TITLE, options, Box::new(|cc| Ok(Box::new(App::new(cc)))))
        .map_err(|e| anyhow::anyhow!("{e}"))
        .context("cannot open the launcher window")
}
