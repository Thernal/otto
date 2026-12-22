//! This Mac's keys (`docs/protocol` → A Mac's keys): two P-256 key pairs — `seal`, which the phone seals a secret
//! input to (the sealed input, to come), and `sign`, which signs every card this Mac makes. Their private halves are
//! one Keychain item under the `macId`, which the Keychain gives without a dialog only to an `otto` signed like the
//! one that made it, or one the owner let have them (`otto signing use`, then `otto signing keys`); the public halves and their `kid` go into `/macs` and every pairing, and
//! the phone pins them from the pairing's QR. A Keychain that refuses this build leaves the daemon without keys —
//! never new ones over the old, which the phones have pinned — until `otto seal rotate`.

use crate::log::log;
use crate::protocol::{Action, MacKeys};
use base64::Engine;
use base64::engine::general_purpose::{STANDARD, URL_SAFE_NO_PAD};
use p256::ecdsa::signature::Signer;
use p256::ecdsa::{Signature, SigningKey};
use p256::elliptic_curve::sec1::ToEncodedPoint;
use sha2::{Digest, Sha256};
use std::sync::{Arc, Mutex};
use zeroize::Zeroizing;

/// The Keychain item's service; its account is the `macId`.
pub const SERVICE: &str = "io.thernal.otto.keys";
const SCALAR: usize = 32;
/// The `kid`: this many bytes of the SHA-256 of the public keys and the `macId`.
const KID: usize = 16;

/// Where the private halves are kept: the login Keychain on a Mac, memory in the tests.
pub trait KeyStore: Send + Sync {
    /// What the store is called in a message: the Keychain on a Mac.
    fn name(&self) -> &'static str {
        "Keychain"
    }
    /// The item's bytes; `None` when there is no item.
    fn read(&self, account: &str) -> Result<Option<Zeroizing<Vec<u8>>>, StoreError>;
    /// Writes the item, replacing one that is there — one this build may not read included, if the store lets it.
    fn write(&self, account: &str, secret: &[u8]) -> Result<(), StoreError>;
}

#[derive(Debug)]
pub enum StoreError {
    /// The item is there, but the store does not give it to this build of otto.
    #[cfg_attr(not(target_os = "macos"), allow(dead_code, reason = "only the Mac's Keychain, and the tests, refuse"))]
    Refused(String),
    Failed(String),
}

/// A key pair's private halves and its public `keys`. Its `Debug` shows the `kid` only.
pub struct Keys {
    #[allow(dead_code)] // Opens sealed inputs, with the sealed input.
    seal: p256::SecretKey,
    sign: SigningKey,
    public: MacKeys,
}

impl std::fmt::Debug for Keys {
    fn fmt(&self, formatter: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        formatter.debug_struct("Keys").field("kid", &self.public.kid).finish_non_exhaustive()
    }
}

impl Keys {
    /// Fresh keys from the system's random source.
    fn generate(mac_id: &str) -> Self {
        let scalar = || loop {
            let bytes = Zeroizing::new(rand::random::<[u8; SCALAR]>());
            // Zero, or the curve's order or more: a chance of about 2^-32, tried again.
            if let Ok(key) = p256::SecretKey::from_slice(bytes.as_slice()) {
                return key;
            }
        };
        let (seal, sign) = (scalar(), scalar());
        Self::new(seal, SigningKey::from(sign), mac_id)
    }

    fn new(seal: p256::SecretKey, sign: SigningKey, mac_id: &str) -> Self {
        let seal_point = seal.public_key().to_encoded_point(false);
        let sign_point = sign.verifying_key().to_encoded_point(false);
        let public = MacKeys {
            kid: kid(seal_point.as_bytes(), sign_point.as_bytes(), mac_id),
            seal: URL_SAFE_NO_PAD.encode(seal_point.as_bytes()),
            sign: URL_SAFE_NO_PAD.encode(sign_point.as_bytes()),
        };
        Self { seal, sign, public }
    }

