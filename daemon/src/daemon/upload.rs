//! Files dropped into the app: the daemon stores each under `~/.cache/otto-work/attachments/<date>/` and answers its
//! real path, which the owner's message to Otto then carries (`AttachmentKind::File`).

use anyhow::{Context, Result, bail};
use base64::Engine;
use std::io::Write;
use std::path::{Path, PathBuf};

/// A file's size, at most.
pub const MAX_BYTES: usize = 32 * 1024 * 1024;
/// Names a folder tries before it gives up: `name`, `name-2`, … .
const TRIES: usize = 1000;

/// Where dropped files go.
pub fn root() -> PathBuf {
    crate::accounts::home().join(".cache/otto-work/attachments")
}

/// `data` (base64) stored as `name` in the folder of `date` under `root`, never over a file there — a name taken
/// gets a number — and its real path.
pub fn store(root: &Path, date: &str, name: &str, data: &str) -> Result<PathBuf> {
    let bytes = base64::engine::general_purpose::STANDARD.decode(data.trim()).context("the file's data is not base64")?;
    if bytes.len() > MAX_BYTES {
        bail!("{name} is {} MB; a dropped file takes at most {} MB", bytes.len() >> 20, MAX_BYTES >> 20);
    }
    store_bytes(root, date, name, &bytes)
}

/// `bytes` stored as `name` in the folder of `date` under `root`, as `store` does, and its real path.
pub fn store_bytes(root: &Path, date: &str, name: &str, bytes: &[u8]) -> Result<PathBuf> {
    let (mut file, path) = reserve(root, date, name)?;
    file.write_all(bytes).with_context(|| format!("writing {}", path.display()))?;
    Ok(path)
}

/// A new, empty file named `name` in the folder of `date` under `root` — never over a file there, a name taken gets a
/// number — open for writing, and its real path. For a file too big to hold in memory: write it chunk by chunk.
pub fn reserve(root: &Path, date: &str, name: &str) -> Result<(std::fs::File, PathBuf)> {
    let directory = root.join(date);
    std::fs::create_dir_all(&directory).with_context(|| format!("creating {}", directory.display()))?;
    let name = file_name(name);
    let (stem, extension) = match name.rfind('.') {
        Some(dot) if dot > 0 => name.split_at(dot),
        _ => (name.as_str(), ""),
    };
    for n in 1..=TRIES {
        let path = directory.join(if n == 1 { name.clone() } else { format!("{stem}-{n}{extension}") });
        match std::fs::OpenOptions::new().write(true).create_new(true).open(&path) {
            Ok(file) => return Ok((file, std::fs::canonicalize(&path).unwrap_or(path))),
            Err(error) if error.kind() == std::io::ErrorKind::AlreadyExists => continue,
            Err(error) => return Err(error).with_context(|| format!("writing {}", path.display())),
        }
    }
    bail!("{TRIES} files named {name} in {} already", directory.display())
}

/// The name a dropped file is stored under: its last part, with no folder, control character or leading dot.
pub fn file_name(name: &str) -> String {
    let last = name.rsplit(['/', '\\']).next().unwrap_or_default();
    let cleaned: String = last.chars().map(|char| if char.is_control() || char == ':' { '_' } else { char }).collect();
    let cleaned = cleaned.trim().trim_start_matches('.').trim();
    if cleaned.is_empty() { "attachment".to_owned() } else { cleaned.to_owned() }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn encoded(bytes: &[u8]) -> String {
        base64::engine::general_purpose::STANDARD.encode(bytes)
    }

    #[test]
    fn a_dropped_file_is_stored_under_its_day_and_a_name_taken_gets_a_number() {
        let root = std::env::temp_dir().join(format!("otto-upload-{}", std::process::id()));
        let _ = std::fs::remove_dir_all(&root);
        let first = store(&root, "2026-11-21", "screen shot.png", &encoded(b"one")).unwrap();
        let second = store(&root, "2026-11-21", "screen shot.png", &encoded(b"two")).unwrap();
        let real = std::fs::canonicalize(&root).unwrap().join("2026-11-21");
        assert_eq!(first, real.join("screen shot.png"));
        assert_eq!(second, real.join("screen shot-2.png"));
        assert_eq!(std::fs::read(&first).unwrap(), b"one");
        assert_eq!(std::fs::read(&second).unwrap(), b"two");
        // A name cannot leave the day's folder.
        let escaped = store(&root, "2026-11-21", "../../.ssh/config", &encoded(b"x")).unwrap();
        assert_eq!(escaped, real.join("config"));
        assert_eq!(store(&root, "2026-11-21", "..", &encoded(b"x")).unwrap(), real.join("attachment"));
        assert_eq!(store(&root, "2026-11-21", ".env", &encoded(b"x")).unwrap(), real.join("env"));
        assert!(store(&root, "2026-11-21", "a.txt", "not base64!").is_err());
        let _ = std::fs::remove_dir_all(&root);
    }
}
