#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

mod auth;
mod browse;
mod cosmetics;
mod discord;
mod i18n;
mod install;
mod installer;
mod java;
mod launch;
mod net;
mod optifine;
mod ranks;
mod selfupdate;
mod servers;
mod system;

use std::collections::HashMap;
use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicBool, AtomicU32, Ordering};
use std::sync::{Arc, Mutex};
use std::time::Duration;

use anyhow::{Context, Result, bail};
use eframe::egui;

use auth::Account;
use browse::{Kind, Sort, Source};
use install::Home;
use launch::Settings;
use i18n::{tr, trf};

const TITLE: &str = "Corvid Client";
/// Launcher themes: the accent colour; the logo's red is turned to its hue.
const THEMES: [(&str, [u8; 3]); 7] = [("Red", [0xE5, 0x39, 0x35]), ("Blue", [0x1E, 0x88, 0xE5]), ("Green", [0x43, 0xA0, 0x47]),
    ("Purple", [0x8E, 0x24, 0xAA]), ("Orange", [0xFB, 0x8C, 0x00]), ("Pink", [0xD8, 0x1B, 0x60]), ("Cyan", [0x00, 0xAC, 0xC1])];
static ACCENT_RGB: AtomicU32 = AtomicU32::new(0xE53935);

fn accent() -> egui::Color32 {
    let c = ACCENT_RGB.load(Ordering::Relaxed);
    egui::Color32::from_rgb((c >> 16) as u8, (c >> 8) as u8, c as u8)
}

/// A theme is one of THEMES' names (older settings) or a picked colour, "#rrggbb".
fn theme_rgb(theme: &str) -> [u8; 3] {
    if let Some(c) = theme.strip_prefix('#').and_then(|h| u32::from_str_radix(h, 16).ok()).filter(|_| theme.len() == 7) {
        return [(c >> 16) as u8, (c >> 8) as u8, c as u8];
    }
    THEMES.iter().find(|t| t.0 == theme).map(|t| t.1).unwrap_or(THEMES[0].1)
}

fn hsv([r, g, b]: [u8; 3]) -> (f32, f32, f32) {
    let (r, g, b) = (r as f32 / 255.0, g as f32 / 255.0, b as f32 / 255.0);
    let (max, min) = (r.max(g).max(b), r.min(g).min(b));
    let d = max - min;
    let h = if d == 0.0 { 0.0 } else if max == r { 60.0 * ((g - b) / d).rem_euclid(6.0) } else if max == g { 60.0 * ((b - r) / d + 2.0) } else { 60.0 * ((r - g) / d + 4.0) };
    (h, if max == 0.0 { 0.0 } else { d / max }, max)
}

fn rgb(h: f32, s: f32, v: f32) -> [u8; 3] {
    let c = v * s;
    let x = c * (1.0 - ((h / 60.0).rem_euclid(2.0) - 1.0).abs());
    let (r, g, b) = match (h / 60.0) as u32 % 6 { 0 => (c, x, 0.0), 1 => (x, c, 0.0), 2 => (0.0, c, x), 3 => (0.0, x, c), 4 => (x, 0.0, c), _ => (c, 0.0, x) };
    let m = v - c;
    [((r + m) * 255.0).round() as u8, ((g + m) * 255.0).round() as u8, ((b + m) * 255.0).round() as u8]
}

/// A red picture (logo, background) turned to the theme's hue, its colour as saturated as the theme's: a grey or white
/// theme makes it grey. Brightness stays, so black and white stay.
fn themed(png: &[u8], theme: &str) -> image::RgbaImage {
    let mut image = image::load_from_memory_with_format(png, image::ImageFormat::Png).map(|i| i.to_rgba8()).unwrap_or_else(|_| image::RgbaImage::new(1, 1));
    let ((hue, sat, _), (red_hue, red_sat, _)) = (hsv(theme_rgb(theme)), hsv(THEMES[0].1));
    let (shift, scale) = (hue - red_hue, (sat / red_sat).min(1.0));
    if shift != 0.0 || scale != 1.0 {
        for p in image.pixels_mut() {
            let [r, g, b, a] = p.0;
            let (h, s, v) = hsv([r, g, b]);
            let [r, g, b] = rgb((h + shift).rem_euclid(360.0), s * scale, v);
            p.0 = [r, g, b, a];
        }
    }
    image
}
/// Light mode (Settings): light panels and dark text; the accent stays the theme colour.
static LIGHT: AtomicBool = AtomicBool::new(false);

fn light() -> bool {
    LIGHT.load(Ordering::Relaxed)
}

fn sidebar_bg() -> egui::Color32 {
    if light() { egui::Color32::from_rgb(0xE6, 0xE6, 0xEC) } else { egui::Color32::from_rgb(0x12, 0x12, 0x16) }
}

fn bg() -> egui::Color32 {
    if light() { egui::Color32::from_rgb(0xF3, 0xF3, 0xF6) } else { egui::Color32::from_rgb(0x1A, 0x1A, 0x20) }
}

fn card_bg() -> egui::Color32 {
    if light() { egui::Color32::WHITE } else { egui::Color32::from_rgb(0x24, 0x24, 0x2C) }
}

/// A grey given for the dark look; in light mode the same distance from the other end, so text keeps its contrast.
fn gray(n: u8) -> egui::Color32 {
    egui::Color32::from_gray(if light() { 255 - n } else { n })
}

/// Headings and names: white on dark, near black on light.
fn text_strong() -> egui::Color32 {
    if light() { egui::Color32::from_gray(20) } else { egui::Color32::WHITE }
}

/// Text on the accent colour: black on a light accent (yellow, white), white on a dark one.
fn on_accent() -> egui::Color32 {
    let c = accent();
    let luma = 0.299 * c.r() as f32 + 0.587 * c.g() as f32 + 0.114 * c.b() as f32;
    if luma > 160.0 { egui::Color32::from_gray(20) } else { egui::Color32::WHITE }
}

/// Windows draws the title bar: light or dark like the launcher.
fn title_bar() -> egui::SystemTheme {
    if light() { egui::SystemTheme::Light } else { egui::SystemTheme::Dark }
}

fn visuals() -> egui::Visuals {
    let mut visuals = if light() { egui::Visuals::light() } else { egui::Visuals::dark() };
    visuals.selection.bg_fill = accent();
    visuals.selection.stroke.color = on_accent();
    visuals.panel_fill = bg();
    visuals.window_fill = bg();
    visuals.hyperlink_color = if light() { accent() } else { egui::Color32::from_rgb(0xFF, 0x8A, 0x80) };
    for widget in [&mut visuals.widgets.noninteractive, &mut visuals.widgets.inactive, &mut visuals.widgets.hovered,
            &mut visuals.widgets.active, &mut visuals.widgets.open] {
        widget.corner_radius = egui::CornerRadius::same(8);
    }
    visuals.text_edit_bg_color = Some(bg());
    visuals.widgets.hovered.expansion = 1.0;
    visuals.widgets.active.expansion = 0.5;
    visuals
}
/// How long a hover or switch takes to settle: with an ease-out curve, long enough to see and short enough not to wait for.
const ANIMATION: f32 = 0.18;
const RED_TEXT: egui::Color32 = egui::Color32::from_rgb(0xF2, 0x6D, 0x6D);
const RESOLUTIONS: [(u32, u32); 6] = [(854, 480), (1280, 720), (1366, 768), (1600, 900), (1920, 1080), (2560, 1440)];
const WORDMARK: &[u8] = include_bytes!("../../mod/resources/pack.png");
const ART: &[u8] = include_bytes!("../art/background.png");
const PACK_FILE: &str = "§5!     §b§lggmen neo §7§l[§8§l16x§7§l]§0.zip";
const PACK_URL: &str = "https://github.com/sebyaka864/corvid-client/releases/download/pack-ggmen-neo/ggmen-neo-16x.zip";
const PACK_SHA1: &str = "5592fcfb1a8fca79bc99a95089cf5bf036c59250";
const ICON: &[u8] = include_bytes!("../art/icon.png");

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
    /// The client's newest releases: version and notes.
    news: Option<Result<Vec<(String, String)>, String>>,
    launcher_update: Option<install::Release>,
    /// A newer launcher already in this one's place, downloaded in the background: it opens next time.
    launcher_staged: Option<String>,
    /// Close the window: another launcher has started in this one's place.
    exit: bool,
    /// Hide or show the window again (the game started, the game closed).
    hide: bool,
    reveal: bool,
    /// The installer's download finished.
    setup_finished: bool,
    pings: HashMap<String, Result<servers::Status, String>>,
    /// Corvid games open now, as they tell ntfy.sh every five minutes.
    online: Option<usize>,
    /// Seconds played in all.
    played: u64,
    /// A test of the Discord presence is showing.
    presence_test: bool,
    /// The account's capes and skin, once loaded, and whose (UUID).
    wardrobe: Option<(String, cosmetics::Wardrobe)>,
}

type Shared = Arc<Mutex<Status>>;
type Report<'a> = &'a (dyn Fn(&str, f32) + Sync);

/// The mod browser's results, filled by worker threads.
#[derive(Default)]
struct Catalog {
    categories: Option<Result<Vec<browse::Category>, String>>,
    hits: Option<Result<Vec<browse::Hit>, String>>,
    loading: bool,
    /// Counts the searches: an answer to an older one (another source or kind) is thrown away.
    asked: u64,
    message: Option<String>,
    /// Results being installed and installed this session, by id: their button says so.
    installing: std::collections::HashSet<String>,
    installed: std::collections::HashSet<String>,
}

/// 1234567 as "1.2M", 45210 as "45k".
fn short_count(n: u64) -> String {
    match n {
        0..=999 => n.to_string(),
        1_000..=999_999 => format!("{}k", n / 1_000),
        _ => format!("{:.1}M", n as f64 / 1e6),
    }
}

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
    report(tr("Looking for updates"), 0.0);
    match &local.zip {
        Some(zip) => install::install_zip(home, zip, &version_of(zip))?,
        None => match install::latest_base(agent) {
            Ok(base) => {
                if home.installed_version().as_deref() != Some(base.version.as_str()) {
                    let file = home.path(&format!("cache/{}", base.file));
                    report(&trf("Downloading {0}", &[&format!("modern189 {}", base.version)]), 0.0);
                    net::download(agent, &net::Job::new(base.url.clone(), file.clone(), None))?;
                    if let Err(e) = selfupdate::verify(&file, &base) {
                        let _ = std::fs::remove_file(&file);
                        return Err(e);
                    }
                    install::install_zip(home, &file, &base.version)?;
                    let _ = std::fs::remove_file(&file);
                }
            }
            Err(e) if home.installed_version().is_some() => report(&trf("No update check ({0})", &[&e]), 0.0),
            Err(e) => return Err(e.context(trf("cannot reach GitHub to download {0}", &[&"modern189"]))),
        },
    }
    match &local.client {
        Some(jar) => install::install_client(home, jar)?,
        None => match install::latest_client(agent) {
            Ok(client) => {
                let installed_size = std::fs::metadata(home.game().join("mods").join(&client.file)).ok().map(|m| m.len());
                // A jar of the right version but the wrong size is a download cut short: fetched again.
                if install::client_installed(home).as_deref() != Some(client.version.as_str())
                        || client.size.is_some() && installed_size != client.size {
                    let file = home.path(&format!("cache/{}", client.file));
                    report(&trf("Downloading {0}", &[&format!("{TITLE} {}", client.version)]), 0.0);
                    net::download(agent, &net::Job::new(client.url.clone(), file.clone(), None))?;
                    if let Err(e) = selfupdate::verify(&file, &client) {
                        let _ = std::fs::remove_file(&file);
                        return Err(e);
                    }
                    install::install_client(home, &file)?;
                    let _ = std::fs::remove_file(&file);
                }
            }
            Err(e) if install::client_installed(home).is_some() => report(&trf("No update check ({0})", &[&e]), 0.0),
            Err(e) => return Err(e.context(trf("cannot reach GitHub to download {0}", &[&TITLE]))),
        },
    }
    Ok(())
}

/// Everything the game needs on disk: updates (unless turned off and already installed), libraries, assets, Java.
fn get_ready(home: &Home, settings: &Settings, local: &Local, report: Report) -> Result<(install::Plan, PathBuf)> {
    let agent = net::agent();
    let installed = home.installed_version().is_some() && install::client_installed(home).is_some();
    if settings.auto_update_game || !installed || local.zip.is_some() || local.client.is_some() {
        update(home, &agent, local, report)?;
    }
    let plan = install::prepare(home, &agent, report)?;
    let java = if !settings.java_path.trim().is_empty() {
        PathBuf::from(settings.java_path.trim())
    } else {
        match java::find(home) {
            Some(java) => java,
            None => java::download(home, &agent, report)?,
        }
    };
    Ok((plan, java))
}

const OFFLINE_NEEDS_MICROSOFT: &str = "Sign in with a Microsoft account that owns Minecraft first (Accounts): offline names \
    play only once the game is yours.";

/// Updates, fetches what is missing, signs in again and starts the game. The account comes back refreshed: a
/// Microsoft refresh token is single use, so the new one must be saved.
fn play(home: &Home, settings: &Settings, local: &Local, report: Report, extra: &[String], signed: &dyn Fn(&Account))
        -> Result<(std::process::Child, Account)> {
    let account = settings.account().cloned().context(tr("add an account first (Accounts)"))?;
    if !account.microsoft() && !settings.offline_allowed() {
        anyhow::bail!("{}", OFFLINE_NEEDS_MICROSOFT);
    }
    let (ready, signing) = std::thread::scope(|scope| {
        // Signing in is five requests to Microsoft and Xbox: made while the files are checked, not after.
        let signing = account.microsoft().then(|| scope.spawn(|| auth::refresh(&net::agent(), auth::CLIENT_ID, &account)));
        let ready = get_ready(home, settings, local, report);
        if signing.is_some() {
            report(tr("Signing in"), 1.0);
        }
        (ready, signing.map(|s| s.join().unwrap_or_else(|_| Err(anyhow::anyhow!("the sign-in stopped")))))
    });
    let account = match signing {
        Some(result) => {
            let account = result?;
            // Saved even if the game then fails to start: the old refresh token is used up.
            signed(&account);
            account
        }
        None => account,
    };
    let (plan, java) = ready?;
    report(tr("Starting the game"), 1.0);
    let child = launch::start(home, &java::windowless(&java), &plan, settings, &account, extra)?;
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
    let (mut child, account) = play(&home, &settings, &local, &report, &[], &|_| {})?;
    println!("[launcher] game started as {}, log: {}", account.name, launch::log_file(&home).display());
    Ok(child.wait()?.code().unwrap_or(1))
}

#[derive(PartialEq, Clone, Copy)]
enum Page {
    Home,
    Servers,
    Installed(Kind),
    Browse,
    Accounts,
    Settings,
}

const PAGES: [(Page, &str, &str); 8] = [(Page::Home, "home", "🏠"), (Page::Servers, "quick_play", "🖧"),
    (Page::Installed(Kind::Mod), "mods", "📦"), (Page::Installed(Kind::ResourcePack), "resource_packs", "🎨"),
    (Page::Installed(Kind::Shader), "shaders", "☀"), (Page::Browse, "discover", "🔍"), (Page::Accounts, "accounts", "👤"),
    (Page::Settings, "settings", "⚙")];

#[derive(PartialEq, Clone, Copy)]
enum SettingsTab {
    Game,
    General,
    Advanced,
}

struct App {
    home: Home,
    settings: Settings,
    saved: String,
    status: Shared,
    page: Page,
    settings_tab: SettingsTab,
    new_name: String,
    /// The skin to upload is the slim (Alex) model.
    slim_skin: bool,
    /// The installer's page: welcome, folder, installing.
    step: usize,
    /// This copy is the installer: it runs from outside the install folder, and only installs, repairs or uninstalls.
    setup: bool,
    /// The installer found the launcher already installed: it offers Repair and Uninstall.
    installed_here: bool,
    folder: String,
    optifine: Option<String>,
    optifine_checked: std::time::Instant,
    /// The Java the game would use, as the Advanced page's hint: finding it starts `java -version`, too slow for every frame.
    java_hint: std::cell::OnceCell<String>,
    /// When the servers were last pinged; they are pinged again each minute while shown.
    pinged: std::time::Instant,
    /// Off after Remove, so a jar still in Downloads does not come straight back.
    optifine_auto: bool,
    catalog: Arc<Mutex<Catalog>>,
    source: Source,
    kind: Kind,
    query: String,
    sort: Sort,
    category: Option<String>,
    all_categories: bool,
    server_name: String,
    server_address: String,
    /// The server row being edited on Quick play.
    editing: Option<usize>,
    reset_armed: bool,
    wordmark: Picture,
    icon: Picture,
    art: Picture,
    /// When the theme colour last changed, while its pictures are not redone yet: dragging in the picker redoes them
    /// once it rests, not every frame.
    theme_changed: Option<std::time::Instant>,
    /// The page shown last frame and when it came up: a new page fades and slides in.
    shown: (Page, SettingsTab, std::time::Instant),
    /// The status line's text and since when it shows: it fades out after a while.
    said: (String, std::time::Instant),
    /// Skin faces of Microsoft accounts by UUID; None while being fetched or when there is none.
    faces: Arc<Mutex<std::collections::HashMap<String, Option<egui::TextureHandle>>>>,
    /// Server icons by address, made from the ping's PNG once.
    icons: HashMap<String, Option<egui::TextureHandle>>,
    /// Cape and skin pictures by what they show; None when there is nothing to show.
    previews: HashMap<String, Option<egui::TextureHandle>>,
    /// The account whose capes and skin were asked for.
    wardrobe_asked: String,
    /// The license key being typed, the one in use, and the rank being given with it.
    license_text: String,
    license: Option<ranks::License>,
    gift_name: String,
    gift_rank: usize,
}


