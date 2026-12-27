//! `otto signing`: the identity `otto install` signs otto with, so every build has one designated requirement: the
//! Keychain gives this Mac's keys (`docs/protocol` → A Mac's keys) to a rebuilt otto without a dialog, and macOS
//! privacy grants — Desktop, Documents — keep matching it. `cargo install` alone signs otto ad hoc: a new identity
//! every build.
//!
//! Two kinds of identity:
//! - An Apple-issued one the owner chose with `otto signing use` (Apple Development, from a free Apple ID in Xcode):
//!   otto is signed with the requirement `identifier "io.thernal.otto" and anchor apple generic and … leaf[subject.OU]
//!   = <team>`, and the Keychain files the keys under the team (`teamid:` in the item's partition list), so a rebuilt
//!   otto — and one signed after the certificate is renewed — reads them. `otto signing keys` lets it, once.
//! - Otherwise «Otto local code signing», a self-signed certificate and its key in the login keychain, made once by
//!   `otto signing setup`. Its builds share one designated requirement, but the Keychain partitions an item a
//!   self-signed program made by that build's code hash (`cdhash:`): a rebuild is refused the keys made before it.
//!
//! Nothing need trust the local certificate, and codesign needs nothing more. Its key is given to codesign only — but
//! any of the owner's processes may run codesign, so the identity is the owner's: no guard against code running as them.

use anyhow::{Context, Result, bail};
use std::os::unix::fs::DirBuilderExt;
use std::path::{Path, PathBuf};
use std::process::{Command, Stdio};

const IDENTITY: &str = "Otto local code signing";
/// The kinds of Apple-issued code-signing identity `otto signing use` offers: each names its team.
const APPLE_ISSUED: [&str; 4] = ["Apple Development: ", "Developer ID Application: ", "Mac Developer: ", "Apple Distribution: "];
/// The identifier every signed build carries.
pub const IDENTIFIER: &str = "io.thernal.otto";
/// macOS's own LibreSSL: its PKCS#12 is one `security import` reads (OpenSSL 3's needs `-legacy`).
const OPENSSL: &str = "/usr/bin/openssl";
const SECURITY: &str = "/usr/bin/security";
const CODESIGN: &str = "/usr/bin/codesign";
const CERTIFICATE: &str = "[req]
distinguished_name = name
prompt = no
x509_extensions = signing
[name]
CN = Otto local code signing
[signing]
basicConstraints = critical, CA:false
keyUsage = critical, digitalSignature
extendedKeyUsage = critical, codeSigning
";

/// A keychain file instead of the login keychain — the tests' throwaway one.
fn keychain() -> Option<PathBuf> {
    std::env::var_os("OTTO_SIGNING_KEYCHAIN").map(PathBuf::from)
}

/// `target`: the binary for `setup`, `sign` and `status` (this otto when none), the identity's name for `use`.
pub fn run(action: &str, target: Option<String>) -> Result<()> {
    match action {
        "use" => return choose(target.as_deref()),
        "keys" => return keys(),
        _ => {}
    }
    let binary = match target {
        Some(binary) => PathBuf::from(binary),
        None => std::env::current_exe()?,
    };
    let binary = binary.canonicalize().with_context(|| format!("no file {}", binary.display()))?;
    match action {
        "setup" => {
            setup()?;
            sign(&binary)?;
            println!("Signed {} with it. Now `otto install`: it signs every install from here on.", binary.display());
            Ok(())
        }
        "sign" => {
            let identity = sign(&binary)?;
            println!("Signed {} with {}.", binary.display(), identity.label());
            Ok(())
        }
        "status" => status(&binary),
        action => bail!("no action {action}: use, keys, setup, status, sign [binary]"),
    }
}

/// What otto is signed with: an Apple-issued identity the owner chose, by its team, or the local one.
pub enum Identity {
    Apple { hash: String, name: String, team: String },
    Local { hash: String },
}

impl Identity {
    fn hash(&self) -> &str {
        match self {
            Self::Apple { hash, .. } | Self::Local { hash } => hash,
        }
    }

    fn label(&self) -> String {
        match self {
            Self::Apple { name, team, .. } => format!("«{name}» (team {team})"),
            Self::Local { .. } => format!("«{IDENTITY}»"),
        }
    }
}