    /// From the item's bytes: the seal scalar, then the sign scalar.
    fn from_secret(secret: &[u8], mac_id: &str) -> Result<Self, String> {
        if secret.len() != 2 * SCALAR {
            return Err(format!("{} bytes, not {}", secret.len(), 2 * SCALAR));
        }
        let seal = p256::SecretKey::from_slice(&secret[..SCALAR]).map_err(|_| "not a P-256 seal key".to_owned())?;
        let sign = SigningKey::from_slice(&secret[SCALAR..]).map_err(|_| "not a P-256 sign key".to_owned())?;
        Ok(Self::new(seal, sign, mac_id))
    }

    /// What the item holds.
    fn secret(&self) -> Zeroizing<Vec<u8>> {
        let mut secret = Zeroizing::new(Vec::with_capacity(2 * SCALAR));
        secret.extend_from_slice(&self.seal.to_bytes());
        secret.extend_from_slice(&self.sign.to_bytes());
        secret
    }

    /// Signs the card as it is made: its `kid`, then its `signature` over the rest.
    pub fn sign_card(&self, action: &mut Action) {
        action.kid = Some(self.public.kid.clone());
        action.signature = None;
        action.signature = Some(self.sign(&signed_text(action)));
    }

    /// The signature of `text`, base64 DER.
    pub(super) fn sign(&self, text: &str) -> String {
        let signature: Signature = self.sign.sign(text.as_bytes());
        STANDARD.encode(signature.to_der().as_bytes())
    }
}

#[cfg(test)]
pub(super) mod testing {
    use super::*;

    /// Computer `mac_id`'s keys in a test: the same each time, so its daemon and its `/macs` entry agree.
    pub(in crate::daemon) fn keys(mac_id: &str) -> Keys {
        let scalar = |what: &str| Sha256::digest(format!("{what} {mac_id}").as_bytes());
        let seal = p256::SecretKey::from_slice(&scalar("seal")).unwrap();
        Keys::new(seal, SigningKey::from_slice(&scalar("sign")).unwrap(), mac_id)
    }

    pub(in crate::daemon) fn public(mac_id: &str) -> MacKeys {
        keys(mac_id).public
    }

    pub(in crate::daemon) fn seal(mac_id: &str) -> Seal {
        Seal { store: keychain(), state: Mutex::new(Ok(Arc::new(keys(mac_id)))) }
    }
}

/// The `kid`: the first 16 bytes of the SHA-256 of the seal and sign keys' SEC1 points, then the `macId`, base64url.
pub fn kid(seal: &[u8], sign: &[u8], mac_id: &str) -> String {
    let hash = Sha256::new().chain_update(seal).chain_update(sign).chain_update(mac_id.as_bytes()).finalize();
    URL_SAFE_NO_PAD.encode(&hash[..KID])
}

/// What a card's signature covers: the card without `state`, `result`, `updatedAt` and `signature`, as RFC 8785
/// JSON — what the Mac wrote when it made it.
pub fn signed_text(action: &Action) -> String {
    let mut fields = serde_json::to_value(action).unwrap_or_default();
    if let Some(fields) = fields.as_object_mut() {
        for field in ["state", "result", "updatedAt", "signature"] {
            fields.remove(field);
        }
    }
    super::command::canonical(&fields)
}

/// The keys from the store, made and kept the first time; why there are none otherwise. `true` when made now.
fn load(store: &dyn KeyStore, mac_id: &str) -> Result<(Keys, bool), String> {
    match store.read(mac_id) {
        Ok(Some(secret)) => Keys::from_secret(&secret, mac_id)
            .map(|keys| (keys, false))
            .map_err(|error| format!("the Keychain item {SERVICE} holds no keys otto can use ({error}); `otto seal rotate` replaces it")),
        Ok(None) => {
            let keys = Keys::generate(mac_id);
            store.write(mac_id, &keys.secret()).map_err(|error| format!("the new keys were not kept: {}", reason(store, error)))?;
            Ok((keys, true))
        }
        Err(error) => Err(reason(store, error)),
    }
}

fn reason(store: &dyn KeyStore, error: StoreError) -> String {
    match error {
        StoreError::Refused(why) => format!(
            "the Keychain does not give this build of otto its keys ({why}): the Keychain is locked, or this otto is not \
             signed like the one that made them — `cargo install` signs it ad hoc, anew each build. Run `otto signing \
             use` (an Apple Development identity: it signs by its team) or `otto signing setup` once and `otto install`, \
             then `otto signing keys` lets the signed otto have them, once; or `otto seal rotate` replaces them, and \
             every phone pairs here again"
        ),
        StoreError::Failed(why) => format!("the {} failed: {why}", store.name()),
    }
}

