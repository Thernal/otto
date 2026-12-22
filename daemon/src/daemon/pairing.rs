//! Pairing (`docs/protocol` → Pairing): `otto pair` opens a code, a phone claims it, the daemon decides.

use super::Daemon;
use crate::log::{log, now_ms};
use crate::protocol::{Device, Pairing, PairingClaim, PairingState};
use crate::socket::{Connection, Reply};
use anyhow::{Result, bail};
use base64::Engine;
use base64::engine::general_purpose::URL_SAFE_NO_PAD;
use hmac::{Hmac, Mac as _};
use serde_json::{Value, json};
use sha2::{Digest, Sha256};
use std::collections::{HashMap, HashSet};
use std::sync::Arc;
use std::time::Duration;
use tokio::sync::{Mutex, oneshot};

const NO_FIREBASE: &str = "this computer has no Firebase, which a phone needs: README → Setting up a computer (`otto doctor` says what is missing)";
const OPEN_FOR: Duration = Duration::from_secs(5 * 60);
/// A decided pairing stays this long, so the phone reads the decision.
const KEPT_FOR: Duration = Duration::from_secs(60);
/// How many bytes of the code's SHA-256 name its node.
const NODE: usize = 16;

/// The pairings opened by this daemon and still waiting for a claim.
#[derive(Default)]
pub struct Pairings {
    open: Mutex<HashMap<String, Open>>,
    deciding: Mutex<HashSet<String>>,
}

struct Open {
    /// What the screen shows, and the phone proves it read (`proof`). The database holds only its hash.
    code: String,
    new_owner: bool,
    decided: oneshot::Sender<Reply>,
}

/// Where the pairing of the shown `code` is in the database: a name from which the code cannot be told.
fn node_of(code: &str) -> String {
    URL_SAFE_NO_PAD.encode(&Sha256::digest(code.as_bytes())[..NODE])
}

/// Whether the claim's `proof` was made with `code`: the HMAC-SHA256 by it over the claimant's uid, device id and
/// public key, a line each, base64url. So a claim is the phone's that read the screen, and its key is its own.
fn is_proven(claim: &PairingClaim, code: &str) -> bool {
    let check = || -> Option<()> {
        let proof = URL_SAFE_NO_PAD.decode(claim.proof.as_ref()?).ok()?;
        let mut mac = Hmac::<Sha256>::new_from_slice(code.as_bytes()).ok()?;
        mac.update(format!("{}\n{}\n{}", claim.uid, claim.device_id, claim.public_key).as_bytes());
        mac.verify_slice(&proof).ok()
    };
    check().is_some()
}

impl Daemon {
    pub(super) async fn pair(&self, new_owner: bool, connection: &mut Connection) -> Result<()> {
        if self.firebase.is_off() {
            bail!("{NO_FIREBASE}");
        }
        let code = URL_SAFE_NO_PAD.encode(rand::random::<[u8; 16]>());
        let node = node_of(&code);
        let created_at = now_ms();
        let expires_at = created_at + OPEN_FOR.as_millis() as i64;
        let (decided, decision) = oneshot::channel();
        self.pairings.open.lock().await.insert(node.clone(), Open { code: code.clone(), new_owner, decided });
        let mac_id = self.mac.id.clone();
        // The keys go in the node, their `kid` in the QR: the phone pins them only when the two agree.
        let keys = self.seal.status().ok();
        let kid = keys.as_ref().map(|keys| keys.kid.clone());
        let pairing = Pairing { mac_id, created_at, expires_at, keys, claim: None, state: None, reason: None };
        self.firebase.put(&format!("pairing/{node}"), &pairing).await?;
        log!("pairing opened{}", if new_owner { " (new owner)" } else { "" });
        let url = match &kid {
            Some(kid) => format!("otto://pair?code={code}&kid={kid}"),
            None => format!("otto://pair?code={code}"),
        };
        connection.reply(&Reply::PairingOpen { code: code.clone(), url, expires_at, kid }).await?;

        let reply = match tokio::time::timeout(OPEN_FOR + Duration::from_secs(5), decision).await {
            Ok(Ok(reply)) => reply,
            _ => {
                self.pairings.open.lock().await.remove(&node);
                Reply::Expired
            }
        };
        connection.reply(&reply).await
    }

