//! Discord Rich Presence: what it shows is set in the launcher and handed to the game (corvid.feature.DiscordPresence),
//! which keeps it up to date while you play; the launcher itself only shows it for its 15 second test.
//! Needs a Discord application ID (discord.com/developers, a "logo" image under Rich Presence → Art Assets).

use std::fs::{File, OpenOptions};
use std::io::{Read, Write};

use anyhow::{Result, bail};
use serde::{Deserialize, Serialize};
use serde_json::json;

/// Discord shows a picture from a link, so the application needs no uploaded art.
const LOGO: &str = "https://raw.githubusercontent.com/sebyaka864/corvid-client/main/mod/resources/assets/corvid/textures/gui/emblem.png";

/// What the presence shows. `{server}`, `{name}` and `{version}` in the texts are filled in.
#[derive(Clone, PartialEq, Serialize, Deserialize)]
#[serde(default)]
pub struct Activity {
    pub details: String,
    pub state_menu: String,
    pub state_server: String,
    /// Off: the server stays private and the menu text is shown everywhere.
    pub show_server: bool,
    pub show_time: bool,
    pub show_logo: bool,
    pub logo_text: String,
    pub button_label: String,
    pub button_url: String,
}

impl Default for Activity {
    fn default() -> Activity {
        Activity {
            details: "Playing Minecraft 1.8.9".into(),
            state_menu: "In the menus".into(),
            state_server: "On {server}".into(),
            show_server: true,
            show_time: true,
            show_logo: true,
            logo_text: "Corvid Client {version}".into(),
            button_label: String::new(),
            button_url: String::new(),
        }
    }
}

/// The values for the placeholders.
pub struct Context<'a> {
    pub server: Option<&'a str>,
    pub name: &'a str,
    pub version: &'a str,
}

fn fill(text: &str, context: &Context) -> String {
    text.replace("{server}", context.server.unwrap_or("")).replace("{name}", context.name)
        .replace("{version}", context.version).trim().to_string()
}

impl Activity {
    /// The two lines under the game's name, as Discord shows them.
    pub fn lines(&self, context: &Context) -> (String, String) {
        let state = match context.server {
            Some(_) if self.show_server => &self.state_server,
            _ => &self.state_menu,
        };
        (fill(&self.details, context), fill(state, context))
    }

    fn json(&self, context: &Context) -> serde_json::Value {
        let (details, state) = self.lines(context);
        let mut activity = json!({});
        if !details.is_empty() {
            activity["details"] = json!(details);
        }
        if !state.is_empty() {
            activity["state"] = json!(state);
        }
        if self.show_time {
            let start = std::time::SystemTime::now().duration_since(std::time::UNIX_EPOCH).map(|d| d.as_secs()).unwrap_or(0);
            activity["timestamps"] = json!({"start": start});
        }
        if self.show_logo {
            activity["assets"] = json!({"large_image": LOGO, "large_text": fill(&self.logo_text, context)});
        }
        let url = self.button_url.trim();
        if !self.button_label.trim().is_empty() && (url.starts_with("https://") || url.starts_with("http://")) {
            activity["buttons"] = json!([{"label": self.button_label.trim(), "url": url}]);
        }
        activity
    }
}

pub struct Presence {
    _pipe: File,
}

fn frame(op: u32, payload: &serde_json::Value) -> Vec<u8> {
    let body = payload.to_string().into_bytes();
    let mut out = Vec::with_capacity(8 + body.len());
    out.extend_from_slice(&op.to_le_bytes());
    out.extend_from_slice(&(body.len() as u32).to_le_bytes());
    out.extend_from_slice(&body);
    out
}

fn read_frame(pipe: &mut File) -> Result<()> {
    let mut header = [0u8; 8];
    pipe.read_exact(&mut header)?;
    let len = u32::from_le_bytes(header[4..8].try_into().unwrap()) as usize;
    let mut body = vec![0u8; len.min(1 << 16)];
    pipe.read_exact(&mut body)?;
    Ok(())
}

impl Presence {
    /// Connects and shows the activity; it goes away when the Presence is dropped (the pipe closes).
    pub fn start(app_id: &str, activity: &Activity, context: &Context) -> Result<Presence> {
        if app_id.trim().is_empty() {
            bail!("{}", crate::i18n::tr("no Discord application ID"));
        }
        let mut last = None;
        for i in 0..10 {
            match OpenOptions::new().read(true).write(true).open(format!(r"\\.\pipe\discord-ipc-{i}")) {
                Ok(mut pipe) => {
                    pipe.write_all(&frame(0, &json!({"v": 1, "client_id": app_id.trim()})))?;
                    read_frame(&mut pipe)?;
                    let activity = json!({
                        "cmd": "SET_ACTIVITY", "nonce": "corvid",
                        "args": {"pid": std::process::id(), "activity": activity.json(context)}
                    });
                    pipe.write_all(&frame(1, &activity))?;
                    read_frame(&mut pipe)?;
                    return Ok(Presence { _pipe: pipe });
                }
                Err(e) => last = Some(e),
            }
        }
        bail!("{}", crate::i18n::trf("Discord is not running ({0})", &[&last.map(|e| e.to_string()).unwrap_or_default()]))
    }
}
