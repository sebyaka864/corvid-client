#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

mod auth;
mod install;
mod java;
mod launch;
mod net;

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
        let tab = if settings.accounts.is_empty() { Tab::Accounts } else { Tab::Play };
        App { home, settings, status, tab, new_name: String::new() }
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

    fn settings_tab(&mut self, ui: &mut egui::Ui, busy: bool) {
        ui.add_enabled_ui(!busy, |ui| {
            egui::Grid::new("settings").num_columns(2).spacing([12.0, 8.0]).show(ui, |ui| {
                ui.label("Memory");
                ui.add(egui::Slider::new(&mut self.settings.memory_mb, 2048..=16384).step_by(512.0).suffix(" MB"));
                ui.end_row();
                ui.label("Java");
                ui.add(egui::TextEdit::singleline(&mut self.settings.java_path).hint_text("found automatically")
                    .desired_width(260.0));
                ui.end_row();
                ui.label("JVM arguments");
                ui.add(egui::TextEdit::singleline(&mut self.settings.extra_jvm_args).hint_text("none").desired_width(260.0));
                ui.end_row();
                ui.label("Microsoft app ID");
                ui.add(egui::TextEdit::singleline(&mut self.settings.microsoft_client_id).hint_text("Azure client ID")
                    .desired_width(260.0));
                ui.end_row();
            });
            ui.checkbox(&mut self.settings.close_on_start, "Close the launcher when the game starts");
            if ui.button("Save").clicked() {
                let _ = self.settings.save(&self.home);
            }
        });
        ui.add_space(10.0);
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
        if close {
            ctx.send_viewport_cmd(egui::ViewportCommand::Close);
        }
        egui::CentralPanel::default().show(ui, |ui| {
            ui.horizontal(|ui| {
                ui.heading(egui::RichText::new("Corvid").size(28.0).strong());
                ui.heading(egui::RichText::new("Client").size(28.0).color(ACCENT));
            });
            ui.horizontal(|ui| {
                for (tab, name) in [(Tab::Play, "Play"), (Tab::Accounts, "Accounts"), (Tab::Settings, "Settings"), (Tab::News, "News")] {
                    ui.selectable_value(&mut self.tab, tab, name);
                }
            });
            ui.separator();
            match self.tab {
                Tab::Play => self.play_tab(ui, ctx, busy, running),
                Tab::Accounts => self.accounts_tab(ui, ctx, busy),
                Tab::Settings => self.settings_tab(ui, busy),
                Tab::News => self.news_tab(ui),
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
