//! The report a worker ends its turn with: a short block of `key: value` lines the daemon reads from the turn's last
//! message (`Stop`'s `last_assistant_message`). When it parses, Otto gets the block's few lines, never the message;
//! a turn that is done and verified, or that goes on by itself, needs no turn of Otto's at all (`triage`).
//!
//! The daemon appends `SNIPPET` to every worker's first prompt; what `worker_send` types stays Otto's own words — a
//! reminder added to it would come back with a message an Esc gives back.

/// What a worker's brief ends with, so its turns end with a report.
pub const SNIPPET: &str = "\
End every turn with this report as the last lines of your message — Otto's daemon reads it, and when it parses, \
nothing else of the turn reaches Otto:

REPORT
state: done | working | blocked | question | failed
changed:
- at most 5 lines on what changed
files: the files changed, comma-separated, or none
verified: how you checked it — the commands, and the paths of logs or screenshots — or \"not verified\"
question: for question or blocked: what you need — recommend: your answer
artifacts: the task directory or report file, or none
load: with `working` only — what you still hold: light, normal or heavy, and a few words (heavy — Gradle tests)

`done`: the whole brief is finished and verified. `working`: you stop this turn but go on by yourself — a \
subagent or background job you started wakes you. `question`: you need an answer to go on. `blocked`: you cannot \
go on (access, a decision, something outside your reach). `failed`: it did not work.";

/// How a worker's turn ended, as its report says.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum State {
    Done,
    /// It stopped, but goes on by itself: a subagent's or a background job's notification wakes it.
    Working,
    Blocked,
    Question,
    Failed,
}

impl State {
    fn parse(word: &str) -> Option<Self> {
        match word {
            "done" => Some(Self::Done),
            "working" => Some(Self::Working),
            "blocked" => Some(Self::Blocked),
            "question" => Some(Self::Question),
            "failed" => Some(Self::Failed),
            _ => None,
        }
    }

    pub fn word(self) -> &'static str {
        match self {
            Self::Done => "done",
            Self::Working => "working",
            Self::Blocked => "blocked",
            Self::Question => "question",
            Self::Failed => "failed",
        }
    }
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Report {
    pub state: State,
    /// At most `MAX_CHANGED` lines.
    pub changed: Vec<String>,
    pub files: Option<String>,
    pub verified: Option<String>,
    pub question: Option<String>,
    pub recommend: Option<String>,
    pub artifacts: Option<String>,
    /// What it still holds while it goes on: "heavy — Gradle tests".
    pub load: Option<String>,
}

const MAX_CHANGED: usize = 5;
/// A value's characters, at most: a report is a few short lines.
const MAX_VALUE: usize = 300;

/// The keys a report has.
const KEYS: [&str; 10] =
    ["state", "changed", "files", "verified", "question", "recommend", "recommendation", "artifacts", "artifact", "load"];

/// The report at the end of `message`: its last `state:` line with one of the five states, and the keys after it.
/// `None` when there is none — the snippet's own template line (`done | working | …`) is none.
pub fn parse(message: &str) -> Option<Report> {
    let lines: Vec<String> = message.lines().map(plain).collect();
    let (start, state) = lines.iter().enumerate().rev().find_map(|(index, line)| {
        let (key, value) = key_value(line)?;
        if key != "state" || value.contains('|') {
            return None;
        }
        let word: String = value.chars().take_while(char::is_ascii_alphabetic).collect();
        State::parse(&word.to_ascii_lowercase()).map(|state| (index, state))
    })?;
    let mut report = Report { state, changed: Vec::new(), files: None, verified: None, question: None, recommend: None, artifacts: None, load: None };
    let mut in_changed = false;
    for line in &lines[start + 1..] {
        if line.is_empty() {
            continue;
        }
        let pair = key_value(line).filter(|(key, _)| KEYS.contains(&key.as_str()));
        let Some((key, raw)) = pair else {
            // A line of `changed` (a bullet, maybe with a colon of its own) — or prose after the block, which ends it.
            if in_changed && report.changed.len() < MAX_CHANGED {
                report.changed.push(shortened(bullet(line)));
            } else if key_value(line).is_some() {
                in_changed = false;
            }
            continue;
        };
        in_changed = key == "changed";
        let value = (!is_none(raw)).then(|| shortened(raw));
        match key.as_str() {
            "changed" => report.changed.extend(value),
            "files" => report.files = value,
            // Kept as said, "not verified" too: Otto reads it.
            "verified" => report.verified = (!raw.is_empty()).then(|| shortened(raw)),
            "question" => match value.as_deref().and_then(split_recommend) {
                Some((question, recommend)) => {
                    report.question = Some(question);
                    report.recommend = Some(recommend);
                }
                None => report.question = value,
            },
            "recommend" | "recommendation" => report.recommend = value,
            "load" => report.load = value,
            _ => report.artifacts = value,
        }
    }
    Some(report)
}

