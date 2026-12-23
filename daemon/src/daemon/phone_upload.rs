//! What the phone sends with a message or into a terminal (`docs/protocol` → `/uploads`), named in a command's `uploadIds`, read
//! once and deleted: a photo (base64 in the node, 4 MB) or a file (any type, up to 20 MB — base64 chunks of 256 KiB in
//! the node's `chunks`, put together here, checked for size and SHA-256). Each is stored under `~/.cache/otto-work/attachments/<date>/` as a
//! dropped file is; a message carries its `[attached file <name>: <path>]` line, a terminal gets its path.

use super::{Daemon, upload};
use super::background::Use;
use crate::log::log;
use crate::protocol::{Attachment, AttachmentKind, Command, Upload};
use anyhow::{Context, Result, bail};
use sha2::{Digest, Sha256};
use std::io::Write;

/// Photos and files in one message, at most.
const MAX_PER_MESSAGE: usize = 4;
const TYPES: [&str; 4] = ["image/jpeg", "image/png", "image/webp", "image/heic"];
/// The pictures Claude Code reads from a pasted path.
const PICTURES: [&str; 5] = ["png", "jpg", "jpeg", "gif", "webp"];
/// A file's size, at most: 20 MB. The phone checks it before it uploads; the rules and the daemon again.
pub const MAX_FILE_BYTES: u64 = 20 << 20;
/// What one chunk carries of the file, at most.
pub const CHUNK_BYTES: u64 = 256 << 10;

impl Daemon {
    /// [text] with what `ids` (comma-separated) name added, each a paragraph of its own.
    pub(super) async fn take_uploads(&self, command: &Command, ids: &str, mut text: String) -> Result<String> {
        for attachment in self.keep_uploads(command, ids).await? {
            text.push_str(&super::relay::describe(&attachment, None));
        }
        Ok(text.trim_start().to_owned())
    }

    /// `agentAttach`: puts what `ids` name into the session's prompt, each its path pasted as a file dropped on a
    /// terminal is — Claude Code shows a picture's as `[Image #1]` — and submits nothing.
    pub(super) async fn agent_attach(&self, command: &Command, session_id: &str, ids: &str) -> Result<()> {
        // Before anything is taken: a session without a terminal keeps the uploads for another try.
        self.pane_for(session_id, Use::Screen).await?;
        for attachment in self.keep_uploads(command, ids).await? {
            let pane = self.pane_for(session_id, Use::Screen).await?;
            if !pane.type_text(&pasted(&attachment)).await? {
                bail!("the session no longer runs in its pane");
            }
            self.screens.touched(session_id).await;
        }
        Ok(())
    }

    /// What `ids` (comma-separated) name, each stored on this computer and gone from the database.
    async fn keep_uploads(&self, command: &Command, ids: &str) -> Result<Vec<Attachment>> {
        let mut kept = Vec::new();
        let ids = split_ids(ids)?;
        let date = chrono::Local::now().format("%Y-%m-%d").to_string();
        for id in ids {
            let path = format!("uploads/{}/{id}", self.mac.id);
            let upload = self.read_upload(&path).await?;
            if upload.device_id != command.device_id {
                bail!("the upload is another device's");
            }
            let attachment = if upload.chunk_count.is_some() {
                let result = self.keep_file(&date, &upload, &path).await;
                // Whatever came of it, the node and its chunks go: a retry is a new upload.
                self.firebase.delete(&path).await?;
                result?
            } else {
                self.firebase.delete(&path).await?;
                keep(&upload::root(), &date, &upload)?
            };
            log!("upload: {} from the phone stored as {}", upload.name, attachment.path.as_deref().unwrap_or("?"));
            kept.push(attachment);
        }
        Ok(kept)
    }

    /// The upload at `path`, without its chunks — a file is up to 27 MB of them, read one at a time.
    async fn read_upload(&self, path: &str) -> Result<Upload> {
        let mut node = serde_json::Map::new();
        for key in self.firebase.keys(path).await? {
            if key != "chunks" {
                let value: Option<serde_json::Value> = self.firebase.get(&format!("{path}/{key}")).await?;
                node.extend(value.map(|value| (key, value)));
            }
        }
        if node.is_empty() {
            bail!("no such upload {path}");
        }
        serde_json::from_value(node.into()).with_context(|| format!("{path} is not an upload"))
    }

