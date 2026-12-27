//! Where otto keeps its files — `~/.config/otto/`, each overridable for tests — and finds the programs it
//! runs.

use std::env;
use std::path::PathBuf;

/// Which of this user's Ottos this is: `None` for the first, else what `OTTO_INSTANCE` names (`2`) — another one beside it, with an
/// owner, a phone, a Firebase project, accounts and terminals of its own. Its daemon's service sets it, and the terminals that
/// daemon opens carry it on to the hooks and commands run there.
pub fn instance() -> Option<String> {
    let named = env::var("OTTO_INSTANCE").ok().filter(|name| !name.is_empty())?;
    if !is_instance(&named) {
        // Never taken for the first one: it would act on that one's files.
        eprintln!("otto: OTTO_INSTANCE is 1 to 12 small letters and digits, not «{named}»");
        std::process::exit(2);
    }
    Some(named)
}

fn is_instance(name: &str) -> bool {
    (1..=12).contains(&name.len()) && name.bytes().all(|byte| byte.is_ascii_lowercase() || byte.is_ascii_digit())
}

/// What this Otto's files, service and terminals are named after: `otto`, or `otto-2`.
pub fn own_name() -> String {
    named(instance().as_deref())
}

pub fn named(instance: Option<&str>) -> String {
    instance.map_or_else(|| "otto".to_owned(), |name| format!("otto-{name}"))
}

pub fn config_dir() -> PathBuf {
    config_dir_of(&own_name())
}

/// The first Otto's folder: what every Otto of this user shares, the voice models and how the program is signed, is there once.
pub fn shared_dir() -> PathBuf {
    config_dir_of("otto")
}

fn config_dir_of(name: &str) -> PathBuf {
    // A test keeps what it writes in a folder of its own run, never in the computer's.
    let home = if cfg!(test) {
        env::temp_dir().join(format!("otto-test-{}", std::process::id()))
    } else {
        env::var_os("HOME").map(PathBuf::from).unwrap_or_default()
    };
    home.join(".config").join(name)
}

/// Writes `bytes` to `path` so a crash leaves the old file or the new one, never half of one: a temporary file beside
/// it (0600), fsynced, then renamed over it. Creates the folder.
pub fn write_atomic(path: &std::path::Path, bytes: &[u8]) -> std::io::Result<()> {
    use std::io::Write as _;
    use std::os::unix::fs::OpenOptionsExt as _;
    static COUNTER: std::sync::atomic::AtomicU64 = std::sync::atomic::AtomicU64::new(0);
    if let Some(folder) = path.parent().filter(|folder| !folder.as_os_str().is_empty()) {
        std::fs::create_dir_all(folder)?;
    }
    let mut name = path.as_os_str().to_owned();
    name.push(format!(".tmp-{}-{}", std::process::id(), COUNTER.fetch_add(1, std::sync::atomic::Ordering::Relaxed)));
    let temporary = PathBuf::from(name);
    let written = (|| {
        let mut file = std::fs::OpenOptions::new().write(true).create(true).truncate(true).mode(0o600).open(&temporary)?;
        file.write_all(bytes)?;
        file.sync_all()?;
        std::fs::rename(&temporary, path)
    })();
    if written.is_err() {
        let _ = std::fs::remove_file(&temporary);
    }
    written
}

/// Moves a state file that does not parse to `<name>.corrupt-<ms>`, so the next write cannot overwrite it; the new name.
pub fn set_aside(path: &std::path::Path) -> Option<PathBuf> {
    let mut name = path.as_os_str().to_owned();
    name.push(format!(".corrupt-{}", crate::log::now_ms()));
    let aside = PathBuf::from(name);
    std::fs::rename(path, &aside).ok().map(|()| aside)
}

/// Where the daemon's log is kept: a Mac's `~/Library/Logs/otto`; elsewhere the XDG state directory, `$XDG_STATE_HOME/otto`
/// or `~/.local/state/otto`.
pub fn log_dir() -> PathBuf {
    log_dir_in(&crate::accounts::home(), env::var_os("XDG_STATE_HOME").map(PathBuf::from), cfg!(target_os = "macos"), &own_name())
}

fn log_dir_in(home: &std::path::Path, xdg_state: Option<PathBuf>, mac: bool, name: &str) -> PathBuf {
    if mac {
        return home.join("Library/Logs").join(name);
    }
    xdg_state.filter(|dir| dir.is_absolute()).unwrap_or_else(|| home.join(".local/state")).join(name)
}

/// The daemon's log file.
pub fn daemon_log() -> PathBuf {
    log_dir().join("daemon.log")
}

/// What the daemon says of its own health, written every minute for `otto doctor` (`health.rs`).
pub fn health() -> PathBuf {
    config_dir().join("health.json")
}