/// `~/.config/otto/signing.json`: the Apple-issued identity `otto signing use` chose, and its team.
#[derive(serde::Serialize, serde::Deserialize)]
struct Chosen {
    identity: String,
    team: String,
}

fn chosen_path() -> PathBuf {
    // One for every Otto of this user: they run the same program, and the last to sign it would take the keys from the others.
    crate::paths::shared_dir().join("signing.json")
}

fn chosen() -> Option<Chosen> {
    serde_json::from_str(&std::fs::read_to_string(chosen_path()).ok()?).ok()
}

/// The identity otto is signed with: the chosen one — an error when the keychain no longer holds it valid — or the
/// local one; `None` when neither is there.
pub fn current() -> Result<Option<Identity>> {
    let Some(chosen) = chosen() else {
        return Ok(identity()?.map(|hash| Identity::Local { hash }));
    };
    let hash = identity_in(&listing(true)?, &chosen.identity).with_context(|| {
        format!(
            "«{}», which `otto signing use` chose, is no valid identity in the keychain — expired or removed: renew it in \
             Xcode (Settings → Accounts → Manage Certificates → +), or `otto signing use local`",
            chosen.identity
        )
    })?;
    Ok(Some(Identity::Apple { hash, name: chosen.identity, team: chosen.team }))
}

/// `security find-identity`'s listing of code-signing identities; with `valid`, only those a trusted root issued.
fn listing(valid: bool) -> Result<String> {
    let mut command = Command::new(SECURITY);
    command.arg("find-identity");
    if valid {
        command.arg("-v");
    }
    command.args(["-p", "codesigning"]);
    if let Some(keychain) = keychain() {
        command.arg(keychain);
    }
    let output = command.output().context("running security")?;
    if !output.status.success() {
        bail!("security find-identity: {}", String::from_utf8_lossy(&output.stderr).trim());
    }
    Ok(String::from_utf8_lossy(&output.stdout).into_owned())
}

/// `otto signing use [name|local]`: signs otto from here on with an Apple-issued identity, by its team — or, `local`,
/// with «Otto local code signing» again. With no name, the identities there are to choose from.
fn choose(name: Option<&str>) -> Result<()> {
    match name {
        None => {
            let listed = listing(true)?;
            let apple: Vec<&str> = listed
                .lines()
                .filter_map(|line| line.split_once('"').map(|(_, rest)| rest.trim_end_matches('"')))
                .filter(|name| APPLE_ISSUED.iter().any(|kind| name.starts_with(kind)))
                .collect();
            if apple.is_empty() {
                println!(
                    "No Apple-issued code-signing identity in the keychain. Xcode makes one from an Apple ID, free: \
                     Settings → Accounts → + → Apple ID, then Manage Certificates → + → Apple Development."
                );
            } else {
                println!("Identities to sign otto with — `otto signing use \"<name>\"`:");
                for name in apple {
                    println!("  {name}");
                }
            }
            println!("`otto signing use local` signs it with «{IDENTITY}» again.");
            Ok(())
        }
        Some("local") => {
            match std::fs::remove_file(chosen_path()) {
                Ok(()) => {}
                Err(error) if error.kind() == std::io::ErrorKind::NotFound => {}
                Err(error) => return Err(error).context("removing the chosen identity"),
            }
            println!("otto is signed with «{IDENTITY}» from the next `otto install` (`otto signing setup` makes it).");
            Ok(())
        }
        Some(name) => {
            identity_in(&listing(true)?, name).with_context(|| {
                format!("no valid code-signing identity «{name}» in the keychain: `otto signing use` lists them")
            })?;
            let team = team_of(name)?;
            let json = serde_json::to_vec_pretty(&Chosen { identity: name.to_owned(), team: team.clone() })?;
            crate::paths::write_atomic(&chosen_path(), &json).context("keeping the chosen identity")?;
            let binary = std::env::current_exe()?.canonicalize()?;
            sign(&binary)?;
            println!(
                "Signed {} with «{name}», by its team {team}; `otto install` signs every install so from here on.\n\
                 Now `otto signing keys`, once: the Keychain asks you to let this otto have this Mac's keys — type your \
                 login password and choose Always Allow — and from then on every otto signed so reads them with no dialog.",
                binary.display()
            );
            Ok(())
        }
    }
}

