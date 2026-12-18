//! Skins and capes. A skin goes to Mojang (everyone sees it). A cape is shared with Corvid players: it is posted to
//! an ntfy topic with a signature made with the key pair Mojang gives each account (/player/certificates), and the
//! market workflow (tools/capes.py) keeps it on the market branch only if Mojang's signature on that key and the cape's
//! signature both hold, so nobody can put a cape on someone else.

use anyhow::{Context, Result, bail};
use aws_lc_rs::{digest, rand::SystemRandom, signature};
use base64::Engine;
use base64::engine::general_purpose::STANDARD;
use serde_json::{Value, json};

use crate::auth::Account;

const SKINS: &str = "https://api.minecraftservices.com/minecraft/profile/skins";
const PROFILE: &str = "https://api.minecraftservices.com/minecraft/profile";
const ACTIVE_CAPE: &str = "https://api.minecraftservices.com/minecraft/profile/capes/active";
const CERTIFICATES: &str = "https://api.minecraftservices.com/player/certificates";
const CAPES: &str = "https://ntfy.sh/corvid-capes-v1";
/// The market workflow refuses bigger files.
const MAX_CAPE: usize = 64 * 1024;

fn bearer(account: &Account) -> String {
    format!("Bearer {}", account.access_token)
}

fn check(response: &mut ureq::http::Response<ureq::Body>, what: &str) -> Result<()> {
    let status = response.status().as_u16();
    if !(200..300).contains(&status) {
        let text = response.body_mut().read_to_string().unwrap_or_default();
        let reason = serde_json::from_str::<Value>(&text).ok()
            .and_then(|v| v["errorMessage"].as_str().or(v["error"].as_str()).map(String::from))
            .unwrap_or_default();
        bail!("{what}: HTTP {status} {reason}");
    }
    Ok(())
}

/// A skin file: a PNG of 64x64, or 64x32 (the old layout).
pub fn read_skin(path: &std::path::Path) -> Result<Vec<u8>> {
    let bytes = std::fs::read(path)?;
    let image = image::load_from_memory_with_format(&bytes, image::ImageFormat::Png).context("a skin must be a PNG")?;
    if image.width() != 64 || (image.height() != 64 && image.height() != 32) {
        bail!("{}", crate::i18n::trf("a skin is 64x64 (or 64x32), this is {0}x{1}", &[&image.width(), &image.height()]));
    }
    Ok(bytes)
}

/// Sets the account's skin at Mojang: on every server, for everyone.
pub fn upload_skin(agent: &ureq::Agent, account: &Account, png: &[u8], slim: bool) -> Result<()> {
    let boundary = "corvid-skin-7d1f2a";
    let mut body = format!("--{boundary}\r\nContent-Disposition: form-data; name=\"variant\"\r\n\r\n{}\r\n--{boundary}\r\n\
        Content-Disposition: form-data; name=\"file\"; filename=\"skin.png\"\r\nContent-Type: image/png\r\n\r\n",
        if slim { "slim" } else { "classic" }).into_bytes();
    body.extend_from_slice(png);
    body.extend_from_slice(format!("\r\n--{boundary}--\r\n").as_bytes());
    let mut response = agent.post(SKINS).header("Authorization", &bearer(account))
        .header("Content-Type", &format!("multipart/form-data; boundary={boundary}")).send(&body[..])?;
    check(&mut response, crate::i18n::tr("Mojang refused the skin"))
}

/// A Minecraft cape the account owns (Migrator, Pan, a Minecon cape...).
#[derive(Clone)]
pub struct MojangCape {
    pub id: String,
    pub alias: String,
    pub active: bool,
    pub url: Option<String>,
    /// The texture, once downloaded.
    pub png: Option<Vec<u8>>,
}

fn parse_capes(profile: &Value) -> Vec<MojangCape> {
    profile["capes"].as_array().map(|capes| capes.iter().filter_map(|c| Some(MojangCape {
        id: c["id"].as_str()?.to_string(),
        alias: c["alias"].as_str().unwrap_or("Cape").to_string(),
        active: c["state"].as_str() == Some("ACTIVE"),
        url: c["url"].as_str().map(String::from),
        png: None,
    })).collect()).unwrap_or_default()
}

