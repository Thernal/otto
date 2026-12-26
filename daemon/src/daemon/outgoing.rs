//! Files handed to the owner (`docs/protocol` → `/files`) — a report, a proposal, a worker's findings — to read on the
//! phone. `otto attach` and the MCP tool `attach_file` read the file in the caller's process, which may read where the
//! daemon may not (`~/Desktop`, `~/Documents`), check it and send it here. The daemon keeps a copy in Otto's cache
//! (`~/.cache/otto-work/outgoing/<date>/`, until `otto cache clean`), writes the file's node and its bytes in chunks,
//! then the chat message whose card the phone opens: the phone takes the bytes and deletes them, and the hourly sweep
//! deletes what no phone took by `expiresAt`. A file's contents are never logged, and never read as instructions.

use super::Daemon;
use super::assistant::triage::{Event, Urgency};
use super::relay::Manager;
use super::upload;
use crate::log::{log, now_ms};
use crate::protocol::{ChatFile, OutgoingFile, Relay, RelayKind};
use crate::socket::Request;
use anyhow::{Context, Result, bail};
use base64::Engine;
use serde_json::json;
use sha2::{Digest, Sha256};
use std::path::{Path, PathBuf};
use std::sync::Arc;

/// A file's size, at most.
pub const MAX_BYTES: usize = 20 * 1024 * 1024;
/// The bytes of one chunk of `/fileData/{fileId}`, at most.
pub const CHUNK_BYTES: usize = 512 * 1024;
/// How long the database keeps a file no phone took.
pub const LIFETIME: i64 = 14 * 24 * 60 * 60 * 1000;
/// A title's length, at most (characters).
const TITLE_CHARS: usize = 200;

/// Where the daemon keeps what it hands the owner.
pub fn root() -> PathBuf {
    crate::accounts::home().join(".cache/otto-work/outgoing")
}

/// What a client sends for the file at `path`: read and checked here, in the client's process. `task_id` defaults to
/// the session's task (`OTTO_TASK`); `cwd` names the sending session's project.
pub fn request(path: &Path, title: Option<String>, task_id: Option<String>, cwd: &str) -> Result<Request> {
    let metadata = std::fs::metadata(path).with_context(|| format!("{}", path.display()))?;
    if !metadata.is_file() {
        bail!("{} is not a file", path.display());
    }
    let name = path.file_name().map(|name| name.to_string_lossy().into_owned()).unwrap_or_default();
    // Before reading it: a file too big or named like a secret is never read.
    if metadata.len() > MAX_BYTES as u64 {
        bail!("{name} is {}; a file handed to the owner is at most {}", size_label(metadata.len()), size_label(MAX_BYTES as u64));
    }
    let source = std::fs::canonicalize(path).unwrap_or_else(|_| path.to_path_buf());
    if let Some(reason) = refused(&source) {
        bail!("{reason}");
    }
    let bytes = std::fs::read(path).with_context(|| format!("reading {}", path.display()))?;
    check(&name, &bytes)?;
    let environment = |key: &str| std::env::var(key).ok().filter(|value| !value.is_empty());
    Ok(Request::Attach {
        name,
        data: base64::engine::general_purpose::STANDARD.encode(&bytes),
        title,
        task_id: task_id.filter(|id| !id.is_empty()).or_else(|| environment("OTTO_TASK")),
        source: Some(source.to_string_lossy().into_owned()),
        project: crate::project::name(cwd),
        role: environment("OTTO_ROLE"),
        session_id: environment("CLAUDE_CODE_SESSION_ID").unwrap_or_default(),
    })
}

/// Why `path` must not leave the Mac — a secret by its name, or by the folder it is in — or `None`.
pub fn refused(path: &Path) -> Option<String> {
    let name = path.file_name()?.to_string_lossy().to_lowercase();
    if let Some(what) = secret_name(&name) {
        return Some(format!(
            "{name} looks like {what}: secrets never leave the Mac (rename it if it holds none)"
        ));
    }
    let home = crate::accounts::home();
    let real = std::fs::canonicalize(&home).unwrap_or_else(|_| home.clone());
    const FOLDERS: [&str; 10] = [
        ".ssh", ".gnupg", ".aws", ".docker", ".kube", ".config/otto", ".config/tokens", ".config/gcloud", ".config/gh",
        "Library/Keychains",
    ];
    let is_otto = |home: &Path| {
        let first = path.strip_prefix(home.join(".config")).ok().and_then(|rest| rest.iter().next());
        first.is_some_and(|folder| folder.to_string_lossy().starts_with("otto-"))
    };
    if is_otto(&home) || is_otto(&real) {
        return Some(format!("{name} is in another Otto's folder, where secrets are kept: nothing there leaves the Mac"));
    }
    FOLDERS
        .iter()
        .find(|folder| path.starts_with(home.join(folder)) || path.starts_with(real.join(folder)))
        .map(|folder| format!("{name} is in ~/{folder}, where secrets are kept: nothing there leaves the Mac"))
}

