//! Whom this computer takes orders from (`docs/protocol` → Trust): the devices paired or added here, the computers the
//! owner trusted here (`otto trust`). Their public keys are kept on this disk, never taken from the database: whoever
//! can write there — another computer's service account, a leaked key of it — can write a device, but not make this
//! computer obey it.

use super::command::verifies_text;
use super::{Daemon, command, seal};
use crate::log::{log, now_ms};
use crate::protocol::{Device, Mac, Platform, Relay};
use anyhow::{Context, Result, bail};
use base64::Engine;
use base64::engine::general_purpose::{STANDARD, URL_SAFE_NO_PAD};
use p256::ecdsa::VerifyingKey;
use p256::pkcs8::EncodePublicKey;
use serde::{Deserialize, Serialize};
use serde_json::Value;
use std::collections::BTreeMap;
use std::path::PathBuf;
use std::sync::{Arc, Mutex};
use std::time::Duration;

/// A relay that waited longer for this computer is not taken: its id is no longer remembered well enough to tell it
/// from one written again.
pub(super) const RELAY_LIFE: i64 = 7 * 24 * 60 * 60 * 1000;

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct TrustedDevice {
    pub name: String,
    pub platform: Platform,
    /// Base64 SPKI, as in `/devices`.
    pub public_key: String,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct TrustedComputer {
    pub name: String,
    /// Its `sign` key, as in `/macs/{macId}/keys`.
    pub sign: String,
}

#[derive(Debug, Clone, Default, PartialEq, Serialize, Deserialize)]
struct Trusted {
    #[serde(default)]
    devices: BTreeMap<String, TrustedDevice>,
    #[serde(default)]
    computers: BTreeMap<String, TrustedComputer>,
}

/// Kept in `trusted.json`, read once.
pub struct Trust {
    file: PathBuf,
    held: Mutex<Trusted>,
    /// An Otto from before this file: what the database holds is taken once, as it was trusted until now. `true` while
    /// it has not been.
    adopts: tokio::sync::Mutex<bool>,
}

impl Default for Trust {
    fn default() -> Self {
        // Only a computer that took commands before: a new one begins with nobody, whoever is in the database.
        let is_older = crate::paths::config_dir().join("commands-seen.json").exists();
        Self::at(crate::paths::config_dir().join("trusted.json"), is_older)
    }
}

impl Trust {
    pub(super) fn at(file: PathBuf, is_older: bool) -> Self {
        let (held, adopts) = match std::fs::read(&file) {
            Ok(json) => match serde_json::from_slice(&json) {
                Ok(held) => (Some(held), false),
                Err(error) => {
                    log!("trust: {} does not parse ({error}), set aside: every phone pairs here again", file.display());
                    crate::paths::set_aside(&file);
                    (None, false)
                }
            },
            Err(error) if error.kind() == std::io::ErrorKind::NotFound => (None, is_older),
            Err(error) => {
                log!("trust: {}: {error}", file.display());
                (Some(Trusted::default()), false)
            }
        };
        let is_new = held.is_none() && !adopts;
        let trust = Self { file, held: Mutex::new(held.unwrap_or_default()), adopts: tokio::sync::Mutex::new(adopts) };
        // Trusting nobody is written down: with no file, the next start would take this for an older Otto, and take over
        // whoever is in the database by then.
        if is_new && let Err(error) = trust.change(|_| ()) {
            log!("trust: {error:#}");
        }
        trust
    }

    fn held(&self) -> std::sync::MutexGuard<'_, Trusted> {
        self.held.lock().unwrap_or_else(std::sync::PoisonError::into_inner)
    }

    /// Changes what is trusted, on the disk first: a trust that would not outlive a restart is not given.
    fn change(&self, change: impl FnOnce(&mut Trusted)) -> Result<()> {
        let mut held = self.held();
        let mut next = held.clone();
        change(&mut next);
        let json = serde_json::to_vec_pretty(&next)?;
        crate::paths::write_atomic(&self.file, &json).with_context(|| self.file.display().to_string())?;
        *held = next;
        Ok(())
    }

    pub(super) fn device(&self, id: &str) -> Option<TrustedDevice> {
        self.held().devices.get(id).cloned()
    }

    pub(super) fn trust_device(&self, id: &str, device: &Device) -> Result<()> {
        let device = TrustedDevice { name: device.name.clone(), platform: device.platform, public_key: device.public_key.clone() };
        self.change(|trusted| drop(trusted.devices.insert(id.to_owned(), device)))
    }

    pub(super) fn forget_device(&self, id: &str) -> Result<()> {
        if self.device(id).is_none() {
            return Ok(());
        }
        self.change(|trusted| drop(trusted.devices.remove(id)))
    }

    /// A new owner: no device of the old one is obeyed.
    pub(super) fn forget_devices(&self) -> Result<()> {
        self.change(|trusted| trusted.devices.clear())
    }

    pub(super) fn computer(&self, id: &str) -> Option<TrustedComputer> {
        self.held().computers.get(id).cloned()
    }

    pub(super) fn trust_computer(&self, id: &str, computer: TrustedComputer) -> Result<()> {
        self.change(|trusted| drop(trusted.computers.insert(id.to_owned(), computer)))
    }

    pub(super) fn forget_computer(&self, id: &str) -> Result<()> {
        if self.computer(id).is_none() {
            return Ok(());
        }
        self.change(|trusted| drop(trusted.computers.remove(id)))
    }
}

