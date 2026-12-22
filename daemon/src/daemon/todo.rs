//! `addTodo` (`docs/protocol` → `/commands`): a todo from the phone in the owner's vault, its inbox note, synced
//! the way the vault is — pulled before, committed and pushed after.

use super::system::run;
use anyhow::{Context, Result, bail};
use std::time::Duration;

const INBOX: &str = "00 Inbox/Inbox.md";
const SECTION: &str = "## Todo";
const GIT_TIMEOUT: Duration = Duration::from_secs(60);
const SUBJECT_LENGTH: usize = 50;

pub async fn add(text: &str) -> Result<()> {
    let text = text.split_whitespace().collect::<Vec<_>>().join(" ");
    if text.is_empty() {
        bail!("the todo is empty");
    }
    let vault = crate::paths::vault();
    let note = vault.join(INBOX);
    if !note.is_file() {
        bail!("no {INBOX} in the vault");
    }
    let root = vault.to_string_lossy().into_owned();
    let has_upstream = git(&root, &["rev-parse", "--abbrev-ref", "@{u}"]).await.is_ok();
    if has_upstream {
        git(&root, &["pull", "--rebase", "--autostash", "-q"]).await.context("pulling the vault")?;
    }
    let today = chrono::Local::now().format("%Y-%m-%d");
    let written = with_todo(&std::fs::read_to_string(&note)?, &format!("- [ ] {text} ➕ {today}"));
    std::fs::write(&note, written)?;
    let subject = format!("inbox: {}", text.chars().take(SUBJECT_LENGTH).collect::<String>());
    git(&root, &["add", INBOX]).await?;
    git(&root, &["commit", "-qm", &subject]).await?;
    if has_upstream {
        git(&root, &["push", "-q"]).await.context("pushing the vault")?;
    }
    Ok(())
}

async fn git(root: &str, arguments: &[&str]) -> Result<String> {
    let all: Vec<&str> = ["-C", root].into_iter().chain(arguments.iter().copied()).collect();
    run("git", &all, GIT_TIMEOUT).await
}

/// `note` with `todo` as the last line of its `## Todo` section — the section added at the end when missing.
fn with_todo(note: &str, todo: &str) -> String {
    let mut lines: Vec<&str> = note.lines().collect();
    let Some(start) = lines.iter().position(|line| line.trim() == SECTION) else {
        return format!("{}\n\n{SECTION}\n\n{todo}\n", note.trim_end());
    };
    let end =
        lines[start + 1..].iter().position(|line| line.starts_with("## ")).map_or(lines.len(), |at| start + 1 + at);
    let last =
        lines[start + 1..end].iter().rposition(|line| !line.trim().is_empty()).map_or(start, |at| start + 1 + at);
    let at = if last == start { start + 1 } else { last + 1 };
    if last == start {
        lines.insert(at, "");
        lines.insert(at + 1, todo);
    } else {
        lines.insert(at, todo);
    }
    lines.join("\n") + "\n"
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_todo_goes_last_in_its_section() {
        let note = "# Inbox\n\n## Todo\n\n- [ ] one ➕ 2026-10-14\n\n## Notes\n\nx\n";
        assert_eq!(
            with_todo(note, "- [ ] two"),
            "# Inbox\n\n## Todo\n\n- [ ] one ➕ 2026-10-14\n- [ ] two\n\n## Notes\n\nx\n"
        );
        assert_eq!(with_todo("# Inbox\n\n## Todo\n", "- [ ] two"), "# Inbox\n\n## Todo\n\n- [ ] two\n");
        assert_eq!(with_todo("# Inbox\n", "- [ ] two"), "# Inbox\n\n## Todo\n\n- [ ] two\n");
    }
}
