//! Servers for quick play: a list the player keeps, each pinged the way Minecraft's server list does (Server List
//! Ping: handshake, status request, JSON answer) for its player count.

use std::io::{Read, Write};
use std::net::{TcpStream, ToSocketAddrs};
use std::time::{Duration, Instant};

use anyhow::{Context, Result, bail};
use serde::{Deserialize, Serialize};
use serde_json::Value;

#[derive(Clone, Serialize, Deserialize, PartialEq)]
pub struct Server {
    pub name: String,
    pub address: String,
}

pub fn defaults() -> Vec<Server> {
    [("Hypixel", "mc.hypixel.net"), ("Minemen Club", "minemen.club"), ("PvP Legacy", "pvplegacy.net")]
        .into_iter().map(|(name, address)| Server { name: name.into(), address: address.into() }).collect()
}

#[derive(Clone)]
pub struct Status {
    pub online: i64,
    pub ping_ms: u128,
    /// The server's 64x64 icon, a PNG, when it has one.
    pub icon: Option<std::sync::Arc<Vec<u8>>>,
}

/// The PNG in a status answer's "data:image/png;base64,..." favicon.
fn favicon(status: &Value) -> Option<std::sync::Arc<Vec<u8>>> {
    use base64::Engine;
    let data = status["favicon"].as_str()?.strip_prefix("data:image/png;base64,")?;
    let clean: String = data.chars().filter(|c| !c.is_whitespace()).collect();
    base64::engine::general_purpose::STANDARD.decode(clean).ok().map(std::sync::Arc::new)
}

/// Host and port of an address; 25565 when it has none.
pub fn split(address: &str) -> (String, u16) {
    let address = address.trim();
    match address.rsplit_once(':') {
        Some((host, port)) if port.parse::<u16>().is_ok() => (host.to_string(), port.parse().unwrap()),
        _ => (address.to_string(), 25565),
    }
}

/// Where the game must connect: the address, or on the plain port what its SRV record names, as Minecraft's own server
/// list does. Asks the DNS server, so not on the window's thread.
pub fn resolve(address: &str) -> (String, u16) {
    let (host, port) = split(address);
    if port != 25565 || host.parse::<std::net::IpAddr>().is_ok() {
        return (host, port);
    }
    srv(&format!("_minecraft._tcp.{host}")).unwrap_or((host, port))
}

#[cfg(windows)]
fn srv(name: &str) -> Option<(String, u16)> {
    const SRV: u16 = 33;
    // DNS_RECORDW, with the SRV answer in its union.
    #[repr(C)]
    struct Record {
        next: *mut Record,
        name: *mut u16,
        kind: u16,
        data_length: u16,
        flags: u32,
        ttl: u32,
        reserved: u32,
        target: *mut u16,
        priority: u16,
        weight: u16,
        port: u16,
        pad: u16,
    }
    #[link(name = "dnsapi")]
    unsafe extern "system" {
        fn DnsQuery_W(name: *const u16, kind: u16, options: u32, extra: *mut u8, results: *mut *mut Record, reserved: *mut u8) -> i32;
        fn DnsFree(data: *mut Record, kind: i32);
    }
    let wide: Vec<u16> = name.encode_utf16().chain([0]).collect();
    let mut first: *mut Record = std::ptr::null_mut();
    let mut best: Option<(u16, String, u16)> = None;
    unsafe {
        if DnsQuery_W(wide.as_ptr(), SRV, 0, std::ptr::null_mut(), &mut first, std::ptr::null_mut()) != 0 {
            return None;
        }
        let mut at = first;
        while !at.is_null() {
            // Other kinds of record may come along, and only an SRV one is as long as Record.
            if (*at).kind == SRV && !(*at).target.is_null() && best.as_ref().is_none_or(|b| (*at).priority < b.0) {
                let target = (*at).target;
                let length = (0..).take_while(|&i| *target.add(i) != 0).count();
                let host = String::from_utf16_lossy(std::slice::from_raw_parts(target, length));
                best = Some(((*at).priority, host.trim_end_matches('.').to_string(), (*at).port));
            }
            at = (*at).next;
        }
        DnsFree(first, 1); // DnsFreeRecordList
    }
    best.filter(|(_, host, _)| !host.is_empty()).map(|(_, host, port)| (host, port))
}