/// `sign`, a base64url SEC1 point, as the base64 SPKI key a signature is checked with.
pub(super) fn spki(sign: &str) -> Option<String> {
    let key = VerifyingKey::from_sec1_bytes(&URL_SAFE_NO_PAD.decode(sign).ok()?).ok()?;
    Some(STANDARD.encode(key.to_public_key_der().ok()?.as_bytes()))
}

impl Daemon {
    /// Takes over, once, what an Otto from before `trusted.json` trusted: the devices and the computers in the database.
    pub(super) async fn adopt_trust(&self) -> Result<()> {
        let mut adopts = self.trust.adopts.lock().await;
        if !*adopts {
            return Ok(());
        }
        if self.firebase.is_off() {
            if self.firebase.token_expiry().await.is_err() {
                // There is a Firebase, not readable now (its key's file, say): at a start that reaches it.
                return Ok(());
            }
            // It took orders from nobody: a Firebase it is given later has nothing it trusted.
            self.trust.change(|_| ())?;
            *adopts = false;
            return Ok(());
        }
        let devices = self.firebase.get::<BTreeMap<String, Value>>("devices").await?.unwrap_or_default();
        let macs = self.firebase.get::<BTreeMap<String, Value>>("macs").await?.unwrap_or_default();
        self.trust.change(|trusted| {
            for (id, device) in devices {
                let Ok(Device { name, platform, public_key, .. }) = serde_json::from_value(device) else { continue };
                trusted.devices.entry(id).or_insert(TrustedDevice { name, platform, public_key });
            }
            for (id, mac) in macs {
                let Ok(Mac { name, keys: Some(keys), .. }) = serde_json::from_value(mac) else { continue };
                if id != self.mac.id {
                    trusted.computers.entry(id).or_insert(TrustedComputer { name, sign: keys.sign });
                }
            }
            log!("trust: took over {} device(s) and {} computer(s), trusted until now", trusted.devices.len(), trusted.computers.len());
        })?;
        *adopts = false;
        Ok(())
    }

    /// `relay` as this computer sends it to `mac_id`: with an id of its own, its reader and its signature.
    pub(super) fn signed_relay(&self, mac_id: &str, mut relay: Relay) -> Result<Relay> {
        let Some(keys) = self.seal.keys() else {
            bail!(
                "this computer has no keys to sign with, and another computer takes nothing unsigned: {}",
                self.seal.status().err().unwrap_or_default()
            );
        };
        relay.id = Some(super::state::push_id());
        relay.to_mac_id = Some(mac_id.to_owned());
        relay.signature = None;
        relay.signature = Some(keys.sign(&relay_text(&relay)));
        Ok(relay)
    }

    /// Why this computer does not take `relay`; `None` when it does. An error: the database could not say yet.
    pub(super) async fn refuse_relay(&self, relay: &Relay) -> Result<Option<String>> {
        self.adopt_trust().await?;
        let from = &relay.from_mac_id;
        let Some(computer) = self.trust.computer(from) else {
            return Ok(Some(format!("{} does not trust {}: run `otto trust` there", self.mac.name(), relay.from_mac)));
        };
        let is_signed = relay.id.is_some()
            && relay.to_mac_id.as_deref() == Some(self.mac.id.as_str())
            && relay.signature.as_deref().zip(spki(&computer.sign)).is_some_and(|(signature, key)| {
                verifies_text(&relay_text(relay), signature, &key)
            });
        Ok(if !is_signed {
            Some(format!(
                "it is not signed with the key {} trusts {} by: an older Otto there, or its keys are new (`otto trust`)",
                self.mac.name(),
                computer.name
            ))
        } else if now_ms() - relay.created_at > RELAY_LIFE {
            Some("it was sent more than 7 days ago".to_owned())
        } else {
            None
        })
    }

