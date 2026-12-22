//! Concise answers for Otto's tools: compact task rows, a screen's tail, a capped history page.

use std::collections::BTreeMap;

use serde_json::{json, Map, Value};

use crate::protocol::{Task, TaskState};

/// A history message's text in a page, shortened.
pub(super) const HISTORY_TEXT: usize = 600;
/// A history message's text when one message is asked for whole.
pub(super) const HISTORY_FULL_TEXT: usize = 4000;
/// The most bytes a history page's messages take.
pub(super) const HISTORY_CAP: usize = 10_000;

const TASKS_CAP: usize = 12_000;
const TASKS_LIMIT: usize = 20;
const SUMMARY_CHARS: usize = 160;
const SCREEN_LINES: usize = 15;
const SCREEN_CAP: usize = 6_000;

/// The tasks as short rows, newest update first, in `{"tasks", "total", "nextOffset"?}`. Finished
/// tasks are left out unless `all`; a page is `limit` rows (default 20, at most 100) from `offset`, and
/// the rows are trimmed from the end of the page to fit 12 KB, `nextOffset` naming the first row not shown.
pub(super) fn task_rows(
    tasks: &BTreeMap<String, Task>,
    all: bool,
    limit: Option<usize>,
    offset: Option<usize>,
    now: i64,
) -> Value {
    let mut matching: Vec<(&String, &Task)> = tasks
        .iter()
        .filter(|(_, t)| all || !matches!(t.state, TaskState::Done | TaskState::Failed))
        .collect();
    matching.sort_by(|a, b| b.1.updated_at.cmp(&a.1.updated_at).then_with(|| a.0.cmp(b.0)));
    let total = matching.len();
    let limit = limit.unwrap_or(TASKS_LIMIT).clamp(1, 100);
    let offset = offset.unwrap_or(0);

    let mut rows: Vec<Value> = matching
        .into_iter()
        .skip(offset)
        .take(limit)
        .map(|(id, task)| task_row(id, task, now))
        .collect();
    let page_len = rows.len();
    let mut size = 2 + rows.iter().map(|r| r.to_string().len() + 1).sum::<usize>();
    while rows.len() > 1 && size > TASKS_CAP {
        size -= rows.pop().map_or(0, |r| r.to_string().len() + 1);
    }

    let mut out = json!({ "tasks": rows, "total": total });
    let shown = out["tasks"].as_array().map_or(0, Vec::len);
    if shown < page_len || offset + page_len < total {
        out["nextOffset"] = json!(offset + shown);
    }
    out
}

fn task_row(id: &str, task: &Task, now: i64) -> Value {
    let mut row = Map::new();
    row.insert("taskId".into(), json!(id));
    row.insert("title".into(), json!(task.title));
    row.insert("state".into(), json!(task.state));
    if let Some(project) = &task.project {
        row.insert("project".into(), json!(project));
    }
    if let Some(summary) = &task.summary {
        row.insert("summary".into(), json!(shorten(summary, SUMMARY_CHARS)));
    }
    if let Some(waiting) = &task.waiting_on {
        row.insert("waitingOn".into(), json!(shorten(waiting, SUMMARY_CHARS)));
    }
    if let Some(workbench) = &task.workbench {
        row.insert("workbench".into(), json!(workbench));
    }
    if let Some(profile) = &task.profile {
        row.insert("profile".into(), json!(profile));
    }
    if !task.workers.is_empty() {
        let workers: Vec<Value> = task
            .workers
            .iter()
            .map(|(session, w)| json!({ "session": session.chars().take(8).collect::<String>(), "state": w.state }))
            .collect();
        row.insert("workers".into(), Value::Array(workers));
    }
    row.insert("updated".into(), json!(format!("{} ago", ago(now - task.updated_at))));
    Value::Object(row)
}

/// The text cut to `max` chars, ending `…` when it was longer.
fn shorten(text: &str, max: usize) -> String {
    if text.chars().count() <= max {
        return text.to_string();
    }
    let mut out: String = text.chars().take(max.saturating_sub(1)).collect();
    out.push('…');
    out
}

fn ago(millis: i64) -> String {
    let seconds = millis.max(0) / 1000;
    match seconds {
        ..60 => format!("{seconds} s"),
        60..3_600 => format!("{} min", seconds / 60),
        3_600..86_400 => format!("{} h", seconds / 3_600),
        _ => format!("{} days", seconds / 86_400),
    }
}