/// Wears one of the account's Minecraft capes at Mojang (everyone sees it), or none.
pub fn wear_mojang_cape(agent: &ureq::Agent, account: &Account, id: Option<&str>) -> Result<()> {
    let mut response = match id {
        Some(id) => agent.put(ACTIVE_CAPE).header("Authorization", &bearer(account)).header("Content-Type", "application/json")
            .send(json!({ "capeId": id }).to_string().as_bytes())?,
        None => agent.delete(ACTIVE_CAPE).header("Authorization", &bearer(account)).call()?,
    };
    check(&mut response, crate::i18n::tr("Mojang refused the cape"))
}

/// What the Accounts page shows of an account: its Minecraft capes, its skin and its OptiFine cape, as PNGs.
#[derive(Clone, Default)]
pub struct Wardrobe {
    pub capes: Vec<MojangCape>,
    pub skin: Option<Vec<u8>>,
    pub slim: bool,
    pub optifine: Option<Vec<u8>>,
}

/// A PNG from the web, or None (missing, too big, not a PNG).
fn fetch_png(agent: &ureq::Agent, url: &str) -> Option<Vec<u8>> {
    let mut response = agent.get(url).call().ok()?;
    if !(200..300).contains(&response.status().as_u16()) {
        return None;
    }
    let bytes = response.body_mut().with_config().limit(4 << 20).read_to_vec().ok()?;
    image::load_from_memory_with_format(&bytes, image::ImageFormat::Png).ok()?;
    Some(bytes)
}

pub fn wardrobe(agent: &ureq::Agent, account: &Account) -> Result<Wardrobe> {
    let mut response = agent.get(PROFILE).header("Authorization", &bearer(account)).call()?;
    check(&mut response, "Mojang gave no profile")?;
    let profile: Value = response.body_mut().read_json()?;
    let mut capes = parse_capes(&profile);
    for cape in &mut capes {
        cape.png = cape.url.as_deref().and_then(|url| fetch_png(agent, url));
    }
    let skin = profile["skins"].as_array().into_iter().flatten().find(|s| s["state"] == "ACTIVE");
    Ok(Wardrobe {
        capes,
        skin: skin.and_then(|s| s["url"].as_str()).and_then(|url| fetch_png(agent, url)),
        slim: skin.is_some_and(|s| s["variant"] == "SLIM"),
        optifine: fetch_png(agent, &format!("http://s.optifine.net/capes/{}.png", account.name)),
    })
}

/// The side of a cape seen behind the player: 10x16 at 1,1 of a 64x32 texture, scaled with it (OptiFine's 46x22 alike).
pub fn cape_front(png: &[u8]) -> Option<image::RgbaImage> {
    let image = image::load_from_memory_with_format(png, image::ImageFormat::Png).ok()?.to_rgba8();
    let k = if image.width() == image.height() * 2 { image.width() / 64 } else { image.height() / 22 }.max(1);
    if 11 * k > image.width() || 17 * k > image.height() {
        return None;
    }
    Some(image::imageops::crop_imm(&image, k, k, 10 * k, 16 * k).to_image())
}

/// Corvid's cape in a colour, as the mod draws it (corvid.feature.Cape.corvid): keep the two alike.
pub fn corvid_cape(rgb: [u8; 3]) -> image::RgbaImage {
    let [cr, cg, cb] = rgb.map(u32::from);
    let max = cr.max(cg).max(cb).max(1);
    let mut image = image::RgbaImage::new(64, 32);
    for y in 0..32 {
        let shade = 18 + y * 2;
        let tint = |c: u32| (shade * (64 + 192 * c / max) / 256) as u8;
        for x in 0..64 {
            image.put_pixel(x, y, image::Rgba([tint(cr), tint(cg), tint(cb), 255]));
        }
    }
    let edge = image::Rgba([(cr * 5 / 8) as u8, (cg * 5 / 8) as u8, (cb * 5 / 8) as u8, 255]);
    for left in [1, 12] {
        for y in 0..16i32 {
            for x in 0..10i32 {
                let d = (2 * x - 9).abs();
                let v = (3..=11).contains(&y) && (d - (12 - y)).abs() <= 1 && d <= 9;
                if x == 0 || x == 9 || y == 15 {
                    image.put_pixel(left + x as u32, 1 + y as u32, edge);
                } else if v {
                    image.put_pixel(left + x as u32, 1 + y as u32, image::Rgba([rgb[0], rgb[1], rgb[2], 255]));
                }
            }
        }
    }
    image
}