/// The team an Apple-issued identity's certificate names (its subject's OU).
fn team_of(name: &str) -> Result<String> {
    let mut find = Command::new(SECURITY);
    find.args(["find-certificate", "-c", name, "-p"]);
    if let Some(keychain) = keychain() {
        find.arg(keychain);
    }
    let found = find.output().context("running security")?;
    if !found.status.success() {
        bail!("security find-certificate: {}", String::from_utf8_lossy(&found.stderr).trim());
    }
    let mut openssl = Command::new(OPENSSL)
        .args(["x509", "-noout", "-subject"])
        .stdin(Stdio::piped())
        .stdout(Stdio::piped())
        .stderr(Stdio::piped())
        .spawn()
        .context("running openssl")?;
    {
        use std::io::Write;
        let mut stdin = openssl.stdin.take().context("openssl's input")?;
        stdin.write_all(&found.stdout)?;
    }
    let read = openssl.wait_with_output()?;
    let subject = String::from_utf8_lossy(&read.stdout);
    team_in(&subject).with_context(|| format!("«{name}»'s certificate names no team: {}", subject.trim()))
}

/// The team in a certificate's subject as openssl prints it — `/CN=…/OU=ABCDE12345/O=…` (LibreSSL) or
/// `CN = …, OU = ABCDE12345, O = …`: ten capitals and digits.
fn team_in(subject: &str) -> Option<String> {
    subject.split(['/', ',']).find_map(|part| {
        let (key, value) = part.split_once('=')?;
        let value = value.trim();
        let is_team = value.len() == 10 && value.chars().all(|c| c.is_ascii_uppercase() || c.is_ascii_digit());
        (key.trim() == "OU" && is_team).then(|| value.to_owned())
    })
}

/// The designated requirement every build signed with an Apple-issued identity carries: its team's, so a renewed
/// certificate signs builds the Keychain and macOS privacy still take for this otto.
fn requirement(team: &str) -> String {
    format!(
        "designated => identifier \"{IDENTIFIER}\" and anchor apple generic and certificate 1[field.1.2.840.113635.100.6.2.1] \
         exists and certificate leaf[subject.OU] = \"{team}\""
    )
}

/// `otto signing keys`: this Mac's keys, read by this otto with the Keychain's dialog allowed — the owner's Always
/// Allow there lets every otto signed like this one have them from then on.
fn keys() -> Result<()> {
    #[cfg(not(target_os = "macos"))]
    {
        bail!("only a Mac keeps its keys in the Keychain");
    }
    #[cfg(target_os = "macos")]
    {
        let path = crate::paths::mac_id();
        let mac_id = std::fs::read_to_string(&path).with_context(|| format!("reading {}", path.display()))?;
        println!(
            "Reading this Mac's keys as this otto. If the Keychain asks, type your login password and choose Always \
             Allow (Allow lets this one read only)."
        );
        let kid = crate::daemon::seal::trust(mac_id.trim()).map_err(anyhow::Error::msg)?;
        println!("This otto has this Mac's keys, kid {kid}. The daemon takes them within five minutes, or when it restarts.");
        Ok(())
    }
}

/// The local identity's SHA-1, as codesign takes it; `None` when it was never made.
pub fn identity() -> Result<Option<String>> {
    Ok(identity_in(&listing(false)?, IDENTITY))
}

/// The hash of identity `name` in `security find-identity`'s listing — `1) <SHA-1> "<name>" (<why not valid>)`; an
/// untrusted certificate is listed too unless `-v`, which is all codesign needs for the local one.
fn identity_in(listing: &str, name: &str) -> Option<String> {
    let name = format!("\"{name}\"");
    listing.lines().find_map(|line| {
        let (_, rest) = line.trim().split_once(") ")?;
        let (hash, label) = rest.split_once(' ')?;
        let is_hash = hash.len() == 40 && hash.chars().all(|c| c.is_ascii_hexdigit());
        (is_hash && label.starts_with(&name)).then(|| hash.to_owned())
    })
}