impl Report {
    /// Whether it says how the result was checked: a `verified:` that is not "not verified", "no", "none".
    pub fn verified(&self) -> bool {
        self.verified.as_deref().is_some_and(|verified| {
            let lower = verified.to_lowercase();
            !lower.is_empty() && !is_none(&lower) && !lower.starts_with("not ") && lower != "not" && lower != "no" && !lower.starts_with("no,")
        })
    }

    /// One line on it: the task's summary, the owner's line.
    pub fn summary(&self) -> String {
        match (&self.question, self.changed.first()) {
            (Some(question), _) if matches!(self.state, State::Question | State::Blocked) => question.clone(),
            (_, Some(first)) => first.clone(),
            _ => self.state.word().to_owned(),
        }
    }

    /// The links it gives, each once, in order: what its changes and artifacts name on the web (a deploy, a review
    /// page, a merge request) — what the owner opens. Local paths are none: the phone cannot open them.
    pub fn links(&self) -> Vec<String> {
        let mut links: Vec<String> = Vec::new();
        for value in self.changed.iter().chain(&self.artifacts) {
            for word in value.split_whitespace() {
                let Some(at) = word.find("https://").or_else(|| word.find("http://")) else { continue };
                let link = word[at..].trim_end_matches(['.', ',', ';', ':', ')', ']', '>', '"', '\'', '…']);
                if link.len() > "https://".len() && !links.iter().any(|known| known == link) {
                    links.push(link.to_owned());
                }
            }
        }
        links
    }

    /// The owner's line for a task it closed: its title and summary, then each of its links the summary does not
    /// already hold, on a line of its own.
    pub fn owner_line(&self, title: &str) -> String {
        let summary = self.summary();
        let mut line = format!("✓ {title} — {summary}");
        for link in self.links().iter().filter(|link| !summary.contains(link.as_str())) {
            line.push_str(&format!("\n{link}"));
        }
        line
    }

    /// The report as Otto reads it: a few lines.
    pub fn render(&self) -> String {
        let mut text = self.state.word().to_owned();
        if let Some(question) = &self.question {
            text.push_str(&format!("\nquestion: {question}"));
        }
        if let Some(recommend) = &self.recommend {
            text.push_str(&format!("\nrecommends: {recommend}"));
        }
        for line in &self.changed {
            text.push_str(&format!("\n- {line}"));
        }
        for (key, value) in [("files", &self.files), ("verified", &self.verified), ("artifacts", &self.artifacts)] {
            if let Some(value) = value {
                text.push_str(&format!("\n{key}: {value}"));
            }
        }
        if self.verified.is_none() {
            text.push_str("\nverified: not said");
        }
        text
    }
}

/// A line without its markdown: list marks, quotes, headings, bold, code marks, a fence.
fn plain(line: &str) -> String {
    let line = line.trim();
    if line.starts_with("```") {
        return String::new();
    }
    line.trim_start_matches(['#', '>', ' '])
        .replace("**", "")
        .replace('`', "")
        .trim()
        .to_owned()
}

/// `key: value` of a line, the key lowercase and bare (`- state: done`, `State: done`); `None` for a line with no
/// short key before a colon.
fn key_value(line: &str) -> Option<(String, &str)> {
    let line = bullet(line);
    let (key, value) = line.split_once(':')?;
    let key = key.trim();
    if key.is_empty() || key.len() > 16 || !key.chars().all(|char| char.is_ascii_alphabetic() || char == ' ') {
        return None;
    }
    Some((key.to_ascii_lowercase(), value.trim()))
}