    /// Decides the pairing at the node `code` if a phone has claimed it and nobody decided it yet.
    async fn consider(&self, code: &str) -> Result<()> {
        let Some(pairing) = self.firebase.get::<Pairing>(&format!("pairing/{code}")).await? else { return Ok(()) };
        // Another Mac's pairing is that Mac's to decide: it alone knows whether it was opened with --new-owner.
        if pairing.mac_id != self.mac.id {
            return Ok(());
        }
        let Some(claim) = pairing.claim.filter(|_| pairing.state.is_none()) else { return Ok(()) };
        if !self.pairings.deciding.lock().await.insert(code.to_owned()) {
            return Ok(());
        }
        let open = self.pairings.open.lock().await.remove(code);
        let new_owner = open.as_ref().is_some_and(|open| open.new_owner);
        let owner: Option<String> = self.firebase.get("owner").await?;
        let refused = match (&open, &owner) {
            // Opened before this daemon started: what the screen showed is forgotten.
            (None, _) => Some("the computer's Otto restarted meanwhile; run `otto pair` again"),
            (Some(open), _) if !is_proven(&claim, &open.code) => {
                Some("the claim does not show that the phone read this code: update Otto on the phone, then `otto pair` again")
            }
            (_, Some(owner)) if *owner != claim.uid && !new_owner => {
                Some("another owner is paired; run `otto pair --new-owner` to replace them")
            }
            _ => None,
        };

        let reply = match refused {
            Some(reason) => {
                let state = json!({ "state": PairingState::Rejected, "reason": reason });
                self.firebase.patch(&format!("pairing/{code}"), &state).await?;
                log!("pairing rejected: {}: {reason}", claim.name);
                Reply::Rejected { reason: reason.to_owned() }
            }
            None => {
                // What was trusted before this file goes in first, so it is not lost to this pairing.
                self.adopt_trust().await?;
                let owner_changed = owner.as_deref() != Some(claim.uid.as_str());
                if owner_changed {
                    // A new owner starts with no devices: the old owner's phones lose their access with it.
                    let reset = json!({ "owner": claim.uid, "devices": Value::Null, "inbox": Value::Null });
                    self.trust.forget_devices()?;
                    self.firebase.patch("", &reset).await?;
                }
                let now = now_ms();
                let device = Device {
                    name: claim.name.clone(),
                    named: claim.named,
                    model: claim.model,
                    platform: claim.platform,
                    fcm_token: Some(claim.fcm_token),
                    public_key: claim.public_key,
                    paired_at: now,
                    last_seen_at: now,
                };
                self.trust.trust_device(&claim.device_id, &device)?;
                // The owner and the device first: the phone reads them as soon as it sees the state.
                self.store("devices", None, &claim.device_id, &format!("devices/{}", claim.device_id), Some(&device)).await?;
                self.firebase.patch(&format!("pairing/{code}"), &json!({ "state": PairingState::Paired })).await?;
                log!("paired {} ({}){}", claim.name, claim.device_id, if owner_changed { ", new owner" } else { "" });
                Reply::Paired { device: claim.name, owner_changed }
            }
        };
        if let Some(open) = open {
            let _ = open.decided.send(reply);
        }
        let (firebase, code) = (self.firebase.clone(), code.to_owned());
        tokio::spawn(async move {
            tokio::time::sleep(KEPT_FOR).await;
            if let Err(error) = firebase.delete(&format!("pairing/{code}")).await {
                log!("pairing cleanup: {error:#}");
            }
        });
        Ok(())
    }
}

/// Listens to `/pairing` and decides every claim of a pairing this Mac opened.
pub async fn watch(daemon: Arc<Daemon>) {
    let mut events = daemon.firebase.listen("pairing");
    while let Some(event) = events.recv().await {
        let codes: Vec<String> = match event.path().trim_start_matches('/').split('/').next() {
            Some("") | None => event.data().as_object().map(|all| all.keys().cloned().collect()).unwrap_or_default(),
            Some(code) => vec![code.to_owned()],
        };
        for code in codes {
            let daemon = daemon.clone();
            tokio::spawn(async move {
                if let Err(error) = daemon.consider(&code).await {
                    log!("pairing: {error:#}");
                    daemon.pairings.deciding.lock().await.remove(&code);
                }
            });
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::firebase::testing::Fake;

    fn docs(path: &str) -> Value {
        let file = std::path::Path::new(env!("CARGO_MANIFEST_DIR")).join("../docs/protocol/fixtures").join(path);
        serde_json::from_slice(&std::fs::read(file).unwrap()).unwrap()
    }

    /// The code the fixture's proof was made with (`docs/protocol` → Pairing).
    const CODE: &str = "k3Jd8sQ1vX0mB7pLw2ZtYg";

    #[test]
    fn a_claim_is_proven_by_the_code_and_for_its_own_fields_alone() {
        assert_eq!(node_of(CODE), "9O0SGDOFltugERuVsCkRcQ");
        let claim: PairingClaim = serde_json::from_value(docs("pairing-claim/android.json")).unwrap();
        assert!(is_proven(&claim, CODE));
        assert!(!is_proven(&claim, "another code"));
        for field in ["uid", "deviceId", "publicKey"] {
            let mut changed = docs("pairing-claim/android.json");
            changed[field] = "x".into();
            assert!(!is_proven(&serde_json::from_value(changed).unwrap(), CODE), "{field}");
        }
        assert!(!is_proven(&PairingClaim { proof: None, ..claim }, CODE));
    }

    #[tokio::test]
    async fn only_the_phone_that_read_the_code_is_paired_and_obeyed() {
        let (firebase, database) = Fake::start(json!({})).await;
        let daemon = Daemon::for_test(firebase, "m1");
        let node = node_of(CODE);
        let claimed = |claim: Value| {
            let now = now_ms();
            database.set(&format!("pairing/{node}"), json!({ "macId": "m1", "createdAt": now, "expiresAt": now + 60_000, "claim": claim }));
        };
        let claim = docs("pairing-claim/android.json");
        let id = claim["deviceId"].as_str().unwrap();
        let mut forged = claim.clone();
        forged["publicKey"] = "another".into();
        for (claim, state) in [(forged, "rejected"), (claim.clone(), "paired")] {
            let (decided, _decision) = oneshot::channel();
            daemon.pairings.open.lock().await.insert(node.clone(), Open { code: CODE.to_owned(), new_owner: false, decided });
            daemon.pairings.deciding.lock().await.clear();
            claimed(claim);
            daemon.consider(&node).await.unwrap();
            assert_eq!(database.at(&format!("pairing/{node}/state")), state);
            assert_eq!(daemon.trust.device(id).is_some(), state == "paired");
        }
        assert_eq!(daemon.trust.device(id).unwrap().public_key, claim["publicKey"].as_str().unwrap());
        // Opened by a daemon that is gone: nobody knows its code.
        daemon.pairings.deciding.lock().await.clear();
        claimed(claim);
        daemon.consider(&node).await.unwrap();
        assert_eq!(database.at(&format!("pairing/{node}/state")), "rejected");
    }
}