/// Makes the identity unless it is there, then lets codesign use its key without asking — which takes the login
/// keychain's password, typed to `security` itself.
fn setup() -> Result<()> {
    match identity()? {
        Some(hash) => println!("«{IDENTITY}» is in the keychain already ({}).", &hash[..8]),
        None => {
            make()?;
            let hash = identity()?.context("the identity was imported, but security does not list it")?;
            println!("Made «{IDENTITY}» ({}): a self-signed certificate and its key, in the keychain.", &hash[..8]);
        }
    }
    println!(
        "So codesign may use its key without a dialog, macOS wants your login keychain's password: you type it to \
         `security`, otto never sees it."
    );
    let mut command = Command::new(SECURITY);
    command.args(["set-key-partition-list", "-S", "apple-tool:,apple:", "-s", "-l", IDENTITY]);
    if let Some(keychain) = keychain() {
        command.arg(keychain);
    }
    // The prompt and the password go between the owner and `security`; its listing of the key is left out.
    if !command.stdout(Stdio::null()).status().context("running security")?.success() {
        bail!("the keychain did not take the password, so codesign cannot use the identity yet: `otto signing setup` again");
    }
    Ok(())
}

/// The certificate and its key, made in a folder only the owner reads and imported; the files are gone after.
fn make() -> Result<()> {
    let folder = std::env::temp_dir().join(format!("otto-signing-{}", std::process::id()));
    std::fs::DirBuilder::new().mode(0o700).create(&folder).with_context(|| format!("making {}", folder.display()))?;
    let made = make_in(&folder);
    for file in ["otto.cnf", "key.pem", "certificate.pem", "identity.p12"] {
        let _ = std::fs::remove_file(folder.join(file));
    }
    let _ = std::fs::remove_dir(&folder);
    made
}

fn make_in(folder: &Path) -> Result<()> {
    std::fs::write(folder.join("otto.cnf"), CERTIFICATE)?;
    let quiet = |command: &mut Command, what: &str| -> Result<()> {
        let output = command.current_dir(folder).stdin(Stdio::null()).output().with_context(|| format!("running {what}"))?;
        if !output.status.success() {
            bail!("{what}: {}", String::from_utf8_lossy(&output.stderr).trim());
        }
        Ok(())
    };
    quiet(
        Command::new(OPENSSL).args(["req", "-x509", "-newkey", "rsa:2048", "-nodes", "-days", "3650"]).args([
            "-keyout",
            "key.pem",
            "-out",
            "certificate.pem",
            "-config",
            "otto.cnf",
        ]),
        "openssl req",
    )?;
    // Only to carry the key into the keychain, a moment later: random, and gone with the file.
    let passphrase: String = rand::random::<[u8; 16]>().iter().map(|byte| format!("{byte:02x}")).collect();
    quiet(
        Command::new(OPENSSL)
            .args(["pkcs12", "-export", "-inkey", "key.pem", "-in", "certificate.pem", "-name", IDENTITY])
            .args(["-out", "identity.p12", "-passout", "env:OTTO_P12"])
            .env("OTTO_P12", &passphrase),
        "openssl pkcs12",
    )?;
    // No `-f pkcs12`: told the format, `security` labels the key "Imported Private Key" instead of the identity's name,
    // which `set-key-partition-list -l` finds it by.
    let mut import = Command::new(SECURITY);
    import.args(["import", "identity.p12", "-P", &passphrase, "-T", CODESIGN]);
    if let Some(keychain) = keychain() {
        import.arg("-k").arg(keychain);
    }
    quiet(&mut import, "security import")
}