/// The daemon's keys: none until loaded, or why there are none.
pub struct Seal {
    store: Box<dyn KeyStore>,
    state: Mutex<Result<Arc<Keys>, String>>,
}

impl Seal {
    pub fn new(store: Box<dyn KeyStore>) -> Self {
        Self { store, state: Mutex::new(Err("not read yet".to_owned())) }
    }

    /// The keys to sign with, if the daemon has them.
    pub fn keys(&self) -> Option<Arc<Keys>> {
        self.state.lock().ok()?.as_ref().ok().cloned()
    }

    /// The public keys, or why there are none.
    pub fn status(&self) -> Result<MacKeys, String> {
        let state = self.state.lock().map_err(|_| "the keys' lock is poisoned".to_owned())?;
        state.as_ref().map(|keys| keys.public.clone()).map_err(String::clone)
    }

    /// Reads the keys if the daemon has none yet — at the start, and again while the Keychain refuses them.
    pub fn load(&self, mac_id: &str) {
        if self.keys().is_some() {
            return;
        }
        let loaded = load(self.store.as_ref(), mac_id);
        match &loaded {
            Ok((keys, true)) => log!("keys: made this Mac's keys, kid {}", keys.public.kid),
            Ok((keys, false)) => log!("keys: kid {}", keys.public.kid),
            Err(reason) => {
                // Said once, not at every retry.
                if self.status().err().as_deref() != Some(reason.as_str()) {
                    log!("keys: none — {reason}");
                }
            }
        }
        if let Ok(mut state) = self.state.lock() {
            *state = loaded.map(|(keys, _)| Arc::new(keys));
        }
    }

    /// New keys, kept in place of the old: every phone's pin of this Mac no longer matches.
    pub fn rotate(&self, mac_id: &str) -> Result<MacKeys, String> {
        let keys = Keys::generate(mac_id);
        self.store.write(mac_id, &keys.secret()).map_err(|error| match error {
            StoreError::Refused(why) => format!(
                "the Keychain does not let this build of otto replace its keys ({why}); delete the item {SERVICE} in \
                 Keychain Access, then `otto seal rotate` again"
            ),
            StoreError::Failed(why) => format!("the {} failed: {why}", self.store.name()),
        })?;
        let public = keys.public.clone();
        let before = self.status().ok().map(|keys| keys.kid);
        log!("keys: rotated, kid {} → {}", before.as_deref().unwrap_or("none"), public.kid);
        if let Ok(mut state) = self.state.lock() {
            *state = Ok(Arc::new(keys));
        }
        Ok(public)
    }
}

/// `otto signing keys`: this Mac's keys read by the otto that runs it, the Keychain's dialog allowed — the owner's
/// Always Allow there puts its signature (with an Apple-issued identity, its team) on the item's access and partition
/// lists, so every otto signed like it reads them with no dialog from then on. Their kid; why not otherwise.
#[cfg(target_os = "macos")]
pub fn trust(mac_id: &str) -> Result<String, String> {
    let path = std::env::var_os("OTTO_KEYCHAIN").map(std::path::PathBuf::from);
    match keychain::read_asking(path, mac_id) {
        Ok(Some(secret)) => Keys::from_secret(&secret, mac_id)
            .map(|keys| keys.public.kid)
            .map_err(|error| format!("the Keychain item {SERVICE} holds no keys otto can use ({error}); `otto seal rotate` replaces it")),
        Ok(None) => Err(format!("there are no keys under this Mac's id in {SERVICE}: the daemon makes them when it starts")),
        Err(StoreError::Refused(why)) => Err(format!("the Keychain did not give them ({why}): denied, or the keychain is locked")),
        Err(StoreError::Failed(why)) => Err(format!("the Keychain failed: {why}")),
    }
}