/// What a name says the file is, when that is a secret: `.env`, a key, a credentials file, a name with the word.
fn secret_name(name: &str) -> Option<&'static str> {
    if name == ".env" || name.starts_with(".env.") || name == ".envrc" {
        return Some("an environment file");
    }
    const CREDENTIALS: [&str; 6] = [".netrc", ".npmrc", ".pypirc", ".git-credentials", ".pgpass", ".htpasswd"];
    if CREDENTIALS.contains(&name) {
        return Some("a credentials file");
    }
    const KEYS: [&str; 4] = ["id_rsa", "id_dsa", "id_ecdsa", "id_ed25519"];
    if KEYS.iter().any(|key| name == *key || name.starts_with(&format!("{key}.")) && !name.ends_with(".pub")) {
        return Some("a private key");
    }
    const EXTENSIONS: [&str; 9] = ["pem", "key", "p12", "pfx", "jks", "keystore", "p8", "ppk", "kdbx"];
    if name.rsplit_once('.').is_some_and(|(stem, extension)| !stem.is_empty() && EXTENSIONS.contains(&extension)) {
        return Some("a key or a keystore");
    }
    let words: Vec<&str> = name.split(|char: char| !char.is_ascii_alphanumeric()).filter(|word| !word.is_empty()).collect();
    const WORDS: [&str; 10] =
        ["secret", "secrets", "token", "tokens", "credential", "credentials", "password", "passwords", "passwd", "apikey"];
    const PAIRS: [(&str, &str); 3] = [("api", "key"), ("private", "key"), ("service", "account")];
    if words.iter().any(|word| WORDS.contains(word)) || words.windows(2).any(|pair| PAIRS.contains(&(pair[0], pair[1]))) {
        return Some("a secret");
    }
    None
}

/// The checks of the bytes themselves: not empty, not too big, no private key in them.
fn check(name: &str, bytes: &[u8]) -> Result<()> {
    if bytes.is_empty() {
        bail!("{name} is empty");
    }
    if bytes.len() > MAX_BYTES {
        bail!("{name} is {}; a file handed to the owner is at most {}", size_label(bytes.len() as u64), size_label(MAX_BYTES as u64));
    }
    const KEYS: [&[u8]; 2] = [b"PRIVATE KEY-----", b"PRIVATE KEY BLOCK-----"];
    if KEYS.iter().any(|key| bytes.windows(key.len()).any(|window| window == *key)) {
        bail!("{name} holds a private key: secrets never leave the Mac");
    }
    Ok(())
}

/// The type the phone opens a file as, from its extension.
pub fn mime(name: &str) -> &'static str {
    let extension = name.rsplit_once('.').map(|(_, extension)| extension.to_lowercase()).unwrap_or_default();
    match extension.as_str() {
        "md" | "markdown" => "text/markdown",
        "txt" | "log" | "rs" | "kt" | "kts" | "swift" | "py" | "sh" | "gradle" | "toml" | "ini" | "conf" | "diff"
        | "patch" => "text/plain",
        "csv" => "text/csv",
        "html" | "htm" => "text/html",
        "json" => "application/json",
        "xml" => "application/xml",
        "yaml" | "yml" => "application/yaml",
        "pdf" => "application/pdf",
        "png" => "image/png",
        "jpg" | "jpeg" => "image/jpeg",
        "gif" => "image/gif",
        "webp" => "image/webp",
        "heic" => "image/heic",
        "svg" => "image/svg+xml",
        "mp4" => "video/mp4",
        "mov" => "video/quicktime",
        "mp3" => "audio/mpeg",
        "m4a" => "audio/mp4",
        "wav" => "audio/wav",
        "zip" => "application/zip",
        "gz" | "tgz" => "application/gzip",
        "apk" => "application/vnd.android.package-archive",
        "docx" => "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "xlsx" => "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "pptx" => "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        _ => "application/octet-stream",
    }
}

/// A size as the card shows it: `512 B`, `18 KB`, `1.4 MB`.
pub fn size_label(bytes: u64) -> String {
    const KB: u64 = 1024;
    const MB: u64 = 1024 * 1024;
    match bytes {
        bytes if bytes < KB => format!("{bytes} B"),
        bytes if bytes < MB => format!("{} KB", (bytes + KB / 2) / KB),
        bytes => format!("{:.1} MB", bytes as f64 / MB as f64),
    }
}