/// Signs `binary` with the identity: a signed copy beside it, checked, then moved over it — a running otto keeps
/// the file it started from. Returns the identity.
pub fn sign(binary: &Path) -> Result<Identity> {
    let identity = current()?.context("no signing identity on this Mac: `otto signing use` or `otto signing setup`, once")?;
    let name = binary.file_name().context("no file name")?.to_string_lossy();
    let copy = binary.with_file_name(format!(".{name}.signing"));
    std::fs::copy(binary, &copy).with_context(|| format!("copying {}", binary.display()))?;
    let signed = (|| -> Result<()> {
        let mut command = Command::new(CODESIGN);
        command.args(["--force", "--sign", identity.hash(), "--identifier", IDENTIFIER, "--timestamp=none"]);
        if let Identity::Apple { team, .. } = &identity {
            command.arg("--requirements").arg(format!("={}", requirement(team)));
        }
        if let Some(keychain) = keychain() {
            command.arg("--keychain").arg(keychain);
        }
        let output = command.arg(&copy).output().context("running codesign")?;
        if !output.status.success() {
            bail!("codesign: {}", String::from_utf8_lossy(&output.stderr).trim());
        }
        let verified = Command::new(CODESIGN).args(["--verify", "--strict"]).arg(&copy).output()?;
        if !verified.status.success() {
            bail!("codesign --verify: {}", String::from_utf8_lossy(&verified.stderr).trim());
        }
        std::fs::rename(&copy, binary).with_context(|| format!("replacing {}", binary.display()))?;
        Ok(())
    })();
    if signed.is_err() {
        let _ = std::fs::remove_file(&copy);
    }
    signed.map(|()| identity)
}

/// `binary`'s designated requirement — what the Keychain's access list and macOS privacy match it by. An ad-hoc
/// signature's is implicit, its code's hash: codesign prints it as a comment.
fn designated(binary: &Path) -> Result<String> {
    let output = Command::new(CODESIGN).args(["--display", "-r-"]).arg(binary).output().context("running codesign")?;
    let text = format!("{}{}", String::from_utf8_lossy(&output.stdout), String::from_utf8_lossy(&output.stderr));
    text.lines()
        .find_map(|line| line.strip_prefix("designated => ").or_else(|| line.strip_prefix("# designated => ")))
        .map(str::to_owned)
        .with_context(|| format!("{} is not signed: {}", binary.display(), text.trim()))
}

fn status(binary: &Path) -> Result<()> {
    let identity = match current() {
        Ok(identity) => identity,
        Err(error) => {
            println!("Identity: {error:#}");
            None
        }
    };
    match &identity {
        Some(Identity::Local { hash }) => println!("Identity: «{IDENTITY}» ({hash})."),
        Some(Identity::Apple { hash, name, team }) => println!("Identity: «{name}», team {team} ({hash})."),
        None if chosen().is_none() => println!("Identity: none — `otto signing use` or `otto signing setup` makes one, once."),
        None => {}
    }
    let requirement = designated(binary)?;
    let ours = identity.is_some_and(|identity| is_ours(&requirement, &identity));
    println!("{}: {requirement}", binary.display());
    println!(
        "{}",
        if ours {
            "Signed with it: a rebuilt otto signed the same way reads this Mac's keys with no dialog."
        } else {
            "Not signed with it: after the next `cargo install` the Keychain refuses this Mac's keys to the new build."
        }
    );
    Ok(())
}

/// Whether a designated requirement is the identity's: its identifier and its certificate — or, Apple-issued, its team.
fn is_ours(requirement: &str, identity: &Identity) -> bool {
    // codesign prints a plain value without its quotes: compared without any.
    let requirement = requirement.replace('"', "").to_ascii_lowercase();
    let signed_by = match identity {
        Identity::Local { hash } => requirement.contains(&format!("certificate leaf = h{}", hash.to_ascii_lowercase())),
        Identity::Apple { team, .. } => {
            requirement.contains("anchor apple generic")
                && requirement.contains(&format!("certificate leaf[subject.ou] = {}", team.to_ascii_lowercase()))
        }
    };
    requirement.contains(&format!("identifier {IDENTIFIER}")) && signed_by
}