    /// The file `upload` is, its chunks put together on disk.
    async fn keep_file(&self, date: &str, upload: &Upload, node: &str) -> Result<Attachment> {
        let (size, count) = check_file(upload)?;
        let (mut file, path) = upload::reserve(&upload::root(), date, &upload.name)?;
        let mut digest = Sha256::new();
        let mut written: u64 = 0;
        let result: Result<()> = async {
            for index in 0..count {
                let chunk: Option<String> = self.firebase.get(&format!("{node}/chunks/{index:03}")).await?;
                let chunk = chunk.with_context(|| format!("{} lacks chunk {index} of {count}", upload.name))?;
                let bytes = decode_chunk(&chunk, index, count, size)?;
                written += bytes.len() as u64;
                digest.update(&bytes);
                file.write_all(&bytes).context("writing the file")?;
            }
            finish(&upload.name, size, written, upload.sha256.as_deref(), &hex(&digest.finalize()))
        }
        .await;
        match result {
            Ok(()) => Ok(attachment(&path)),
            Err(error) => {
                let _ = std::fs::remove_file(&path);
                Err(error)
            }
        }
    }
}

/// The path as it is pasted: a picture's alone, for the program to know it by; any other with a space after it.
fn pasted(attachment: &Attachment) -> String {
    let path = attachment.path.as_deref().unwrap_or_default();
    let is_picture = path.rsplit_once('.').is_some_and(|(_, extension)| PICTURES.contains(&extension.to_lowercase().as_str()));
    if is_picture { path.to_owned() } else { format!("{path} ") }
}

/// One chunk, decoded: base64 of [CHUNK_BYTES] — the last one the rest of `size`.
fn decode_chunk(chunk: &str, index: u64, count: u64, size: u64) -> Result<Vec<u8>> {
    use base64::Engine;
    let bytes = base64::engine::general_purpose::STANDARD.decode(chunk).with_context(|| format!("chunk {index} is not base64"))?;
    let expected = if index + 1 == count { size - CHUNK_BYTES * (count - 1) } else { CHUNK_BYTES };
    if bytes.len() as u64 != expected {
        bail!("chunk {index} is {} bytes, not {expected}", bytes.len());
    }
    Ok(bytes)
}

/// The assembled file is whole: the size and the SHA-256 the phone said.
fn finish(name: &str, size: u64, written: u64, said: Option<&str>, got: &str) -> Result<()> {
    if written != size {
        bail!("{name} came to {written} of {size} bytes");
    }
    match said {
        Some(said) if said.eq_ignore_ascii_case(got) => Ok(()),
        _ => bail!("{name} does not match its checksum"),
    }
}

fn hex(bytes: &[u8]) -> String {
    bytes.iter().map(|byte| format!("{byte:02x}")).collect()
}

/// The size and the chunk count of a file upload, when it is one this Mac takes: within [MAX_FILE_BYTES], in as many
/// chunks as that size needs.
fn check_file(upload: &Upload) -> Result<(u64, u64)> {
    let size = upload.size.with_context(|| format!("{} has no size", upload.name))?;
    if size == 0 || size > MAX_FILE_BYTES {
        bail!("{} is {} MB; a file from the phone takes at most {} MB", upload.name, size >> 20, MAX_FILE_BYTES >> 20);
    }
    let count = upload.chunk_count.with_context(|| format!("{} has no chunk count", upload.name))?;
    if count != size.div_ceil(CHUNK_BYTES) {
        bail!("{} says {count} chunks for {size} bytes", upload.name);
    }
    Ok((size, count))
}

/// The ids a `tell` names: not empty, at most [MAX_PER_MESSAGE], each a plain database key.
fn split_ids(ids: &str) -> Result<Vec<&str>> {
    let ids: Vec<&str> = ids.split(',').map(str::trim).filter(|id| !id.is_empty()).collect();
    if ids.len() > MAX_PER_MESSAGE {
        bail!("{} uploads in one message; at most {MAX_PER_MESSAGE}", ids.len());
    }
    if let Some(bad) = ids.iter().find(|id| !id.chars().all(|char| char.is_ascii_alphanumeric() || char == '-' || char == '_')) {
        bail!("{bad} is not an upload id");
    }
    Ok(ids)
}

/// A photo [upload] stored under [root]; the attachment its message carries.
fn keep(root: &std::path::Path, date: &str, upload: &Upload) -> Result<Attachment> {
    if !TYPES.contains(&upload.mime.as_str()) {
        bail!("{} is {}; a photo sent in the node is an image", upload.name, upload.mime);
    }
    let data = upload.data.as_deref().with_context(|| format!("{} has no data", upload.name))?;
    Ok(attachment(&upload::store(root, date, &upload.name, data)?))
}