/// The last `lines` (default 15, 1 to 60) non-blank lines of a screen, trailing spaces trimmed, joined
/// by newlines; past 6 KB the start is cut at a line boundary and `…` leads the rest.
pub(super) fn screen_tail(screen: &str, lines: Option<usize>) -> String {
    let n = lines.unwrap_or(SCREEN_LINES).clamp(1, 60);
    let all: Vec<&str> = screen
        .lines()
        .map(str::trim_end)
        .filter(|l| !l.trim().is_empty())
        .collect();
    let tail = &all[all.len().saturating_sub(n)..];
    let joined = tail.join("\n");
    if joined.len() <= SCREEN_CAP {
        return joined;
    }
    let budget = SCREEN_CAP - "…\n".len();
    let mut kept: Vec<&str> = Vec::new();
    let mut size = 0;
    for line in tail.iter().rev() {
        let add = line.len() + usize::from(!kept.is_empty());
        if size + add > budget {
            break;
        }
        size += add;
        kept.push(line);
    }
    if kept.is_empty() {
        let last = tail[tail.len() - 1];
        let mut start = last.len() - budget;
        while !last.is_char_boundary(start) {
            start += 1;
        }
        return format!("…\n{}", &last[start..]);
    }
    kept.reverse();
    format!("…\n{}", kept.join("\n"))
}