/// The chat message's text: one line for a phone that does not know `file`, and the push's body.
pub fn card_text(file: &ChatFile) -> String {
    let mut text = format!("📎 {} ({})", file.name, size_label(file.size));
    if let Some(title) = &file.title {
        text.push_str(&format!(" — {title}"));
    }
    text
}

/// `path` with the home folder as `~`.
fn tilde(path: &Path) -> String {
    let home = std::fs::canonicalize(crate::accounts::home()).unwrap_or_else(|_| crate::accounts::home());
    match path.strip_prefix(&home) {
        Ok(rest) => format!("~/{}", rest.display()),
        Err(_) => path.display().to_string(),
    }
}

pub(super) fn sha256(bytes: &[u8]) -> String {
    Sha256::digest(bytes).iter().map(|byte| format!("{byte:02x}")).collect()
}

/// A title as the card shows it: one line, at most `TITLE_CHARS`.
fn title_line(title: Option<String>) -> Option<String> {
    let title = title?.split_whitespace().collect::<Vec<_>>().join(" ");
    match title.char_indices().nth(TITLE_CHARS) {
        _ if title.is_empty() => None,
        Some((index, _)) => Some(format!("{}…", &title[..index])),
        None => Some(title),
    }
}

/// What `Request::Attach` carries.
pub struct Attach {
    pub name: String,
    pub data: String,
    pub title: Option<String>,
    pub task_id: Option<String>,
    pub source: Option<String>,
    pub project: String,
    pub role: Option<String>,
    /// The session that hands it over.
    pub session_id: String,
}

impl Daemon {
    /// A file handed to the owner: checked again, kept in Otto's cache, written to `/files`, and put in the chat —
    /// here, or relayed to Otto's Mac. Answers a line on where it went.
    pub(super) async fn attach(self: &Arc<Self>, attach: Attach) -> Result<String> {
        let bytes =
            base64::engine::general_purpose::STANDARD.decode(attach.data.trim()).context("the file's data is not base64")?;
        let name = upload::file_name(&attach.name);
        // The client checked it; a client of another build, or none, may not have.
        let source = attach.source.as_deref().map(Path::new);
        if let Some(reason) = refused(source.unwrap_or(Path::new(&attach.name))).or_else(|| refused(Path::new(&name))) {
            bail!("{reason}");
        }
        check(&name, &bytes)?;
        // An agent at another person's request: its file is part of their answer, not the owner's chat.
        if let Some(request) = self.people.work_of(&attach.session_id) {
            return self.hand_to_person(&request, &name, &bytes).await;
        }
        let title = title_line(attach.title);
        let mut task_id = attach.task_id.filter(|id| !id.is_empty());
        let mut thread = None;
        let from_otto = attach.role.as_deref() == Some("assistant");
        // A worker of another computer's Otto hands its files to that one's chat; Otto's own file is its own chat's.
        let here = (from_otto && self.assistant.is_here()) || matches!(self.manager_of(task_id.as_deref()).await, Ok(Manager::Here));
        if here
            && let Some(id) = &task_id
        {
            thread = Some(self.tasks.get(id).await.with_context(|| format!("no task {id}"))?.title);
        }
        let date = chrono::Local::now().format("%Y-%m-%d").to_string();
        let path = upload::store_bytes(&root(), &date, &name, &bytes)?;
        let stored = path.file_name().map(|file| file.to_string_lossy().into_owned()).unwrap_or(name);
        let kept = tilde(&path);
        // A local Otto's file stays on this Mac: its card in the chat names the copy kept here, and no phone takes it.
        let mut file = if here && self.assistant.is_local() {
            ChatFile { file_id: super::state::push_id(), name: stored.clone(), mime: mime(&stored).to_owned(), size: bytes.len() as u64, title, path: None }
        } else {
            self.publish(&stored, &bytes, title, task_id.clone())
                .await
                .with_context(|| format!("not handed to the owner — the Mac keeps it at {kept}"))?
        };
        file.path = Some(kept.clone());
        log!("attach: {stored} ({} bytes) as {}", bytes.len(), file.file_id);
        let text = card_text(&file);
        let place = if here {
            self.post_file(&text, file.clone(), task_id.clone(), from_otto).await?;
            if !from_otto {
                self.tell_otto_of_file(&file, &attach.project, task_id.take());
            }
            match thread {
                Some(title) => format!("in Otto's chat, the thread of «{title}»"),
                None => "in Otto's chat".to_owned(),
            }
        } else {
            self.relay_file(&text, &file, task_id, &attach.project).await?;
            "relayed to Otto's Mac, for its chat".to_owned()
        };
        Ok(format!(
            "Handed {stored} ({}) to the owner: {place} (file {}). The Mac keeps it at {kept}.",
            size_label(file.size),
            file.file_id
        ))
    }