/// Release notes as paragraphs: Markdown headings and list items start one, wrapped lines join the one before.
fn paragraphs(notes: &str) -> Vec<String> {
    let mut out: Vec<String> = Vec::new();
    for line in notes.lines().map(str::trim) {
        if line.is_empty() {
            continue;
        }
        let line = line.replace("**", "").replace('`', "");
        if line.starts_with('#') || line.starts_with("- ") || line.starts_with("* ") || out.is_empty() {
            out.push(line.trim_start_matches('#').trim().to_string());
        } else if let Some(last) = out.last_mut() {
            last.push(' ');
            last.push_str(&line);
        }
    }
    out
}

fn valid_name(name: &str) -> bool {
    (3..=16).contains(&name.len()) && name.chars().all(|c| c.is_ascii_alphanumeric() || c == '_')
}

/// The theme's icon on the taskbar and on this launcher's shortcuts, from an .ico in the game folder.
fn theme_icon(home: &Home, theme: &str) {
    let image = themed(ICON, theme);
    installer::taskbar_icon(TITLE, &image);
    let dir = home.path("launcher-icons");
    let name: String = theme.chars().filter(|c| c.is_ascii_alphanumeric()).collect();
    let file = dir.join(format!("icon-{name}.ico"));
    std::thread::spawn(move || {
        let bytes = installer::ico(&image);
        if std::fs::read(&file).ok().as_deref() != Some(&bytes[..])
            && std::fs::create_dir_all(&dir).and_then(|_| std::fs::write(&file, &bytes)).is_err() {
            return;
        }
        if installer::theme_shortcuts(&file).is_ok() {
            for old in std::fs::read_dir(&dir).into_iter().flatten().flatten().map(|e| e.path()).filter(|p| p != &file) {
                let _ = std::fs::remove_file(old);
            }
        }
    });
}

/// The logo, wordmark or background in the theme's colour, made again at each size it is shown. The video card reads four
/// pixels of a picture and skips the rest, so one shrunk by it more than twice is jagged.
struct Picture {
    name: &'static str,
    /// Colours multiplied by alpha, so clear pixels do not darken the edges when it shrinks.
    full: image::RgbaImage,
    sizes: Mutex<HashMap<u32, egui::TextureHandle>>,
}

impl Picture {
    fn new(name: &'static str, png: &[u8], theme: &str) -> Picture {
        let mut full = themed(png, theme);
        for p in full.pixels_mut() {
            let [r, g, b, a] = p.0;
            p.0 = egui::Color32::from_rgba_unmultiplied(r, g, b, a).to_array();
        }
        Picture { name, full, sizes: Default::default() }
    }

    /// `width` pixels wide, or as it is when that is less.
    fn scaled(&self, width: u32) -> image::RgbaImage {
        let (w, h) = self.full.dimensions();
        if width >= w {
            return self.full.clone();
        }
        let height = (h as f32 * width as f32 / w as f32).round().max(1.0) as u32;
        let mut small = image::imageops::resize(&self.full, width.max(1), height, image::imageops::FilterType::CatmullRom);
        // The filter sharpens edges, which can leave a colour above its alpha: a bright speck.
        for p in small.pixels_mut() {
            let [r, g, b, a] = p.0;
            p.0 = [r.min(a), g.min(a), b.min(a), a];
        }
        small
    }

    fn at(&self, ctx: &egui::Context, width: u32) -> egui::TextureHandle {
        let mut sizes = self.sizes.lock().unwrap();
        // Dragging the window's edge asks for a new size every frame.
        if sizes.len() > 8 && !sizes.contains_key(&width) {
            sizes.clear();
        }
        sizes.entry(width).or_insert_with(|| {
            let i = self.scaled(width);
            ctx.load_texture(self.name, egui::ColorImage::from_rgba_premultiplied([i.width() as usize, i.height() as usize], i.as_raw()),
                egui::TextureOptions::LINEAR)
        }).clone()
    }

    /// The picture `width` points wide, on whole pixels.
    fn show(&self, ctx: &egui::Context, width: f32) -> egui::Image<'static> {
        let scale = ctx.pixels_per_point();
        let pixels = (width * scale).round();
        let texture = self.at(ctx, pixels as u32);
        let [w, h] = texture.size().map(|n| n as f32);
        egui::Image::new((texture.id(), egui::vec2(w, h))).fit_to_exact_size(egui::vec2(pixels, (pixels * h / w).round()) / scale)
    }
}

fn open(target: &str) {
    // Explorer does not open a path with '/' in it (home.path("logs/game.log") makes one).
    #[cfg(windows)]
    let _ = std::process::Command::new("explorer")
        .arg(if target.contains("://") { target.to_string() } else { target.replace('/', "\\") }).spawn();
    #[cfg(not(windows))]
    let _ = std::process::Command::new("xdg-open").arg(target).spawn();
}

/// Brings the launcher's window back from a worker thread (a hidden window gets no frames to do it itself).
#[cfg(windows)]
fn reveal_window() {
    #[link(name = "user32")]
    unsafe extern "system" {
        fn FindWindowW(class: *const u16, title: *const u16) -> *mut std::ffi::c_void;
        fn ShowWindow(window: *mut std::ffi::c_void, show: i32) -> i32;
        fn SetForegroundWindow(window: *mut std::ffi::c_void) -> i32;
    }
    let title: Vec<u16> = TITLE.encode_utf16().chain(Some(0)).collect();
    unsafe {
        let window = FindWindowW(std::ptr::null(), title.as_ptr());
        if !window.is_null() {
            ShowWindow(window, 9);
            SetForegroundWindow(window);
        }
    }
}

#[cfg(not(windows))]
fn reveal_window() {}

/// The main screen's size in pixels; large when unknown.
#[cfg(windows)]
fn screen_size() -> (f32, f32) {
    #[link(name = "user32")]
    unsafe extern "system" {
        fn GetSystemMetrics(index: i32) -> i32;
    }
    let (w, h) = unsafe { (GetSystemMetrics(0), GetSystemMetrics(1)) };
    if w <= 0 || h <= 0 { (f32::MAX, f32::MAX) } else { (w as f32, h as f32) }
}

#[cfg(not(windows))]
fn screen_size() -> (f32, f32) {
    (f32::MAX, f32::MAX)
}

fn toggle(ui: &mut egui::Ui, on: &mut bool, text: &str) -> egui::Response {
    ui.horizontal(|ui| {
        let size = egui::vec2(36.0, 20.0);
        let (rect, mut response) = ui.allocate_exact_size(size, egui::Sense::click());
        if response.clicked() {
            *on = !*on;
            response.mark_changed();
        }
        let t = smooth(ui.ctx(), response.id, *on);
        let fill = gray(70).lerp_to_gamma(accent(), t);
        ui.painter().rect_filled(rect, 10.0, fill);
        let x = egui::lerp((rect.left() + 10.0)..=(rect.right() - 10.0), t);
        let knob = egui::Color32::WHITE.lerp_to_gamma(on_accent(), t);
        ui.painter().circle_filled(egui::pos2(x, rect.center().y), 7.0, knob);
        let label = ui.add(egui::Label::new(text).sense(egui::Sense::click()));
        if label.clicked() {
            *on = !*on;
            response.mark_changed();
        }
        response
    }).inner
}

/// 0 to 1 as `on` changes, starting fast and settling softly.
fn smooth(ctx: &egui::Context, id: egui::Id, on: bool) -> f32 {
    ctx.animate_bool_with_easing(id, on, egui::emath::easing::cubic_out)
}

/// A value moving to `target` over `secs` along `curve` (from where it was when the target changed).
fn glide(ctx: &egui::Context, id: egui::Id, target: f32, secs: f32, curve: fn(f32) -> f32) -> f32 {
    let now = ctx.input(|i| i.time);
    let (from, to, start) = ctx.data_mut(|d| *d.get_temp_mut_or_insert_with(id, || (target, target, now)));
    let t = if secs <= 0.0 { 1.0 } else { ((now - start) as f32 / secs).clamp(0.0, 1.0) };
    let value = from + (to - from) * curve(t);
    if to != target {
        ctx.data_mut(|d| d.insert_temp(id, (value, target, now)));
        ctx.request_repaint();
    } else if t < 1.0 {
        ctx.request_repaint();
    }
    value
}

/// Cards come in one after another when a page opens: each fades in, 45 ms after the one before, without moving the layout.
fn card<R>(ui: &mut egui::Ui, add: impl FnOnce(&mut egui::Ui) -> R) -> R {
    let ctx = ui.ctx().clone();
    let (age, index) = ctx.data_mut(|d| {
        let age = d.get_temp::<f32>(egui::Id::new("page age")).unwrap_or(f32::MAX);
        let index = d.get_temp_mut_or_default::<u32>(egui::Id::new("card index"));
        *index += 1;
        (age, *index - 1)
    });
    let t = egui::emath::easing::cubic_out(((age - index as f32 * 0.045) / 0.22).clamp(0.0, 1.0));
    if t < 1.0 {
        ctx.request_repaint();
    }
    ui.scope(|ui| {
        ui.multiply_opacity(t);
        egui::Frame::new().fill(card_bg()).corner_radius(10.0).inner_margin(14.0).show(ui, |ui| {
            ui.set_width(ui.available_width());
            add(ui)
        }).inner
    }).inner
}

/// Paints `art` over `rect` like a cover image (cropped, never stretched, `zoom` times closer), `focus` the part kept in
/// view (0 to 1), then a shade from `left` to `right` alpha so text stays readable on it.
fn paint_art(ctx: &egui::Context, rect: egui::Rect, art: &Picture, focus: egui::Vec2, zoom: f32, radius: f32, left: u8, right: u8)
        -> egui::Shape {
    let (w, h) = art.full.dimensions();
    let (image, area) = (w as f32 / h as f32, rect.width() / rect.height());
    let (uw, vh) = if area > image { (1.0, image / area) } else { (area / image, 1.0) };
    let (uw, vh) = (uw / zoom, vh / zoom);
    let u0 = ((focus.x - uw / 2.0).max(0.0)).min(1.0 - uw);
    let v0 = ((focus.y - vh / 2.0).max(0.0)).min(1.0 - vh);
    let uv = egui::Rect::from_min_size(egui::pos2(u0, v0), egui::vec2(uw, vh));
    // It zooms, so not a copy for each size: the smallest half, quarter... that still has a pixel for each on the screen.
    let mut width = w;
    while (width / 2) as f32 >= rect.width() / uw * ctx.pixels_per_point() {
        width /= 2;
    }
    let image = egui::epaint::RectShape::filled(rect, radius, egui::Color32::WHITE).with_texture(art.at(ctx, width).id(), uv);
    // The shade has the picture's rounded corners (a square one showed dark corners past them), a fan from the middle.
    let mut shade = egui::Mesh::default();
    let colour = |x: f32| egui::Color32::from_black_alpha(
        (left as f32 + (right as f32 - left as f32) * ((x - rect.left()) / rect.width().max(1.0))).round() as u8);
    shade.colored_vertex(rect.center(), colour(rect.center().x));
    let r = radius.min(rect.width() / 2.0).min(rect.height() / 2.0);
    let corners = [(rect.right_bottom() - egui::vec2(r, r), 0.0), (rect.left_bottom() + egui::vec2(r, -r), 90.0),
        (rect.left_top() + egui::vec2(r, r), 180.0), (rect.right_top() + egui::vec2(-r, r), 270.0)];
    for (centre, start) in corners {
        for i in 0..=6 {
            let a = (start + 15.0 * i as f32).to_radians();
            let p = centre + egui::vec2(a.cos(), a.sin()) * r;
            shade.colored_vertex(p, colour(p.x));
        }
    }
    let n = shade.vertices.len() as u32;
    for i in 1..n {
        shade.add_triangle(0, i, if i + 1 < n { i + 1 } else { 1 });
    }
    egui::Shape::Vec(vec![image.into(), shade.into()])
}

/// Fast at first and settling softly, like the animations on Apple's systems.
fn quart_out(t: f32) -> f32 {
    1.0 - (1.0 - t).powi(4)
}

/// 29000 as "29.000".
fn thousands(n: i64) -> String {
    let digits = n.unsigned_abs().to_string();
    let mut out = String::new();
    for (i, c) in digits.chars().enumerate() {
        if i > 0 && (digits.len() - i) % 3 == 0 {
            out.push('.');
        }
        out.push(c);
    }
    if n < 0 { format!("-{out}") } else { out }
}

/// A cape or skin to choose: its picture over its name, outlined in the theme colour when chosen.
fn tile(ui: &mut egui::Ui, texture: Option<&egui::TextureHandle>, label: &str, selected: bool) -> egui::Response {
    let size = egui::vec2(88.0, 122.0);
    let (rect, response) = ui.allocate_exact_size(size, egui::Sense::click());
    let hover = ui.ctx().animate_bool_responsive(response.id, response.hovered());
    let chosen = ui.ctx().animate_bool_responsive(response.id.with("chosen"), selected);
    let painter = ui.painter();
    let fill = bg().lerp_to_gamma(card_bg(), 0.35 + 0.65 * hover).lerp_to_gamma(accent(), 0.12 * chosen);
    painter.rect_filled(rect, 12.0, fill);
    let edge = gray(255).gamma_multiply(0.06 + 0.08 * hover).lerp_to_gamma(accent(), chosen);
    painter.rect_stroke(rect, 12.0, egui::Stroke::new(1.0 + chosen, edge), egui::StrokeKind::Inside);
    let picture = egui::Rect::from_center_size(egui::pos2(rect.center().x, rect.top() + 48.0), egui::vec2(40.0, 72.0));
    painter.rect_filled(picture.expand2(egui::vec2(14.0, 6.0)), 8.0, bg().gamma_multiply(0.6));
    if chosen > 0.0 {
        let c = egui::pos2(rect.right() - 13.0, rect.top() + 13.0);
        painter.circle_filled(c, 8.0 * chosen, accent());
        painter.line(vec![c + egui::vec2(-3.5, 0.0), c + egui::vec2(-1.0, 2.5), c + egui::vec2(3.5, -2.5)],
            egui::Stroke::new(1.6, on_accent().gamma_multiply(chosen)));
    }
    match texture {
        Some(texture) => {
            let [w, h] = texture.size().map(|n| n as f32);
            let fit = egui::Rect::from_center_size(picture.center(), egui::vec2(w, h) * (picture.width() / w).min(picture.height() / h));
            painter.image(texture.id(), fit, egui::Rect::from_min_max(egui::pos2(0.0, 0.0), egui::pos2(1.0, 1.0)), egui::Color32::WHITE);
        }
        None => {
            // Nothing to wear: a crossed-out circle.
            let c = picture.center();
            painter.circle_stroke(c, 12.0, egui::Stroke::new(2.0, gray(130)));
            painter.line_segment([c + egui::vec2(-8.5, 8.5), c + egui::vec2(8.5, -8.5)], egui::Stroke::new(2.0, gray(130)));
        }
    }
    let text = if label.chars().count() > 13 { format!("{}…", label.chars().take(12).collect::<String>()) } else { label.to_string() };
    painter.text(egui::pos2(rect.center().x, rect.bottom() - 16.0), egui::Align2::CENTER_CENTER, text, egui::FontId::proportional(13.0),
        if selected { text_strong() } else { gray(190) });
    response.on_hover_cursor(egui::CursorIcon::PointingHand).on_hover_text(label)
}

fn heading(ui: &mut egui::Ui, text: &str) {
    ui.label(egui::RichText::new(text).size(17.0).strong().color(text_strong()));
}

