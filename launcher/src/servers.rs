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
    pub max: i64,
    pub ping_ms: u128,
}

/// Host and port of an address; 25565 when it has none.
pub fn split(address: &str) -> (String, u16) {
    let address = address.trim();
    match address.rsplit_once(':') {
        Some((host, port)) if port.parse::<u16>().is_ok() => (host.to_string(), port.parse().unwrap()),
        _ => (address.to_string(), 25565),
    }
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
    let (host, port) = split(address);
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
        max: status["players"]["max"].as_i64().unwrap_or(0),
        ping_ms,
    })
}
