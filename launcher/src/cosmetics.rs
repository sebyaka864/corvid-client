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
        bail!("a skin is 64x64 (or 64x32), this is {}x{}", image.width(), image.height());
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
    check(&mut response, "Mojang refused the skin")
}

/// A Minecraft cape the account owns (Migrator, Pan, a Minecon cape...).
#[derive(Clone)]
pub struct MojangCape {
    pub id: String,
    pub alias: String,
    pub active: bool,
}

pub fn mojang_capes(agent: &ureq::Agent, account: &Account) -> Result<Vec<MojangCape>> {
    let mut response = agent.get(PROFILE).header("Authorization", &bearer(account)).call()?;
    check(&mut response, "Mojang gave no profile")?;
    let profile: Value = response.body_mut().read_json()?;
    Ok(parse_capes(&profile))
}

fn parse_capes(profile: &Value) -> Vec<MojangCape> {
    profile["capes"].as_array().map(|capes| capes.iter().filter_map(|c| Some(MojangCape {
        id: c["id"].as_str()?.to_string(),
        alias: c["alias"].as_str().unwrap_or("Cape").to_string(),
        active: c["state"].as_str() == Some("ACTIVE"),
    })).collect()).unwrap_or_default()
}

/// Wears one of the account's Minecraft capes at Mojang (everyone sees it), or none.
pub fn wear_mojang_cape(agent: &ureq::Agent, account: &Account, id: Option<&str>) -> Result<()> {
    let mut response = match id {
        Some(id) => agent.put(ACTIVE_CAPE).header("Authorization", &bearer(account)).header("Content-Type", "application/json")
            .send(json!({ "capeId": id }).to_string().as_bytes())?,
        None => agent.delete(ACTIVE_CAPE).header("Authorization", &bearer(account)).call()?,
    };
    check(&mut response, "Mojang refused the cape")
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
        bail!("the cape is {} KB once saved; at most {} KB", png.len() / 1024, MAX_CAPE / 1024);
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