    /// The file's node, then its chunks; a chunk that fails takes the rest away again.
    async fn publish(&self, name: &str, bytes: &[u8], title: Option<String>, task_id: Option<String>) -> Result<ChatFile> {
        let now = now_ms();
        let chunks: Vec<&[u8]> = bytes.chunks(CHUNK_BYTES).collect();
        let node = OutgoingFile {
            mac_id: self.mac.id.clone(),
            mac: self.mac.name(),
            name: name.to_owned(),
            mime: mime(name).to_owned(),
            size: bytes.len() as u64,
            sha256: sha256(bytes),
            chunks: chunks.len(),
            title: title.clone(),
            task_id,
            created_at: now,
            expires_at: now + LIFETIME,
        };
        // The node first: data the sweep finds with no node is a leftover, and goes.
        let id = self.firebase.push("files", &node).await?;
        for (index, chunk) in chunks.iter().enumerate() {
            let data = base64::engine::general_purpose::STANDARD.encode(chunk);
            if let Err(error) = self.firebase.put_silent(&format!("fileData/{id}/{index}"), &data).await {
                let gone = json!({ format!("files/{id}"): null, format!("fileData/{id}"): null });
                if let Err(error) = self.firebase.patch("", &gone).await {
                    log!("attach: {id} left half written, for the sweep: {error:#}");
                }
                return Err(error);
            }
        }
        Ok(ChatFile { file_id: id, name: node.name, mime: node.mime, size: node.size, title, path: None })
    }

    /// On a Mac Otto does not run on: the message goes to Otto's Mac, which puts it in the chat. With Otto nowhere,
    /// no phone would hear of the file: its node goes.
    async fn relay_file(&self, text: &str, file: &ChatFile, task_id: Option<String>, project: &str) -> Result<()> {
        let id = &file.file_id;
        let gone = json!({ format!("files/{id}"): null, format!("fileData/{id}"): null });
        let mac_id = match self.manager_of(task_id.as_deref()).await {
            Ok(Manager::There { mac_id, .. }) => mac_id,
            Ok(_) => {
                let _ = self.firebase.patch("", &gone).await;
                bail!("Otto runs on no Mac, so no chat would show it — the Mac keeps it at {}", file.path.as_deref().unwrap_or_default());
            }
            Err(error) => {
                let _ = self.firebase.patch("", &gone).await;
                return Err(error);
            }
        };
        let relay = Relay {
            task_id,
            project: Some(project.to_owned()).filter(|project| !project.is_empty()),
            file: Some(file.clone()),
            ..self.envelope(RelayKind::File, text.to_owned())
        };
        self.relay_to(&mac_id, relay).await
    }

    /// A file another Mac relayed: in the chat here, and a line for Otto. A task this Mac does not know puts it in the
    /// main chat.
    pub(super) async fn take_relayed_file(self: &Arc<Self>, relay: &Relay) -> Result<()> {
        let file = relay.file.clone().context("a file relay with no file")?;
        let task_id = match &relay.task_id {
            Some(id) if self.tasks.get(id).await.is_some() => Some(id.clone()),
            _ => None,
        };
        self.post_file(&relay.text, file.clone(), task_id.clone(), false).await?;
        log!("attach: {} from {} put in the chat", file.file_id, relay.from_mac);
        let project = relay.project.clone().unwrap_or_else(|| relay.from_mac.clone());
        self.tell_otto_of_file(&file, &project, task_id);
        Ok(())
    }

