use std::thread::sleep;
use std::time::{Duration, Instant};

use anyhow::{Context, Result, anyhow, bail};
use md5::{Digest, Md5};
use serde::{Deserialize, Serialize};
use serde_json::{Value, json};

const MS: &str = "https://login.microsoftonline.com/consumers/oauth2/v2.0";
const SCOPE: &str = "XboxLive.signin offline_access";
/// Corvid Launcher's Azure application (personal Microsoft accounts, public client), sent to Mojang for approval.
pub const CLIENT_ID: &str = "259e845f-49f0-476a-b921-aae6a078775d";

#[derive(Clone, Serialize, Deserialize)]
pub struct Account {
    pub name: String,
    pub uuid: String,
    #[serde(default)]
    pub access_token: String,
    /// Microsoft's refresh token: a new Minecraft token at every start without signing in again.
    #[serde(default)]
    pub refresh_token: Option<String>,
}

impl Account {
    pub fn microsoft(&self) -> bool {
        self.refresh_token.is_some()
    }

    /// Singleplayer and offline-mode servers: the same UUID vanilla gives the name ("OfflinePlayer:" + name, MD5, v3).
    pub fn offline(name: &str) -> Account {
        let mut hash: [u8; 16] = Md5::digest(format!("OfflinePlayer:{name}").as_bytes()).into();
        hash[6] = hash[6] & 0x0f | 0x30;
        hash[8] = hash[8] & 0x3f | 0x80;
        Account { name: name.to_string(), uuid: crate::net::hex(&hash), access_token: "0".into(), refresh_token: None }
    }
}

pub struct DeviceCode {
    pub user_code: String,
    pub verification_uri: String,
    device_code: String,
    interval: u64,
    expires: Instant,
}

fn post_form(agent: &ureq::Agent, url: &str, form: &[(&str, &str)]) -> Result<Value> {
    let mut response = agent.post(url).header("Accept", "application/json").send_form(form.iter().copied())?;
    Ok(response.body_mut().read_json::<Value>()?)
}

fn post_json(agent: &ureq::Agent, url: &str, body: &Value) -> Result<(u16, Value)> {
    let mut response = agent.post(url).header("Accept", "application/json").send_json(body)?;
    let status = response.status().as_u16();
    let text = response.body_mut().read_to_string()?;
    Ok((status, serde_json::from_str(&text).unwrap_or(Value::Null)))
}

/// Step one of signing in: a code to type at microsoft.com/link.
pub fn device_code(agent: &ureq::Agent, client_id: &str) -> Result<DeviceCode> {
    let r = post_form(agent, &format!("{MS}/devicecode"), &[("client_id", client_id), ("scope", SCOPE)])?;
    let field = |k: &str| r[k].as_str().map(String::from)
        .ok_or_else(|| anyhow!("Microsoft sign-in: {}", r["error_description"].as_str().unwrap_or("no device code")));
    Ok(DeviceCode {
        user_code: field("user_code")?,
        verification_uri: field("verification_uri")?,
        device_code: field("device_code")?,
        interval: r["interval"].as_u64().unwrap_or(5),
        expires: Instant::now() + Duration::from_secs(r["expires_in"].as_u64().unwrap_or(900)),
    })
}

/// Waits until the code was entered, then signs in to Xbox Live and Minecraft.
pub fn finish(agent: &ureq::Agent, client_id: &str, code: &DeviceCode) -> Result<Account> {
    let mut interval = code.interval;
    loop {
        if Instant::now() > code.expires {
            bail!("{}", crate::i18n::tr("the sign-in code expired; try again"));
        }
        sleep(Duration::from_secs(interval));
        let r = post_form(agent, &format!("{MS}/token"), &[
            ("grant_type", "urn:ietf:params:oauth:grant-type:device_code"),
            ("client_id", client_id),
            ("device_code", &code.device_code),
        ])?;
        match r["error"].as_str() {
            None => return minecraft(agent, &r),
            Some("authorization_pending") => {}
            Some("slow_down") => interval += 5,
            Some(_) => bail!("Microsoft sign-in: {}", r["error_description"].as_str().unwrap_or("refused")),
        }
    }
}

/// A fresh Minecraft token from the saved refresh token.
pub fn refresh(agent: &ureq::Agent, client_id: &str, account: &Account) -> Result<Account> {
    let token = account.refresh_token.as_deref().context("not a Microsoft account")?;
    // Minecraft answers only a few sign-ins an hour (HTTP 429 past that); its tokens last a day, so one with hours left is kept.
    if seconds_left(&account.access_token) > 6 * 3600 {
        return Ok(account.clone());
    }
    let r = post_form(agent, &format!("{MS}/token"), &[
        ("grant_type", "refresh_token"), ("client_id", client_id), ("refresh_token", token), ("scope", SCOPE),
    ])?;
    if r["error"].is_string() {
        bail!("{}", crate::i18n::trf("sign in again: {0}", &[&r["error_description"].as_str().unwrap_or(crate::i18n::tr("Microsoft refused the saved sign-in"))]));
    }
    let mut fresh = minecraft(agent, &r)?;
    // An answer without a new refresh token leaves the old one good; without any, the account would turn into an offline one.
    fresh.refresh_token = fresh.refresh_token.or_else(|| account.refresh_token.clone());
    Ok(fresh)
}