impl App {
    fn new(cc: &eframe::CreationContext<'_>) -> App {
        let ctx = &cc.egui_ctx;
        let home = Home::locate();
        let settings = Settings::load(&home);
        let [r, g, b] = theme_rgb(&settings.theme);
        ACCENT_RGB.store(u32::from(r) << 16 | u32::from(g) << 8 | u32::from(b), Ordering::Relaxed);
        LIGHT.store(settings.light, Ordering::Relaxed);
        ctx.set_visuals(visuals());
        ctx.send_viewport_cmd(egui::ViewportCommand::SetTheme(title_bar()));
        let installed = (install::client_installed(&home), home.installed_version());
        let license = ranks::parse(&settings.license).ok();
        let mut settings = settings;
        let updated = !settings.seen_launcher.is_empty() && settings.seen_launcher != selfupdate::VERSION;
        settings.seen_launcher = selfupdate::VERSION.to_string();
        let text = if updated { format!("✔ Launcher {}", selfupdate::VERSION) } else { String::new() };
        let status = Arc::new(Mutex::new(Status { installed, played: launch::played(&home), text, ..Default::default() }));
        selfupdate::cleanup();
        let (news, repaint) = (status.clone(), ctx.clone());
        std::thread::spawn(move || {
            let url = format!("https://api.github.com/repos/{}/releases?per_page=10", install::CLIENT_REPO);
            let result = net::get_json(&net::agent(), &url).map(|list| {
                list.as_array().into_iter().flatten().take(6).map(|r| (
                    r["tag_name"].as_str().unwrap_or_default().trim_start_matches('v').to_string(),
                    r["body"].as_str().unwrap_or_default().replace('\r', ""),
                )).collect()
            }).map_err(|e| e.to_string());
            news.lock().unwrap().news = Some(result);
            repaint.request_repaint();
        });
        let (online, repaint) = (status.clone(), ctx.clone());
        std::thread::spawn(move || loop {
            if let Ok(count) = net::online_players(&net::agent()) {
                online.lock().unwrap().online = Some(count);
                repaint.request_repaint();
            }
            std::thread::sleep(Duration::from_secs(60));
        });
        let (updates, repaint) = (status.clone(), ctx.clone());
        let auto_update = settings.auto_update_launcher;
        let setup = cfg!(windows) && installer::dir_of(&settings.install_dir).is_some_and(|d| !installer::running_from(&d));
        // Checked again every ten minutes, so a launcher left open still finds a new release. With automatic updates it is
        // downloaded while this one keeps working, instead of making the player wait for it and a restart.
        // The installer (any copy outside the install folder) installs the newest launcher itself: it never updates.
        std::thread::spawn(move || loop {
            if setup {
                break;
            }
            if let Ok(Some(release)) = selfupdate::check(&net::agent()) {
                let version = release.version.clone();
                match auto_update.then(|| selfupdate::stage(&net::agent(), &release)) {
                    Some(Ok(_)) => updates.lock().unwrap().launcher_staged = Some(version),
                    Some(Err(e)) => {
                        let mut s = updates.lock().unwrap();
                        s.text = format!("Launcher {version}: {e:#}");
                        s.launcher_update = Some(release);
                    }
                    None => updates.lock().unwrap().launcher_update = Some(release),
                }
                repaint.request_repaint();
                break;
            }
            std::thread::sleep(std::time::Duration::from_secs(600));
        });
        let page = if settings.open_settings { Page::Settings } else { Page::Home };
        let folder = installer::dir_of(&settings.install_dir).map(|d| d.display().to_string()).unwrap_or_default();
        let installed_here = setup && installer::exe_in(&PathBuf::from(&folder)).is_file();
        let optifine = optifine::installed(&home);
        let mut app = App {
            saved: String::new(), status, page, settings_tab: SettingsTab::Game, new_name: String::new(), slim_skin: false,
            step: 0, folder, setup, installed_here, optifine, optifine_checked: std::time::Instant::now(), java_hint: Default::default(), pinged: std::time::Instant::now(), optifine_auto: true,
            catalog: Arc::new(Mutex::new(Catalog::default())), source: Source::Modrinth, kind: Kind::Mod,
            query: String::new(), sort: Sort::Popularity, category: None, all_categories: false,
            server_name: String::new(), server_address: String::new(), editing: None, reset_armed: false,
            license_text: String::new(), license, gift_name: String::new(), gift_rank: 0,
            wordmark: Picture::new("wordmark", WORDMARK, &settings.theme), icon: Picture::new("icon", ICON, &settings.theme),
            art: Picture::new("art", ART, &settings.theme), theme_changed: None, shown: (page, SettingsTab::Game, std::time::Instant::now()), said: (String::new(), std::time::Instant::now()), faces: Default::default(), icons: HashMap::new(), previews: HashMap::new(), wardrobe_asked: String::new(), home, settings,
        };
        app.settings.open_settings = false;
        app.ping_all(ctx);
        app
    }