    /// `otto trust`: the other computers, each with its key id and whether this one obeys it; with a `kid`, trusts the
    /// computer whose keys have it. The kid is read on that computer's own screen: the database alone is not believed.
    pub(super) async fn trust_command(&self, wanted: &str) -> Result<String> {
        self.adopt_trust().await?;
        let macs = self.firebase.get::<BTreeMap<String, Value>>("macs").await?.unwrap_or_default();
        let others: Vec<(String, Mac)> = macs
            .into_iter()
            .filter(|(id, _)| *id != self.mac.id)
            .filter_map(|(id, mac)| Some((id, serde_json::from_value(mac).ok()?)))
            .collect();
        let kid = |id: &str, mac: &Mac| {
            let keys = mac.keys.as_ref()?;
            let (seal, sign) = (URL_SAFE_NO_PAD.decode(&keys.seal).ok()?, URL_SAFE_NO_PAD.decode(&keys.sign).ok()?);
            // Made here from the keys themselves: the one written beside them could be another's.
            Some(seal::kid(&seal, &sign, id))
        };
        if wanted.is_empty() {
            let lines: Vec<String> = others
                .iter()
                .map(|(id, mac)| {
                    let trusted = self.trust.computer(id).map(|computer| Some(&computer.sign) == mac.keys.as_ref().map(|keys| &keys.sign));
                    let state = match (trusted, &mac.keys) {
                        (Some(true), _) => "trusted",
                        (Some(false), _) => "its keys are new: not obeyed until trusted again",
                        (None, Some(_)) => "not trusted",
                        (None, None) => "it has no keys",
                    };
                    format!("{}  {state}", mac.name)
                })
                .collect();
            let how = "To trust one: `otto seal show` on that computer, then `otto trust <its kid>` here — and the same the other way.";
            return Ok(if lines.is_empty() { "No other computer.".to_owned() } else { format!("{}\n{how}", lines.join("\n")) });
        }
        let found = others.into_iter().find(|(id, mac)| kid(id, mac).as_deref() == Some(wanted));
        let Some((id, Mac { name, keys: Some(keys), .. })) = found else {
            bail!("no other computer has the keys {wanted}: `otto seal show` on it prints them, once its daemon has run");
        };
        self.trust.trust_computer(&id, TrustedComputer { name: name.clone(), sign: keys.sign })?;
        log!("trust: {name} ({id}), kid {wanted}");
        Ok(format!("{name} is trusted here: this computer does what it relays. Trust this one there too, for the way back."))
    }
}

/// What a relay's signature covers: all of it but the signature, as RFC 8785 JSON.
fn relay_text(relay: &Relay) -> String {
    let mut fields = serde_json::to_value(relay).unwrap_or_default();
    if let Some(fields) = fields.as_object_mut() {
        fields.remove("signature");
    }
    command::canonical(&fields)
}