#[cfg(not(windows))]
fn srv(_name: &str) -> Option<(String, u16)> {
    None
}

fn varint(mut value: u32, out: &mut Vec<u8>) {
    loop {
        if value & !0x7F == 0 {
            out.push(value as u8);
            return;
        }
        out.push((value as u8 & 0x7F) | 0x80);
        value >>= 7;
    }
}

fn read_varint(stream: &mut impl Read) -> Result<u32> {
    let mut value = 0u32;
    for i in 0..5 {
        let mut byte = [0u8];
        stream.read_exact(&mut byte)?;
        value |= ((byte[0] & 0x7F) as u32) << (7 * i);
        if byte[0] & 0x80 == 0 {
            return Ok(value);
        }
    }
    bail!("bad varint")
}

fn packet(body: &[u8]) -> Vec<u8> {
    let mut out = Vec::new();
    varint(body.len() as u32, &mut out);
    out.extend_from_slice(body);
    out
}

pub fn ping(address: &str) -> Result<Status> {
    let (host, port) = resolve(address);
    let target = (host.as_str(), port).to_socket_addrs()?.next().context("no address")?;
    let timeout = Duration::from_secs(4);
    let started = Instant::now();
    let mut stream = TcpStream::connect_timeout(&target, timeout)?;
    let ping_ms = started.elapsed().as_millis();
    stream.set_read_timeout(Some(timeout))?;
    stream.set_write_timeout(Some(timeout))?;
    let mut handshake = vec![0x00];
    varint(47, &mut handshake);
    varint(host.len() as u32, &mut handshake);
    handshake.extend_from_slice(host.as_bytes());
    handshake.extend_from_slice(&port.to_be_bytes());
    varint(1, &mut handshake);
    stream.write_all(&packet(&handshake))?;
    stream.write_all(&packet(&[0x00]))?;
    let _length = read_varint(&mut stream)?;
    if read_varint(&mut stream)? != 0 {
        bail!("not a status answer");
    }
    let size = read_varint(&mut stream)? as usize;
    if size > 1 << 20 {
        bail!("status too large");
    }
    let mut json = vec![0u8; size];
    stream.read_exact(&mut json)?;
    let status: Value = serde_json::from_slice(&json)?;
    Ok(Status {
        online: status["players"]["online"].as_i64().unwrap_or(0),
        ping_ms,
        icon: favicon(&status),
    })
}

#[cfg(test)]
mod tests {
    #[test]
    fn own_port_and_ip_ask_no_dns() {
        assert_eq!(super::resolve(" play.example.invalid:25570 "), ("play.example.invalid".to_string(), 25570));
        assert_eq!(super::resolve("127.0.0.1"), ("127.0.0.1".to_string(), 25565));
        assert_eq!(super::resolve("nothing.invalid"), ("nothing.invalid".to_string(), 25565));
    }

    /// Needs the network: any SRV record shows the answer is read right.
    #[test]
    #[ignore]
    fn srv_record_read() {
        let (host, port) = super::srv("_xmpp-client._tcp.jabber.org").unwrap();
        println!("{host}:{port}");
        assert!(host.contains('.') && port == 5222);
    }

    #[test]
    fn png_out_of_a_favicon() {
        let status = serde_json::json!({ "favicon": "data:image/png;base64,iVBO\nRw==" });
        assert_eq!(super::favicon(&status).unwrap().as_slice(), &[0x89, 0x50, 0x4E, 0x47][..]);
        assert!(super::favicon(&serde_json::json!({})).is_none());
    }
}