/// Seconds until a Minecraft token runs out: its "exp", read (not checked) from the JWT; 0 when it is not one.
fn seconds_left(token: &str) -> i64 {
    use base64::Engine;
    let Some(payload) = token.split('.').nth(1) else { return 0 };
    let Ok(bytes) = base64::engine::general_purpose::URL_SAFE_NO_PAD.decode(payload.trim_end_matches('=')) else { return 0 };
    let Ok(claims) = serde_json::from_slice::<Value>(&bytes) else { return 0 };
    let now = std::time::SystemTime::now().duration_since(std::time::UNIX_EPOCH).map_or(0, |d| d.as_secs() as i64);
    claims["exp"].as_i64().map_or(0, |exp| exp - now)
}

#[cfg(test)]
mod tests {
    use base64::Engine;

    #[test]
    fn seconds_left_reads_exp() {
        let now = std::time::SystemTime::now().duration_since(std::time::UNIX_EPOCH).unwrap().as_secs() as i64;
        let body = base64::engine::general_purpose::URL_SAFE_NO_PAD.encode(format!("{{\"exp\":{}}}", now + 7200));
        let left = super::seconds_left(&format!("e30.{body}.sig"));
        assert!((7190..=7200).contains(&left));
        assert_eq!(super::seconds_left("0"), 0);
        assert_eq!(super::seconds_left("a.%%%.b"), 0);
    }
}

/// Microsoft token → Xbox Live → XSTS → Minecraft token → profile.
fn minecraft(agent: &ureq::Agent, ms: &Value) -> Result<Account> {
    let ms_token = ms["access_token"].as_str().context("Microsoft sent no token")?;
    let (_, xbl) = post_json(agent, "https://user.auth.xboxlive.com/user/authenticate", &json!({
        "Properties": {"AuthMethod": "RPS", "SiteName": "user.auth.xboxlive.com", "RpsTicket": format!("d={ms_token}")},
        "RelyingParty": "http://auth.xboxlive.com", "TokenType": "JWT"
    }))?;
    let xbl_token = xbl["Token"].as_str().context("Xbox Live sign-in failed")?;
    let (status, xsts) = post_json(agent, "https://xsts.auth.xboxlive.com/xsts/authorize", &json!({
        "Properties": {"SandboxId": "RETAIL", "UserTokens": [xbl_token]},
        "RelyingParty": "rp://api.minecraftservices.com/", "TokenType": "JWT"
    }))?;
    if status == 401 {
        bail!(match xsts["XErr"].as_u64() {
            Some(2148916233) => crate::i18n::tr("this Microsoft account has no Xbox profile: sign in once at minecraft.net"),
            Some(2148916238) => crate::i18n::tr("a child account must be added to a family by an adult first"),
            _ => crate::i18n::tr("Xbox Live refused the sign-in"),
        });
    }
    let xsts_token = xsts["Token"].as_str().context("Xbox Live sign-in failed")?;
    let uhs = xsts["DisplayClaims"]["xui"][0]["uhs"].as_str().context("Xbox Live sent no user hash")?;
    let (status, mc) = post_json(agent, "https://api.minecraftservices.com/authentication/login_with_xbox",
        &json!({"identityToken": format!("XBL3.0 x={uhs};{xsts_token}")}))?;
    if status == 429 {
        bail!("{}", crate::i18n::tr("Minecraft is refusing sign-ins for a while (too many): try again in a few minutes"));
    }
    let mc_token = mc["access_token"].as_str().with_context(|| format!(
        "Minecraft refused the sign-in (HTTP {status}); the launcher's Azure application must be approved by Mojang"))?;
    let mut response = agent.get("https://api.minecraftservices.com/minecraft/profile")
        .header("Authorization", &format!("Bearer {mc_token}")).call()?;
    if response.status().as_u16() == 404 {
        bail!("{}", crate::i18n::tr("this Microsoft account does not own Minecraft: Java Edition"));
    }
    let profile: Value = response.body_mut().read_json()?;
    Ok(Account {
        name: profile["name"].as_str().context("no Minecraft profile")?.to_string(),
        uuid: profile["id"].as_str().context("no Minecraft profile")?.to_string(),
        access_token: mc_token.to_string(),
        refresh_token: ms["refresh_token"].as_str().map(String::from),
    })
}