/// The Android SDK: `ANDROID_HOME` or `ANDROID_SDK_ROOT`, else where Android Studio puts it — `~/Library/Android/sdk` on a
/// Mac, `~/Android/Sdk` elsewhere.
pub fn android_sdk() -> PathBuf {
    env::var_os("ANDROID_HOME")
        .or_else(|| env::var_os("ANDROID_SDK_ROOT"))
        .map(PathBuf::from)
        .unwrap_or_else(|| crate::accounts::home().join(if cfg!(target_os = "macos") { "Library/Android/sdk" } else { "Android/Sdk" }))
}

/// The daemon's socket; `OTTO_SOCKET` overrides it.
pub fn socket() -> PathBuf {
    env::var_os("OTTO_SOCKET").map(PathBuf::from).unwrap_or_else(|| config_dir().join("daemon.sock"))
}

/// The socket of the daemon that keeps the build slot: the first Otto's, while it runs, for every Otto of this user — the
/// computer is one.
pub fn slot_socket() -> PathBuf {
    let first = shared_dir().join("daemon.sock");
    if instance().is_some() && first.exists() { first } else { socket() }
}

/// The loopback link's port and token, `{ "port", "token" }` (0600): what the Windows desktop app reads, through
/// `\\wsl$`, to reach the daemon in WSL2 (`daemon/link.rs`).
pub fn link() -> PathBuf {
    config_dir().join("link.json")
}

/// This Mac's `macId`, made once by the daemon (`docs/protocol` → Macs and accounts).
pub fn mac_id() -> PathBuf {
    config_dir().join("mac-id")
}

/// This computer's own name, `{ name, named }` (`docs/protocol` → Names).
pub fn device() -> PathBuf {
    config_dir().join("device.json")
}

/// The sessions the daemon has heard from, kept across its restarts.
pub fn sessions() -> PathBuf {
    config_dir().join("sessions.json")
}

/// Where the key's project keeps its database (`firebase/address.rs`).
pub fn firebase() -> PathBuf {
    config_dir().join("firebase.json")
}

/// The key of the Firebase project's service account (0600, never in a repo); `OTTO_SERVICE_ACCOUNT` overrides it. With
/// none this computer works alone: no phone, no other computer.
pub fn service_account() -> PathBuf {
    env::var_os("OTTO_SERVICE_ACCOUNT")
        .map(PathBuf::from)
        .unwrap_or_else(|| config_dir().join("service-account.json"))
}

/// The Claude Code a process runs (`Command::new`): where `claude` is installed, found as `program` finds it — launchd's
/// narrow `PATH` does not hold `~/.local/bin`, where Claude Code's own installer puts it; `OTTO_CLAUDE` replaces it,
/// for the tests.
pub fn claude() -> String {
    env::var("OTTO_CLAUDE")
        .ok()
        .or_else(|| program("claude").map(|path| path.display().to_string()))
        .unwrap_or_else(|| "claude".to_owned())
}

/// The same as a shell line starts it: the path quoted; `OTTO_CLAUDE` as it is (the tests pass a command with its
/// arguments).
pub fn claude_line() -> String {
    match env::var("OTTO_CLAUDE") {
        Ok(command) => command,
        Err(_) => crate::daemon::quoted(&claude()),
    }
}

/// Where the program `name` is installed: launchd starts the daemon with a narrow `PATH`, so the places programs
/// are installed to are searched too — `~/.local/bin` (Claude Code's installer), Homebrew's and `/usr/local`'s.
pub fn program(name: &str) -> Option<PathBuf> {
    find_program(name, env::var_os("PATH"), &crate::accounts::home())
}

fn find_program(name: &str, path: Option<std::ffi::OsString>, home: &std::path::Path) -> Option<PathBuf> {
    let path = path.unwrap_or_default();
    env::split_paths(&path)
        .chain([home.join(".local/bin")])
        .chain(["/opt/homebrew/bin", "/home/linuxbrew/.linuxbrew/bin", "/usr/local/bin", "/usr/bin"].map(PathBuf::from))
        .filter(|directory| !directory.as_os_str().is_empty())
        .map(|directory| directory.join(name))
        .find(|candidate| candidate.is_file())
}

/// whisper.cpp's model for `transcribe`, fetched by `otto install` into `~/.config/otto/whisper/`.
pub const WHISPER_MODEL: &str = "ggml-large-v3-turbo-q5_0.bin";

/// Where the whisper.cpp model is; `OTTO_WHISPER_MODEL` overrides it.
pub fn whisper_model() -> PathBuf {
    env::var_os("OTTO_WHISPER_MODEL")
        .map(PathBuf::from)
        .unwrap_or_else(|| shared_dir().join("whisper").join(WHISPER_MODEL))
}