/// `otto install`'s part: signs the installed otto with the identity, or says how to make one.
pub fn for_install(binary: &Path, dry_run: bool) -> Result<()> {
    // Signing is macOS's: nothing else asks a binary for a certificate.
    if !cfg!(target_os = "macos") {
        return Ok(());
    }
    match current() {
        Ok(Some(identity)) if dry_run => println!("{}: would sign with {}", binary.display(), identity.label()),
        Ok(Some(_)) => {
            let identity = sign(binary).context("signing otto (`otto signing status` tells more)")?;
            println!("{}: signed with {}", binary.display(), identity.label());
        }
        Ok(None) => eprintln!(
            "warning: {} stays signed ad hoc — there is no signing identity on this Mac. After the next `cargo install` \
             the Keychain refuses this Mac's keys to the new build (it relays nothing to your other computers then) and macOS asks again for \
             Desktop and Documents. Run `otto signing use` (an Apple Development identity, by its team) or `otto \
             signing setup` (it asks for your login keychain's password) once, then `otto install` again.",
            binary.display()
        ),
        Err(error) => eprintln!("warning: {error:#}; otto stays as cargo signed it"),
    }
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn the_identity_is_found_in_the_listing_untrusted_too() {
        let listing = "\nPolicy: Code Signing\n  Matching identities\n  1) 0123456789ABCDEF0123456789ABCDEF01234567 \"Apple Development: x (FGHIJ67890)\"\n  2) 00112233445566778899AABBCCDDEEFF00112233 \"Otto local code signing\" (CSSMERR_TP_NOT_TRUSTED)\n     2 identities found\n\n  Valid identities only\n     0 valid identities found\n";
        assert_eq!(identity_in(listing, IDENTITY).as_deref(), Some("00112233445566778899AABBCCDDEEFF00112233"));
        assert_eq!(
            identity_in(listing, "Apple Development: x (FGHIJ67890)").as_deref(),
            Some("0123456789ABCDEF0123456789ABCDEF01234567")
        );
        assert_eq!(identity_in("  1) 00112233445566778899AABBCCDDEEFF00112233 \"Otto local code signing 2\"", IDENTITY), None);
        assert_eq!(identity_in(listing, "Apple Development: x"), None, "a name is the whole name");
        assert_eq!(identity_in("     0 identities found", IDENTITY), None);
    }

    #[test]
    fn a_requirement_is_ours_by_identifier_and_certificate() {
        let local = Identity::Local { hash: "00112233445566778899AABBCCDDEEFF00112233".to_owned() };
        let ours = "identifier \"io.thernal.otto\" and certificate leaf = H\"00112233445566778899aabbccddeeff00112233\"";
        assert!(is_ours(ours, &local));
        assert!(!is_ours("cdhash H\"0123\"", &local), "ad hoc");
        assert!(!is_ours(&ours.replace("io.thernal.otto", "other"), &local));
    }

    #[test]
    fn an_apple_issued_identity_signs_by_its_team() {
        let apple = Identity::Apple { hash: "0123".to_owned(), name: "Apple Development: x".to_owned(), team: "ABCDE12345".to_owned() };
        // As codesign prints the requirement otto signs with: the team without its quotes.
        let printed = "identifier \"io.thernal.otto\" and anchor apple generic and certificate 1[field.1.2.840.113635.100.6.2.1] /* exists */ and certificate leaf[subject.OU] = ABCDE12345";
        assert!(is_ours(printed, &apple));
        assert!(is_ours(&requirement("ABCDE12345").replace("designated => ", ""), &apple), "the one otto signs with");
        assert!(!is_ours(&printed.replace("ABCDE12345", "KLMNO24680"), &apple), "another team");
        assert!(!is_ours(&printed.replace("anchor apple generic and ", ""), &apple), "not Apple-issued");
        let local = Identity::Local { hash: "00112233445566778899AABBCCDDEEFF00112233".to_owned() };
        assert!(!is_ours(printed, &local));
    }

    #[test]
    fn the_team_is_read_from_either_openssl_s_subject() {
        let libressl = "subject= /UID=ABCDEF1234/CN=Apple Development: a@b.c (FGHIJ67890)/OU=ABCDE12345/O=Some One/C=US\n";
        assert_eq!(team_in(libressl).as_deref(), Some("ABCDE12345"));
        let openssl = "subject=UID = ABCDEF1234, CN = Apple Development: a@b.c (FGHIJ67890), OU = ABCDE12345, O = Some One, C = US";
        assert_eq!(team_in(openssl).as_deref(), Some("ABCDE12345"));
        assert_eq!(team_in("subject= /CN=Otto local code signing"), None);
    }
}