/// The store the daemon uses: the login Keychain on a Mac (or the keychain file `OTTO_KEYCHAIN` names, the tests'),
/// the Secret Service elsewhere (`secret-tool`; `OTTO_SECRET_TOOL` replaces the program, for the tests).
pub fn keychain() -> Box<dyn KeyStore> {
    #[cfg(target_os = "macos")]
    {
        Box::new(keychain::Keychain { path: std::env::var_os("OTTO_KEYCHAIN").map(std::path::PathBuf::from) })
    }
    #[cfg(not(target_os = "macos"))]
    {
        Box::new(secret_service::SecretService::new())
    }
}

#[cfg(target_os = "macos")]
mod keychain {
    //! The login Keychain through the Security framework, never with a dialog: a refusal is an answer, not a prompt
    //! the daemon would wait on. The item is made by this process, so its access list trusts this build of otto — or,
    //! once `otto install` signs it, every build signed by the same identity.

    use super::{KeyStore, SERVICE, StoreError};
    use core_foundation::array::CFArray;
    use core_foundation::base::TCFType;
    use security_framework::base::Error;
    use security_framework::os::macos::keychain::SecKeychain;
    use security_framework::os::macos::keychain_item::SecKeychainItem;
    use security_framework::os::macos::passwords::find_generic_password;
    use security_framework_sys::keychain::SecKeychainFindGenericPassword;
    use security_framework_sys::keychain_item::SecKeychainItemDelete;
    use std::path::PathBuf;
    use std::sync::Mutex;
    use zeroize::Zeroizing;

    const NOT_FOUND: i32 = -25300; // errSecItemNotFound
    /// errSecAuthFailed, errSecInteractionNotAllowed, errSecInteractionRequired: what the access list's refusal is
    /// with no dialog allowed — or a locked keychain.
    const REFUSED: [i32; 3] = [-25293, -25308, -25315];

    /// Whether dialogs are allowed is the process's, so one call at a time changes it.
    static QUIET: Mutex<()> = Mutex::new(());

    pub struct Keychain {
        /// A keychain file instead of the user's own — the tests' throwaway one.
        pub path: Option<PathBuf>,
    }

    fn quietly<T>(call: impl FnOnce() -> Result<T, StoreError>) -> Result<T, StoreError> {
        let _one = QUIET.lock().unwrap_or_else(|poisoned| poisoned.into_inner());
        let _quiet = SecKeychain::disable_user_interaction().map_err(|error| StoreError::Failed(describe(error)))?;
        call()
    }

    fn describe(error: Error) -> String {
        format!("{error} ({})", error.code())
    }

    fn failed(error: Error) -> StoreError {
        if REFUSED.contains(&error.code()) { StoreError::Refused(describe(error)) } else { StoreError::Failed(describe(error)) }
    }

    impl Keychain {
        fn keychains(&self) -> Result<Option<Vec<SecKeychain>>, StoreError> {
            match &self.path {
                Some(path) => Ok(Some(vec![SecKeychain::open(path).map_err(failed)?])),
                None => Ok(None),
            }
        }

        /// The item, found without reading its data — which needs no access, so even a refused item is found.
        fn item(keychains: Option<&[SecKeychain]>, account: &str) -> Result<Option<SecKeychainItem>, StoreError> {
            let array = keychains.map(CFArray::from_CFTypes);
            let keychains = array.as_ref().map_or(std::ptr::null(), |array| array.as_CFTypeRef());
            let mut item = std::ptr::null_mut();
            // SAFETY: the names are passed with their lengths; no data is asked for; a found item is ours to release.
            let status = unsafe {
                SecKeychainFindGenericPassword(
                    keychains,
                    SERVICE.len() as u32,
                    SERVICE.as_ptr().cast(),
                    account.len() as u32,
                    account.as_ptr().cast(),
                    std::ptr::null_mut(),
                    std::ptr::null_mut(),
                    &mut item,
                )
            };
            match status {
                0 => Ok(Some(unsafe { SecKeychainItem::wrap_under_create_rule(item) })),
                NOT_FOUND => Ok(None),
                code => Err(failed(Error::from_code(code))),
            }
        }
    }

