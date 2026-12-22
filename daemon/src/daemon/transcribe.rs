//! `transcribe` (`docs/protocol` → `/audio`): a long message the owner spoke on the phone, written down here — the
//! phone's own recognizer stops at a pause and misses the projects' names. The recording is read once and deleted,
//! decoded by ffmpeg to the 16 kHz mono WAV whisper.cpp takes, and written down in Azerbaijani with a prompt of the
//! words it would miss: the sessions' projects, the owner's own list, the trade's English.

use super::Daemon;
use super::system::{run, run_at};
use crate::log::log;
use crate::protocol::{Audio, Command};
use anyhow::{Context, Result, bail};
use base64::Engine;
use base64::engine::general_purpose::STANDARD;
use std::path::Path;
use std::time::Duration;

const LANGUAGE: &str = "az";
const DECODE_TIMEOUT: Duration = Duration::from_secs(60);
/// Inside the command's 5 minutes: on Apple silicon a 5-minute recording takes well under one.
const WHISPER_TIMEOUT: Duration = Duration::from_secs(240);
/// whisper reads at most 224 tokens of a prompt: names and words this long stay well inside it.
const PROMPT_LENGTH: usize = 600;
/// The trade's words, spelled as the owner writes them.
const WORDS: [&str; 20] = [
    "Claude Code", "commit", "push", "pull", "rebase", "branch", "merge request", "pull request", "release", "deploy",
    "build", "test", "Gradle", "Kotlin", "Compose", "Rust", "Firebase", "daemon", "hook", "tmux",
];

impl Daemon {
    /// The recording `audio_id` as text; `session_id`'s project leads the prompt.
    pub(super) async fn transcribe(
        &self,
        command: &Command,
        audio_id: &str,
        session_id: Option<&str>,
    ) -> Result<String> {
        let path = format!("audio/{}/{audio_id}", self.mac.id);
        let audio: Audio = self.firebase.get(&path).await?.context("no such recording")?;
        self.firebase.delete(&path).await?;
        if audio.device_id != command.device_id {
            bail!("the recording is another device's");
        }
        let bytes = STANDARD.decode(&audio.data).context("the recording is not base64")?;
        let first = match session_id {
            Some(session_id) => self.sessions.get(session_id).await.map(|known| known.live.project),
            None => None,
        };
        let prompt = prompt(first, self.sessions.projects().await, vocabulary());
        let directory = std::env::temp_dir().join(format!("otto-{audio_id}"));
        std::fs::create_dir_all(&directory)?;
        let text = write_down(&directory, &audio.mime, &bytes, &prompt).await;
        let _ = std::fs::remove_dir_all(&directory);
        let text = text?;
        log!("transcribe: {audio_id}, {} s of audio, {} characters", audio.duration_ms / 1000, text.chars().count());
        if text.is_empty() {
            bail!("nothing was heard");
        }
        Ok(text)
    }
}

async fn write_down(directory: &Path, mime: &str, bytes: &[u8], prompt: &str) -> Result<String> {
    let whisper = crate::paths::whisper().context("whisper.cpp is not installed: brew install whisper-cpp")?;
    let model = crate::paths::whisper_model();
    if !model.is_file() {
        bail!("no whisper model at {}: `otto install` fetches it", model.display());
    }
    let input = directory.join(if mime == "audio/ogg" { "recording.ogg" } else { "recording.m4a" });
    let wav = directory.join("recording.wav");
    tokio::fs::write(&input, bytes).await?;
    let (input, wav, model) = (input.to_string_lossy(), wav.to_string_lossy(), model.to_string_lossy());
    let decode =
        ["-nostdin", "-loglevel", "error", "-y", "-i", &input, "-ar", "16000", "-ac", "1", "-c:a", "pcm_s16le", &wav];
    run("ffmpeg", &decode, DECODE_TIMEOUT).await?;
    let threads = std::thread::available_parallelism().map_or(4, |count| count.get().min(8)).to_string();
    let arguments = ["-m", &model, "-l", LANGUAGE, "-t", &threads, "-nt", "-np", "--prompt", prompt, "-f", &wav];
    Ok(joined(&run_at(&whisper, &arguments, WHISPER_TIMEOUT).await?))
}

/// whisper prints a segment a line, after a space; a line that is only a tag, `[BLANK_AUDIO]`, is no speech.
fn joined(output: &str) -> String {
    output
        .lines()
        .map(str::trim)
        .filter(|line| !line.is_empty() && !(line.starts_with('[') && line.ends_with(']')))
        .collect::<Vec<_>>()
        .join(" ")
}

/// A list of names reads to whisper as what it has just heard: the session's project first, then the other
/// sessions', the owner's words and the trade's, each once, as many as fit.
fn prompt(first: Option<String>, projects: Vec<String>, owner: Vec<String>) -> String {
    let words = first.into_iter().chain(projects).chain(owner).chain(WORDS.map(str::to_owned));
    let mut prompt = String::new();
    let mut seen: Vec<String> = Vec::new();
    for word in words {
        if word.is_empty() || seen.contains(&word) {
            continue;
        }
        if prompt.len() + word.len() + 2 > PROMPT_LENGTH {
            break;
        }
        if !prompt.is_empty() {
            prompt.push_str(", ");
        }
        prompt.push_str(&word);
        seen.push(word);
    }
    prompt.push('.');
    prompt
}

/// The owner's words, one a line, `#` for a comment; none without the file.
fn vocabulary() -> Vec<String> {
    let text = std::fs::read_to_string(crate::paths::vocabulary()).unwrap_or_default();
    text.lines().map(str::trim).filter(|line| !line.is_empty() && !line.starts_with('#')).map(str::to_owned).collect()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn the_prompt_leads_with_the_session_s_project_and_names_each_word_once() {
        let prompt = prompt(
            Some("Otto CMP".to_owned()),
            vec!["Jotter".to_owned(), "Otto CMP".to_owned()],
            vec!["Thernal".to_owned(), "commit".to_owned()],
        );
        assert!(prompt.starts_with("Otto CMP, Jotter, Thernal, commit, Claude Code, push"), "{prompt}");
        assert_eq!(prompt.matches("commit").count(), 1);
        assert!(prompt.ends_with("tmux."));
    }

    #[test]
    fn the_segments_are_joined_without_the_tags() {
        assert_eq!(joined(" Salam.\n [BLANK_AUDIO]\n\n Push et.\n"), "Salam. Push et.");
    }
}