    /// Otto hears that a worker, or any session, handed the owner a file — a line with its next message, so it does
    /// not send it again; never the file itself.
    fn tell_otto_of_file(self: &Arc<Self>, file: &ChatFile, project: &str, task_id: Option<String>) {
        let from = if project.is_empty() { "A session".to_owned() } else { format!("A session in {project}") };
        let line = format!("{from} handed the owner {} ({}): it is in their chat.", file.name, size_label(file.size));
        let event = Event::new(&line, task_id, Urgency::Handled);
        // Not awaited here: the answer to the client does not wait for Otto's batch.
        let daemon = self.clone();
        tokio::spawn(async move { daemon.event_to_otto(event, false).await });
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn secrets_are_refused_by_name_and_folder() {
        let home = crate::accounts::home();
        for name in [
            ".env", ".env.local", ".envrc", ".netrc", ".npmrc", ".git-credentials", "id_rsa", "id_ed25519", "server.pem",
            "release.keystore", "upload.jks", "AuthKey_X1.p8", "cert.p12", "vault.kdbx", "secrets.md", "my-secret.txt",
            "github_token", "tokens.json", "credentials.json", "aws-credentials", "passwords.csv", "api-key.txt",
            "API_KEY", "private_key.txt", "service-account.json", "apikey.yaml",
        ] {
            assert!(refused(&home.join("Desktop").join(name)).is_some(), "{name} is not refused");
        }
        for name in ["report.md", "id_rsa.pub", "keyboard.md", "proposal.pdf", "monkey.png", "tokenizer.rs", "keys.md", "pem"] {
            assert!(refused(&home.join("Desktop").join(name)).is_none(), "{name} is refused");
        }
        assert!(refused(&home.join(".ssh/config")).unwrap().contains("~/.ssh"));
        assert!(refused(&home.join(".config/otto-2/notes.md")).is_some());
        assert!(refused(&home.join(".config/otto/notes.md")).unwrap().contains("~/.config/otto"));
        assert!(refused(&home.join(".config/tokens/jira.example.com")).is_some());
        assert!(refused(&home.join(".config/gh/hosts.yml")).is_some());
        assert!(refused(&home.join(".config/zed/notes.md")).is_none());
    }

    #[test]
    fn a_file_is_checked_for_its_size_and_a_private_key() {
        assert!(check("a.md", b"# A report\n").is_ok());
        assert!(check("a.md", b"").unwrap_err().to_string().contains("empty"));
        let key = b"notes\n-----BEGIN OPENSSH PRIVATE KEY-----\nb3Blbn\n-----END OPENSSH PRIVATE KEY-----\n";
        assert!(check("a.md", key).unwrap_err().to_string().contains("private key"));
        assert!(check("a.md", b"-----BEGIN PGP PRIVATE KEY BLOCK-----").is_err());
        assert!(check("a.md", b"-----BEGIN PUBLIC KEY-----").is_ok());
        assert!(check("big.bin", &vec![b'x'; MAX_BYTES + 1]).unwrap_err().to_string().contains("at most 20.0 MB"));
    }

    #[test]
    fn a_card_says_the_name_the_size_and_the_title() {
        assert_eq!(size_label(512), "512 B");
        assert_eq!(size_label(18_342), "18 KB");
        assert_eq!(size_label(1_048_577), "1.0 MB");
        assert_eq!(mime("Report.MD"), "text/markdown");
        assert_eq!(mime("screen.png"), "image/png");
        assert_eq!(mime("Makefile"), "application/octet-stream");
        let file = ChatFile {
            file_id: "-Of1".into(),
            name: "proposal.md".into(),
            mime: "text/markdown".into(),
            size: 18_342,
            title: Some("The proposal".into()),
            path: None,
        };
        assert_eq!(card_text(&file), "📎 proposal.md (18 KB) — The proposal");
        assert_eq!(card_text(&ChatFile { title: None, ..file }), "📎 proposal.md (18 KB)");
        assert_eq!(title_line(Some("  two\nlines ".into())).as_deref(), Some("two lines"));
        assert_eq!(title_line(Some(" ".into())), None);
        assert_eq!(title_line(Some("x".repeat(300))).unwrap().chars().count(), TITLE_CHARS + 1);
    }

    #[test]
    fn the_request_reads_the_file_and_names_its_task() {
        let directory = std::env::temp_dir().join(format!("otto-outgoing-{}", std::process::id()));
        std::fs::create_dir_all(&directory).unwrap();
        let path = directory.join("report.md");
        std::fs::write(&path, "# Report\n").unwrap();
        let Request::Attach { name, data, title, task_id, source, .. } =
            request(&path, Some("A report".into()), Some("-OfT1".into()), "/tmp").unwrap()
        else {
            panic!("not an attach")
        };
        assert_eq!((name.as_str(), title.as_deref(), task_id.as_deref()), ("report.md", Some("A report"), Some("-OfT1")));
        assert_eq!(base64::engine::general_purpose::STANDARD.decode(data).unwrap(), b"# Report\n");
        assert!(source.unwrap().ends_with("report.md"));
        let secret = directory.join(".env");
        std::fs::write(&secret, "KEY=1").unwrap();
        assert!(request(&secret, None, None, "/tmp").unwrap_err().to_string().contains("environment file"));
        assert!(request(&directory, None, None, "/tmp").unwrap_err().to_string().contains("not a file"));
        let _ = std::fs::remove_dir_all(&directory);
    }
}