/// A skin seen from the front, 16x32: head, body, arms and legs with their outer layers (old 64x32 skins mirror the right side).
pub fn skin_front(png: &[u8], slim: bool) -> Option<image::RgbaImage> {
    let skin = image::load_from_memory_with_format(png, image::ImageFormat::Png).ok()?.to_rgba8();
    if skin.width() != 64 || skin.height() != 64 && skin.height() != 32 {
        return None;
    }
    let modern = skin.height() == 64;
    let arm = if slim { 3 } else { 4 };
    let mut out = image::RgbaImage::new(16, 32);
    let mut part = |sx: u32, sy: u32, w: u32, h: u32, dx: u32, dy: u32, mirror: bool, over: bool| {
        for y in 0..h {
            for x in 0..w {
                let p = *skin.get_pixel(sx + if mirror { w - 1 - x } else { x }, sy + y);
                if !over || p.0[3] > 0 {
                    out.put_pixel(dx + x, dy + y, image::Rgba([p.0[0], p.0[1], p.0[2], if over { p.0[3] } else { 255 }]));
                }
            }
        }
    };
    part(8, 8, 8, 8, 4, 0, false, false);
    part(20, 20, 8, 12, 4, 8, false, false);
    part(44, 20, arm, 12, 4 - arm, 8, false, false);
    part(4, 20, 4, 12, 4, 20, false, false);
    if modern {
        part(36, 52, arm, 12, 12, 8, false, false);
        part(20, 52, 4, 12, 8, 20, false, false);
        part(20, 36, 8, 12, 4, 8, false, true);
        part(44, 36, arm, 12, 4 - arm, 8, false, true);
        part(52, 52, arm, 12, 12, 8, false, true);
        part(4, 36, 4, 12, 4, 20, false, true);
        part(4, 52, 4, 12, 8, 20, false, true);
    } else {
        part(44, 20, arm, 12, 12, 8, true, false);
        part(4, 20, 4, 12, 8, 20, true, false);
    }
    part(40, 8, 8, 8, 4, 0, false, true);
    Some(out)
}

/// OptiFine's cape editor for the account, signed in as the game's OptiFine does it: Mojang is told the account joins a
/// server with a random id, and OptiFine's page checks that join.
pub fn optifine_editor(agent: &ureq::Agent, account: &Account) -> Result<String> {
    let mut random = [0u8; 16];
    aws_lc_rs::rand::fill(&mut random).map_err(|_| anyhow::anyhow!("no random numbers"))?;
    let server = crate::net::hex(&random);
    let uuid = account.uuid.replace('-', "");
    let mut response = agent.post("https://sessionserver.mojang.com/session/minecraft/join").header("Content-Type", "application/json")
        .send(json!({ "accessToken": account.access_token, "selectedProfile": uuid, "serverId": server }).to_string().as_bytes())?;
    check(&mut response, "Mojang refused the sign-in for OptiFine")?;
    Ok(format!("https://optifine.net/capeChange?u={uuid}&n={}&s={server}", account.name))
}

/// Gives the game the Corvid cape's colour (its Cape module reads and removes the file).
pub fn color_in_game(game: &std::path::Path, rgb: [u8; 3]) -> Result<()> {
    let file = game.join("config/corvid/cape-color");
    std::fs::create_dir_all(file.parent().unwrap())?;
    std::fs::write(file, format!("{:02X}{:02X}{:02X}", rgb[0], rgb[1], rgb[2]))?;
    Ok(())
}

/// Tells the game which cape to show (Corvid's Cape module reads and removes the file): corvid, yours, optifine or minecraft.
pub fn choose_in_game(game: &std::path::Path, choice: &str) -> Result<()> {
    let file = game.join("config/corvid/cape-choice");
    std::fs::create_dir_all(file.parent().unwrap())?;
    std::fs::write(file, choice)?;
    Ok(())
}

/// Any PNG as a cape: a cape texture (twice as wide as high) is kept, up to 1024 wide; any other picture goes on both
/// sides of a dark 512x256 cape, as Corvid's Cape module does.
pub fn read_cape(path: &std::path::Path) -> Result<Vec<u8>> {
    let image = image::load_from_memory_with_format(&std::fs::read(path)?, image::ImageFormat::Png)
        .context("a cape must be a PNG")?.to_rgba8();
    let cape = if image.width() == image.height() * 2 && image.width() >= 64 && image.width() <= 1024 {
        image
    } else {
        let k = 8;
        let mut cape = image::RgbaImage::from_pixel(64 * k, 32 * k, image::Rgba([0x1A, 0x1A, 0x20, 0xFF]));
        let face = image::imageops::resize(&image, 10 * k, 16 * k, image::imageops::FilterType::CatmullRom);
        for left in [1, 12] {
            image::imageops::overlay(&mut cape, &face, (left * k) as i64, k as i64);
        }
        cape
    };
    let mut png = Vec::new();
    image::DynamicImage::ImageRgba8(cape).write_to(&mut std::io::Cursor::new(&mut png), image::ImageFormat::Png)?;
    if png.len() > MAX_CAPE {
        bail!("{}", crate::i18n::trf("the cape is {0} KB once saved; at most {1} KB", &[&(png.len() / 1024), &(MAX_CAPE / 1024)]));
    }
    Ok(png)
}