/// Once, at the daemon's start: [`Daemon::adopt_trust`], tried until the database answers.
pub async fn adopt(daemon: Arc<Daemon>) {
    let mut wait = Duration::from_secs(1);
    while let Err(error) = daemon.adopt_trust().await {
        log!("trust: taking over what was trusted before: {error:#}");
        tokio::time::sleep(wait).await;
        wait = (wait * 2).min(Duration::from_secs(60));
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn docs(path: &str) -> Value {
        let file = PathBuf::from(env!("CARGO_MANIFEST_DIR")).join("../docs/protocol/fixtures").join(path);
        serde_json::from_slice(&std::fs::read(file).unwrap()).unwrap()
    }

    #[test]
    fn the_fixtures_relays_are_signed_by_the_fixtures_key() {
        let key = spki(docs("macs/home.json")["keys"]["sign"].as_str().unwrap()).unwrap();
        let folder = PathBuf::from(env!("CARGO_MANIFEST_DIR")).join("../docs/protocol/fixtures/relay");
        let mut read = 0;
        for file in std::fs::read_dir(folder).unwrap() {
            let name = file.unwrap().file_name().into_string().unwrap();
            let mut relay: Relay = serde_json::from_value(docs(&format!("relay/{name}"))).unwrap();
            let signature = relay.signature.clone().unwrap();
            assert!(verifies_text(&relay_text(&relay), &signature, &key), "{name}");
            relay.text.push('!');
            assert!(!verifies_text(&relay_text(&relay), &signature, &key), "{name}");
            read += 1;
        }
        assert!(read >= 9);
    }

    fn device(key: &str) -> Device {
        serde_json::from_value(serde_json::json!({ "name": "Phone", "platform": "android", "publicKey": key, "pairedAt": 1, "lastSeenAt": 1 })).unwrap()
    }

    #[test]
    fn what_is_trusted_outlives_a_restart_and_a_broken_file_trusts_nobody() {
        let file = std::env::temp_dir().join(format!("otto-trusted-{}.json", std::process::id()));
        let _ = std::fs::remove_file(&file);
        let trust = Trust::at(file.clone(), false);
        trust.trust_device("d1", &device("k1")).unwrap();
        trust.trust_device("d2", &device("k2")).unwrap();
        trust.trust_computer("m2", TrustedComputer { name: "Desk".to_owned(), sign: "s".to_owned() }).unwrap();
        trust.forget_device("d2").unwrap();
        let restarted = Trust::at(file.clone(), true);
        assert_eq!(restarted.device("d1").unwrap().public_key, "k1");
        assert!(restarted.device("d2").is_none() && restarted.computer("m2").is_some());
        restarted.forget_devices().unwrap();
        assert!(Trust::at(file.clone(), true).device("d1").is_none());
        std::fs::write(&file, "{").unwrap();
        // Never taken over from the database again: that would trust whoever is written there now.
        let broken = Trust::at(file.clone(), true);
        assert!(broken.computer("m2").is_none() && !*broken.adopts.try_lock().unwrap());
        assert!(!*Trust::at(file.clone(), true).adopts.try_lock().unwrap(), "nor at the start after");
        // A new computer stays one, though it has seen commands by its second start.
        std::fs::remove_file(&file).unwrap();
        drop(Trust::at(file.clone(), false));
        assert!(!*Trust::at(file.clone(), true).adopts.try_lock().unwrap());
        let _ = std::fs::remove_file(file);
    }

    #[tokio::test]
    async fn an_older_otto_takes_over_the_database_once_and_a_new_one_never() {
        let tree = || {
            serde_json::json!({
                "devices": { "d1": device("k1") },
                "macs": { "m2": { "name": "Desk", "aliases": {}, "startedAt": 1, "lastSeenAt": 1, "keys": seal::testing::public("m2") } },
            })
        };
        let (firebase, database) = crate::firebase::testing::Fake::start(tree()).await;
        let mut daemon = Daemon::for_test(firebase.clone(), "m1");
        daemon.adopt_trust().await.unwrap();
        assert!(daemon.trust.device("d1").is_some() && daemon.trust.computer("m2").is_some());
        database.set("devices/d2", serde_json::to_value(device("k2")).unwrap());
        daemon.adopt_trust().await.unwrap();
        assert!(daemon.trust.device("d2").is_none(), "once");
        let file = crate::paths::config_dir().join("trusted-new.json");
        Arc::get_mut(&mut daemon).unwrap().trust = Trust::at(file, false);
        daemon.adopt_trust().await.unwrap();
        assert!(daemon.trust.device("d1").is_none() && daemon.trust.computer("m2").is_none());
    }

    #[tokio::test]
    async fn an_older_otto_with_no_firebase_has_nobody_to_take_over() {
        let file = crate::paths::config_dir().join("trusted-alone.json");
        let _ = std::fs::remove_file(&file);
        for (trouble, still_adopts) in [(Some("no key".to_owned()), true), (None, false)] {
            let mut daemon = Daemon::for_test(crate::firebase::Firebase::in_memory(trouble), "m1");
            Arc::get_mut(&mut daemon).unwrap().trust = Trust::at(file.clone(), true);
            daemon.adopt_trust().await.unwrap();
            assert_eq!(*Trust::at(file.clone(), true).adopts.try_lock().unwrap(), still_adopts);
        }
    }
}