    /// The item's data, the Keychain's dialog allowed: the owner's answer to it is the point (`otto signing keys`).
    pub fn read_asking(path: Option<PathBuf>, account: &str) -> Result<Option<Zeroizing<Vec<u8>>>, StoreError> {
        let keychains = Keychain { path }.keychains()?;
        match find_generic_password(keychains.as_deref(), SERVICE, account) {
            Ok((secret, _)) => Ok(Some(Zeroizing::new(secret.to_vec()))),
            Err(error) if error.code() == NOT_FOUND => Ok(None),
            Err(error) => Err(failed(error)),
        }
    }

    impl KeyStore for Keychain {
        fn read(&self, account: &str) -> Result<Option<Zeroizing<Vec<u8>>>, StoreError> {
            quietly(|| {
                let keychains = self.keychains()?;
                match find_generic_password(keychains.as_deref(), SERVICE, account) {
                    Ok((secret, _)) => Ok(Some(Zeroizing::new(secret.to_vec()))),
                    Err(error) if error.code() == NOT_FOUND => Ok(None),
                    Err(error) => Err(failed(error)),
                }
            })
        }

        fn write(&self, account: &str, secret: &[u8]) -> Result<(), StoreError> {
            quietly(|| {
                let keychains = self.keychains()?;
                match find_generic_password(keychains.as_deref(), SERVICE, account) {
                    // Its data changed in place: its access list stays.
                    Ok((_, mut item)) => return item.set_password(secret).map_err(failed),
                    Err(error) if error.code() == NOT_FOUND => {}
                    Err(error) if REFUSED.contains(&error.code()) => {
                        // An item an earlier build made: deleted, if the Keychain lets this build, to make it anew.
                        if let Some(item) = Self::item(keychains.as_deref(), account)? {
                            // SAFETY: a valid item reference, released by its wrapper afterwards.
                            let status = unsafe { SecKeychainItemDelete(item.as_concrete_TypeRef()) };
                            if status != 0 {
                                return Err(failed(Error::from_code(status)));
                            }
                        }
                    }
                    Err(error) => return Err(failed(error)),
                }
                let keychain = match keychains {
                    Some(keychains) => keychains.into_iter().next().ok_or_else(|| StoreError::Failed("no keychain".to_owned()))?,
                    None => SecKeychain::default().map_err(failed)?,
                };
                keychain.add_generic_password(SERVICE, account, secret).map_err(failed)
            })
        }
    }
}

#[cfg(test)]
pub mod tests {
    use super::*;
    use p256::ecdsa::VerifyingKey;
    use p256::ecdsa::signature::Verifier;
    use std::collections::HashMap;
    use std::path::PathBuf;

    /// A store in memory; `refused` plays a Keychain that will not give this build its item.
    #[derive(Default)]
    pub struct MemoryStore {
        pub items: Mutex<HashMap<String, Vec<u8>>>,
        pub refused: std::sync::atomic::AtomicBool,
    }

    impl KeyStore for MemoryStore {
        fn read(&self, account: &str) -> Result<Option<Zeroizing<Vec<u8>>>, StoreError> {
            let items = self.items.lock().unwrap();
            match items.get(account) {
                Some(_) if self.refused.load(std::sync::atomic::Ordering::SeqCst) => Err(StoreError::Refused("test".to_owned())),
                item => Ok(item.map(|item| Zeroizing::new(item.clone()))),
            }
        }
        fn write(&self, account: &str, secret: &[u8]) -> Result<(), StoreError> {
            self.items.lock().unwrap().insert(account.to_owned(), secret.to_vec());
            self.refused.store(false, std::sync::atomic::Ordering::SeqCst);
            Ok(())
        }
    }

    const MAC: &str = "q7ZpX2mN4vB8kT1w";

    fn docs(path: &str) -> serde_json::Value {
        let file = PathBuf::from(env!("CARGO_MANIFEST_DIR")).join("../docs/protocol/fixtures").join(path);
        serde_json::from_slice(&std::fs::read(file).unwrap()).unwrap()
    }

    /// The fixtures' test keys (`docs/protocol` → A Mac's keys): scalars that are the SHA-256 of two phrases.
    fn test_keys() -> Keys {
        let seal = p256::SecretKey::from_slice(&Sha256::digest(b"otto test seal key")).unwrap();
        let sign = SigningKey::from_slice(&Sha256::digest(b"otto test sign key")).unwrap();
        Keys::new(seal, sign, MAC)
    }