    fn save(&mut self) {
        let _ = self.settings.save(&self.home);
        self.saved = serde_json::to_string(&self.settings).unwrap_or_default();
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
                // An update changes the installed versions before the game starts, not only when it ends.
                let installed = (install::client_installed(&home), home.installed_version());
                let mut s = status.lock().unwrap();
                s.text = text.to_string();
                s.progress = progress;
                s.installed = installed;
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

    fn ping_all(&self, ctx: &egui::Context) {
        for server in self.settings.servers.clone() {
            let (status, ctx) = (self.status.clone(), ctx.clone());
            std::thread::spawn(move || {
                let result = servers::ping(&server.address).map_err(|e| e.to_string());
                status.lock().unwrap().pings.insert(server.address.clone(), result);
                ctx.request_repaint();
            });
        }
    }

    /// Starts the game, straight onto `server` for quick play.
    fn start_game(&mut self, ctx: &egui::Context, server: Option<String>) {
        if let Some(address) = &server {
            self.settings.last_server = address.clone();
        }
        self.save();
        let settings = self.settings.clone();
        let mut extra = Vec::new();
        let (mut width, mut height) = (settings.width, settings.height);
        if settings.maximized {
            if let Some(size) = ctx.input(|i| i.viewport().monitor_size) {
                // The monitor's size comes in points; the game's window is in pixels.
                let size = size * ctx.pixels_per_point();
                width = size.x as u32;
                height = (size.y as u32).saturating_sub(60);
            }
        }
        extra.extend(["--width".into(), width.to_string(), "--height".into(), height.to_string()]);
        if settings.fullscreen {
            extra.push("--fullscreen".into());
        }
        let ctx2 = ctx.clone();
        self.spawn(ctx, move |home, status, report| {
            if let Some(address) = &server {
                let (host, port) = servers::resolve(address);
                extra.extend(["--server".into(), host, "--port".into(), port.to_string()]);
            }
            let (mut child, account) = play(home, &settings, &Local::default(), report, &extra,
                &|account| status.lock().unwrap().account = Some(account.clone()))?;
            {
                let mut s = status.lock().unwrap();
                s.account = Some(account.clone());
                s.running = true;
                s.text = trf("Playing as {0}", &[&account.name]);
                s.hide = settings.hide_on_launch;
            }
            ctx2.request_repaint();
            let started = std::time::Instant::now();
            let exit = child.wait()?;
            status.lock().unwrap().played = launch::add_played(home, started.elapsed().as_secs());
            if settings.quit_on_close {
                std::process::exit(0);
            }
            if settings.hide_on_launch && settings.show_on_close {
                reveal_window();
                status.lock().unwrap().reveal = true;
            }
            report("", 0.0);
            if !exit.success() {
                match launch::crash_reason(home) {
                    Some(reason) => bail!("{}", trf("the game crashed: {0}", &[&reason])),
                    None => bail!("{}", trf("the game stopped with code {0}; see the log", &[&exit.code().unwrap_or(-1)])),
                }
            }
            Ok(())
        });
    }

    fn sign_in(&mut self, ctx: &egui::Context) {
        let client_id = auth::CLIENT_ID;
        self.spawn(ctx, move |_, status, report| {
            let agent = net::agent();
            report(tr("Signing in with Microsoft"), 0.0);
            let code = auth::device_code(&agent, client_id)?;
            status.lock().unwrap().device = Some((code.user_code.clone(), code.verification_uri.clone()));
            open(&code.verification_uri);
            let account = auth::finish(&agent, client_id, &code)?;
            report(&trf("Signed in as {0}", &[&account.name]), 1.0);
            status.lock().unwrap().account = Some(account);
            Ok(())
        });
    }

    /// Signs the account in again (its token may be old), then uploads a skin or shares a cape (None: takes it away).
    fn cosmetic(&self, ctx: &egui::Context, account: Account, skin: Option<(Vec<u8>, bool)>, cape: Option<Option<Vec<u8>>>) {
        self.spawn(ctx, move |home, status, report| {
            let agent = net::agent();
            report(tr("Signing in"), 0.2);
            let account = auth::refresh(&agent, auth::CLIENT_ID, &account)?;
            status.lock().unwrap().account = Some(account.clone());
            if let Some((png, slim)) = skin {
                report(tr("Uploading the skin"), 0.6);
                cosmetics::upload_skin(&agent, &account, &png, slim)?;
                let wardrobe = cosmetics::wardrobe(&agent, &account)?;
                status.lock().unwrap().wardrobe = Some((account.uuid.clone(), wardrobe));
                report(tr("Skin changed: everyone sees it from your next join"), 1.0);
            }
            if let Some(png) = cape {
                report(tr("Sharing the cape"), 0.6);
                cosmetics::share_cape(&agent, &account, png.as_deref())?;
                let local = home.game().join("config/corvid/cape.png");
                match &png {
                    Some(png) => {
                        std::fs::create_dir_all(local.parent().unwrap())?;
                        std::fs::write(&local, png)?;
                    }
                    None => {
                        let _ = std::fs::remove_file(&local);
                    }
                }
                report(if png.is_some() { tr("Cape shared: Corvid players see it within about half an hour") } else { tr("Cape taken away") }, 1.0);
            }
            Ok(())
        });
    }

    /// Loads the account's capes and skin, or first wears one of its Minecraft capes (Some(None): none) and has the game show it.
    fn mojang_cape(&self, ctx: &egui::Context, account: Account, wear: Option<Option<String>>) {
        self.spawn(ctx, move |home, status, report| {
            let agent = net::agent();
            report(tr("Signing in"), 0.2);
            let account = auth::refresh(&agent, auth::CLIENT_ID, &account)?;
            status.lock().unwrap().account = Some(account.clone());
            if let Some(id) = &wear {
                report(tr("Changing your Minecraft cape"), 0.6);
                cosmetics::wear_mojang_cape(&agent, &account, id.as_deref())?;
                cosmetics::choose_in_game(&home.game(), "minecraft")?;
            }
            report(tr("Loading your capes and skin"), 0.8);
            let wardrobe = cosmetics::wardrobe(&agent, &account)?;
            let text = if wear.is_some() { tr("Minecraft cape changed: everyone sees it from your next join").to_string() }
                else { trf("{0} Minecraft capes", &[&wardrobe.capes.len()]) };
            status.lock().unwrap().wardrobe = Some((account.uuid.clone(), wardrobe));
            report(&text, 1.0);
            Ok(())
        });
    }

    /// Opens OptiFine's cape editor in the browser, signed in as this account.
    fn optifine_editor(&self, ctx: &egui::Context, account: Account) {
        let browser = ctx.clone();
        self.spawn(ctx, move |_, status, report| {
            let agent = net::agent();
            report(tr("Signing in"), 0.3);
            let account = auth::refresh(&agent, auth::CLIENT_ID, &account)?;
            status.lock().unwrap().account = Some(account.clone());
            report(tr("Opening OptiFine's cape editor"), 0.7);
            let url = cosmetics::optifine_editor(&agent, &account)?;
            browser.open_url(egui::OpenUrl::new_tab(url));
            report(tr("OptiFine's cape editor opened in your browser; the game shows the new cape after a restart"), 1.0);
            Ok(())
        });
    }

    fn update_launcher(&self, ctx: &egui::Context, release: install::Release) {
        self.spawn(ctx, move |_, status, report| {
            report(&trf("Downloading the launcher {0}", &[&release.version]), 0.3);
            selfupdate::apply(&net::agent(), &release)?;
            status.lock().unwrap().exit = true;
            Ok(())
        });
    }

    fn add_dropped(&mut self, path: &Path) {
        let name = path.file_name().map(|n| n.to_string_lossy().to_ascii_lowercase()).unwrap_or_default();
        let result = if name.contains("optifine") {
            optifine::add(&self.home, path).map(|n| trf("{0} added to mods", &[&n]))
        } else {
            browse::add_file(&self.home, path).map(|(kind, n)| trf("{0} added to {1}", &[&n, &kind.folder()]))
        };
        let mut s = self.status.lock().unwrap();
        match result {
            Ok(text) => {
                s.error = None;
                s.text = text;
            }
            Err(e) => s.error = Some(format!("{e:#}")),
        }
        drop(s);
        self.optifine = optifine::installed(&self.home);
    }


    fn wizard(&mut self, ui: &mut egui::Ui, ctx: &egui::Context) {
        let full = ui.max_rect();
        let alpha = if self.step == 0 { 70 } else { 170 };
        ui.painter().add(paint_art(ui.ctx(), ui.ctx().content_rect(), &self.art, egui::vec2(0.5, 0.4), 1.0, 0.0, alpha, alpha));
        let bottom = egui::Rect::from_min_max(egui::pos2(full.left() + 24.0, full.bottom() - 60.0),
                                              egui::pos2(full.right() - 24.0, full.bottom() - 20.0));
        let body = egui::Rect::from_min_max(full.min + egui::vec2(60.0, 40.0), egui::pos2(full.right() - 60.0, bottom.top()));
        let lang = i18n::index(&self.settings.language);
        let mut next = false;
        let mut back = false;
        let mut uninstall = false;
        let failed = self.step == 2 && { let s = self.status.lock().unwrap(); !s.busy && s.error.is_some() };
        ui.scope_builder(egui::UiBuilder::new().max_rect(body), |ui| match self.step {
            0 if self.installed_here => {
                ui.vertical_centered(|ui| {
                    ui.add_space(body.height() * 0.18);
                    let width = (body.width() * 0.5).min(420.0);
                    ui.add(self.wordmark.show(ui.ctx(), width));
                    ui.add_space(18.0);
                    ui.label(egui::RichText::new(i18n::t(lang, "installed_title")).size(22.0).color(gray(210)));
                    ui.add_space(6.0);
                    ui.label(egui::RichText::new(i18n::t(lang, "installed_about")).weak());
                    ui.add_space(18.0);
                    ui.horizontal(|ui| {
                        ui.add_space((ui.available_width() - 260.0).max(0.0) / 2.0);
                        let repair = egui::Button::new(egui::RichText::new(i18n::t(lang, "repair")).color(on_accent()).size(15.0))
                            .fill(accent()).min_size(egui::vec2(120.0, 36.0));
                        if ui.add(repair).clicked() {
                            self.step = 1;
                            next = true;
                        }
                        ui.add_space(20.0);
                        uninstall = ui.add(egui::Button::new(egui::RichText::new(i18n::t(lang, "uninstall")).size(15.0))
                            .min_size(egui::vec2(120.0, 36.0))).clicked();
                    });
                });
            }
            0 => {
                ui.vertical_centered(|ui| {
                    ui.add_space(body.height() * 0.22);
                    ui.label(egui::RichText::new(i18n::t(lang, "welcome")).size(26.0).color(gray(210)));
                    ui.add_space(14.0);
                    let width = (body.width() * 0.7).min(560.0);
                    ui.add(self.wordmark.show(ui.ctx(), width));
                });
            }
            1 => {
                ui.add_space(body.height() * 0.2);
                heading(ui, i18n::t(lang, "folder"));
                ui.label(egui::RichText::new(i18n::t(lang, "folder_about")).weak());
                ui.add_space(10.0);
                ui.horizontal(|ui| {
                    ui.add(egui::TextEdit::singleline(&mut self.folder).desired_width(body.width() - 130.0));
                    if ui.button(i18n::t(lang, "browse")).clicked() {
                        if let Some(dir) = rfd::FileDialog::new().set_directory(&self.folder).pick_folder() {
                            self.folder = dir.join("Corvid").display().to_string();
                        }
                    }
                });
            }
            _ => {
                ui.add_space(body.height() * 0.25);
                heading(ui, i18n::t(lang, "installing"));
                ui.label(egui::RichText::new(i18n::t(lang, "installing_about")).weak());
                ui.add_space(12.0);
                let s = self.status.lock().unwrap();
                ui.add(egui::ProgressBar::new(s.progress).text(egui::RichText::new(&s.text).color(text_strong())).fill(accent()));
                if let Some(error) = &s.error {
                    ui.colored_label(RED_TEXT, error);
                }
            }
        });
        ui.scope_builder(egui::UiBuilder::new().max_rect(bottom).layout(egui::Layout::left_to_right(egui::Align::Center)), |ui| {
            if self.step == 0 {
                egui::ComboBox::from_id_salt("language").selected_text(format!("🌐 {}", i18n::LANGUAGES[lang].1))
                    .show_ui(ui, |ui| {
                        for (code, name) in i18n::LANGUAGES {
                            ui.selectable_value(&mut self.settings.language, code.to_string(), name);
                        }
                    });
            } else if self.step == 1 || failed {
                back = ui.button(i18n::t(lang, "back")).clicked();
            }
            ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                if self.step < 2 && !(self.step == 0 && self.installed_here) {
                    let button = egui::Button::new(egui::RichText::new(i18n::t(lang, "next")).color(on_accent()).size(15.0))
                        .fill(accent()).min_size(egui::vec2(120.0, 36.0));
                    next = ui.add(button).clicked();
                }
            });
        });
        if uninstall {
            // The installed launcher removes itself (it asks first): its folder can only go once it is not running.
            if std::process::Command::new(installer::exe_in(&PathBuf::from(&self.folder))).arg("--uninstall").spawn().is_ok() {
                ctx.send_viewport_cmd(egui::ViewportCommand::Close);
            }
        }
        if back {
            self.step -= 1;
        }
        if next {
            self.step += 1;
            if self.step == 2 {
                self.run_install(ctx);
            }
        }
        let finished = std::mem::take(&mut self.status.lock().unwrap().setup_finished);
        if finished {
            self.settings.setup_done = true;
            self.settings.install_dir = self.folder.clone();
            let dir = PathBuf::from(&self.folder);
            if installer::running_from(&dir) || !cfg!(windows) {
                self.page = Page::Settings;
                self.save();
            } else {
                self.settings.open_settings = true;
                self.save();
                if std::process::Command::new(installer::exe_in(&dir)).spawn().is_ok() {
                    ctx.send_viewport_cmd(egui::ViewportCommand::Close);
                } else {
                    self.settings.open_settings = false;
                    self.page = Page::Settings;
                    self.save();
                }
            }
        }
    }

    fn run_install(&mut self, ctx: &egui::Context) {
        self.save();
        let (dir, settings) = (PathBuf::from(&self.folder), self.settings.clone());
        self.spawn(ctx, move |home, status, report| {
            report(tr("Installing the launcher"), 0.05);
            if cfg!(windows) {
                installer::install(&dir)?;
            }
            get_ready(home, &settings, &Local::default(), report)?;
            report(tr("done"), 1.0);
            status.lock().unwrap().setup_finished = true;
            Ok(())
        });
    }


    fn sidebar(&mut self, ui: &mut egui::Ui) {
        ui.add_space(18.0);
        ui.horizontal(|ui| {
            ui.add_space(14.0);
            ui.add(self.icon.show(ui.ctx(), 30.0));
            ui.label(egui::RichText::new("Corvid").size(20.0).strong().color(text_strong()));
        });
        ui.add_space(22.0);
        // The selected page's highlight slides to the clicked one; hovered pages light up and fade back.
        let highlight = ui.painter().add(egui::Shape::Noop);
        let mut target = None;
        for (page, key, glyph) in PAGES {
            let selected = self.page == page;
            let (rect, response) = ui.allocate_exact_size(egui::vec2(ui.available_width(), 40.0), egui::Sense::click());
            let rect = rect.shrink2(egui::vec2(10.0, 2.0));
            let hover = smooth(ui.ctx(), response.id.with("hover"), response.hovered() && !selected);
            ui.painter().rect_filled(rect, 8.0, card_bg().gamma_multiply(hover));
            if selected {
                target = Some(rect);
            }
            let color = gray(180).lerp_to_gamma(text_strong(), if selected { 1.0 } else { hover });
            ui.painter().text(rect.left_center() + egui::vec2(14.0 + 3.0 * hover, 0.0), egui::Align2::LEFT_CENTER,
                              format!("{glyph}  {}", tr(key)), egui::FontId::proportional(15.0), color);
            if response.clicked() {
                self.page = page;
            }
        }
        if let Some(rect) = target {
            let time = if self.settings.animations { 0.32 } else { 0.0 };
            let y = glide(ui.ctx(), egui::Id::new("sidebar highlight"), rect.top(), time, egui::emath::easing::cubic_out);
            let rect = rect.translate(egui::vec2(0.0, y - rect.top()));
            ui.painter().set(highlight, egui::Shape::Vec(vec![
                egui::Shape::rect_filled(rect, 8.0, accent().gamma_multiply(0.22)),
                egui::Shape::rect_filled(egui::Rect::from_min_size(rect.min + egui::vec2(0.0, 9.0), egui::vec2(3.0, 22.0)), 2.0, accent()),
            ]));
        }
        ui.with_layout(egui::Layout::bottom_up(egui::Align::Min), |ui| {
            ui.add_space(12.0);
            ui.horizontal(|ui| {
                ui.add_space(16.0);
                ui.label(egui::RichText::new(format!("Launcher {}", selfupdate::VERSION)).weak().small());
            });
        });
    }

    fn banners(&mut self, ui: &mut egui::Ui, ctx: &egui::Context, busy: bool) {
        let staged = self.status.lock().unwrap().launcher_staged.clone();
        if let Some(version) = &staged {
            ui.horizontal(|ui| {
                ui.label(egui::RichText::new(format!("Launcher {version}: {}", tr("launcher_ready"))).weak().small());
                if ui.add_enabled(!busy, egui::Button::new(tr("restart_now"))).clicked() {
                    match selfupdate::restart() {
                        Ok(()) => ctx.send_viewport_cmd(egui::ViewportCommand::Close),
                        Err(e) => self.status.lock().unwrap().text = format!("{e:#}"),
                    }
                }
            });
            ui.add_space(4.0);
        }
        // Once one is in place, the running launcher is the file aside: another update now could not move it again.
        let update = self.status.lock().unwrap().launcher_update.clone().filter(|_| staged.is_none());
        if staged.is_none() && selfupdate::updating() {
            card(ui, |ui| {
                ui.add(egui::ProgressBar::new(selfupdate::progress()).fill(accent())
                    .text(egui::RichText::new(format!("{} {:.0}%", tr("launcher_downloading"), selfupdate::progress() * 100.0)).color(text_strong())));
            });
            ui.add_space(8.0);
            ctx.request_repaint_after(Duration::from_millis(100));
        } else if let Some(release) = update {
            card(ui, |ui| {
                ui.horizontal(|ui| {
                    ui.colored_label(accent(), format!("Launcher {} ({})", release.version, selfupdate::VERSION))
                        .on_hover_text(&release.notes);
                    if ui.add_enabled(!busy, egui::Button::new(tr("update_now"))).clicked() {
                        self.update_launcher(ctx, release);
                    }
                });
            });
            ui.add_space(8.0);
        }
    }

    fn home_page(&mut self, ui: &mut egui::Ui, ctx: &egui::Context, busy: bool, running: bool) {
        let width = ui.available_width();
        let right = (width * 0.4).clamp(280.0, 330.0);
        ui.horizontal_top(|ui| {
            ui.allocate_ui(egui::vec2(width - right - 16.0, ui.available_height()), |ui| {
                ui.vertical(|ui| {
                    let installed = self.status.lock().unwrap().installed.clone();
                    let behind = ui.painter().add(egui::Shape::Noop);
                    let hero = egui::Frame::new().corner_radius(10.0).inner_margin(14.0).show(ui, |ui| {
                        // The picture behind is dark in both modes: the text on it stays light.
                        ui.style_mut().visuals = egui::Visuals { selection: ui.visuals().selection, ..egui::Visuals::dark() };
                        ui.set_width(ui.available_width());
                        if let Some(count) = self.status.lock().unwrap().online {
                            let corner = ui.max_rect().right_top();
                            let text = ui.painter().layout_no_wrap(trf("{0} online", &[&thousands(count as i64)]),
                                egui::FontId::proportional(13.0), egui::Color32::from_white_alpha(220));
                            let left = corner.x - text.size().x;
                            ui.painter().circle_filled(egui::pos2(left - 9.0, corner.y + text.size().y / 2.0), 4.0,
                                egui::Color32::from_rgb(80, 200, 120));
                            ui.painter().galley(egui::pos2(left, corner.y), text, egui::Color32::WHITE);
                        }
                        ui.add_space(26.0);
                        ui.add(self.wordmark.show(ctx, 300.0));
                        ui.add_space(16.0);
                        let label = if running { tr("playing") } else if busy { tr("wait") } else { tr("launch") };
                        let version = match &installed.0 {
                            Some(client) => format!("Corvid {client} · Minecraft 1.8.9"),
                            None => "Minecraft 1.8.9".into(),
                        };
                        let can = self.settings.account().is_some();
                        let enter = ctx.memory(|m| m.focused().is_none()) && ui.input(|i| i.key_pressed(egui::Key::Enter));
                        let enabled = !busy && can;
                        let (rect, play) = ui.allocate_exact_size(egui::vec2(ui.available_width(), 66.0),
                            if enabled { egui::Sense::click() } else { egui::Sense::hover() });
                        let play = play.on_hover_text(format!("Enter · modern189 {} · Forge 1.8.9 · Java 25",
                            installed.1.as_deref().unwrap_or("-")));
                        if enabled && play.hovered() {
                            ctx.set_cursor_icon(egui::CursorIcon::PointingHand);
                        }
                        let lift = smooth(ctx, play.id.with("lift"), enabled && play.hovered());
                        let painter = ui.painter();
                        painter.rect_filled(rect, 10.0, if enabled { accent() } else { accent().gamma_multiply(0.55) });
                        let mut top = rect;
                        top.set_bottom(rect.center().y);
                        painter.rect_filled(top, egui::CornerRadius { nw: 10, ne: 10, sw: 0, se: 0 },
                            egui::Color32::from_white_alpha((20.0 + 16.0 * lift) as u8));
                        painter.rect_stroke(rect, 10.0, egui::Stroke::new(1.0, egui::Color32::from_white_alpha(50)), egui::StrokeKind::Inside);
                        let title = egui::pos2(rect.center().x, rect.top() + 25.0);
                        // Drawn twice, a hair apart: the font has no bold weight.
                        for dx in [0.0, 0.8] {
                            painter.text(title + egui::vec2(dx, 0.0), egui::Align2::CENTER_CENTER, label.to_uppercase(),
                                egui::FontId::proportional(25.0), on_accent());
                        }
                        let line = painter.layout_no_wrap(version, egui::FontId::proportional(13.0), on_accent().gamma_multiply(0.85));
                        let (size, gap) = (15.0, 6.0);
                        let left = rect.center().x - (size + gap + line.size().x) / 2.0;
                        let middle = rect.top() + 49.0;
                        painter.circle(egui::pos2(left + size / 2.0, middle), size / 2.0 + 1.5, egui::Color32::from_black_alpha(120),
                            egui::Stroke::new(1.0, egui::Color32::from_white_alpha(90)));
                        self.icon.show(ctx, size).paint_at(ui, egui::Rect::from_center_size(egui::pos2(left + size / 2.0, middle), egui::vec2(size, size)));
                        painter.galley(egui::pos2(left + size + gap, middle - line.size().y / 2.0), line, on_accent());
                        // While getting ready the button fills with the progress, smoothed so it does not jump.
                        let progress = if busy && !running { self.status.lock().unwrap().progress } else { 0.0 };
                        let shown = glide(ctx, egui::Id::new("launch progress"), progress, if self.settings.animations { 0.4 } else { 0.0 },
                            egui::emath::easing::cubic_out);
                        if shown > 0.001 {
                            let mut fill = play.rect;
                            fill.set_right(fill.left() + fill.width() * shown.clamp(0.0, 1.0));
                            ui.painter().rect_filled(fill, 10.0, egui::Color32::from_white_alpha(38));
                        }
                        let glow = smooth(ctx, play.id.with("glow"), play.hovered() && !busy && can);
                        if glow > 0.0 {
                            for (grow, alpha) in [(2.0, 0.55), (5.0, 0.25), (9.0, 0.1)] {
                                ui.painter().rect_stroke(play.rect.expand(grow * glow), 10.0 + grow,
                                    egui::Stroke::new(2.0, accent().gamma_multiply(alpha * glow)), egui::StrokeKind::Outside);
                            }
                        }
                        if play.clicked() || enter && !busy && can {
                            self.start_game(ctx, None);
                        }
                        ui.horizontal(|ui| {
                            match self.settings.account().cloned() {
                                Some(account) => {
                                    match self.face(ctx, &account) {
                                        Some(face) => {
                                            ui.add(egui::Image::new(&face).fit_to_exact_size(egui::vec2(18.0, 18.0)).corner_radius(3.0));
                                            ui.label(egui::RichText::new(&account.name).strong());
                                        }
                                        None => {
                                            ui.label(egui::RichText::new(format!("👤 {}", account.name)).strong());
                                        }
                                    }
                                    let played = self.status.lock().unwrap().played;
                                    if played >= 60 {
                                        ui.label(egui::RichText::new(trf("· played {0}h {1}m", &[&(played / 3600), &format!("{:02}", played / 60 % 60)])).weak());
                                    }
                                }
                                None => {
                                    if ui.link(tr("no_account")).clicked() {
                                        self.page = Page::Accounts;
                                    }
                                }
                            }
                            ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                                match &self.optifine {
                                    Some(_) => {}
                                    None => {
                                        if ui.add_enabled(!busy, egui::Button::new(tr("Get OptiFine"))).clicked() {
                                            self.optifine_auto = true;
                                            open(optifine::PAGE);
                                        }
                                    }
                                }
                            });
                        });
                    });
                    ui.add_space(8.0);
                    ui.horizontal(|ui| {
                        let last = self.settings.last_server.clone();
                        if !last.is_empty() {
                            let name = self.settings.servers.iter().find(|s| s.address == last).map(|s| s.name.clone()).unwrap_or(last.clone());
                            if ui.add_enabled(!busy && self.settings.account().is_some(), egui::Button::new(trf("↻ Rejoin {0}", &[&name]))).clicked() {
                                self.start_game(ctx, Some(last));
                            }
                        }
                    });
                    let rect = hero.response.rect;
                    // The picture drifts slowly, as if the camera moved over the hills; still with Animations off or while playing.
                    let focus = if self.settings.animations && !running {
                        let t = ctx.input(|i| i.time) as f32;
                        ctx.request_repaint_after(Duration::from_millis(40));
                        egui::vec2(0.72 + 0.05 * (t * 0.07).sin(), 0.36 + 0.04 * (t * 0.05).cos())
                    } else {
                        egui::vec2(0.72, 0.36)
                    };
                    // Pointing at the picture (or the button on it) moves the camera in a little.
                    let closer = glide(ctx, egui::Id::new("hero zoom"), if ui.rect_contains_pointer(rect) { 1.0 } else { 0.0 },
                        if self.settings.animations { 0.38 } else { 0.0 }, quart_out);
                    ui.painter().set(behind, paint_art(ui.ctx(), rect, &self.art, focus, 1.12 + 0.07 * closer, 10.0, 210, 30));
                    ui.add_space(12.0);
                    card(ui, |ui| {
                        heading(ui, tr("news"));
                        ui.add_space(6.0);
                        let news = self.status.lock().unwrap().news.clone();
                        egui::ScrollArea::vertical().id_salt("news").max_height(ui.available_height() - 8.0).show(ui, |ui| {
                            match news {
                                None => {
                                    ui.spinner();
                                }
                                Some(Err(e)) => {
                                    ui.label(egui::RichText::new(e).weak());
                                }
                                Some(Ok(list)) => {
                                    for (i, (version, notes)) in list.into_iter().enumerate() {
                                        egui::CollapsingHeader::new(egui::RichText::new(format!("Corvid {version}")).strong().color(accent()))
                                            .id_salt(("news", i)).default_open(i == 0).show(ui, |ui| {
                                                for item in paragraphs(&notes) {
                                                    ui.label(egui::RichText::new(item).color(gray(200)));
                                                }
                                            });
                                        ui.add_space(4.0);
                                    }
                                }
                            }
                        });
                    });
                });
            });
            ui.add_space(16.0);
            ui.allocate_ui(egui::vec2(right, ui.available_height()), |ui| {
                ui.vertical(|ui| self.servers_widget(ui, ctx, busy, false));
            });
        });
    }

    fn servers_widget(&mut self, ui: &mut egui::Ui, ctx: &egui::Context, busy: bool, editable: bool) {
        card(ui, |ui| {
            ui.horizontal(|ui| {
                heading(ui, tr("servers"));
                ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                    if ui.button("⟳").on_hover_text(tr("refresh")).clicked() {
                        self.status.lock().unwrap().pings.clear();
                        self.icons.clear();
                        self.pinged = std::time::Instant::now();
                        self.ping_all(ctx);
                    }
                    if self.pinged.elapsed() >= Duration::from_secs(60) {
                        self.pinged = std::time::Instant::now();
                        self.ping_all(ctx);
                    }
                    ctx.request_repaint_after(Duration::from_secs(60));
                });
            });
            ui.add_space(6.0);
            let pings = self.status.lock().unwrap().pings.clone();
            let mut remove = None;
            let mut join = None;
            let mut edited = false;
            for (i, server) in self.settings.servers.clone().iter().enumerate() {
                let editing = editable && self.editing == Some(i);
                let row = egui::Id::new(("server row", i));
                let hover = smooth(ui.ctx(), row, ui.ctx().data(|d| d.get_temp::<bool>(row.with("was")).unwrap_or(false)));
                let frame = egui::Frame::new().fill(bg().lerp_to_gamma(card_bg().gamma_multiply(1.6), hover * 0.6))
                    .stroke(egui::Stroke::new(1.0, accent().gamma_multiply(0.5 * hover))).corner_radius(8.0).inner_margin(10.0).show(ui, |ui| {
                    ui.set_width(ui.available_width());
                    ui.horizontal(|ui| {
                        let icon = match pings.get(&server.address) {
                            Some(Ok(p)) => self.icons.entry(server.address.clone()).or_insert_with(|| p.icon.as_ref().and_then(|png| {
                                let i = image::load_from_memory_with_format(png, image::ImageFormat::Png).ok()?.to_rgba8();
                                Some(ui.ctx().load_texture(format!("server {}", server.address),
                                    egui::ColorImage::from_rgba_unmultiplied([i.width() as usize, i.height() as usize], i.as_raw()),
                                    egui::TextureOptions::LINEAR))
                            })).clone(),
                            _ => None,
                        };
                        let (square, _) = ui.allocate_exact_size(egui::vec2(34.0, 34.0), egui::Sense::hover());
                        match icon {
                            Some(icon) => {
                                ui.painter().image(icon.id(), square, egui::Rect::from_min_max(egui::pos2(0.0, 0.0), egui::pos2(1.0, 1.0)),
                                    egui::Color32::WHITE);
                            }
                            None => {
                                ui.painter().rect_filled(square, 6.0, card_bg());
                                let letter = server.name.chars().next().map(|c| c.to_uppercase().to_string()).unwrap_or_default();
                                ui.painter().text(square.center(), egui::Align2::CENTER_CENTER, letter, egui::FontId::proportional(16.0),
                                    gray(170));
                            }
                        }
                        if editing {
                            ui.vertical(|ui| {
                                let entry = &mut self.settings.servers[i];
                                ui.add(egui::TextEdit::singleline(&mut entry.name).hint_text(tr("server_name")).desired_width(220.0));
                                let address = ui.add(egui::TextEdit::singleline(&mut entry.address).hint_text(tr("server_address"))
                                    .desired_width(220.0));
                                let ok = !entry.name.trim().is_empty() && !entry.address.trim().is_empty();
                                let enter = address.lost_focus() && ui.input(|i| i.key_pressed(egui::Key::Enter));
                                if ui.add_enabled(ok, egui::Button::new(tr("done"))).clicked() || ok && enter {
                                    entry.name = entry.name.trim().to_string();
                                    entry.address = entry.address.trim().to_string();
                                    edited = true;
                                }
                            });
                            return;
                        }
                        // The buttons on the right keep their room; the name and status shorten with "…" instead of running under them.
                        let buttons = if editable { 300.0 } else { 66.0 };
                        let text_width = (ui.available_width() - buttons).max(60.0);
                        ui.allocate_ui(egui::vec2(text_width, 40.0), |ui| ui.vertical(|ui| {
                            ui.set_max_width(text_width);
                            ui.add(egui::Label::new(egui::RichText::new(&server.name).strong().color(text_strong())).truncate());
                            let line = match pings.get(&server.address) {
                                None => "…".to_string(),
                                Some(Ok(p)) => format!("{} · {} ms", thousands(p.online), p.ping_ms),
                                Some(Err(_)) => tr("offline").to_string(),
                            };
                            let color = match pings.get(&server.address) {
                                Some(Ok(p)) if p.ping_ms >= 250 => RED_TEXT,
                                Some(Ok(p)) if p.ping_ms >= 120 => egui::Color32::from_rgb(0xF2, 0xC9, 0x4C),
                                Some(Ok(_)) => egui::Color32::from_rgb(0x7C, 0xD9, 0x92),
                                Some(Err(_)) => RED_TEXT,
                                None => egui::Color32::GRAY,
                            };
                            ui.horizontal(|ui| {
                                let (dot, _) = ui.allocate_exact_size(egui::vec2(8.0, 8.0), egui::Sense::hover());
                                let pulse = if pings.contains_key(&server.address) { 1.0 } else {
                                    ui.ctx().request_repaint_after(Duration::from_millis(30));
                                    0.5 + 0.5 * (ui.input(|i| i.time) as f32 * 5.0).sin()
                                };
                                ui.painter().circle_filled(dot.center(), 4.0, color.gamma_multiply(pulse));
                                ui.add(egui::Label::new(egui::RichText::new(line).small().color(gray(170))).truncate());
                            });
                            if editable {
                                ui.add(egui::Label::new(egui::RichText::new(&server.address).small().weak()).truncate());
                            }
                        }));
                        ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                            if editable && ui.button(tr("remove")).clicked() {
                                remove = Some(i);
                            }
                            if editable && ui.button(tr("edit")).clicked() {
                                self.editing = Some(i);
                            }
                            if editable && ui.button(tr("copy")).on_hover_text(&server.address).clicked() {
                                ui.ctx().copy_text(server.address.clone());
                            }
                            let button = egui::Button::new(egui::RichText::new(tr("play")).color(on_accent())).fill(accent());
                            if ui.add_enabled(!busy && self.settings.account().is_some(), button).clicked() {
                                join = Some(server.address.clone());
                            }
                        });
                    });
                });
                let inside = ui.rect_contains_pointer(frame.response.rect);
                if inside != ui.ctx().data(|d| d.get_temp::<bool>(row.with("was")).unwrap_or(false)) {
                    ui.ctx().data_mut(|d| d.insert_temp(row.with("was"), inside));
                    ui.ctx().request_repaint();
                }
                ui.add_space(4.0);
            }
            if let Some(i) = remove {
                self.settings.servers.remove(i);
                self.editing = None;
            }
            if edited {
                self.editing = None;
                self.status.lock().unwrap().pings.clear();
                self.icons.clear();
                self.ping_all(ctx);
            }
            if let Some(address) = join {
                self.start_game(ctx, Some(address));
            }
            if !editable && ui.link(format!("+ {}", tr("add_server"))).clicked() {
                self.page = Page::Servers;
            }
        });
    }

    fn servers_page(&mut self, ui: &mut egui::Ui, ctx: &egui::Context, busy: bool) {
        egui::ScrollArea::vertical().show(ui, |ui| {
            card(ui, |ui| {
                heading(ui, tr("add_server"));
                ui.horizontal(|ui| {
                    ui.add(egui::TextEdit::singleline(&mut self.server_name).hint_text(tr("server_name")).desired_width(160.0));
                    let address = ui.add(egui::TextEdit::singleline(&mut self.server_address).hint_text(tr("server_address")).desired_width(220.0));
                    let enter = address.lost_focus() && ui.input(|i| i.key_pressed(egui::Key::Enter));
                    let ok = !self.server_name.trim().is_empty() && !self.server_address.trim().is_empty();
                    if ui.add_enabled(ok, egui::Button::new("+")).clicked() || ok && enter {
                        self.settings.servers.push(servers::Server {
                            name: self.server_name.trim().into(), address: self.server_address.trim().into() });
                        self.server_name.clear();
                        self.server_address.clear();
                        self.ping_all(ctx);
                    }
                });
            });
            ui.add_space(10.0);
            self.servers_widget(ui, ctx, busy, true);
        });
    }

    /// Browse: seby's pack first, then CurseForge and Modrinth.
    fn discover_page(&mut self, ui: &mut egui::Ui, ctx: &egui::Context) {
        {
            let c = self.catalog.lock().unwrap();
            let first = c.hits.is_none() && !c.loading;
            drop(c);
            if first {
                self.load_catalog(ctx, true);
            }
        }
        let pack = self.home.game().join("resourcepacks").join(PACK_FILE);
        card(ui, |ui| {
            ui.horizontal(|ui| {
                ui.label(egui::RichText::new("🎨 ggmen neo").strong());
                ui.label(egui::RichText::new(tr("Custom made 16x pack for this client")).weak());
                ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                    let label = if pack.exists() { tr("installed") } else { tr("install") };
                    if ui.add_enabled(!pack.exists(), egui::Button::new(label)).clicked() {
                        let (status, ctx2) = (self.status.clone(), ctx.clone());
                        status.lock().unwrap().text = trf("Downloading {0}", &[&"ggmen neo"]);
                        std::thread::spawn(move || {
                            let job = net::Job::new(PACK_URL, pack, Some(PACK_SHA1.into()));
                            status.lock().unwrap().text = match net::download(&net::agent(), &job) {
                                Ok(()) => trf("{0} is in Resource packs", &[&"ggmen neo"]),
                                Err(e) => format!("ggmen neo: {e:#}"),
                            };
                            ctx2.request_repaint();
                        });
                    }
                });
            });
        });
        ui.add_space(8.0);
        self.browse_page(ui, ctx);
    }

    fn installed_page(&mut self, ui: &mut egui::Ui, kind: Kind) {
        egui::ScrollArea::vertical().show(ui, |ui| {
            // Lights up in the theme colour, and breathes, while a file is dragged over the window.
            let dragging = ui.input(|i| !i.raw.hovered_files.is_empty());
            let lit = smooth(ui.ctx(), egui::Id::new("drop zone"), dragging);
            let breath = if dragging {
                ui.ctx().request_repaint();
                0.75 + 0.25 * (ui.input(|i| i.time) as f32 * 4.0).sin()
            } else { 1.0 };
            egui::Frame::new().fill(accent().gamma_multiply(0.12 * lit))
                .stroke(egui::Stroke::new(1.5 + lit, gray(70).lerp_to_gamma(accent(), lit * breath)))
                .corner_radius(10.0).inner_margin(18.0 + 6.0 * lit).show(ui, |ui| {
                    ui.set_width(ui.available_width());
                    ui.vertical_centered(|ui| {
                        ui.label(egui::RichText::new(format!("⬇  {}", tr("drop"))).size(15.0)
                            .color(gray(190).lerp_to_gamma(text_strong(), lit)));
                    });
                });
            ui.add_space(10.0);
            {
                let title = match kind {
                    Kind::Mod => tr("mods"),
                    Kind::ResourcePack => tr("resource_packs"),
                    Kind::Shader => tr("shaders"),
                };
                card(ui, |ui| {
                    ui.horizontal(|ui| {
                        heading(ui, title);
                        ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                            if ui.button("📂").clicked() {
                                let folder = self.home.game().join(kind.folder());
                                let _ = std::fs::create_dir_all(&folder);
                                open(&folder.display().to_string());
                            }
                        });
                    });
                    let files = browse::list(&self.home, kind);
                    if files.is_empty() {
                        ui.label(egui::RichText::new("—").weak());
                    }
                    ui.add_space(6.0);
                    for name in files {
                        let (rect, response) = ui.allocate_exact_size(egui::vec2(ui.available_width(), 32.0), egui::Sense::hover());
                        let hover = smooth(ui.ctx(), response.id.with("hover"), response.hovered());
                        ui.painter().rect_filled(rect, 6.0, bg().lerp_to_gamma(card_bg().gamma_multiply(1.6), hover * 0.6));
                        let shown = name.trim_end_matches(".jar").trim_end_matches(".zip");
                        ui.painter().text(rect.left_center() + egui::vec2(12.0 + 3.0 * hover, 0.0), egui::Align2::LEFT_CENTER, shown,
                            egui::FontId::proportional(14.0), gray(200).lerp_to_gamma(text_strong(), hover));
                        let cross = egui::Rect::from_center_size(rect.right_center() - egui::vec2(18.0, 0.0), egui::vec2(24.0, 24.0));
                        let x = ui.interact(cross, response.id.with("remove"), egui::Sense::click());
                        if hover > 0.0 {
                            let colour = if x.hovered() { RED_TEXT } else { gray(150) };
                            ui.painter().text(cross.center(), egui::Align2::CENTER_CENTER, "✕", egui::FontId::proportional(13.0), colour.gamma_multiply(hover));
                        }
                        if x.on_hover_text(tr("remove")).clicked() {
                            let _ = browse::remove(&self.home, kind, &name);
                            if name.to_ascii_lowercase().contains("optifine") {
                                self.optifine_auto = false;
                                self.optifine = None;
                            }
                        }
                        ui.add_space(3.0);
                    }
                });
                ui.add_space(8.0);
            }
        });
    }

    /// Fetches the categories (when the source or kind changed) and the results.
    fn load_catalog(&mut self, ctx: &egui::Context, categories: bool) {
        let (catalog, ctx) = (self.catalog.clone(), ctx.clone());
        let (source, kind, query, sort, category, key) = (self.source, self.kind, self.query.clone(), self.sort,
            self.category.clone(), launch::CURSEFORGE_KEY.to_string());
        let asked = {
            let mut c = catalog.lock().unwrap();
            c.loading = true;
            c.asked += 1;
            if categories {
                c.categories = None;
            }
            c.asked
        };
        // Still None when a second search overtook the one that was to fill it.
        let categories = categories || catalog.lock().unwrap().categories.is_none();
        std::thread::spawn(move || {
            let agent = net::agent();
            if categories {
                let list = browse::categories(&agent, source, kind, &key).map_err(|e| format!("{e:#}"));
                let mut c = catalog.lock().unwrap();
                if c.asked != asked {
                    return;
                }
                c.categories = Some(list);
            }
            let hits = browse::search(&agent, source, kind, &query, sort, category.as_deref(), &key).map_err(|e| format!("{e:#}"));
            let mut c = catalog.lock().unwrap();
            if c.asked != asked {
                return;
            }
            c.hits = Some(hits);
            c.loading = false;
            ctx.request_repaint();
        });
    }

    fn browse_page(&mut self, ui: &mut egui::Ui, ctx: &egui::Context) {
        let mut reload = None;
        ui.horizontal_top(|ui| {
            // Top-down explicitly: inside horizontal_top the filters would otherwise be laid out side by side.
            ui.allocate_ui_with_layout(egui::vec2(240.0, ui.available_height()), egui::Layout::top_down(egui::Align::Min), |ui| {
                egui::ScrollArea::vertical().id_salt("filters").show(ui, |ui| {
                    ui.set_width(232.0);
                    ui.horizontal(|ui| {
                        for (source, name) in [(Source::CurseForge, "CurseForge"), (Source::Modrinth, "Modrinth")] {
                            let selected = self.source == source;
                            let button = egui::Button::new(egui::RichText::new(name).strong().color(if selected { on_accent() } else { gray(200) }))
                                .fill(if selected { accent() } else { card_bg() }).stroke(egui::Stroke::NONE).corner_radius(8.0)
                                .min_size(egui::vec2(112.0, 34.0));
                            if ui.add(button).clicked() && !selected {
                                self.source = source;
                                self.category = None;
                                reload = Some(true);
                            }
                        }
                    });
                    ui.add_space(8.0);
                    for kind in Kind::ALL {
                        let name = match kind {
                            Kind::Mod => tr("mods"),
                            Kind::ResourcePack => tr("resource_packs"),
                            Kind::Shader => tr("shaders"),
                        };
                        if ui.selectable_label(self.kind == kind, name).clicked() && self.kind != kind {
                            self.kind = kind;
                            self.category = None;
                            reload = Some(true);
                        }
                    }
                    ui.add_space(10.0);
                    ui.label(egui::RichText::new(tr("categories")).strong());
                    let categories = self.catalog.lock().unwrap().categories.clone();
                    match categories {
                        None => {
                            ui.spinner();
                        }
                        Some(Err(e)) => {
                            ui.label(egui::RichText::new(e).small().color(RED_TEXT));
                        }
                        Some(Ok(list)) => {
                            let shown = if self.all_categories { list.len() } else { list.len().min(8) };
                            ui.horizontal_wrapped(|ui| {
                                ui.spacing_mut().item_spacing = egui::vec2(6.0, 6.0);
                                for c in list.iter().take(shown) {
                                    let selected = self.category.as_deref() == Some(c.id.as_str());
                                    let button = egui::Button::new(egui::RichText::new(&c.name).color(if selected { on_accent() } else { gray(200) }))
                                        .fill(if selected { accent() } else { card_bg() }).stroke(egui::Stroke::NONE).corner_radius(13.0)
                                        .min_size(egui::vec2(0.0, 28.0));
                                    if ui.add(button).clicked() {
                                        self.category = if selected { None } else { Some(c.id.clone()) };
                                        reload = Some(false);
                                    }
                                }
                            });
                            if list.len() > 8 {
                                let text = if self.all_categories { tr("view_less").to_string() }
                                           else { format!("{} ({})", tr("view_more"), list.len() - 8) };
                                if ui.link(text).clicked() {
                                    self.all_categories = !self.all_categories;
                                }
                            }
                        }
                    }
                    ui.add_space(10.0);
                    ui.label(egui::RichText::new("Minecraft 1.8.9").weak());
                    if self.kind == Kind::Mod {
                        ui.label(egui::RichText::new("Forge").weak());
                    }
                });
            });
            ui.add_space(12.0);
            ui.allocate_ui_with_layout(ui.available_size(), egui::Layout::top_down(egui::Align::Min), |ui| {
                ui.horizontal(|ui| {
                    let search = ui.add(egui::TextEdit::singleline(&mut self.query).hint_text(format!("🔍 {}", tr("search")))
                        .desired_width((ui.available_width() - 170.0).max(120.0)));
                    if search.lost_focus() && ui.input(|i| i.key_pressed(egui::Key::Enter)) {
                        reload = Some(false);
                    }
                    let before = self.sort;
                    egui::ComboBox::from_id_salt("sort").selected_text(tr(self.sort.key())).width(150.0).show_ui(ui, |ui| {
                        for sort in Sort::ALL {
                            ui.selectable_value(&mut self.sort, sort, tr(sort.key()));
                        }
                    });
                    if self.sort != before {
                        reload = Some(false);
                    }
                });
                ui.add_space(8.0);
                let (hits, loading, message) = {
                    let c = self.catalog.lock().unwrap();
                    (c.hits.clone(), c.loading, c.message.clone())
                };
                if let Some(message) = message {
                    ui.label(egui::RichText::new(message).color(accent()));
                }
                egui::ScrollArea::vertical().id_salt("hits").show(ui, |ui| {
                    // While loading: placeholder cards with a light sweeping across them.
                    if loading {
                        let t = ui.input(|i| i.time) as f32;
                        ctx.request_repaint();
                        for row in 0..5 {
                            let (rect, _) = ui.allocate_exact_size(egui::vec2(ui.available_width(), 64.0), egui::Sense::hover());
                            ui.painter().rect_filled(rect, 10.0, card_bg());
                            for (w, y, h) in [(0.35, 14.0, 12.0), (0.8, 36.0, 9.0)] {
                                let bar = egui::Rect::from_min_size(rect.min + egui::vec2(14.0, y), egui::vec2((rect.width() - 28.0) * w, h));
                                let sweep = ((t * 0.8 - row as f32 * 0.12).rem_euclid(1.6) - 0.3) * rect.width();
                                let near = 1.0 - ((bar.center().x - rect.left() - sweep).abs() / 220.0).min(1.0);
                                ui.painter().rect_filled(bar, 4.0, gray(52).lerp_to_gamma(gray(78), near));
                            }
                            ui.add_space(6.0);
                        }
                        return;
                    }
                    let (installing, installed) = {
                        let c = self.catalog.lock().unwrap();
                        (c.installing.clone(), c.installed.clone())
                    };
                    match hits {
                        Some(Err(e)) => {
                            ui.label(egui::RichText::new(e).color(RED_TEXT));
                        }
                        Some(Ok(list)) => {
                            for hit in list {
                                card(ui, |ui| {
                                    ui.horizontal(|ui| {
                                        ui.vertical(|ui| {
                                            ui.horizontal(|ui| {
                                                ui.label(egui::RichText::new(&hit.title).strong().color(text_strong()));
                                                ui.label(egui::RichText::new(format!("· {} · ⬇ {}", hit.author, short_count(hit.downloads))).small().weak());
                                            });
                                            ui.label(egui::RichText::new(&hit.description).color(gray(180)));
                                        });
                                        ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                                            if installed.contains(&hit.id) {
                                                ui.label(egui::RichText::new(format!("✔ {}", tr("installed"))).color(egui::Color32::from_rgb(0x7C, 0xD9, 0x92)));
                                            } else if installing.contains(&hit.id) {
                                                ui.spinner();
                                            } else if ui.add(egui::Button::new(egui::RichText::new(tr("install")).color(on_accent()))
                                                .fill(accent())).clicked() {
                                                self.install_hit(ctx, hit.clone());
                                            }
                                        });
                                    });
                                });
                                ui.add_space(6.0);
                            }
                        }
                        None => {}
                    }
                });
            });
        });
        if let Some(categories) = reload {
            self.load_catalog(ctx, categories);
        }
    }

    fn install_hit(&mut self, ctx: &egui::Context, hit: browse::Hit) {
        let (catalog, ctx, home) = (self.catalog.clone(), ctx.clone(), self.home.clone());
        let (source, kind, key) = (self.source, self.kind, launch::CURSEFORGE_KEY.to_string());
        catalog.lock().unwrap().installing.insert(hit.id.clone());
        std::thread::spawn(move || {
            let result = browse::install(&home, &net::agent(), source, kind, &hit.id, &key);
            let mut c = catalog.lock().unwrap();
            c.installing.remove(&hit.id);
            c.message = match result {
                Ok(_) => {
                    c.installed.insert(hit.id.clone());
                    None
                }
                Err(e) => Some(format!("{}: {e:#}", hit.title)),
            };
            ctx.request_repaint();
        });
    }

    fn accounts_page(&mut self, ui: &mut egui::Ui, ctx: &egui::Context, busy: bool) {
        egui::ScrollArea::vertical().show(ui, |ui| self.accounts_cards(ui, ctx, busy));
    }

    /// The account's skin face, fetched once in the background; None for offline accounts and until it arrives.
    fn face(&self, ctx: &egui::Context, account: &Account) -> Option<egui::TextureHandle> {
        if !account.microsoft() {
            return None;
        }
        let mut faces = self.faces.lock().unwrap();
        if let Some(face) = faces.get(&account.uuid) {
            return face.clone();
        }
        faces.insert(account.uuid.clone(), None);
        let (faces, ctx, uuid) = (self.faces.clone(), ctx.clone(), account.uuid.clone());
        std::thread::spawn(move || {
            if let Ok(face) = cosmetics::face(&net::agent(), &uuid) {
                let image = egui::ColorImage::from_rgba_unmultiplied([8, 8], face.as_raw());
                let texture = ctx.load_texture(format!("face {uuid}"), image, egui::TextureOptions::NEAREST);
                faces.lock().unwrap().insert(uuid, Some(texture));
                ctx.request_repaint();
            }
        });
        None
    }

    /// Each account a row to click: a letter avatar, the name, its kind; the chosen one in the theme colour.
    fn account_rows(&mut self, ui: &mut egui::Ui, busy: bool) {
        let mut remove = None;
        if self.settings.accounts.is_empty() {
            ui.label(egui::RichText::new(tr("Add an offline name or a Microsoft account.")).weak());
        }
        let accounts = self.settings.accounts.clone();
        for (i, account) in accounts.iter().enumerate() {
            let chosen = self.settings.selected == i;
            let face = self.face(ui.ctx(), account);
            let (rect, response) = ui.allocate_exact_size(egui::vec2(ui.available_width(), 46.0), egui::Sense::click());
            let cross = egui::Rect::from_center_size(rect.right_center() - egui::vec2(22.0, 0.0), egui::vec2(28.0, 28.0));
            let x = ui.interact(cross, response.id.with("remove"), egui::Sense::click());
            // The cross takes the pointer from the row: the row stays lit (and its cross shown) while either is hovered.
            let hover = smooth(ui.ctx(), response.id.with("hover"), response.hovered() || x.hovered());
            let pick = smooth(ui.ctx(), response.id.with("chosen"), chosen);
            let fill = bg().lerp_to_gamma(card_bg().gamma_multiply(1.6), hover * 0.6).lerp_to_gamma(accent().gamma_multiply(0.25), pick);
            ui.painter().rect_filled(rect, 8.0, fill);
            if pick > 0.0 {
                ui.painter().rect_stroke(rect, 8.0, egui::Stroke::new(1.5, accent().gamma_multiply(pick)), egui::StrokeKind::Inside);
            }
            let centre = rect.left_center() + egui::vec2(26.0, 0.0);
            if let Some(face) = &face {
                let square = egui::Rect::from_center_size(centre, egui::vec2(28.0, 28.0));
                ui.painter().rect_filled(square.expand(2.0), 6.0, accent().gamma_multiply(pick));
                ui.painter().image(face.id(), square, egui::Rect::from_min_max(egui::pos2(0.0, 0.0), egui::pos2(1.0, 1.0)), egui::Color32::WHITE);
            } else {
                ui.painter().circle_filled(centre, 15.0, accent().gamma_multiply(0.35 + 0.65 * pick));
                let letter = account.name.chars().next().map(|c| c.to_ascii_uppercase().to_string()).unwrap_or_default();
                ui.painter().text(centre, egui::Align2::CENTER_CENTER, letter, egui::FontId::proportional(16.0),
                    if pick > 0.5 { on_accent() } else { text_strong() });
            }
            ui.painter().text(rect.left_center() + egui::vec2(52.0, -7.0), egui::Align2::LEFT_CENTER, &account.name,
                egui::FontId::proportional(15.0), text_strong());
            ui.painter().text(rect.left_center() + egui::vec2(52.0, 10.0), egui::Align2::LEFT_CENTER,
                if account.microsoft() { "Microsoft" } else { "offline" }, egui::FontId::proportional(13.0), gray(150));
            if hover > 0.0 {
                let colour = if x.hovered() { RED_TEXT } else { gray(150) };
                if x.hovered() {
                    ui.painter().circle_filled(cross.center(), 13.0, RED_TEXT.gamma_multiply(0.15));
                }
                ui.painter().text(cross.center(), egui::Align2::CENTER_CENTER, "✕", egui::FontId::proportional(16.0), colour.gamma_multiply(hover));
            }
            if x.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() && !busy {
                remove = Some(i);
            } else if response.clicked() {
                self.settings.selected = i;
            }
            ui.add_space(4.0);
        }
        if let Some(i) = remove {
            self.settings.remove_account(i);
        }
    }

    fn accounts_cards(&mut self, ui: &mut egui::Ui, ctx: &egui::Context, busy: bool) {
        card(ui, |ui| {
            heading(ui, tr("accounts"));
            ui.add_space(6.0);
            self.account_rows(ui, busy);
        });
        ui.add_space(10.0);
        self.microsoft_card(ui, ctx, busy);
        ui.add_space(10.0);
        card(ui, |ui| {
            heading(ui, tr("Offline"));
            ui.label(egui::RichText::new(tr("Singleplayer and servers in offline mode.")).weak());
            ui.horizontal(|ui| {
                ui.add(egui::TextEdit::singleline(&mut self.new_name).hint_text(tr("Name")).char_limit(16).desired_width(160.0));
                let name = self.new_name.trim().to_string();
                let allowed = self.settings.offline_allowed();
                if ui.add_enabled(allowed && valid_name(&name), egui::Button::new("+")).clicked() {
                    self.settings.add_account(Account::offline(&name));
                    self.new_name.clear();
                }
            });
            if !self.settings.offline_allowed() {
                ui.label(egui::RichText::new(OFFLINE_NEEDS_MICROSOFT).weak());
            } else if !self.new_name.is_empty() && !valid_name(self.new_name.trim()) {
                ui.label(egui::RichText::new(tr("3 to 16 letters, digits or _")).weak());
            }
        });
        ui.add_space(10.0);
        card(ui, |ui| {
            heading(ui, tr("Skin and cape"));
            let account = self.settings.account().filter(|a| a.microsoft()).cloned();
            let Some(account) = account else {
                ui.label(egui::RichText::new(tr("Choose a Microsoft account above to change its skin and share a cape.")).weak());
                return;
            };
            ui.label(egui::RichText::new(trf("For {0}. Click one to use it. The skin changes everywhere.", &[&account.name])).weak());
            if self.wardrobe_asked != account.uuid && !busy {
                self.wardrobe_asked = account.uuid.clone();
                self.mojang_cape(ctx, account.clone(), None);
            }
            let wardrobe = self.status.lock().unwrap().wardrobe.clone().filter(|(uuid, _)| *uuid == account.uuid).map(|(_, w)| w);
            ui.add_space(8.0);
            self.cape_menu(ui, ctx, &account, wardrobe.as_ref(), busy);
            ui.add_space(12.0);
            self.skin_menu(ui, ctx, &account, wardrobe.as_ref(), busy);
        });
    }

    /// A picture made once for its key (which changes with what it shows).
    fn preview(&mut self, ctx: &egui::Context, key: String, make: impl FnOnce() -> Option<image::RgbaImage>) -> Option<egui::TextureHandle> {
        if let Some(texture) = self.previews.get(&key) {
            return texture.clone();
        }
        let texture = make().map(|i| ctx.load_texture(&key, egui::ColorImage::from_rgba_unmultiplied([i.width() as usize, i.height() as usize],
            i.as_raw()), egui::TextureOptions::NEAREST));
        self.previews.insert(key, texture.clone());
        texture
    }

    fn cape_menu(&mut self, ui: &mut egui::Ui, ctx: &egui::Context, account: &Account, wardrobe: Option<&cosmetics::Wardrobe>, busy: bool) {
        ui.label(egui::RichText::new(tr("Cape")).size(16.0).strong());
        let rgb = u32::from_str_radix(&self.settings.cape_color, 16).ok().filter(|_| self.settings.cape_color.len() == 6)
            .map(|c| [(c >> 16) as u8, (c >> 8) as u8, c as u8]).unwrap_or([0xE0, 0x30, 0x3C]);
        let yours_file = self.home.game().join("config/corvid/cape.png");
        let yours = std::fs::read(&yours_file).ok();
        let yours_key = format!("yours {}", yours.as_ref().map(|p| net::hex(&p[p.len().saturating_sub(16)..])).unwrap_or_default());
        let mut chosen: Option<&str> = None;
        let mut wear: Option<Option<String>> = None;
        let mut color_changed = false;
        ui.add_enabled_ui(!busy, |ui| {
            ui.horizontal_wrapped(|ui| {
                ui.spacing_mut().item_spacing = egui::vec2(10.0, 10.0);
                let corvid = self.preview(ctx, format!("corvid {rgb:?}"), || {
                    let image = cosmetics::corvid_cape(rgb);
                    Some(image::imageops::crop_imm(&image, 1, 1, 10, 16).to_image())
                });
                if tile(ui, corvid.as_ref(), "Corvid", self.settings.cape == "corvid").clicked() {
                    chosen = Some("corvid");
                }
                if let Some(png) = &yours {
                    let texture = self.preview(ctx, yours_key.clone(), || cosmetics::cape_front(png));
                    if tile(ui, texture.as_ref(), tr("Uploaded"), self.settings.cape == "yours").clicked() {
                        chosen = Some("yours");
                    }
                }
                if let Some(png) = wardrobe.and_then(|w| w.optifine.as_ref()) {
                    let texture = self.preview(ctx, format!("optifine {}", account.uuid), || cosmetics::cape_front(png));
                    if tile(ui, texture.as_ref(), "OptiFine", self.settings.cape == "optifine").clicked() {
                        chosen = Some("optifine");
                    }
                }
            });
            ui.add_space(8.0);
            ui.horizontal(|ui| {
                let mut picked = rgb;
                ui.label(tr("Colour"));
                if ui.color_edit_button_srgb(&mut picked).changed() {
                    color_changed = true;
                    self.settings.cape_color = format!("{:02X}{:02X}{:02X}", picked[0], picked[1], picked[2]);
                }
                ui.add_space(8.0);
                if ui.button(if yours.is_some() { tr("Upload another cape...") } else { tr("Upload...") }).clicked() {
                    if let Some(path) = rfd::FileDialog::new().add_filter("PNG", &["png"]).pick_file() {
                        match cosmetics::read_cape(&path) {
                            Ok(png) => {
                                self.cosmetic(ctx, account.clone(), None, Some(Some(png)));
                                chosen = Some("yours");
                            }
                            Err(e) => self.status.lock().unwrap().error = Some(e.to_string()),
                        }
                    }
                }
                if yours.is_some() && ui.button(tr("Remove uploaded cape")).clicked() {
                    self.cosmetic(ctx, account.clone(), None, Some(None));
                    if self.settings.cape == "yours" {
                        chosen = Some("corvid");
                    }
                }
                if ui.button(tr("OptiFine cape editor")).on_hover_text(tr("Change your OptiFine cape on optifine.net (needs a donor account there)")).clicked() {
                    self.optifine_editor(ctx, account.clone());
                }
            });
            ui.label(egui::RichText::new(tr("Uploaded capes show for Corvid players; a cape is any PNG, a cape texture or a picture.")).weak().small());
            if !wardrobe.is_some_and(|w| !w.capes.is_empty()) {
                return;
            }
            ui.add_space(12.0);
            ui.label(egui::RichText::new(tr("Minecraft capes")).size(14.0).strong());
            ui.add_space(4.0);
            ui.horizontal_wrapped(|ui| {
                ui.spacing_mut().item_spacing = egui::vec2(10.0, 10.0);
                for cape in wardrobe.map(|w| w.capes.as_slice()).unwrap_or_default() {
                    let texture = match &cape.png {
                        Some(png) => self.preview(ctx, format!("mojang {}", cape.id), || cosmetics::cape_front(png)),
                        None => None,
                    };
                    if tile(ui, texture.as_ref(), &cape.alias, self.settings.cape == "minecraft" && cape.active).clicked() {
                        wear = Some(Some(cape.id.clone()));
                    }
                }
                let none = self.settings.cape == "minecraft" && !wardrobe.unwrap().capes.iter().any(|c| c.active);
                if tile(ui, None, tr("None"), none).on_hover_text(tr("No Minecraft cape")).clicked() {
                    wear = Some(None);
                }
            });
        });
        if color_changed {
            let picked = u32::from_str_radix(&self.settings.cape_color, 16).unwrap_or(0);
            let _ = cosmetics::color_in_game(&self.home.game(), [(picked >> 16) as u8, (picked >> 8) as u8, picked as u8]);
            chosen = chosen.or(Some("corvid"));
        }
        if let Some(id) = wear {
            self.settings.cape = "minecraft".into();
            self.mojang_cape(ctx, account.clone(), Some(id));
        }
        if let Some(choice) = chosen {
            self.settings.cape = choice.into();
            if let Err(e) = cosmetics::choose_in_game(&self.home.game(), choice) {
                self.status.lock().unwrap().error = Some(format!("{e:#}"));
            }
        }
    }

    fn skin_menu(&mut self, ui: &mut egui::Ui, ctx: &egui::Context, account: &Account, wardrobe: Option<&cosmetics::Wardrobe>, busy: bool) {
        ui.label(egui::RichText::new(tr("Skin")).size(16.0).strong());
        let library = self.home.game().join("config/corvid/skins");
        let mut saved: Vec<std::path::PathBuf> = std::fs::read_dir(&library).into_iter().flatten().flatten().map(|e| e.path())
            .filter(|p| p.extension().is_some_and(|e| e.eq_ignore_ascii_case("png"))).collect();
        saved.sort();
        let mut upload: Option<(Vec<u8>, bool)> = None;
        let mut forget = None;
        ui.add_enabled_ui(!busy, |ui| {
            ui.horizontal_wrapped(|ui| {
                ui.spacing_mut().item_spacing = egui::vec2(10.0, 10.0);
                if let Some(w) = wardrobe {
                    if let Some(png) = &w.skin {
                        let texture = self.preview(ctx, format!("skin {} {}", account.uuid, png.len()), || cosmetics::skin_front(png, w.slim));
                        tile(ui, texture.as_ref(), tr("Current"), true);
                    }
                }
                for path in &saved {
                    let name = path.file_stem().map(|s| s.to_string_lossy().into_owned()).unwrap_or_default();
                    let slim = name.ends_with("-slim");
                    let Ok(png) = std::fs::read(path) else { continue };
                    let texture = self.preview(ctx, format!("saved {} {}", path.display(), png.len()), || cosmetics::skin_front(&png, slim));
                    let response = tile(ui, texture.as_ref(), name.trim_end_matches("-slim"), false)
                        .on_hover_text(tr("Click to wear it; right click to forget it"));
                    if response.clicked() {
                        upload = Some((png, slim));
                    } else if response.secondary_clicked() {
                        forget = Some(path.clone());
                    }
                }
            });
            ui.horizontal(|ui| {
                ui.radio_value(&mut self.slim_skin, false, tr("Classic arms"));
                ui.radio_value(&mut self.slim_skin, true, tr("Slim arms"));
                if ui.button(tr("Add skin...")).clicked() {
                    if let Some(path) = rfd::FileDialog::new().add_filter("PNG", &["png"]).pick_file() {
                        match cosmetics::read_skin(&path) {
                            Ok(png) => {
                                let stem = path.file_stem().map(|s| s.to_string_lossy().into_owned()).unwrap_or_else(|| "skin".into());
                                let file = library.join(format!("{}{}.png", stem.trim_end_matches("-slim"), if self.slim_skin { "-slim" } else { "" }));
                                if let Err(e) = std::fs::create_dir_all(&library).and_then(|_| std::fs::write(&file, &png)) {
                                    self.status.lock().unwrap().error = Some(trf("cannot keep the skin: {0}", &[&e]));
                                }
                                upload = Some((png, self.slim_skin));
                            }
                            Err(e) => self.status.lock().unwrap().error = Some(e.to_string()),
                        }
                    }
                }
            });
        });
        if let Some(path) = forget {
            let _ = std::fs::remove_file(path);
        }
        if let Some(skin) = upload {
            self.cosmetic(ctx, account.clone(), Some(skin), None);
        }
    }

    fn microsoft_card(&mut self, ui: &mut egui::Ui, ctx: &egui::Context, busy: bool) {
        card(ui, |ui| {
            heading(ui, "Microsoft");
            ui.label(egui::RichText::new(tr("Online servers (Hypixel and others) need it.")).weak());
            if ui.add_enabled(!busy, egui::Button::new(tr("Sign in with Microsoft"))).clicked() {
                self.sign_in(ctx);
            }
            if let Some((code, uri)) = self.status.lock().unwrap().device.clone() {
                ui.add_space(6.0);
                ui.horizontal(|ui| {
                    ui.label(trf("Open {0} and enter", &[&uri]));
                    ui.label(egui::RichText::new(&code).monospace().strong().size(18.0));
                    if ui.button(tr("copy")).clicked() {
                        ctx.copy_text(code.clone());
                    }
                });
            }
        });
    }

    fn settings_page(&mut self, ui: &mut egui::Ui, ctx: &egui::Context, busy: bool) {
        // Tabs as words with a line under the chosen one; the line slides (and stretches) to the one clicked.
        let mut under = None;
        ui.horizontal(|ui| {
            ui.spacing_mut().item_spacing.x = 22.0;
            for (tab, key) in [(SettingsTab::Game, "game_settings"), (SettingsTab::General, "general_settings"),
                               (SettingsTab::Advanced, "advanced")] {
                let chosen = self.settings_tab == tab;
                let label = egui::Label::new(egui::RichText::new(tr(key)).size(15.0)).sense(egui::Sense::click()).selectable(false);
                // The colour is drawn before this frame's hover is known: last frame's decides it.
                let id = egui::Id::new(("settings tab", key));
                let was = ctx.data(|d| d.get_temp::<bool>(id).unwrap_or(false));
                let light = smooth(ctx, id.with("light"), was || chosen);
                let response = ui.scope(|ui| {
                    ui.visuals_mut().override_text_color = Some(gray(150).lerp_to_gamma(text_strong(), light));
                    ui.add(label)
                }).inner;
                if response.hovered() != was {
                    ctx.data_mut(|d| d.insert_temp(id, response.hovered()));
                    ctx.request_repaint();
                }
                if response.clicked() {
                    self.settings_tab = tab;
                }
                if chosen {
                    under = Some(response.rect);
                }
            }
        });
        if let Some(rect) = under {
            let time = if self.settings.animations { 0.3 } else { 0.0 };
            let left = glide(ctx, egui::Id::new("tab line left"), rect.left(), time, egui::emath::easing::cubic_out);
            let right = glide(ctx, egui::Id::new("tab line right"), rect.right(), time * 0.8, egui::emath::easing::cubic_out);
            let y = rect.bottom() + 4.0;
            ui.painter().rect_filled(egui::Rect::from_min_max(egui::pos2(left, y), egui::pos2(right, y + 3.0)), 2.0, accent());
        }
        ui.add_space(12.0);
        egui::ScrollArea::vertical().show(ui, |ui| {
            ui.add_enabled_ui(!busy, |ui| match self.settings_tab {
                SettingsTab::Game => self.game_settings(ui),
                SettingsTab::General => self.general_settings(ui, ctx),
                SettingsTab::Advanced => self.advanced_settings(ui, ctx),
            });
        });
    }

    fn game_settings(&mut self, ui: &mut egui::Ui) {
        card(ui, |ui| {
            ui.horizontal(|ui| {
                heading(ui, &format!("🖵 {}", tr("resolution")));
                if ui.button("⟲").clicked() {
                    self.settings.width = 1280;
                    self.settings.height = 720;
                }
            });
            ui.label(egui::RichText::new(tr("resolution_about")).weak());
            ui.add_space(6.0);
            ui.horizontal(|ui| {
                egui::Frame::new().fill(bg()).corner_radius(8.0).inner_margin(egui::Margin::symmetric(10, 6)).show(ui, |ui| {
                    ui.horizontal(|ui| {
                        ui.label(egui::RichText::new("W").weak());
                        ui.add(egui::DragValue::new(&mut self.settings.width).range(320..=7680));
                        ui.label(egui::RichText::new("×").weak());
                        ui.label(egui::RichText::new("H").weak());
                        ui.add(egui::DragValue::new(&mut self.settings.height).range(240..=4320));
                    });
                });
                egui::ComboBox::from_id_salt("preset").selected_text(tr("preset")).show_ui(ui, |ui| {
                    for (pw, ph) in RESOLUTIONS {
                        if ui.selectable_label(self.settings.width == pw && self.settings.height == ph, format!("{pw} × {ph}")).clicked() {
                            self.settings.width = pw;
                            self.settings.height = ph;
                        }
                    }
                });
            });
            ui.add_space(6.0);
            let (full, max) = (tr("fullscreen"), tr("maximized"));
            toggle(ui, &mut self.settings.fullscreen, full);
            toggle(ui, &mut self.settings.maximized, max);
        });
        ui.add_space(10.0);
        card(ui, |ui| {
            heading(ui, tr("on_launch"));
            ui.horizontal(|ui| {
                let (keep, hide) = (tr("keep_open"), tr("hide"));
                ui.selectable_value(&mut self.settings.hide_on_launch, false, keep);
                ui.selectable_value(&mut self.settings.hide_on_launch, true, hide);
            });
            ui.add_space(4.0);
            let (quit, show) = (tr("quit_on_close"), tr("show_on_close"));
            toggle(ui, &mut self.settings.quit_on_close, quit);
            ui.add_enabled_ui(self.settings.hide_on_launch && !self.settings.quit_on_close, |ui| {
                toggle(ui, &mut self.settings.show_on_close, show);
            });
        });
    }

    fn general_settings(&mut self, ui: &mut egui::Ui, ctx: &egui::Context) {
        card(ui, |ui| {
            let lang = i18n::index(&self.settings.language);
            ui.horizontal(|ui| {
                ui.label(tr("language"));
                egui::ComboBox::from_id_salt("language").selected_text(i18n::LANGUAGES[lang].1).show_ui(ui, |ui| {
                    for (code, name) in i18n::LANGUAGES {
                        ui.selectable_value(&mut self.settings.language, code.to_string(), name);
                    }
                });
            });
            ui.horizontal(|ui| {
                ui.label(tr("theme"));
                let mut colour = theme_rgb(&self.settings.theme);
                if egui::color_picker::color_edit_button_srgb(ui, &mut colour).changed() {
                    let [r, g, b] = colour;
                    self.settings.theme = format!("#{r:02x}{g:02x}{b:02x}");
                    ACCENT_RGB.store(u32::from(r) << 16 | u32::from(g) << 8 | u32::from(b), Ordering::Relaxed);
                    ctx.set_visuals(visuals());
                    self.theme_changed = Some(std::time::Instant::now());
                }
            });
            if let Some(at) = self.theme_changed {
                if at.elapsed() < Duration::from_millis(150) {
                    ctx.request_repaint_after(Duration::from_millis(150));
                } else {
                    self.theme_changed = None;
                    let theme = self.settings.theme.clone();
                    self.wordmark = Picture::new("wordmark", WORDMARK, &theme);
                    self.icon = Picture::new("icon", ICON, &theme);
                    self.art = Picture::new("art", ART, &theme);
                    let i = themed(ICON, &theme);
                    ctx.send_viewport_cmd(egui::ViewportCommand::Icon(Some(Arc::new(egui::IconData {
                        width: i.width(), height: i.height(), rgba: i.into_raw() }))));
                    theme_icon(&self.home, &theme);
                    let file = self.home.game().join("config/corvid/theme-choice");
                    let _ = std::fs::create_dir_all(file.parent().unwrap()).and_then(|_| std::fs::write(&file, &theme));
                }
            }
            if toggle(ui, &mut self.settings.light, tr("light_mode")).changed() {
                LIGHT.store(self.settings.light, Ordering::Relaxed);
                ctx.set_visuals(visuals());
                ctx.send_viewport_cmd(egui::ViewportCommand::SetTheme(title_bar()));
            }
            ui.add_space(4.0);
            let keys = [tr("hardware"), tr("animations"), tr("auto_launcher"), tr("auto_game"), tr("discord")];
            toggle(ui, &mut self.settings.hardware_acceleration, keys[0]);
            if toggle(ui, &mut self.settings.animations, keys[1]).changed() {
                let time = if self.settings.animations { ANIMATION } else { 0.0 };
                ctx.all_styles_mut(|s| s.animation_time = time);
            }
            toggle(ui, &mut self.settings.auto_update_launcher, keys[2]);
            toggle(ui, &mut self.settings.auto_update_game, keys[3]);
            toggle(ui, &mut self.settings.discord, keys[4]);
        });
        if self.settings.discord {
            ui.add_space(10.0);
            card(ui, |ui| self.presence_settings(ui, ctx));
        }
        ui.add_space(10.0);
        card(ui, |ui| self.license_settings(ui, ctx));
        ui.add_space(10.0);
        card(ui, |ui| {
            ui.horizontal(|ui| {
                ui.label(format!("Launcher {}", selfupdate::VERSION));
                if ui.button(tr("refresh")).clicked() {
                    let (status, ctx) = (self.status.clone(), ctx.clone());
                    std::thread::spawn(move || {
                        let text = match selfupdate::check(&net::agent()) {
                            Ok(Some(release)) => {
                                let version = release.version.clone();
                                status.lock().unwrap().launcher_update = Some(release);
                                trf("Launcher {0} is out", &[&version])
                            }
                            Ok(None) => tr("The launcher is up to date").to_string(),
                            Err(e) => trf("Could not check: {0}", &[&e]),
                        };
                        status.lock().unwrap().text = text;
                        ctx.request_repaint();
                    });
                }
            });
            ui.add_space(6.0);
            let text = if self.reset_armed { tr("reset_sure") } else { tr("reset") };
            if ui.add(egui::Button::new(egui::RichText::new(text).color(RED_TEXT))).clicked() {
                if self.reset_armed {
                    let keep = (self.settings.accounts.clone(), self.settings.selected, self.settings.install_dir.clone(),
                                self.settings.language.clone(), self.settings.license.clone());
                    self.settings = Settings::default();
                    self.settings.setup_done = true;
                    (self.settings.accounts, self.settings.selected, self.settings.install_dir, self.settings.language,
                     self.settings.license) = keep;
                    self.reset_armed = false;
                    let [r, g, b] = theme_rgb(&self.settings.theme);
                    ACCENT_RGB.store(u32::from(r) << 16 | u32::from(g) << 8 | u32::from(b), Ordering::Relaxed);
                    LIGHT.store(self.settings.light, Ordering::Relaxed);
                    ctx.set_visuals(visuals());
                    ctx.send_viewport_cmd(egui::ViewportCommand::SetTheme(title_bar()));
                    self.theme_changed = Some(std::time::Instant::now());
                } else {
                    self.reset_armed = true;
                }
            }
        });
    }

    /// The license key box; with a developer's key also a row that gives a rank to a player.
    fn license_settings(&mut self, ui: &mut egui::Ui, ctx: &egui::Context) {
        heading(ui, tr("license"));
        ui.label(egui::RichText::new(tr("license_about")).weak());
        ui.add_space(6.0);
        if let Some(license) = &self.license {
            ui.label(egui::RichText::new(format!("✔ {} ({})", license.name, license.rank)).color(accent()));
        }
        ui.horizontal(|ui| {
            ui.add(egui::TextEdit::singleline(&mut self.license_text).password(true).hint_text("CORVID.…").desired_width(300.0));
            if ui.add_enabled(!self.license_text.trim().is_empty(), egui::Button::new(tr("activate"))).clicked() {
                match ranks::parse(&self.license_text) {
                    Ok(license) => {
                        self.settings.license = self.license_text.trim().to_string();
                        self.license_text.clear();
                        self.send_rank(ctx, license.activation());
                        self.license = Some(license);
                    }
                    Err(_) => self.status.lock().unwrap().text = tr("license_bad").into(),
                }
            }
        });
        if !self.license.as_ref().is_some_and(|l| l.can_give()) {
            return;
        }
        ui.add_space(8.0);
        ui.label(tr("gift"));
        ui.horizontal(|ui| {
            ui.add(egui::TextEdit::singleline(&mut self.gift_name).hint_text(tr("Name")).char_limit(16).desired_width(160.0));
            let shown = |rank: &'static str| if rank == "none" { tr("gift_none") } else { rank };
            egui::ComboBox::from_id_salt("gift").selected_text(shown(ranks::GIFTS[self.gift_rank])).show_ui(ui, |ui| {
                for (i, rank) in ranks::GIFTS.into_iter().enumerate() {
                    ui.selectable_value(&mut self.gift_rank, i, shown(rank));
                }
            });
            if ui.add_enabled(ranks::valid_name(&self.gift_name), egui::Button::new(tr("give"))).clicked() {
                let time = std::time::SystemTime::now().duration_since(std::time::UNIX_EPOCH).map_or(0, |d| d.as_secs() as i64);
                match self.license.as_ref().unwrap().gift(&self.gift_name, ranks::GIFTS[self.gift_rank], time) {
                    Ok(message) => {
                        self.send_rank(ctx, message);
                        self.gift_name.clear();
                    }
                    Err(e) => self.status.lock().unwrap().text = format!("{e:#}"),
                }
            }
        });
    }

    fn send_rank(&self, ctx: &egui::Context, message: String) {
        let (status, ctx) = (self.status.clone(), ctx.clone());
        std::thread::spawn(move || {
            let text = match ranks::post(&net::agent(), &message) {
                Ok(()) => tr("rank_sent").to_string(),
                Err(e) => trf("Could not check: {0}", &[&e]),
            };
            status.lock().unwrap().text = text;
            ctx.request_repaint();
        });
    }

    /// What Discord shows, a preview of it, and a test that shows it in Discord for a few seconds.
    fn presence_settings(&mut self, ui: &mut egui::Ui, ctx: &egui::Context) {
        heading(ui, "Discord Rich Presence");
        ui.label(egui::RichText::new(tr("{server}, {name} and {version} are filled in.")).weak().small());
        ui.add_space(6.0);
        let p = &mut self.settings.presence;
        egui::Grid::new("presence").num_columns(2).spacing([12.0, 6.0]).show(ui, |ui| {
            for (label, value, hint) in [("First line", &mut p.details, "Playing Minecraft 1.8.9"),
                                         ("In the menus", &mut p.state_menu, "In the menus"),
                                         ("On a server", &mut p.state_server, "On {server}"),
                                         ("Logo tooltip", &mut p.logo_text, "Corvid Client {version}"),
                                         ("Button text", &mut p.button_label, "none"),
                                         ("Button link", &mut p.button_url, "https://...")] {
                ui.label(tr(label));
                ui.add(egui::TextEdit::singleline(value).hint_text(hint).char_limit(128).desired_width(280.0));
                ui.end_row();
            }
        });
        toggle(ui, &mut p.show_server, tr("Show the server"));
        toggle(ui, &mut p.show_time, tr("Show the time played"));
        toggle(ui, &mut p.show_logo, tr("Show the logo"));
        if ui.button(tr("Defaults")).clicked() {
            *p = discord::Activity::default();
        }
        ui.add_space(8.0);
        let name = self.settings.account().map(|a| a.name.clone()).unwrap_or_else(|| "Steve".into());
        let version = self.status.lock().unwrap().installed.0.clone().unwrap_or_default();
        let context = discord::Context { server: Some("mc.hypixel.net"), name: &name, version: &version };
        let (first, second) = self.settings.presence.lines(&context);
        let p = &self.settings.presence;
        egui::Frame::new().fill(egui::Color32::from_rgb(0x23, 0x24, 0x28)).corner_radius(8.0).inner_margin(12.0).show(ui, |ui| {
            ui.label(egui::RichText::new("PLAYING A GAME").small().strong().color(egui::Color32::from_gray(170)));
            ui.horizontal(|ui| {
                if p.show_logo {
                    ui.add(self.icon.show(ui.ctx(), 56.0).corner_radius(8.0));
                }
                ui.vertical(|ui| {
                    ui.label(egui::RichText::new(TITLE).strong().color(egui::Color32::WHITE));
                    for line in [&first, &second] {
                        if !line.is_empty() {
                            ui.label(egui::RichText::new(line.as_str()).small().color(egui::Color32::from_gray(210)));
                        }
                    }
                    if p.show_time {
                        ui.label(egui::RichText::new("12:34 elapsed").small().color(egui::Color32::from_gray(210)));
                    }
                });
            });
            if !p.button_label.trim().is_empty() {
                ui.add_sized([ui.available_width(), 28.0], egui::Button::new(p.button_label.trim()));
            }
        });
        ui.add_space(6.0);
        ui.horizontal(|ui| {
            let ready = !launch::DISCORD_APP_ID.is_empty();
            let testing = self.status.lock().unwrap().presence_test;
            if ui.add_enabled(ready && !testing, egui::Button::new(tr("Show in Discord for 15 s"))).clicked() {
                let (settings, ctx2) = (self.settings.clone(), ctx.clone());
                let status = self.status.clone();
                status.lock().unwrap().presence_test = true;
                std::thread::spawn(move || {
                    let version = install::client_installed(&Home::locate()).unwrap_or_default();
                    let name = settings.account().map(|a| a.name.clone()).unwrap_or_else(|| "Steve".into());
                    let context = discord::Context { server: Some("mc.hypixel.net"), name: &name, version: &version };
                    let text = match discord::Presence::start(launch::DISCORD_APP_ID, &settings.presence, &context) {
                        Ok(presence) => {
                            std::thread::sleep(Duration::from_secs(15));
                            drop(presence);
                            tr("Discord presence test done").to_string()
                        }
                        Err(e) => format!("Discord: {e:#}"),
                    };
                    let mut s = status.lock().unwrap();
                    s.text = text;
                    s.presence_test = false;
                    ctx2.request_repaint();
                });
            }
            if !ready {
                ui.label(egui::RichText::new("Built without CORVID_DISCORD_APP_ID").weak().small());
            } else if testing {
                ui.label(egui::RichText::new(tr("Look at your Discord profile")).weak().small());
            }
        });
    }

    fn advanced_settings(&mut self, ui: &mut egui::Ui, ctx: &egui::Context) {
        card(ui, |ui| {
            heading(ui, tr("memory"));
            let memory = system::memory();
            let top = if memory.total_mb == 0 { 8192 } else { memory.total_mb.saturating_sub(1024).clamp(1024, 16384) };
            ui.spacing_mut().slider_width = (ui.available_width() - 120.0).clamp(200.0, 520.0);
            ui.add(egui::Slider::new(&mut self.settings.memory_mb, 1024..=top).step_by(256.0).suffix(" MB"));
            if memory.total_mb != 0 {
                ui.label(egui::RichText::new(trf("{0} GB used of {1} GB · recommended {2} GB", &[
                    &format!("{:.1}", memory.used_mb() as f32 / 1024.0), &format!("{:.1}", memory.total_mb as f32 / 1024.0),
                    &format!("{:.1}", memory.recommended_mb() as f32 / 1024.0)])).weak().small());
            }
            ctx.request_repaint_after(Duration::from_secs(2));
        });
        ui.add_space(10.0);
        card(ui, |ui| {
            egui::Grid::new("advanced").num_columns(2).spacing([12.0, 8.0]).show(ui, |ui| {
                ui.label("Java");
                let found = self.java_hint.get_or_init(|| java::found(&self.home).map(|(path, major)| format!("Java {major}: {}", path.display()))
                    .unwrap_or_else(|| tr("downloaded on first launch").into())).clone();
                ui.add(egui::TextEdit::singleline(&mut self.settings.java_path).hint_text(found).desired_width(300.0));
                ui.end_row();
            });
        });
        ui.add_space(10.0);
        card(ui, |ui| self.launch_options(ui));
        ui.add_space(10.0);
        ui.horizontal(|ui| {
            if ui.link(tr("Game folder")).clicked() {
                let _ = std::fs::create_dir_all(self.home.game());
                open(&self.home.game().display().to_string());
            }
            if ui.link(tr("Log")).clicked() {
                open(&launch::log_file(&self.home).display().to_string());
            }
            if ui.link(tr("Launcher folder")).clicked() {
                open(&self.home.0.display().to_string());
            }
        });
    }

    /// The JVM's options: collector, the Java 25 options, extra arguments, and exactly what the game will get.
    fn launch_options(&mut self, ui: &mut egui::Ui) {
        ui.horizontal(|ui| {
            heading(ui, tr("Launch options"));
            let recommended = launch::LaunchOptions::default();
            if (self.settings.launch != recommended || !self.settings.extra_jvm_args.trim().is_empty())
                && ui.button(tr("Back to recommended")).clicked() {
                self.settings.launch = recommended;
                self.settings.extra_jvm_args.clear();
            }
        });
        let options = &mut self.settings.launch;
        ui.horizontal(|ui| {
            ui.label(tr("Garbage collector"));
            egui::ComboBox::from_id_salt("gc").selected_text(options.gc.label()).show_ui(ui, |ui| {
                for gc in launch::Gc::ALL {
                    ui.selectable_value(&mut options.gc, gc, gc.label()).on_hover_text(gc.about());
                }
            });
        });
        ui.label(egui::RichText::new(options.gc.about()).weak().small());
        ui.checkbox(&mut options.compact_headers, tr("Compact object headers"))
            .on_hover_text(tr("Java 25: objects take less memory, and the game runs a little faster"));
        ui.checkbox(&mut options.string_dedup, tr("String deduplication"))
            .on_hover_text(tr("Equal text in memory is kept once: less memory for a little CPU time"));
        ui.checkbox(&mut options.all_memory, tr("Start with all of the memory (-Xms = -Xmx)"))
            .on_hover_text(tr("The heap never has to grow, so no stutter from resizing, but Task Manager shows all of it in use. With little free memory the game starts small anyway."));
        ui.horizontal(|ui| {
            ui.label(tr("Extra arguments"));
            ui.add(egui::TextEdit::singleline(&mut self.settings.extra_jvm_args).hint_text(tr("none needed")).desired_width(250.0));
        });
        for warning in launch::warnings(&self.settings.extra_jvm_args) {
            ui.colored_label(RED_TEXT, egui::RichText::new(warning).small());
        }
        let flags = launch::jvm_flags(&self.settings, system::memory()).join(" ");
        ui.label(egui::RichText::new(tr("The game starts with")).weak().small());
        ui.add(egui::Label::new(egui::RichText::new(flags).monospace().small()).wrap());
    }
}