/// whisper.cpp's program (Homebrew's `whisper-cpp`); `OTTO_WHISPER` replaces it, for the tests.
pub fn whisper() -> Option<PathBuf> {
    env::var_os("OTTO_WHISPER").map(PathBuf::from).or_else(|| program("whisper-cli"))
}

/// The owner's own words for `transcribe`'s prompt, one a line.
pub fn vocabulary() -> PathBuf {
    config_dir().join("vocabulary.txt")
}

/// The owner's spoken forms for `tts`, `word = said` a line, over the built-in ones.
pub fn lexicon() -> PathBuf {
    config_dir().join("lexicon.txt")
}

/// Azure Speech for `tts` — `{ "key", "region", "voice"? }`, 0600, never in a repo; without it the voice is MMS-TTS.
pub fn azure_speech() -> PathBuf {
    config_dir().join("azure-speech.json")
}

/// MMS-TTS's script, written by the daemon and `otto install` and run by uv.
pub fn mms_script() -> PathBuf {
    shared_dir().join("tts/mms.py")
}

/// uv, which runs MMS-TTS's Python; `OTTO_UV` replaces it, for the tests.
pub fn uv() -> Option<PathBuf> {
    env::var_os("OTTO_UV").map(PathBuf::from).or_else(|| program("uv"))
}

/// The owner's vault: `~/Vault`; `OTTO_VAULT` replaces it, for the tests.
pub fn vault() -> PathBuf {
    env::var_os("OTTO_VAULT").map(PathBuf::from).unwrap_or_else(|| crate::accounts::home().join("Vault"))
}

/// Otto's own Bitwarden CLI data (`BITWARDENCLI_APPDATA_DIR`): its login is the owner's personal vault, apart from
/// any other account `bw` is logged in to on this Mac (the employer's server).
pub fn bitwarden_dir() -> PathBuf {
    config_dir().join("bitwarden")
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn another_otto_has_a_name_of_its_own() {
        assert_eq!((named(None), named(Some("2"))), ("otto".to_owned(), "otto-2".to_owned()));
        let home = std::path::Path::new("/home/o");
        assert_eq!(log_dir_in(home, None, true, "otto-2"), PathBuf::from("/home/o/Library/Logs/otto-2"));
        assert!(is_instance("2") && is_instance("family"));
        for name in ["", "../x", "A", "a b", "a/b", "thirteenchars"] {
            assert!(!is_instance(name), "{name}");
        }
    }

    #[test]
    fn the_log_is_where_the_platform_keeps_logs() {
        let home = std::path::Path::new("/home/o");
        assert_eq!(log_dir_in(home, None, true, "otto"), PathBuf::from("/home/o/Library/Logs/otto"));
        assert_eq!(log_dir_in(home, Some("/x".into()), true, "otto"), PathBuf::from("/home/o/Library/Logs/otto"));
        assert_eq!(log_dir_in(home, None, false, "otto"), PathBuf::from("/home/o/.local/state/otto"));
        assert_eq!(log_dir_in(home, Some("/state".into()), false, "otto"), PathBuf::from("/state/otto"));
        assert_eq!(log_dir_in(home, Some("relative".into()), false, "otto"), PathBuf::from("/home/o/.local/state/otto"));
    }

    #[test]
    fn a_program_in_local_bin_is_found_with_launchds_path() {
        let home = std::env::temp_dir().join(format!("otto-paths-{}", std::process::id()));
        let bin = home.join(".local/bin");
        std::fs::create_dir_all(&bin).unwrap();
        std::fs::write(bin.join("claude-otto-test"), "#!/bin/sh\n").unwrap();
        let launchd = Some(std::ffi::OsString::from("/usr/bin:/bin:/usr/sbin:/sbin"));
        assert_eq!(find_program("claude-otto-test", launchd.clone(), &home), Some(bin.join("claude-otto-test")));
        // The PATH comes first; a name nowhere is none; an empty PATH entry is not the working directory.
        let own = home.join("own");
        std::fs::create_dir_all(&own).unwrap();
        std::fs::write(own.join("claude-otto-test"), "#!/bin/sh\n").unwrap();
        let path = Some(std::env::join_paths([own.clone()]).unwrap());
        assert_eq!(find_program("claude-otto-test", path, &home), Some(own.join("claude-otto-test")));
        assert_eq!(find_program("no-such-program-otto", launchd, &home), None);
        assert_eq!(find_program("claude-otto-test", Some(std::ffi::OsString::from("")), &home.join("elsewhere")), None);
        let _ = std::fs::remove_dir_all(&home);
    }
}