fn pem(text: &str) -> Result<Vec<u8>> {
    let body: String = text.lines().filter(|l| !l.starts_with("-----")).collect();
    Ok(STANDARD.decode(body.trim())?)
}

/// The text a cape post signs: which account, when, and the file's SHA-256 (or "remove").
pub fn signed_text(uuid: &str, time: u64, sha: &str) -> String {
    format!("corvid-cape-v1\n{}\n{time}\n{sha}", uuid.replace('-', "").to_ascii_lowercase())
}

/// Signs with a PKCS#8 RSA private key (Mojang's, despite its "RSA PRIVATE KEY" label), SHA256withRSA.
pub fn sign(private_pkcs8: &[u8], text: &str) -> Result<Vec<u8>> {
    let key = signature::RsaKeyPair::from_pkcs8(private_pkcs8).map_err(|e| anyhow::anyhow!("Mojang's key: {e}"))?;
    let mut out = vec![0; key.public_modulus_len()];
    key.sign(&signature::RSA_PKCS1_SHA256, &SystemRandom::new(), text.as_bytes(), &mut out)
        .map_err(|_| anyhow::anyhow!("signing the cape failed"))?;
    Ok(out)
}

/// Shares a cape with Corvid players (None takes it away). It shows for others once the market workflow kept it.
pub fn share_cape(agent: &ureq::Agent, account: &Account, png: Option<&[u8]>) -> Result<()> {
    let mut response = agent.post(CERTIFICATES).header("Authorization", &bearer(account)).send_empty()?;
    check(&mut response, "Mojang gave no key pair")?;
    let certs: Value = response.body_mut().read_json()?;
    let private = pem(certs["keyPair"]["privateKey"].as_str().context("no private key")?)?;
    let public = pem(certs["keyPair"]["publicKey"].as_str().context("no public key")?)?;
    let time = std::time::SystemTime::now().duration_since(std::time::UNIX_EPOCH)?.as_secs();
    let sha = match png {
        Some(png) => crate::net::hex(digest::digest(&digest::SHA256, png).as_ref()),
        None => "remove".to_string(),
    };
    let meta = json!({
        "uuid": account.uuid.replace('-', "").to_ascii_lowercase(), "name": account.name, "time": time, "sha": sha,
        "key": STANDARD.encode(&public), "expires": certs["expiresAt"], "mojang": certs["publicKeySignatureV2"],
        "sig": STANDARD.encode(sign(&private, &signed_text(&account.uuid, time, &sha))?),
    });
    let mut response = match png {
        Some(png) => agent.put(CAPES).header("X-Message", &meta.to_string()).header("X-Filename", "cape.png").send(png)?,
        None => agent.post(CAPES).send(meta.to_string().as_bytes())?,
    };
    check(&mut response, "posting the cape failed")
}