    fn verifies(action: &Action, sign: &str) -> bool {
        let check = || -> Option<()> {
            let key = VerifyingKey::from_sec1_bytes(&URL_SAFE_NO_PAD.decode(sign).ok()?).ok()?;
            let signature = Signature::from_der(&STANDARD.decode(action.signature.as_ref()?).ok()?).ok()?;
            key.verify(signed_text(action).as_bytes(), &signature).ok()
        };
        check().is_some()
    }

    #[test]
    fn the_test_keys_are_the_fixtures() {
        let keys = test_keys();
        let home: MacKeys = serde_json::from_value(docs("macs/home.json")["keys"].clone()).unwrap();
        assert_eq!(keys.public, home);
        assert_eq!(keys.public.kid.len(), 22);
        let pairing: MacKeys = serde_json::from_value(docs("pairing/open.json")["keys"].clone()).unwrap();
        assert_eq!(pairing, home);
        assert_eq!(URL_SAFE_NO_PAD.decode(&keys.public.seal).unwrap().len(), 65);
    }

    #[test]
    fn the_kid_covers_both_keys_and_the_mac() {
        let keys = test_keys();
        let seal = URL_SAFE_NO_PAD.decode(&keys.public.seal).unwrap();
        let sign = URL_SAFE_NO_PAD.decode(&keys.public.sign).unwrap();
        assert_eq!(kid(&seal, &sign, MAC), keys.public.kid);
        assert_ne!(kid(&seal, &sign, "another-mac-id00"), keys.public.kid);
        assert_ne!(kid(&sign, &seal, MAC), keys.public.kid);
    }

    #[test]
    fn a_card_is_signed_as_the_fixtures_are() {
        let keys = test_keys();
        for name in ["open-command.json", "open-script.json", "running.json", "done.json", "open-escapes.json"] {
            let fixture: Action = serde_json::from_value(docs(&format!("actions/{name}"))).unwrap();
            assert!(verifies(&fixture, &keys.public.sign), "{name} verifies with the fixtures' key");
            let mut signed = fixture.clone();
            keys.sign_card(&mut signed);
            // RFC 6979: the same key and text give the same signature.
            assert_eq!(signed.signature, fixture.signature, "{name}");
            assert_eq!(signed.kid, fixture.kid, "{name}");
        }
    }

    #[test]
    fn what_a_card_says_is_signed_and_its_state_is_not() {
        let keys = test_keys();
        let mut action: Action = serde_json::from_value(docs("actions/open-command.json")).unwrap();
        keys.sign_card(&mut action);
        let text = signed_text(&action);
        assert!(text.contains("\"kid\":") && text.contains("\"digest\":") && text.contains("\"title\":"));
        assert!(!text.contains("\"state\":") && !text.contains("\"signature\":") && !text.contains("\"updatedAt\":"));

        let mut ran = action.clone();
        ran.state = crate::protocol::ActionState::Done;
        ran.updated_at += 1;
        assert!(verifies(&ran, &keys.public.sign), "its state changes, its signature holds");
        for change in [
            |action: &mut Action| action.title.push('!'),
            |action: &mut Action| action.purpose.push('!'),
            |action: &mut Action| action.expires_at += 1,
            |action: &mut Action| action.mac_id.push('x'),
            |action: &mut Action| action.run.cwd.push('x'),
            |action: &mut Action| action.kid = Some("another".to_owned()),
        ] {
            let mut changed = action.clone();
            change(&mut changed);
            assert!(!verifies(&changed, &keys.public.sign));
        }
        let other = Keys::generate(MAC);
        assert!(!verifies(&action, &other.public.sign), "another Mac's key");
    }

    #[test]
    fn the_keys_are_made_once_and_kept() {
        let seal = Seal::new(Box::new(MemoryStore::default()));
        assert!(seal.keys().is_none());
        seal.load(MAC);
        let first = seal.status().unwrap();
        let again = Seal::new(Box::new(MemoryStore::default()));
        again.load(MAC);
        assert_ne!(again.status().unwrap().kid, first.kid, "another Mac's store, other keys");

        let store = MemoryStore::default();
        let secret = test_keys().secret();
        store.items.lock().unwrap().insert(MAC.to_owned(), secret.to_vec());
        let seal = Seal::new(Box::new(store));
        seal.load(MAC);
        assert_eq!(seal.status().unwrap(), test_keys().public, "the kept keys, read back");
        assert_eq!(format!("{:?}", seal.keys().unwrap()), format!("Keys {{ kid: {:?}, .. }}", test_keys().public.kid));
    }