/// A line without its list mark.
fn bullet(line: &str) -> &str {
    let line = line.trim_start();
    for mark in ["- ", "* ", "• ", "– "] {
        if let Some(rest) = line.strip_prefix(mark) {
            return rest.trim_start();
        }
    }
    line
}

fn is_none(value: &str) -> bool {
    matches!(value.trim().trim_end_matches('.').to_lowercase().as_str(), "none" | "n/a" | "-" | "—" | "")
}

/// `question — recommend: answer`: the two parts.
fn split_recommend(value: &str) -> Option<(String, String)> {
    let lower = value.to_lowercase();
    let at = lower.find("recommend")?;
    let question = value[..at].trim().trim_end_matches(['—', '-', ';', ',', '(']).trim().to_owned();
    let rest = &value[at..];
    let answer = rest.split_once(':').map(|(_, answer)| answer).unwrap_or_else(|| rest.trim_start_matches(|char: char| char.is_alphabetic()));
    let answer = answer.trim().trim_end_matches(')').trim().to_owned();
    (!question.is_empty() && !answer.is_empty()).then_some((question, answer))
}

fn shortened(value: &str) -> String {
    let value = value.trim();
    match value.char_indices().nth(MAX_VALUE) {
        Some((index, _)) => format!("{}…", &value[..index]),
        None => value.to_owned(),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_clean_block_parses_whole() {
        let message = "I fixed the login screen.\n\nREPORT\nstate: done\nchanged:\n- the login button waits for the token\n- \
                       a test for it\nfiles: app/Login.kt, app/LoginTest.kt\nverified: ./gradlew test — build/reports/tests/index.html\n\
                       question: none\nartifacts: .misc/tasks/2026-11-20-login/";
        let report = parse(message).unwrap();
        assert_eq!(report.state, State::Done);
        assert_eq!(report.changed, ["the login button waits for the token", "a test for it"]);
        assert_eq!(report.files.as_deref(), Some("app/Login.kt, app/LoginTest.kt"));
        assert!(report.verified());
        assert_eq!(report.question, None);
        assert_eq!(report.artifacts.as_deref(), Some(".misc/tasks/2026-11-20-login/"));
        assert_eq!(report.summary(), "the login button waits for the token");
    }

    #[test]
    fn markdown_around_the_block_is_tolerated() {
        let message = "Done.\n\n## Report\n```\n**State:** `question`\n**Changed:**\n* nothing yet\n**Question:** which branch \
                       does the release go from — recommend: main\n```";
        let report = parse(message).unwrap();
        assert_eq!(report.state, State::Question);
        assert_eq!(report.changed, ["nothing yet"]);
        assert_eq!(report.question.as_deref(), Some("which branch does the release go from"));
        assert_eq!(report.recommend.as_deref(), Some("main"));
        assert_eq!(report.summary(), "which branch does the release go from");
        assert!(!report.verified());
    }

    #[test]
    fn the_last_state_line_counts_and_prose_after_it_is_not_the_report() {
        let message = "The old state: done was wrong.\nstate: failed\nchanged:\n- tried the migration\nverified: not verified\n\n\
                       Next I would look at the schema: it may be stale.";
        let report = parse(message).unwrap();
        assert_eq!(report.state, State::Failed);
        assert_eq!(report.changed, ["tried the migration"]);
        assert!(!report.verified());
    }

    #[test]
    fn a_message_without_a_state_has_no_report() {
        assert_eq!(parse("I fixed it and ran the tests; all pass."), None);
        assert_eq!(parse("state: thinking about it"), None);
        assert_eq!(parse(""), None);
    }

    #[test]
    fn a_change_with_a_colon_stays_a_change() {
        let report = parse("state: done\nchanged:\n- Login: waits for the token\n- src/a.rs: one test more\nfiles: src/a.rs\nverified: cargo test").unwrap();
        assert_eq!(report.changed, ["Login: waits for the token", "src/a.rs: one test more"]);
        assert_eq!(report.files.as_deref(), Some("src/a.rs"));
    }

    #[test]
    fn at_most_five_changes_are_kept() {
        let held = parse("state: working\nload: heavy — Gradle tests").unwrap();
        assert_eq!(held.load.as_deref(), Some("heavy — Gradle tests"));
        let message = format!("state: done\nchanged:\n{}\nverified: cargo test", (1..=8).map(|n| format!("- change {n}")).collect::<Vec<_>>().join("\n"));
        let report = parse(&message).unwrap();
        assert_eq!(report.changed.len(), 5);
        assert_eq!(report.changed[4], "change 5");
        assert!(report.verified());
    }

    #[test]
    fn working_and_blocked_are_states_and_none_is_no_value() {
        let report = parse("REPORT\nstate: working\nchanged: none\nfiles: none\nverified: n/a").unwrap();
        assert_eq!(report.state, State::Working);
        assert!(report.changed.is_empty());
        assert_eq!(report.files, None);
        assert!(!report.verified());
        let report = parse("state: blocked\nquestion: the GitLab token is missing — recommend: otto secret run gitlab").unwrap();
        assert_eq!(report.state, State::Blocked);
        assert_eq!(report.recommend.as_deref(), Some("otto secret run gitlab"));
    }

    #[test]
    fn verified_says_no_in_its_own_ways() {
        let with = |verified: &str| parse(&format!("state: done\nverified: {verified}")).unwrap().verified();
        assert!(with("cargo test, 142 passed"));
        assert!(with("on the emulator — ~/shots/login.png"));
        assert!(!with("not verified"));
        assert!(!with("Not yet: the build slot was busy"));
        assert!(!with("no"));
        assert!(!with("none"));
        assert!(!with(""));
    }

    #[test]
    fn otto_reads_a_few_lines() {
        let report = parse("state: question\nchanged:\n- read the MR\nquestion: post the 3 comments? — recommend: yes").unwrap();
        assert_eq!(report.render(), "question\nquestion: post the 3 comments?\nrecommends: yes\n- read the MR\nverified: not said");
    }

    /// Worker 1333de53's last message (2026-11-21 09:14:05), its prose shortened: done and verified, the link
    /// in the fifth change — the line the owner got held the first change and no link.
    const CLICKABLE_PROTOTYPE: &str = "The new design round is finished.\n\n**Link:** https://design.example.com/screens/proto.html\n\n\
        REPORT\nstate: done\nchanged:\n- One clickable prototype, `screens/proto.html`, for phone and Mac; every flow works by tapping\n\
        - The chat you're in is named in every head and marked in one shared chat list\n\
        - Phone opens on Otto (A); the Mac uses B's list-and-one-chat layout, because A's Mac showed two chats at once\n\
        - Flows board, the UX and design-system records, and a design-history snapshot; 3 commits on `feat/clickable-prototype` (not pushed)\n\
        - Deployed: https://design.example.com/screens/proto.html\n\
        files: screens/proto.html, screens/proto-mac.html, screens/proto.js\n\
        verified: scripted walk ~/.cache/otto-work/evidence/otto-clickable-prototype/walk.mjs (96 steps, 0 dead)\n\
        question: none\nartifacts: ~/.cache/otto-work/evidence/otto-clickable-prototype/";

    #[test]
    fn a_closed_task_s_line_gives_the_owner_its_links() {
        let report = parse(CLICKABLE_PROTOTYPE).unwrap();
        assert_eq!(report.state, State::Done);
        assert!(report.verified());
        assert_eq!(report.links(), ["https://design.example.com/screens/proto.html"]);
        assert_eq!(
            report.owner_line("Otto UI: clickable full-flow prototype"),
            "✓ Otto UI: clickable full-flow prototype — One clickable prototype, screens/proto.html, for phone and Mac; every \
             flow works by tapping\nhttps://design.example.com/screens/proto.html"
        );
        // A link in the summary is not said twice; a markdown link and an MR in the artifacts are links too.
        let report = parse("state: done\nchanged:\n- deployed https://a.example/x.\nverified: curl\nartifacts: [MR](https://gitlab.example/mr/7), ~/x").unwrap();
        assert_eq!(report.links(), ["https://a.example/x", "https://gitlab.example/mr/7"]);
        assert_eq!(report.owner_line("T"), "✓ T — deployed https://a.example/x.\nhttps://gitlab.example/mr/7");
    }

    #[test]
    fn the_snippet_parses_as_a_report_once_filled() {
        let filled = SNIPPET.replace("state: done | working | blocked | question | failed", "state: done");
        let report = parse(&filled).unwrap();
        assert_eq!(report.state, State::Done);
        // Copied as it is, with no state chosen: no report.
        assert_eq!(parse(SNIPPET), None);
    }
}