#[cfg(test)]
mod mojang_tests {
    #[test]
    fn capes() {
        let profile: serde_json::Value = serde_json::from_str(r#"{"id":"x","capes":[{"id":"a1","state":"INACTIVE","alias":"Migrator"},{"id":"b2","state":"ACTIVE","alias":"Pan"}]}"#).unwrap();
        let capes = super::parse_capes(&profile);
        assert_eq!(capes.len(), 2);
        assert_eq!((capes[0].alias.as_str(), capes[0].active), ("Migrator", false));
        assert_eq!((capes[1].id.as_str(), capes[1].active), ("b2", true));
        assert!(super::parse_capes(&serde_json::json!({"id": "x"})).is_empty());
        let corvid = super::corvid_cape([0xE0, 0x30, 0x3C]);
        let mut png = Vec::new();
        image::DynamicImage::ImageRgba8(corvid.clone()).write_to(&mut std::io::Cursor::new(&mut png), image::ImageFormat::Png).unwrap();
        let front = super::cape_front(&png).unwrap();
        assert_eq!((front.width(), front.height()), (10, 16));
        assert_eq!(front.get_pixel(0, 0), corvid.get_pixel(1, 1));
        let mut skin = image::RgbaImage::from_pixel(64, 64, image::Rgba([10, 20, 30, 255]));
        skin.put_pixel(40, 8, image::Rgba([200, 0, 0, 255]));
        let mut png = Vec::new();
        image::DynamicImage::ImageRgba8(skin).write_to(&mut std::io::Cursor::new(&mut png), image::ImageFormat::Png).unwrap();
        let body = super::skin_front(&png, true).unwrap();
        assert_eq!((body.get_pixel(4, 0).0, body.get_pixel(0, 8).0[3], body.get_pixel(1, 8).0[3]), ([200, 0, 0, 255], 0, 255));
        let dir = std::env::temp_dir().join("corvid-cape-choice-test");
        super::choose_in_game(&dir, "optifine").unwrap();
        assert_eq!(std::fs::read_to_string(dir.join("config/corvid/cape-choice")).unwrap(), "optifine");
        let _ = std::fs::remove_dir_all(dir);
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    /// A throwaway test key (made with openssl for this test only).
    const TEST_KEY: &str = include_str!("../tests/cape-test-key.pem");

    #[test]
    fn signs_a_cape_post_with_a_pkcs8_key() {
        let text = signed_text("3F6A0E0C-dba4-4f95-8446-4fd124e13749", 1700000000, "remove");
        assert_eq!(text, "corvid-cape-v1\n3f6a0e0cdba44f9584464fd124e13749\n1700000000\nremove");
        let sig = sign(&pem(TEST_KEY).unwrap(), &text).unwrap();
        assert_eq!(sig.len(), 256);
        std::fs::write(std::env::temp_dir().join("corvid-cape-test.sig"), STANDARD.encode(&sig)).unwrap();
    }
}

/// The face of an account's skin (8x8, the hat layer over it), from Mojang's public profile of that player.
pub fn face(agent: &ureq::Agent, uuid: &str) -> Result<image::RgbaImage> {
    let url = format!("https://sessionserver.mojang.com/session/minecraft/profile/{}", uuid.replace('-', ""));
    let mut response = agent.get(&url).call().context("the player's profile")?;
    check(&mut response, "the player's profile")?;
    let profile: Value = serde_json::from_str(&response.body_mut().read_to_string()?)?;
    let encoded = profile["properties"].as_array().into_iter().flatten()
        .find(|p| p["name"] == "textures").and_then(|p| p["value"].as_str()).context("no textures in the profile")?;
    let textures: Value = serde_json::from_slice(&STANDARD.decode(encoded)?)?;
    let skin_url = textures["textures"]["SKIN"]["url"].as_str().context("no skin")?;
    let mut response = agent.get(skin_url).call().context("the skin")?;
    check(&mut response, "the skin")?;
    let skin = image::load_from_memory_with_format(&response.body_mut().read_to_vec()?, image::ImageFormat::Png)?.to_rgba8();
    Ok(face_of(&skin))
}

/// The face square of a skin with its hat layer drawn over it where the hat is not see-through.
pub fn face_of(skin: &image::RgbaImage) -> image::RgbaImage {
    let mut face = image::RgbaImage::new(8, 8);
    for y in 0..8 {
        for x in 0..8 {
            let mut p = *skin.get_pixel(8 + x, 8 + y);
            p.0[3] = 255;
            if skin.width() >= 48 {
                let hat = skin.get_pixel(40 + x, 8 + y);
                if hat.0[3] > 0 {
                    p = *hat;
                    p.0[3] = 255;
                }
            }
            face.put_pixel(x, y, p);
        }
    }
    face
}

#[cfg(test)]
mod face_tests {
    #[test]
    fn hat_over_face() {
        let mut skin = image::RgbaImage::new(64, 64);
        skin.put_pixel(8, 8, image::Rgba([10, 20, 30, 255]));
        skin.put_pixel(9, 8, image::Rgba([10, 20, 30, 255]));
        skin.put_pixel(41, 8, image::Rgba([200, 0, 0, 255]));
        let face = super::face_of(&skin);
        assert_eq!(face.get_pixel(0, 0).0, [10, 20, 30, 255]);
        assert_eq!(face.get_pixel(1, 0).0, [200, 0, 0, 255]);
    }

    #[test]
    #[ignore = "network"]
    fn face_from_mojang() {
        let face = super::face(&crate::net::agent(), "069a79f4-44e9-4726-a5be-fca90e38aaf5").unwrap();
        assert_eq!(face.dimensions(), (8, 8));
    }
}
