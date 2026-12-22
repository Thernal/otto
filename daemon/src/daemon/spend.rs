//! The tokens a session has spent, counted from its transcript: each assistant message's `input_tokens`,
//! `cache_creation_input_tokens` and `output_tokens`. Cache reads are left out — every turn re-reads the same context,
//! and they would swamp the number. Claude Code writes one line per content block, each repeating its message's
//! usage, so a message counts once, by its `id`, at the largest usage any of its lines carried. Only the main transcript is read: subagents' (`<session>/subagents/`,
//! beside it) are not added.

use serde_json::Value;
use std::collections::HashMap;
use std::io::{Read, Seek, SeekFrom};
use std::path::{Path, PathBuf};

/// One session's count, read on from where it stopped.
#[derive(Debug, Default)]
pub struct Spend {
    path: Option<PathBuf>,
    /// Bytes of the transcript consumed: whole lines only.
    offset: u64,
    pub total: i64,
    /// What each message added so far.
    seen: HashMap<String, i64>,
}

impl Spend {
    /// Counts one transcript entry, or a stream-json `assistant` message (the same shape).
    pub fn add_entry(&mut self, entry: &Value) {
        if entry["type"].as_str() != Some("assistant") {
            return;
        }
        let message = &entry["message"];
        let usage = &message["usage"];
        let tokens = ["input_tokens", "cache_creation_input_tokens", "output_tokens"]
            .iter()
            .filter_map(|key| usage[key].as_i64())
            .sum::<i64>();
        let Some(id) = message["id"].as_str() else {
            self.total += tokens;
            return;
        };
        // A later line of the same message may carry its final, larger output count.
        let counted = self.seen.entry(id.to_owned()).or_insert(0);
        if tokens > *counted {
            self.total += tokens - *counted;
            *counted = tokens;
        }
    }

    /// Reads what `path` gained since the last call and returns the total. A partial last line waits for the next call;
    /// another file, or a shorter one, starts the count again.
    pub fn read(&mut self, path: &Path) -> std::io::Result<i64> {
        let length = std::fs::metadata(path)?.len();
        if self.path.as_deref() != Some(path) || length < self.offset {
            *self = Self { path: Some(path.to_owned()), ..Self::default() };
        }
        if length == self.offset {
            return Ok(self.total);
        }
        let mut file = std::fs::File::open(path)?;
        file.seek(SeekFrom::Start(self.offset))?;
        let mut bytes = Vec::new();
        file.take(length - self.offset).read_to_end(&mut bytes)?;
        let whole = bytes.iter().rposition(|byte| *byte == b'\n').map_or(0, |end| end + 1);
        for line in bytes[..whole].split(|byte| *byte == b'\n') {
            if let Ok(entry) = serde_json::from_slice::<Value>(line) {
                self.add_entry(&entry);
            }
        }
        self.offset += whole as u64;
        Ok(self.total)
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::io::Write;

    fn line(id: &str, input: i64, created: i64, read: i64, output: i64) -> String {
        format!(
            r#"{{"type":"assistant","message":{{"id":"{id}","usage":{{"input_tokens":{input},"cache_creation_input_tokens":{created},"cache_read_input_tokens":{read},"output_tokens":{output}}}}}}}"#
        )
    }

    #[test]
    fn a_message_counts_once_at_its_largest_without_cache_reads_and_a_partial_line_waits() {
        let path = std::env::temp_dir().join(format!("otto-spend-{}.jsonl", std::process::id()));
        let mut file = std::fs::File::create(&path).unwrap();
        // Three content blocks of message a (the last two with its final output count), one of b, a user line, and the
        // start of a line not finished.
        writeln!(file, "{}", line("a", 10, 100, 5000, 20)).unwrap();
        writeln!(file, "{}", line("a", 10, 100, 5000, 30)).unwrap();
        writeln!(file, "{}", line("a", 10, 100, 5000, 30)).unwrap();
        writeln!(file, "{}", line("b", 1, 0, 9000, 4)).unwrap();
        writeln!(file, r#"{{"type":"user","message":{{"content":"hi"}}}}"#).unwrap();
        let unfinished = line("c", 7, 0, 0, 3);
        write!(file, "{}", &unfinished[..30]).unwrap();
        let mut spend = Spend::default();
        assert_eq!(spend.read(&path).unwrap(), 140 + 5);
        assert_eq!(spend.read(&path).unwrap(), 145, "nothing new");
        // The line is finished and another appended.
        write!(file, "{}\n{}\n", &unfinished[30..], line("d", 2, 2, 2, 2)).unwrap();
        assert_eq!(spend.read(&path).unwrap(), 145 + 10 + 6);
        // A missing transcript is an error, which leaves the caller's number as it was.
        assert!(spend.read(&path.with_extension("none")).is_err());
        std::fs::remove_file(&path).unwrap();
    }
}