fn attachment(path: &std::path::Path) -> Attachment {
    let name = path.file_name().map(|file| file.to_string_lossy().into_owned()).unwrap_or_default();
    Attachment {
        name,
        kind: AttachmentKind::File,
        path: Some(path.to_string_lossy().into_owned()),
        release: None,
        package_name: None,
        data: None,
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use base64::Engine;
    use base64::engine::general_purpose::STANDARD;

    fn photo(name: &str, mime: &str, bytes: &[u8]) -> Upload {
        Upload {
            device_id: "d1".into(),
            name: name.into(),
            mime: mime.into(),
            data: Some(STANDARD.encode(bytes)),
            size: None,
            chunk_count: None,
            sha256: None,
            created_at: 0,
        }
    }

    fn file(name: &str, size: u64, chunks: u64) -> Upload {
        Upload {
            device_id: "d1".into(),
            name: name.into(),
            mime: "application/zip".into(),
            data: None,
            size: Some(size),
            chunk_count: Some(chunks),
            sha256: Some("0".repeat(64)),
            created_at: 0,
        }
    }

    #[test]
    fn a_file_over_20_mb_is_refused_before_anything_is_read() {
        assert_eq!(check_file(&file("a.zip", MAX_FILE_BYTES, 80)).unwrap(), (MAX_FILE_BYTES, 80));
        let error = check_file(&file("big.zip", MAX_FILE_BYTES + 1, 81)).unwrap_err();
        assert!(error.to_string().contains("at most 20 MB"), "{error}");
        assert!(check_file(&file("big.zip", 2_000_000_000, 7630)).is_err());
        assert!(check_file(&file("empty", 0, 0)).is_err());
        // A count that is not the size's.
        assert!(check_file(&file("a.zip", CHUNK_BYTES + 1, 1)).is_err());
        assert!(check_file(&file("a.zip", CHUNK_BYTES, 2)).is_err());
        assert_eq!(check_file(&file("a.zip", CHUNK_BYTES + 1, 2)).unwrap(), (CHUNK_BYTES + 1, 2));
        let mut sizeless = file("a.zip", 1, 1);
        sizeless.size = None;
        assert!(check_file(&sizeless).is_err());
        let mut countless = file("a.zip", 1, 1);
        countless.chunk_count = None;
        assert!(check_file(&countless).is_err());
    }

    #[test]
    fn chunks_are_whole_or_refused() {
        let size = CHUNK_BYTES + 10;
        let full = STANDARD.encode(vec![7u8; CHUNK_BYTES as usize]);
        let tail = STANDARD.encode(vec![8u8; 10]);
        assert_eq!(decode_chunk(&full, 0, 2, size).unwrap().len() as u64, CHUNK_BYTES);
        assert_eq!(decode_chunk(&tail, 1, 2, size).unwrap(), vec![8u8; 10]);
        assert!(decode_chunk(&tail, 0, 2, size).is_err(), "a short chunk in the middle");
        assert!(decode_chunk(&full, 1, 2, size).is_err(), "a long last chunk");
        assert!(decode_chunk("not base64!", 0, 2, size).is_err());
    }

    #[test]
    fn the_assembled_file_must_match_its_size_and_checksum() {
        let sum = hex(&Sha256::digest(b"hello"));
        assert_eq!(sum, "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824");
        finish("a", 5, 5, Some(&sum), &sum).unwrap();
        assert!(finish("a", 5, 4, Some(&sum), &sum).is_err());
        assert!(finish("a", 5, 5, Some(&"0".repeat(64)), &sum).is_err());
        assert!(finish("a", 5, 5, None, &sum).is_err());
    }

    #[test]
    fn ids_are_plain_keys_and_few() {
        assert_eq!(split_ids("a1, b-2,c_3").unwrap(), ["a1", "b-2", "c_3"]);
        assert!(split_ids("a/../b").is_err());
        assert!(split_ids("1,2,3,4,5").is_err());
    }

    #[test]
    fn a_picture_s_path_is_pasted_alone_and_a_file_s_with_a_space() {
        let pasted = |path: &str| pasted(&attachment(std::path::Path::new(path)));
        assert_eq!(pasted("/a/IMG 1.JPG"), "/a/IMG 1.JPG");
        assert_eq!(pasted("/a/notes.txt"), "/a/notes.txt ");
        assert_eq!(pasted("/a/noext"), "/a/noext ");
    }

    #[test]
    fn a_photo_is_stored_and_named_in_the_message() {
        let root = std::env::temp_dir().join(format!("otto-phone-upload-{}", std::process::id()));
        let _ = std::fs::remove_dir_all(&root);
        let attachment = keep(&root, "2026-11-23", &photo("IMG 1.jpg", "image/jpeg", b"jpeg")).unwrap();
        assert_eq!(attachment.name, "IMG 1.jpg");
        let path = attachment.path.clone().unwrap();
        assert!(path.ends_with("2026-11-23/IMG 1.jpg"));
        assert_eq!(std::fs::read(&path).unwrap(), b"jpeg");
        let line = crate::daemon::relay::describe(&attachment, None);
        assert_eq!(line, format!("\n\n[attached file IMG 1.jpg: {path}]"));
        assert!(keep(&root, "2026-11-23", &photo("a.zip", "application/zip", b"x")).is_err());
        assert!(keep(&root, "2026-11-23", &file("a.zip", 1, 1)).is_err());
        let _ = std::fs::remove_dir_all(&root);
    }
}