/// A history page with each message's `text` cut to `text_cap` chars, then the oldest messages dropped
/// until the messages fit `total_cap` bytes; `before` then names the oldest message kept, to page back from.
pub(super) fn history_page(mut page: Value, text_cap: usize, total_cap: usize) -> Value {
    let Some(messages) = page.get_mut("messages").and_then(Value::as_array_mut) else {
        return page;
    };
    for message in messages.iter_mut() {
        if let Some(text) = message.get("text").and_then(Value::as_str)
            && text.chars().count() > text_cap
        {
            message["text"] = json!(shorten(text, text_cap));
        }
    }
    let mut dropped = 0;
    while messages.len() > 1 && Value::Array(messages.clone()).to_string().len() > total_cap {
        messages.remove(0);
        dropped += 1;
    }
    if dropped > 0
        && let Some(id) = messages[0].get("id").cloned()
    {
        page["before"] = id;
    }
    page
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::protocol::{LiveState, TaskWorker};

    fn task(title: &str, state: TaskState, updated_at: i64) -> Task {
        Task {
            mac_id: None,
            title: title.into(),
            project: None,
            state,
            summary: None,
            waiting_on: None,
            workers: BTreeMap::new(),
            workbench: None,
            profile: None,
            created_at: 0,
            updated_at,
        }
    }

    fn map(tasks: Vec<(&str, Task)>) -> BTreeMap<String, Task> {
        tasks.into_iter().map(|(k, t)| (k.to_string(), t)).collect()
    }

    fn ids(v: &Value) -> Vec<String> {
        v["tasks"].as_array().unwrap().iter().map(|r| r["taskId"].as_str().unwrap().to_string()).collect()
    }

    #[test]
    fn a_finished_task_is_left_out_unless_all() {
        let tasks = map(vec![
            ("a", task("A", TaskState::Running, 3)),
            ("b", task("B", TaskState::Done, 2)),
            ("c", task("C", TaskState::Failed, 1)),
        ]);
        let open = task_rows(&tasks, false, None, None, 10_000);
        assert_eq!(ids(&open), ["a"]);
        assert_eq!(open["total"], 1);
        let everything = task_rows(&tasks, true, None, None, 10_000);
        assert_eq!(ids(&everything), ["a", "b", "c"]);
        assert_eq!(everything["total"], 3);
    }

    #[test]
    fn the_newest_update_comes_first() {
        let tasks = map(vec![
            ("a", task("A", TaskState::Queued, 1)),
            ("b", task("B", TaskState::Queued, 9)),
            ("c", task("C", TaskState::Queued, 5)),
        ]);
        assert_eq!(ids(&task_rows(&tasks, false, None, None, 10)), ["b", "c", "a"]);
    }

    #[test]
    fn paging_sets_next_offset_until_the_end() {
        let tasks = map((0..5).map(|i| (["a", "b", "c", "d", "e"][i], task("T", TaskState::Queued, i as i64))).collect());
        let first = task_rows(&tasks, false, Some(2), None, 10);
        assert_eq!(ids(&first), ["e", "d"]);
        assert_eq!(first["nextOffset"], 2);
        let last = task_rows(&tasks, false, Some(2), Some(4), 10);
        assert_eq!(ids(&last), ["a"]);
        assert!(last.get("nextOffset").is_none());
        let clamped = task_rows(&tasks, false, Some(0), None, 10);
        assert_eq!(ids(&clamped).len(), 1);
    }

    #[test]
    fn the_task_page_is_trimmed_to_twelve_kilobytes_with_next_offset() {
        let tasks: BTreeMap<String, Task> = (0..100)
            .map(|i| {
                let mut t = task(&"t".repeat(300), TaskState::Running, i);
                t.workbench = Some("w".repeat(300));
                (format!("task-{i:03}"), t)
            })
            .collect();
        let out = task_rows(&tasks, false, Some(100), None, 1000);
        let shown = out["tasks"].as_array().unwrap();
        assert!(Value::Array(shown.clone()).to_string().len() <= 12_000);
        assert!(shown.len() < 100);
        assert_eq!(out["nextOffset"], shown.len());
    }

    #[test]
    fn optional_keys_are_omitted_and_present_ones_shortened() {
        let mut plain = task("Plain", TaskState::Waiting, 0);
        let tasks = map(vec![("p", plain.clone())]);
        let row = &task_rows(&tasks, false, None, None, 40_000)["tasks"][0];
        for key in ["project", "summary", "waitingOn", "workbench", "workers"] {
            assert!(row.get(key).is_none(), "{key}");
        }
        assert_eq!(row["state"], "waiting");
        assert_eq!(row["updated"], "40 s ago");

        plain.summary = Some("é".repeat(200));
        plain.waiting_on = Some("short".into());
        plain.project = Some("proj".into());
        plain.workers.insert(
            "0123456789abcdef".into(),
            TaskWorker { mac_id: "m".into(), alias: "a".into(), project: "p".into(), state: LiveState::Working, last_line: None, typing: false },
        );
        let tasks = map(vec![("p", plain)]);
        let row = &task_rows(&tasks, false, None, None, 0)["tasks"][0];
        let summary = row["summary"].as_str().unwrap();
        assert_eq!(summary.chars().count(), 160);
        assert!(summary.ends_with('…'));
        assert_eq!(row["waitingOn"], "short");
        assert_eq!(row["workers"][0]["session"], "01234567");
        assert_eq!(row["workers"][0]["state"], "working");
    }

    #[test]
    fn the_age_span_picks_its_unit() {
        assert_eq!(ago(12 * 60_000), "12 min");
        assert_eq!(ago(5 * 3_600_000), "5 h");
        assert_eq!(ago(3 * 86_400_000), "3 days");
        assert_eq!(ago(-5), "0 s");
    }

    #[test]
    fn the_screen_tail_drops_blank_lines_and_keeps_the_last() {
        let screen = "one  \n\n   \ntwo\nthree   \n\nfour\n";
        assert_eq!(screen_tail(screen, Some(3)), "two\nthree\nfour");
        assert_eq!(screen_tail(screen, None), "one\ntwo\nthree\nfour");
        assert_eq!(screen_tail(screen, Some(0)), "four");
    }

    #[test]
    fn the_screen_tail_is_capped_keeping_the_end() {
        let screen: String = (0..60).map(|i| format!("{i:02}{}\n", "x".repeat(200))).collect();
        let out = screen_tail(&screen, Some(60));
        assert!(out.len() <= 6_000);
        assert!(out.starts_with("…\n"));
        assert!(out.ends_with(&format!("59{}", "x".repeat(200))));
        let one = screen_tail(&"é".repeat(5_000), Some(1));
        assert!(one.len() <= 6_000 && one.starts_with("…\n"));
    }

    fn page(texts: &[String]) -> Value {
        let messages: Vec<Value> = texts
            .iter()
            .enumerate()
            .map(|(i, t)| json!({ "id": format!("m{i}"), "role": "user", "text": t }))
            .collect();
        json!({ "messages": messages, "before": "old" })
    }

    #[test]
    fn history_text_is_shortened_and_other_fields_kept() {
        let out = history_page(page(&["a".repeat(50), "short".into()]), 10, 10_000);
        let m = out["messages"].as_array().unwrap();
        assert_eq!(m[0]["text"], format!("{}…", "a".repeat(9)));
        assert_eq!(m[1]["text"], "short");
        assert_eq!(m[0]["role"], "user");
        assert_eq!(out["before"], "old");
    }

    #[test]
    fn history_drops_the_oldest_and_points_before_at_the_oldest_kept() {
        let texts: Vec<String> = (0..10).map(|_| "y".repeat(100)).collect();
        let out = history_page(page(&texts), 100, 450);
        let m = out["messages"].as_array().unwrap();
        assert!(Value::Array(m.clone()).to_string().len() <= 450);
        assert!(m.len() < 10);
        assert_eq!(m.last().unwrap()["id"], "m9");
        assert_eq!(out["before"], m[0]["id"]);
        assert_ne!(m[0]["id"], "m0");
    }
}
