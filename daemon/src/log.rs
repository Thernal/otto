//! The daemon's log: one line per event on stderr, which launchd writes to a file; the daemon rotates it.

use std::fs::{File, OpenOptions};
use std::os::fd::{AsFd, AsRawFd};
use std::os::unix::fs::MetadataExt;
use std::path::{Path, PathBuf};

/// `log!("…", args)` — a line with the local time in front, any OAuth token in it hidden.
macro_rules! log {
    ($($arg:tt)*) => {
        $crate::log::line(&format!($($arg)*))
    };
}

pub(crate) use log;

/// Writes one line to stderr. A write that fails is dropped: a full disk must not panic the daemon, least of all in
/// its panic hook.
pub fn line(text: &str) {
    use std::io::Write as _;
    let time = chrono::Local::now().format("%Y-%m-%d %H:%M:%S");
    let _ = writeln!(std::io::stderr().lock(), "{time} {}", redact(text));
}

/// From now on a panic is one line of the log, redacted like any other.
pub fn log_panics() {
    std::panic::set_hook(Box::new(|panic| line(&panic_line(panic))));
}

fn panic_line(panic: &std::panic::PanicHookInfo<'_>) -> String {
    let said = panic.payload_as_str().unwrap_or("no message").replace('\n', " ");
    let at = panic.location().map(|at| format!("{}:{}", at.file(), at.line())).unwrap_or_default();
    format!("panic: thread {} at {at}: {said}", std::thread::current().name().unwrap_or("unnamed"))
}

/// The log is rotated at this size.
pub const LIMIT: u64 = 10 * 1024 * 1024;
/// How many files are kept: the log and `.1` … `.4`.
pub const FILES: usize = 5;

fn numbered(path: &Path, number: usize) -> PathBuf {
    let mut name = path.as_os_str().to_owned();
    name.push(format!(".{number}"));
    PathBuf::from(name)
}

/// Once the log at `path` holds `limit` bytes it becomes `.1`, each older one moves up, the oldest of `files` goes,
/// and a new empty log is opened: that file, when it rotated.
fn rotate(path: &Path, limit: u64, files: usize) -> std::io::Result<Option<File>> {
    if std::fs::metadata(path).map_or(true, |file| file.len() < limit) {
        return Ok(None);
    }
    for number in (1..files.saturating_sub(1)).rev() {
        match std::fs::rename(numbered(path, number), numbered(path, number + 1)) {
            Err(error) if error.kind() != std::io::ErrorKind::NotFound => return Err(error),
            _ => {}
        }
    }
    std::fs::rename(path, numbered(path, 1))?;
    OpenOptions::new().create(true).append(true).open(path).map(Some)
}

unsafe extern "C" {
    fn dup2(from: std::ffi::c_int, to: std::ffi::c_int) -> std::ffi::c_int;
}

/// Whether the descriptor writes to the file at `path`.
fn writes_to(stream: impl AsFd, path: &Path) -> bool {
    let Ok(open) = stream.as_fd().try_clone_to_owned().and_then(|fd| File::from(fd).metadata()) else { return false };
    std::fs::metadata(path).is_ok_and(|file| (file.dev(), file.ino()) == (open.dev(), open.ino()))
}

/// Rotates the daemon's log at `path` when it is full and moves stderr, and stdout if it writes there too, to the new
/// file. A daemon whose stderr is not that file — run at a terminal, a test's — leaves it alone.
pub fn rotate_own(path: &Path) {
    if !writes_to(std::io::stderr(), path) {
        return;
    }
    let out = writes_to(std::io::stdout(), path);
    match rotate(path, LIMIT, FILES) {
        Ok(Some(file)) => {
            // SAFETY: `file` is open for the call, and 1 and 2 are the process's own standard streams.
            unsafe {
                dup2(file.as_raw_fd(), 2);
                if out {
                    dup2(file.as_raw_fd(), 1);
                }
            }
        }
        Ok(None) => {}
        Err(error) => line(&format!("log: not rotated: {error}")),
    }
}

/// `text` with the value of every `access_token=` hidden: a URL in an error carries the database's OAuth token.
pub fn redact(text: &str) -> std::borrow::Cow<'_, str> {
    const KEY: &str = "access_token=";
    if !text.contains(KEY) {
        return std::borrow::Cow::Borrowed(text);
    }
    let mut out = String::with_capacity(text.len());
    let mut rest = text;
    while let Some(at) = rest.find(KEY) {
        out.push_str(&rest[..at + KEY.len()]);
        out.push('…');
        rest = &rest[at + KEY.len()..];
        let end = rest.find(|c: char| c == '&' || c == ')' || c == '"' || c == '\'' || c.is_whitespace()).unwrap_or(rest.len());
        rest = &rest[end..];
    }
    out.push_str(rest);
    std::borrow::Cow::Owned(out)
}

/// Milliseconds since the epoch, as the protocol writes times.
pub fn now_ms() -> i64 {
    chrono::Utc::now().timestamp_millis()
}

#[cfg(test)]
mod tests {
    #[test]
    fn tokens_are_hidden() {
        let text = "error sending request for url (https://x.app/devices.json?access_token=ya29.c.AbC-d_e&ns=1): dns";
        assert_eq!(super::redact(text), "error sending request for url (https://x.app/devices.json?access_token=…&ns=1): dns");
        assert_eq!(super::redact("nothing here"), "nothing here");
    }

    #[test]
    fn the_log_rotates_at_its_limit_and_keeps_five_files() {
        use std::io::Write as _;
        let folder = std::env::temp_dir().join(format!("otto-log-{}", std::process::id()));
        std::fs::create_dir_all(&folder).unwrap();
        let path = folder.join("daemon.log");
        for number in 1..8 {
            let _ = std::fs::remove_file(super::numbered(&path, number));
        }
        std::fs::write(&path, "123456789").unwrap();
        assert!(super::rotate(&path, 10, super::FILES).unwrap().is_none(), "under the limit");
        for round in 0..7 {
            std::fs::write(&path, format!("round {round} ..")).unwrap();
            let mut new = super::rotate(&path, 10, super::FILES).unwrap().expect("at the limit");
            new.write_all(b"next").unwrap();
            assert_eq!(std::fs::read_to_string(&path).unwrap(), "next");
        }
        let read = |number| std::fs::read_to_string(super::numbered(&path, number)).ok();
        let kept: Vec<_> = (1..super::FILES).map(read).collect();
        let wanted: Vec<_> = (3..7).rev().map(|round| Some(format!("round {round} .."))).collect();
        assert_eq!(kept, wanted);
        assert_eq!(std::fs::read_dir(&folder).unwrap().count(), super::FILES);
        // A stderr that is not the log leaves it alone, however big.
        std::fs::write(&path, vec![b'x'; super::LIMIT as usize]).unwrap();
        super::rotate_own(&path);
        assert_eq!(std::fs::metadata(&path).unwrap().len(), super::LIMIT);
        std::fs::remove_dir_all(&folder).unwrap();
    }
}
