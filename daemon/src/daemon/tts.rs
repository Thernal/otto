//! `tts` (`docs/protocol` → `/commands`): one of a session's messages read aloud for the phone. The message comes
//! whole from the transcript and is made into what is said ([`voice`]); Azure Speech's `az-AZ` voice says it when
//! `~/.config/otto/azure-speech.json` holds a key, else — and when Azure fails — Meta's MMS-TTS, offline, through
//! uv. ffmpeg makes it AAC in MPEG-4, which both phones play, and it travels base64 in the command's output.

use super::system::run;
use super::{Daemon, history, voice};
use crate::log::log;
use anyhow::{Context, Result, bail};
use base64::Engine;
use base64::engine::general_purpose::STANDARD;
use serde::Deserialize;
use serde_json::json;
use std::path::{Path, PathBuf};
use std::process::Stdio;
use std::time::Duration;
use tokio::io::AsyncWriteExt;
use tokio::process::Command;

const MIME: &str = "audio/mp4";
const MMS_SCRIPT: &str = include_str!("mms.py");
/// Inside the command's 5 minutes: six minutes of speech take MMS-TTS well under one on Apple silicon.
const MMS_TIMEOUT: Duration = Duration::from_secs(180);
const AZURE_TIMEOUT: Duration = Duration::from_secs(120);
const AZURE_VOICE: &str = "az-AZ-BabekNeural";
const ENCODE_TIMEOUT: Duration = Duration::from_secs(60);
/// Speech at this rate is clear on a phone's speaker: about 240 KB a minute.
const BIT_RATE: &str = "32k";

/// `~/.config/otto/azure-speech.json`.
#[derive(Deserialize)]
struct AzureSpeech {
    key: String,
    region: String,
    voice: Option<String>,
}

impl Daemon {
    /// The message `message_id` of `session_id` read aloud: `{ mime, durationMs, data }` as JSON.
    pub(super) async fn tts(&self, session_id: &str, message_id: &str) -> Result<String> {
        let known = self.sessions.get(session_id).await.context("the daemon does not know this session")?;
        let transcript = self.transcript_of(session_id, &known).await.context("the session has no transcript")?;
        let markdown = history::text(&transcript, message_id)?.context("no such message in the transcript")?;
        let text = voice::text(&markdown, &voice::lexicon());
        if voice::lines(&text).is_empty() {
            bail!("the message has nothing to read aloud");
        }
        let directory = std::env::temp_dir().join(format!("otto-tts-{:016x}", rand::random::<u64>()));
        std::fs::create_dir_all(&directory)?;
        let spoken = speak(&directory, &text).await;
        let _ = std::fs::remove_dir_all(&directory);
        let (bytes, duration_ms, engine) = spoken?;
        log!("tts: {message_id}, {} characters, {} s by {engine}", text.chars().count(), duration_ms / 1000);
        Ok(json!({ "mime": MIME, "durationMs": duration_ms, "data": STANDARD.encode(bytes) }).to_string())
    }
}

/// MMS-TTS's script where uv runs it, written again when this binary carries another.
pub fn mms_script() -> Result<PathBuf> {
    let path = crate::paths::mms_script();
    if std::fs::read_to_string(&path).ok().as_deref() != Some(MMS_SCRIPT) {
        std::fs::create_dir_all(path.parent().context("the script has no folder")?)?;
        std::fs::write(&path, MMS_SCRIPT)?;
    }
    Ok(path)
}