    #[test]
    fn a_refused_item_is_never_replaced_unasked() {
        let store = MemoryStore::default();
        store.items.lock().unwrap().insert(MAC.to_owned(), test_keys().secret().to_vec());
        store.refused.store(true, std::sync::atomic::Ordering::SeqCst);
        let seal = Seal::new(Box::new(store));
        seal.load(MAC);
        assert!(seal.keys().is_none());
        let reason = seal.status().unwrap_err();
        assert!(reason.contains("otto signing setup") && reason.contains("otto seal rotate"), "{reason}");
        seal.load(MAC);
        assert!(seal.keys().is_none(), "a retry makes no keys over the refused ones");

        let rotated = seal.rotate(MAC).unwrap();
        assert_ne!(rotated.kid, test_keys().public.kid);
        assert_eq!(seal.status().unwrap(), rotated);
    }

    #[test]
    fn an_item_that_holds_no_keys_is_said_so() {
        let store = MemoryStore::default();
        store.items.lock().unwrap().insert(MAC.to_owned(), vec![1; 10]);
        let seal = Seal::new(Box::new(store));
        seal.load(MAC);
        assert!(seal.status().unwrap_err().contains("holds no keys otto can use"));
    }
}

/// The Secret Service (GNOME Keyring, KWallet) through libsecret's `secret-tool`, for Linux and WSL2: the keys are one
/// item, base64 text, under the same service and the `macId` as the Mac's Keychain item. No `secret-tool`, no D-Bus
/// session or a locked collection is `Failed` with the program's words — the daemon then has no keys, and says why.
/// Compiled on every OS so its tests run with a fake program.
#[cfg_attr(target_os = "macos", allow(dead_code))]
pub mod secret_service {
    use super::{KeyStore, SERVICE, StoreError};
    use base64::Engine;
    use base64::engine::general_purpose::STANDARD;
    use std::io::Write;
    use std::path::PathBuf;
    use std::process::{Command, Stdio};
    use zeroize::Zeroizing;

    pub struct SecretService {
        program: Option<PathBuf>,
    }

    impl SecretService {
        pub fn new() -> Self {
            Self { program: std::env::var_os("OTTO_SECRET_TOOL").map(PathBuf::from).or_else(|| crate::paths::program("secret-tool")) }
        }

        /// The tests' fake program.
        #[cfg(test)]
        pub fn with_program(program: PathBuf) -> Self {
            Self { program: Some(program) }
        }

        fn command(&self) -> Result<Command, StoreError> {
            let program = self.program.as_ref().ok_or_else(|| {
                StoreError::Failed("no Secret Service on this computer: install libsecret's `secret-tool` (libsecret-tools) and a keyring".to_owned())
            })?;
            Ok(Command::new(program))
        }
    }

    impl KeyStore for SecretService {
        fn name(&self) -> &'static str {
            "Secret Service"
        }

        fn read(&self, account: &str) -> Result<Option<Zeroizing<Vec<u8>>>, StoreError> {
            let output = self
                .command()?
                .args(["lookup", "service", SERVICE, "account", account])
                .stdin(Stdio::null())
                .output()
                .map_err(|error| StoreError::Failed(format!("secret-tool: {error}")))?;
            if !output.status.success() {
                let why = String::from_utf8_lossy(&output.stderr).trim().to_owned();
                // `secret-tool lookup` finds nothing with status 1 and no words.
                return if why.is_empty() && output.status.code() == Some(1) { Ok(None) } else { Err(StoreError::Failed(why)) };
            }
            let text = Zeroizing::new(String::from_utf8_lossy(&output.stdout).trim().to_owned());
            if text.is_empty() {
                return Ok(None);
            }
            STANDARD
                .decode(text.as_bytes())
                .map(Zeroizing::new)
                .map(Some)
                .map_err(|_| StoreError::Failed("the item is not base64 text".to_owned()))
        }

