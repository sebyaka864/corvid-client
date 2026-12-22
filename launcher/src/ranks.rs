//! License keys and ranks: a key the owner signed gives its name a rank (dev, tester, legend, vip), and a developer's key
//! gives the ranks below dev to others. Only a word by the name in game and on the site. The posts go to ntfy, where
//! tools/ranks.py checks them again and keeps them.

use anyhow::{Context, Result, bail};
use aws_lc_rs::signature::{ED25519, Ed25519KeyPair, KeyPair, UnparsedPublicKey};
use base64::Engine;
use base64::engine::general_purpose::URL_SAFE_NO_PAD as B64;
use serde_json::json;

const TOPIC: &str = "https://ntfy.sh/corvid-ranks-v1";
/// The same as ROOT in tools/ranks.py.
const ROOT: &str = "hqEBaMXMdtHOXWNU84jf6R9_5aEjePOR9kSRYVfKEkA";
/// What a developer can give; "none" takes a rank away.
pub const GIFTS: [&str; 4] = ["tester", "legend", "vip", "none"];

pub struct License {
    pub name: String,
    pub rank: String,
    time: i64,
    sig: String,
    /// A developer's own signing key.
    key: Option<Ed25519KeyPair>,
}

fn signed_text(name: &str, rank: &str, time: i64, by: &str, public: &str) -> String {
    format!("corvid-rank-v1\n{}\n{rank}\n{time}\n{}\n{public}", name.to_lowercase(), by.to_lowercase())
}

/// A key as the owner made it: CORVID.name.rank.time..signature.seed (the seed only for a developer).
pub fn parse(text: &str) -> Result<License> {
    parse_with(text, ROOT)
}

fn parse_with(text: &str, root: &str) -> Result<License> {
    let parts: Vec<&str> = text.trim().split('.').collect();
    let ["CORVID", name, rank, time, "", sig, seed] = parts[..] else { bail!("not a license key") };
    let key = match seed {
        "" => None,
        _ => Some(Ed25519KeyPair::from_seed_unchecked(&B64.decode(seed)?).map_err(|_| anyhow::anyhow!("not a license key"))?),
    };
    let license = License { name: name.into(), rank: rank.into(), time: time.parse()?, sig: sig.into(), key };
    UnparsedPublicKey::new(&ED25519, B64.decode(root)?)
        .verify(signed_text(name, rank, license.time, "", &license.public()).as_bytes(), &B64.decode(sig)?)
        .map_err(|_| anyhow::anyhow!("not a license key"))?;
    Ok(license)
}

pub fn valid_name(name: &str) -> bool {
    (1..=16).contains(&name.len()) && name.bytes().all(|b| b.is_ascii_alphanumeric() || b == b'_')
}

impl License {
    fn public(&self) -> String {
        self.key.as_ref().map(|k| B64.encode(k.public_key().as_ref())).unwrap_or_default()
    }

    pub fn can_give(&self) -> bool {
        self.rank == "dev" && self.key.is_some()
    }

    /// The post that puts the key's own rank on its name.
    pub fn activation(&self) -> String {
        json!({ "name": self.name, "rank": self.rank, "time": self.time, "by": "", "pub": self.public(), "sig": self.sig }).to_string()
    }

    /// The post that gives `rank` to `name`, signed with this developer's key.
    pub fn gift(&self, name: &str, rank: &str, time: i64) -> Result<String> {
        let key = self.key.as_ref().context("only developers give ranks")?;
        let sig = B64.encode(key.sign(signed_text(name, rank, time, &self.name, "").as_bytes()).as_ref());
        Ok(json!({ "name": name, "rank": rank, "time": time, "by": self.name, "pub": "", "sig": sig }).to_string())
    }
}

pub fn post(agent: &ureq::Agent, message: &str) -> Result<()> {
    let status = agent.post(TOPIC).send(message.as_bytes())?.status();
    if !status.is_success() {
        bail!("HTTP {status}");
    }
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;

    // Made by tools/ranks.py with the test keys of tools/test_ranks.py: both sides must sign the same text.
    const TEST_ROOT: &str = "iojj3XQJ8ZX9UtstPLpdcspnCb8dlBIb83SIAbQPb1w";
    const KEY: &str = "CORVID.Boss.dev.10..0B1fBjyZCge0u3e21lf5OHlQjkJkPSYAS6UoSUPkAsH8bCfcso1k7uSof9oqSs1p1XKVGygo0o8i_Js-AbcNDA.AgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgI";

    #[test]
    fn keys_and_gifts_match_the_workflow() {
        assert!(include_str!("../../tools/ranks.py").contains(&format!("ROOT = \"{ROOT}\"")));
        let boss = parse_with(&format!(" {KEY}\n"), TEST_ROOT).unwrap();
        assert!(boss.can_give() && boss.name == "Boss");
        assert_eq!(boss.public(), "gTl3Dqh9F19Wo1Rmw0x-zMuNipG07jeiXfYPW4_Js5Q");
        assert!(boss.gift("Alex", "vip", 11).unwrap().contains("ROaeNlKAwpCF-d1ySvoSIlZgeDanJV08nCklyqLQGiBWyfcgCwxF4Wa2lHB-uR71sef-Ar4CAzdbcgmlyGgMCg"));
        assert!(parse(KEY).is_err(), "signed by another root");
        assert!(parse_with(&KEY.replace("Boss", "Alex"), TEST_ROOT).is_err(), "someone else's name");
        assert!(parse_with(&KEY.replace(".10.", ".11."), TEST_ROOT).is_err());
        assert!(parse_with("hello", TEST_ROOT).is_err() && parse_with("", TEST_ROOT).is_err());
        assert!(valid_name("Alex_1") && !valid_name("") && !valid_name("a b") && !valid_name("12345678901234567"));
    }
}