/// `text` as AAC in MPEG-4, its length and the engine that said it.
async fn speak(directory: &Path, text: &str) -> Result<(Vec<u8>, u64, &'static str)> {
    let wav = directory.join("speech.wav");
    let engine = match azure_speech() {
        Some(azure) => match azure_say(&azure, text, &wav).await {
            Ok(()) => "Azure",
            Err(error) => {
                log!("tts: Azure failed, MMS-TTS instead: {error:#}");
                mms_say(&voice::lines(text), &wav).await?;
                "MMS-TTS"
            }
        },
        None => {
            mms_say(&voice::lines(text), &wav).await?;
            "MMS-TTS"
        }
    };
    let m4a = directory.join("speech.m4a");
    let (input, output) = (wav.to_string_lossy(), m4a.to_string_lossy());
    let encode = [
        "-nostdin", "-loglevel", "error", "-y", "-i", &input, "-ac", "1", "-c:a", "aac", "-b:a", BIT_RATE,
        "-movflags", "+faststart", &output,
    ];
    run("ffmpeg", &encode, ENCODE_TIMEOUT).await?;
    let probe = ["-v", "error", "-show_entries", "format=duration", "-of", "default=noprint_wrappers=1:nokey=1"];
    let seconds = run("ffprobe", &[&probe[..], &[&output]].concat(), ENCODE_TIMEOUT).await?;
    let duration_ms = (seconds.trim().parse::<f64>().context("ffprobe gave no length")? * 1000.0).round() as u64;
    Ok((tokio::fs::read(&m4a).await?, duration_ms, engine))
}

fn azure_speech() -> Option<AzureSpeech> {
    let text = std::fs::read_to_string(crate::paths::azure_speech()).ok()?;
    serde_json::from_str(&text).inspect_err(|error| log!("tts: azure-speech.json is not read: {error}")).ok()
}

async fn azure_say(azure: &AzureSpeech, text: &str, wav: &Path) -> Result<()> {
    let voice = azure.voice.as_deref().unwrap_or(AZURE_VOICE);
    let ssml = format!(
        "<speak version=\"1.0\" xml:lang=\"az-AZ\"><voice name=\"{}\">{}</voice></speak>",
        escaped(voice),
        escaped(&text.replace('\n', " "))
    );
    let response = reqwest::Client::new()
        .post(format!("https://{}.tts.speech.microsoft.com/cognitiveservices/v1", azure.region))
        .header("Ocp-Apim-Subscription-Key", &azure.key)
        .header("Content-Type", "application/ssml+xml")
        .header("X-Microsoft-OutputFormat", "riff-24khz-16bit-mono-pcm")
        .header("User-Agent", "otto")
        .body(ssml)
        .timeout(AZURE_TIMEOUT)
        .send()
        .await?;
    if !response.status().is_success() {
        bail!("Azure Speech answered {}", response.status());
    }
    tokio::fs::write(wav, response.bytes().await?).await?;
    Ok(())
}

/// MMS-TTS a line at a time, offline: `otto install` fetched its packages and model.
async fn mms_say(lines: &[String], wav: &Path) -> Result<()> {
    let uv = crate::paths::uv().context("uv is not installed: brew install uv")?;
    let mut child = Command::new(uv)
        .args(["run", "--quiet", "--script"])
        .arg(mms_script()?)
        .arg(wav)
        .env("UV_OFFLINE", "1")
        .env("HF_HUB_OFFLINE", "1")
        .env("TRANSFORMERS_VERBOSITY", "error")
        .stdin(Stdio::piped())
        .stdout(Stdio::null())
        .stderr(Stdio::piped())
        .kill_on_drop(true)
        .spawn()?;
    let mut stdin = child.stdin.take().context("MMS-TTS took no input")?;
    stdin.write_all(lines.join("\n").as_bytes()).await?;
    drop(stdin);
    let output = tokio::time::timeout(MMS_TIMEOUT, child.wait_with_output()).await.context("MMS-TTS hung")??;
    if !output.status.success() {
        let error = String::from_utf8_lossy(&output.stderr);
        let last = error.lines().rev().find(|line| !line.trim().is_empty()).unwrap_or_default();
        bail!("MMS-TTS failed — `otto install` fetches it: {}", last.trim());
    }
    Ok(())
}

fn escaped(text: &str) -> String {
    text.replace('&', "&amp;").replace('<', "&lt;").replace('>', "&gt;").replace('"', "&quot;")
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn ssml_text_is_escaped() {
        assert_eq!(escaped("a < b & \"c\""), "a &lt; b &amp; &quot;c&quot;");
    }
}