        fn write(&self, account: &str, secret: &[u8]) -> Result<(), StoreError> {
            let mut child = self
                .command()?
                .args(["store", "--label=Otto keys", "service", SERVICE, "account", account])
                .stdin(Stdio::piped())
                .stdout(Stdio::null())
                .stderr(Stdio::piped())
                .spawn()
                .map_err(|error| StoreError::Failed(format!("secret-tool: {error}")))?;
            let text = Zeroizing::new(STANDARD.encode(secret));
            if let Some(mut stdin) = child.stdin.take() {
                stdin.write_all(text.as_bytes()).map_err(|error| StoreError::Failed(format!("secret-tool: {error}")))?;
            }
            let output = child.wait_with_output().map_err(|error| StoreError::Failed(format!("secret-tool: {error}")))?;
            if output.status.success() {
                Ok(())
            } else {
                Err(StoreError::Failed(String::from_utf8_lossy(&output.stderr).trim().to_owned()))
            }
        }
    }

    #[cfg(unix)]
    #[cfg(test)]
    mod tests {
        use super::*;
        use std::os::unix::fs::PermissionsExt;

        /// A fake `secret-tool`: items are files under `dir`; an empty `dir/broken` makes it fail like a locked keyring.
        fn fake(dir: &std::path::Path) -> SecretService {
            let script = dir.join("secret-tool");
            std::fs::write(
                &script,
                format!(
                    "#!/bin/sh\nd='{}'\nif [ -e \"$d/broken\" ]; then echo 'Cannot autolaunch D-Bus without X11 $DISPLAY' >&2; exit 1; fi\n\
                     case \"$1\" in\n\
                     lookup) f=\"$d/item-$5\"; [ -f \"$f\" ] || exit 1; cat \"$f\";;\n\
                     store) f=\"$d/item-$6\"; cat > \"$f\";;\n\
                     esac\n",
                    dir.display()
                ),
            )
            .unwrap();
            std::fs::set_permissions(&script, std::fs::Permissions::from_mode(0o755)).unwrap();
            SecretService::with_program(script)
        }

        fn scratch(name: &str) -> PathBuf {
            let dir = std::env::temp_dir().join(format!("otto-secret-service-{name}-{}", std::process::id()));
            let _ = std::fs::remove_dir_all(&dir);
            std::fs::create_dir_all(&dir).unwrap();
            dir
        }

        #[test]
        fn keys_are_written_read_back_and_replaced() {
            let dir = scratch("roundtrip");
            let store = fake(&dir);
            assert!(store.read("mac1").unwrap().is_none());
            store.write("mac1", &[7u8; 64]).unwrap();
            assert_eq!(&**store.read("mac1").unwrap().unwrap(), &[7u8; 64][..]);
            store.write("mac1", &[9u8; 64]).unwrap();
            assert_eq!(&**store.read("mac1").unwrap().unwrap(), &[9u8; 64][..]);
            assert!(store.read("mac2").unwrap().is_none());
            let _ = std::fs::remove_dir_all(&dir);
        }

        #[test]
        fn a_keyring_that_fails_says_why_and_a_missing_program_is_told() {
            let dir = scratch("broken");
            let store = fake(&dir);
            std::fs::write(dir.join("broken"), "").unwrap();
            let StoreError::Failed(why) = store.read("mac1").unwrap_err() else { panic!("not Failed") };
            assert!(why.contains("D-Bus"), "{why}");
            assert!(store.write("mac1", b"x").is_err());
            let none = SecretService { program: None };
            let StoreError::Failed(why) = none.read("mac1").unwrap_err() else { panic!("not Failed") };
            assert!(why.contains("secret-tool"), "{why}");
            let _ = std::fs::remove_dir_all(&dir);
        }

        #[test]
        fn the_daemon_without_a_keyring_has_no_keys_and_the_reason() {
            let none = Box::new(SecretService { program: None });
            let error = super::super::load(&*none, "mac1").map(|_| ()).unwrap_err();
            assert!(error.contains("Secret Service failed"), "{error}");
        }
    }
}