impl eframe::App for App {
    fn ui(&mut self, ui: &mut egui::Ui, _frame: &mut eframe::Frame) {
        let ctx = &ui.ctx().clone();
        i18n::set_language(&self.settings.language);
        static ICON_SET: std::sync::Once = std::sync::Once::new();
        ICON_SET.call_once(|| theme_icon(&self.home, &self.settings.theme));
        let (busy, running, exit, hide, reveal) = {
            let mut s = self.status.lock().unwrap();
            if let Some(account) = s.account.take() {
                self.settings.signed_in(account);
            }
            (s.busy, s.running, s.exit, std::mem::take(&mut s.hide), std::mem::take(&mut s.reveal))
        };
        if exit {
            ctx.send_viewport_cmd(egui::ViewportCommand::Close);
        }
        if hide {
            ctx.send_viewport_cmd(egui::ViewportCommand::Visible(false));
        }
        if reveal {
            ctx.send_viewport_cmd(egui::ViewportCommand::Visible(true));
            ctx.send_viewport_cmd(egui::ViewportCommand::Focus);
        }
        let dropped: Vec<PathBuf> = ctx.input(|i| i.raw.dropped_files.iter().map(|f| f.path().to_path_buf()).collect());
        for path in dropped {
            self.add_dropped(&path);
        }
        if self.optifine.is_none() && self.optifine_auto && !running && self.settings.setup_done && !self.setup {
            if self.optifine_checked.elapsed() >= Duration::from_secs(2) {
                self.optifine_checked = std::time::Instant::now();
                if let Some(jar) = optifine::in_downloads() {
                    self.add_dropped(&jar);
                }
            }
            ctx.request_repaint_after(Duration::from_secs(2));
        }
        if self.settings.setup_done {
            let keys = [egui::Key::Num1, egui::Key::Num2, egui::Key::Num3, egui::Key::Num4, egui::Key::Num5, egui::Key::Num6,
                egui::Key::Num7, egui::Key::Num8];
            if ctx.memory(|m| m.focused().is_none()) && ctx.input_mut(|i| i.consume_key(egui::Modifiers::NONE, egui::Key::Escape)) {
                self.page = Page::Home;
            }
            for ((page, _, _), key) in PAGES.into_iter().zip(keys) {
                if ctx.input_mut(|i| i.consume_key(egui::Modifiers::CTRL, key)) {
                    self.page = page;
                }
            }
        }
        if !self.settings.setup_done || self.setup {
            egui::CentralPanel::default().show(ui, |ui| self.wizard(ui, ctx));
        } else {
            egui::Panel::left("sidebar").exact_size(200.0).resizable(false)
                .frame(egui::Frame::new().fill(sidebar_bg())).show(ui, |ui| self.sidebar(ui));
            egui::CentralPanel::default().frame(egui::Frame::new().fill(bg()).inner_margin(20.0)).show(ui, |ui| {
                self.banners(ui, ctx, busy);
                if (self.shown.0, self.shown.1) != (self.page, self.settings_tab) {
                    self.shown = (self.page, self.settings_tab, std::time::Instant::now());
                }
                let age = if self.settings.animations { self.shown.2.elapsed().as_secs_f32() } else { f32::MAX };
                ctx.data_mut(|d| {
                    d.insert_temp(egui::Id::new("page age"), age);
                    d.insert_temp(egui::Id::new("card index"), 0u32);
                });
                let t = egui::emath::easing::cubic_out((age / 0.2).min(1.0));
                if t < 1.0 {
                    ctx.request_repaint();
                }
                let height = ui.available_height() - 28.0;
                ui.allocate_ui(egui::vec2(ui.available_width(), height), |ui| {
                    ui.multiply_opacity(t);
                    match self.page {
                    Page::Home => self.home_page(ui, ctx, busy, running),
                    Page::Servers => self.servers_page(ui, ctx, busy),
                    Page::Installed(kind) => self.installed_page(ui, kind),
                    Page::Browse => self.discover_page(ui, ctx),
                    Page::Accounts => self.accounts_page(ui, ctx, busy),
                    Page::Settings => self.settings_page(ui, ctx, busy),
                    }
                });
                let s = self.status.lock().unwrap();
                ui.with_layout(egui::Layout::bottom_up(egui::Align::LEFT), |ui| {
                    if let Some(error) = &s.error {
                        ui.horizontal_wrapped(|ui| {
                            if ui.button(tr("Open log")).clicked() {
                                open(&launch::log_file(&self.home).display().to_string());
                            }
                            ui.colored_label(RED_TEXT, error);
                        });
                    } else if busy && !running && !s.text.is_empty() {
                        // The text runs over the bar and the empty track: the track's text colour, not the accent's.
                        ui.add(egui::ProgressBar::new(s.progress).text(egui::RichText::new(&s.text).color(text_strong())).fill(accent())
                            .animate(self.settings.animations));
                    } else if !s.text.is_empty() {
                        if self.said.0 != s.text {
                            self.said = (s.text.clone(), std::time::Instant::now());
                        }
                        // A toast in the corner: it slides up and fades in, stays six seconds, then sinks away.
                        let age = self.said.1.elapsed().as_secs_f32();
                        let shown = if self.settings.animations {
                            egui::emath::easing::cubic_out((age / 0.3).min(1.0)) * (1.0 - egui::emath::easing::cubic_in(((age - 6.0) / 0.4).clamp(0.0, 1.0)))
                        } else if age < 6.0 { 1.0 } else { 0.0 };
                        if shown > 0.0 {
                            egui::Area::new(egui::Id::new("toast")).order(egui::Order::Foreground).interactable(false)
                                .anchor(egui::Align2::RIGHT_BOTTOM, egui::vec2(-20.0, -20.0 + (1.0 - shown) * 28.0)).show(ctx, |ui| {
                                    ui.multiply_opacity(shown);
                                    let frame = egui::Frame::new().fill(card_bg()).corner_radius(10.0).inner_margin(egui::Margin { left: 18, right: 14, top: 10, bottom: 10 })
                                        .shadow(egui::epaint::Shadow { offset: [0, 4], blur: 16, spread: 0, color: egui::Color32::from_black_alpha(120) })
                                        .show(ui, |ui| {
                                            ui.set_max_width(360.0);
                                            ui.label(egui::RichText::new(&s.text).color(gray(225)));
                                        });
                                    let r = frame.response.rect;
                                    ui.painter().rect_filled(egui::Rect::from_min_size(r.min + egui::vec2(6.0, 9.0), egui::vec2(3.0, r.height() - 18.0)), 2.0, accent());
                                });
                            ctx.request_repaint_after(Duration::from_millis(if age < 0.35 || (6.0..6.5).contains(&age) { 16 } else { 500 }));
                        }
                    }
                });
            });
        }
        if self.settings.setup_done && serde_json::to_string(&self.settings).unwrap_or_default() != self.saved {
            self.save();
        }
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
    let settings = Settings::load(&Home::locate());
    let icon = Some(themed(ICON, &settings.theme)).map(|i| egui::IconData { width: i.width(), height: i.height(), rgba: i.into_raw() });
    let (screen_w, screen_h) = screen_size();
    let size = [940f32.min(screen_w * 0.85), 590f32.min(screen_h * 0.8)];
    let mut viewport = egui::ViewportBuilder::default().with_title(TITLE).with_inner_size(size)
        .with_min_inner_size([size[0].min(760.0), size[1].min(480.0)]).with_drag_and_drop(true);
    if let Some(icon) = icon {
        viewport = viewport.with_icon(icon);
    }
    let mut options = eframe::NativeOptions { viewport, centered: true, ..Default::default() };
    if !settings.hardware_acceleration {
        if let eframe::egui_wgpu::WgpuSetup::CreateNew(setup) = &mut options.wgpu_options.wgpu_setup {
            setup.native_adapter_selector = Some(Arc::new(|adapters, _| {
                adapters.iter().find(|a| a.get_info().device_type == eframe::wgpu::DeviceType::Cpu)
                    .or(adapters.first()).cloned().ok_or_else(|| "no graphics adapter".to_string())
            }));
        }
    }
    let animations = settings.animations;
    eframe::run_native(TITLE, options, Box::new(move |cc| {
        cc.egui_ctx.all_styles_mut(|s| {
            s.animation_time = if animations { ANIMATION } else { 0.0 };
            for (style, size) in [(egui::TextStyle::Small, 12.0), (egui::TextStyle::Body, 14.0), (egui::TextStyle::Button, 14.0),
                    (egui::TextStyle::Monospace, 13.0), (egui::TextStyle::Heading, 20.0)] {
                if let Some(font) = s.text_styles.get_mut(&style) {
                    font.size = size;
                }
            }
            s.spacing.item_spacing = egui::vec2(10.0, 7.0);
            s.spacing.button_padding = egui::vec2(14.0, 7.0);
            s.spacing.interact_size.y = 30.0;
        });
        Ok(Box::new(App::new(cc)))
    }))
        .map_err(|e| anyhow::anyhow!("{e}"))
        .context(tr("cannot open the launcher window"))
}

#[cfg(test)]
mod theme_tests {
    #[test]
    fn hue_round_trip_and_red_unchanged() {
        for c in [[0u8, 0, 0], [255, 255, 255], [229, 57, 53], [30, 136, 229], [12, 200, 90], [128, 128, 128]] {
            let (h, s, v) = super::hsv(c);
            let back = super::rgb(h, s, v);
            assert!(c.iter().zip(back).all(|(a, b)| (*a as i32 - b as i32).abs() <= 1), "{c:?} -> {back:?}");
        }
        assert_eq!(super::themed(super::ICON, "Red"), image::load_from_memory(super::ICON).unwrap().to_rgba8());
        use std::sync::atomic::Ordering;
        super::ACCENT_RGB.store(0xFFD600, Ordering::Relaxed);
        assert_eq!(super::on_accent(), super::egui::Color32::from_gray(20));
        super::ACCENT_RGB.store(0xE53935, Ordering::Relaxed);
        assert_eq!(super::on_accent(), super::egui::Color32::WHITE);
        super::LIGHT.store(true, Ordering::Relaxed);
        assert_eq!((super::gray(200), super::text_strong()), (super::egui::Color32::from_gray(55), super::egui::Color32::from_gray(20)));
        super::LIGHT.store(false, Ordering::Relaxed);
        assert_eq!(super::gray(200), super::egui::Color32::from_gray(200));
        assert_eq!([super::short_count(999), super::short_count(45_210), super::short_count(1_234_567)], ["999", "45k", "1.2M"]);
        assert_eq!(super::theme_rgb("#1e88e5"), [0x1E, 0x88, 0xE5]);
        assert_eq!(super::theme_rgb("#zzzzzz"), super::THEMES[0].1);
        assert_eq!(super::themed(super::ICON, "#e53935"), image::load_from_memory(super::ICON).unwrap().to_rgba8());
        assert!(super::themed(super::ART, "#ffffff").pixels().all(|p| p.0[0] == p.0[1] && p.0[1] == p.0[2]));
        let dir = std::env::temp_dir();
        for t in ["Blue", "Green", "Purple"] {
            super::themed(super::WORDMARK, t).save(dir.join(format!("corvid-wordmark-{t}.png"))).unwrap();
            super::themed(super::ICON, t).save(dir.join(format!("corvid-icon-{t}.png"))).unwrap();
        }
    }
}

#[cfg(test)]
mod tests {
    #[test]
    fn thousands_get_dots() {
        assert_eq!([super::thousands(7), super::thousands(29000), super::thousands(1234567)], ["7", "29.000", "1.234.567"]);
    }
}

#[cfg(test)]
mod picture_tests {
    use super::*;

    #[test]
    fn shrinking_skips_no_pixels_and_keeps_clear_edges_clean() {
        // One white column in four, clear between them: a quarter white everywhere.
        let art = image::RgbaImage::from_fn(64, 16, |x, _| image::Rgba(if x % 4 == 1 { [255; 4] } else { [0; 4] }));
        let picture = Picture { name: "test", full: art, sizes: Default::default() };
        let small = picture.scaled(16);
        assert_eq!(small.dimensions(), (16, 4));
        for p in small.pixels() {
            assert!((p.0[3] as i32 - 64).abs() < 12 && p.0[0] == p.0[3], "{:?}", p.0);
        }
        assert_eq!(picture.scaled(100), picture.full);
    }
}
