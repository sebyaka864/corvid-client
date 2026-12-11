//! Discord Rich Presence over Discord's local pipe: "Playing Corvid Client" with the time played, while the game runs.
//! Needs a Discord application ID (discord.com/developers, a "logo" image under Rich Presence → Art Assets).

use std::fs::{File, OpenOptions};
use std::io::{Read, Write};

use anyhow::{Result, bail};
use serde_json::json;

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
    pub fn start(app_id: &str, details: &str, state: &str) -> Result<Presence> {
        if app_id.trim().is_empty() {
            bail!("no Discord application ID");
        }
        let mut last = None;
        for i in 0..10 {
            match OpenOptions::new().read(true).write(true).open(format!(r"\\.\pipe\discord-ipc-{i}")) {
                Ok(mut pipe) => {
                    pipe.write_all(&frame(0, &json!({"v": 1, "client_id": app_id.trim()})))?;
                    read_frame(&mut pipe)?;
                    let start = std::time::SystemTime::now().duration_since(std::time::UNIX_EPOCH)?.as_secs();
                    let activity = json!({
                        "cmd": "SET_ACTIVITY", "nonce": "corvid",
                        "args": {"pid": std::process::id(), "activity": {
                            "details": details, "state": state, "timestamps": {"start": start},
                            "assets": {"large_image": "logo", "large_text": "Corvid Client"}}}
                    });
                    pipe.write_all(&frame(1, &activity))?;
                    read_frame(&mut pipe)?;
                    return Ok(Presence { _pipe: pipe });
                }
                Err(e) => last = Some(e),
            }
        }
        bail!("Discord is not running ({})", last.map(|e| e.to_string()).unwrap_or_default())
    }
}
