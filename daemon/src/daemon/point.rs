//! `/live/…/point` (`docs/protocol` → The manager → The point): where an agent waits, and what can be picked there —
//! a question's options, a permission, a failed turn's two ways on, or the menu its screen shows.

use super::ask::{QUESTION_TOOL, TEXT_LENGTH, shortened, summary, tool_title};
use crate::protocol::{Choice, LiveState, Point, PointKind, Question};
use serde_json::Value;

pub(super) const YES: &str = "Yes";
pub(super) const NO: &str = "No";
pub(super) const START_AGAIN: &str = "Start again";
pub(super) const CLOSE: &str = "Close";
/// What Claude Code asks its recommended option to end with.
const RECOMMENDED: &str = "(Recommended)";
const LABEL_LENGTH: usize = 120;
/// The lines kept above a menu's options, and of a screen with no menu.
const HEADER_LINES: usize = 3;
const SCREEN_LINES: usize = 10;

/// The state a `PermissionRequest` for `tool` puts the session in.
pub(super) fn waits_as(tool: &str) -> LiveState {
    if tool == QUESTION_TOOL { LiveState::Asks } else { LiveState::Permission }
}

/// The point of a `PermissionRequest`, with the line to show for it when the tool's own is not it. Its `askId` comes
/// once the ask is open.
pub(super) fn requested(tool: &str, input: &Value) -> (Point, Option<String>) {
    if tool == QUESTION_TOOL {
        let questions: Vec<Question> = serde_json::from_value(input["questions"].clone()).unwrap_or_default();
        // Choices answer one question; with more, only the ask's form does.
        let choices = match questions.as_slice() {
            [question] => asked(question),
            _ => Vec::new(),
        };
        let said = questions.first().map(|question| question.question.clone());
        return (Point { choices, ..empty(PointKind::Ask) }, said);
    }
    let command = Some(summary(tool, input)).filter(|text| !text.trim().is_empty()).unwrap_or_else(|| tool_title(tool));
    let choices = vec![Choice { pick: true, ..choice(YES) }, choice(NO)];
    (Point { command: Some(command), choices, ..empty(PointKind::Permission) }, None)
}

/// The point of a turn that ended in an error.
pub(super) fn failure(excerpt: &str) -> Point {
    let excerpt = Some(shortened(excerpt.trim(), TEXT_LENGTH)).filter(|excerpt| !excerpt.is_empty());
    let choices = vec![Choice { pick: true, ..choice(START_AGAIN) }, choice(CLOSE)];
    Point { excerpt, choices, ..empty(PointKind::Failure) }
}

/// The point of a screen at a menu or a prompt: a numbered menu's options with the keys that take each, else the
/// screen's last lines and Esc alone.
pub(super) fn screen(screen: &str) -> Point {
    let (excerpt, choices) = match menu(screen) {
        Some(menu) => {
            let choices = menu.options.iter().enumerate().map(|(index, label)| Choice {
                keys: keys(menu.cursor, index),
                ..choice(&shortened(label, LABEL_LENGTH))
            });
            let options = menu.options.iter().enumerate().map(|(index, label)| {
                format!("{} {}. {label}", if index == menu.cursor { "❯" } else { " " }, index + 1)
            });
            let excerpt = menu.header.iter().cloned().chain(options).collect::<Vec<_>>().join("\n");
            (excerpt, choices.collect())
        }
        None => (last_lines(screen).join("\n"), Vec::new()),
    };
    Point {
        excerpt: Some(shortened(&excerpt, TEXT_LENGTH)).filter(|excerpt| !excerpt.is_empty()),
        choices,
        esc_keys: vec!["Escape".to_owned()],
        ..empty(PointKind::Screen)
    }
}

/// A numbered menu on a screen: `❯ 1.` and the options under it.
#[derive(Debug, PartialEq)]
pub(super) struct Menu {
    /// The lines right above the options: what is asked.
    pub header: Vec<String>,
    pub options: Vec<String>,
    /// The option the cursor is on, from 0.
    pub cursor: usize,
}

/// The last numbered menu on the screen: options numbered from 1, one of them under the cursor `❯`, a wrapped
/// option's further lines indented as far as its text.
pub(super) fn menu(screen: &str) -> Option<Menu> {
    let lines: Vec<&str> = screen.lines().map(unboxed).collect();
    let at = lines.iter().rposition(|line| option(line).is_some_and(|option| option.cursor))?;
    let start = (0..=at).rev().find(|&index| option(lines[index]).is_some_and(|option| option.number == 1))?;
    let mut options: Vec<String> = Vec::new();
    let mut cursor = None;
    let mut column = 0;
    for (index, line) in lines.iter().enumerate().skip(start) {
        match option(line) {
            Some(found) if found.number == options.len() + 1 => {
                if index == at {
                    cursor = Some(options.len());
                }
                column = found.column;
                options.push(found.label.to_owned());
            }
            _ => {
                let text = line.trim();
                let indent = line.chars().take_while(|char| char.is_whitespace()).count();
                match options.last_mut() {
                    Some(last) if !text.is_empty() && indent >= column => {
                        last.push(' ');
                        last.push_str(text);
                    }
                    _ => break,
                }
            }
        }
    }
    let mut header: Vec<String> = lines[..start]
        .iter()
        .rev()
        .map(|line| line.trim())
        .skip_while(|line| line.is_empty())
        .take_while(|line| !line.is_empty() && !is_rule(line))
        .take(HEADER_LINES)
        .map(str::to_owned)
        .collect();
    header.reverse();
    Some(Menu { header, options, cursor: cursor? })
}

struct Line<'a> {
    number: usize,
    cursor: bool,
    /// Where its text starts, in characters.
    column: usize,
    label: &'a str,
}

/// `❯ 2. Use this server` or `  2. Use this server`.
fn option(line: &str) -> Option<Line<'_>> {
    let text = line.trim_start();
    let (cursor, text) = match text.strip_prefix('❯') {
        Some(rest) => (true, rest.trim_start()),
        None => (false, text),
    };
    let (number, rest) = text.split_once(". ")?;
    if number.is_empty() || !number.chars().all(|char| char.is_ascii_digit()) {
        return None;
    }
    let label = rest.trim();
    let column = line.chars().count() - rest.trim_start().chars().count();
    (!label.is_empty()).then_some(Line { number: number.parse().ok()?, cursor, column, label })
}

/// A line without the sides of the box a dialog is drawn in.
fn unboxed(line: &str) -> &str {
    let line = line.trim_end();
    match line.trim_start().strip_prefix('│') {
        Some(inside) => inside.strip_suffix('│').unwrap_or(inside).trim_end(),
        None => line,
    }
}

fn is_rule(line: &str) -> bool {
    line.chars().all(|char| matches!(char, '─' | '━' | '╌' | '╭' | '╮' | '╰' | '╯' | ' '))
}

/// What takes the option `to` with the cursor on `from`: arrows, then Enter — never its digit.
fn keys(from: usize, to: usize) -> Vec<String> {
    let arrow = if to > from { "Down" } else { "Up" };
    std::iter::repeat_n(arrow, to.abs_diff(from)).chain(["Enter"]).map(str::to_owned).collect()
}

pub(super) fn last_lines(screen: &str) -> Vec<&str> {
    let lines: Vec<&str> = screen.lines().map(unboxed).filter(|line| !line.trim().is_empty() && !is_rule(line)).collect();
    lines[lines.len().saturating_sub(SCREEN_LINES)..].to_vec()
}

fn choice(label: &str) -> Choice {
    Choice { label: label.to_owned(), ..Choice::default() }
}

/// A question's options as choices; the one marked recommended is the pick.
fn asked(question: &Question) -> Vec<Choice> {
    let pick = question.options.iter().position(|option| option.label.ends_with(RECOMMENDED));
    question
        .options
        .iter()
        .enumerate()
        .map(|(index, option)| Choice { sub: option.description.clone(), pick: pick == Some(index), ..choice(&option.label) })
        .collect()
}

fn empty(kind: PointKind) -> Point {
    Point { kind, ask_id: None, command: None, excerpt: None, choices: Vec::new(), esc_keys: Vec::new() }
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::json;

    fn labels(point: &Point) -> Vec<(&str, String)> {
        point.choices.iter().map(|choice| (choice.label.as_str(), choice.keys.join(" "))).collect()
    }

    #[test]
    fn a_menu_s_options_take_arrows_from_the_cursor_and_never_digits() {
        let shown = "\
────────────────────────────────────────
 New MCP server found in .mcp.json: artoo

   1. Use this and all future MCP servers
 ❯ 2. Use this MCP server
   3. Continue without using it

 Enter to confirm · Esc to cancel";
        let point = screen(shown);
        assert_eq!(
            labels(&point),
            [
                ("Use this and all future MCP servers", "Up Enter".to_owned()),
                ("Use this MCP server", "Enter".to_owned()),
                ("Continue without using it", "Down Enter".to_owned()),
            ]
        );
        assert_eq!(point.esc_keys, ["Escape"]);
        assert_eq!(
            point.excerpt.as_deref(),
            Some("New MCP server found in .mcp.json: artoo\n  1. Use this and all future MCP servers\n❯ 2. Use this MCP server\n  3. Continue without using it")
        );
    }

    #[test]
    fn menus_of_one_to_five_options() {
        for count in 1..=5 {
            let mut shown = "Pick one\n\n❯ 1. Option 1\n".to_owned();
            for number in 2..=count {
                shown.push_str(&format!("  {number}. Option {number}\n"));
            }
            shown.push_str("\nEsc to cancel\n");
            let menu = menu(&shown).expect("a menu");
            assert_eq!((menu.options.len(), menu.cursor), (count, 0));
            assert_eq!(menu.header, ["Pick one"]);
            let last = screen(&shown).choices.pop().unwrap();
            assert_eq!(last.keys, [vec!["Down"; count - 1], vec!["Enter"]].concat());
        }
    }

    #[test]
    fn wrapped_options_in_a_box_are_joined() {
        let shown = "\
╭──────────────────────────────────────────╮
│ Do you trust the files in this folder?   │
│                                          │
│ ❯ 1. Yes, proceed and remember it for    │
│      every session in this folder        │
│   2. No, exit                            │
╰──────────────────────────────────────────╯";
        let menu = menu(shown).expect("a menu");
        assert_eq!(menu.options, ["Yes, proceed and remember it for every session in this folder", "No, exit"]);
        assert_eq!(menu.header, ["Do you trust the files in this folder?"]);
    }

    #[test]
    fn the_last_menu_counts_and_a_list_without_a_cursor_is_none() {
        let shown = "Steps:\n  1. Build\n  2. Test\n\nContinue?\n  1. Yes\n❯ 2. No\n";
        let menu = menu(shown).expect("a menu");
        assert_eq!((menu.options, menu.cursor, menu.header), (vec!["Yes".to_owned(), "No".to_owned()], 1, vec!["Continue?".to_owned()]));
        assert_eq!(super::menu("Steps:\n  1. Build\n  2. Test\n"), None);
        let prompt = screen("Overwrite the file? (y/n)\n");
        assert_eq!((prompt.excerpt.as_deref(), prompt.choices.len()), (Some("Overwrite the file? (y/n)"), 0));
    }

    #[test]
    fn a_question_s_options_are_choices_with_the_recommended_one_picked() {
        let input = json!({ "questions": [{ "question": "Where should a tap land?", "options": [
            { "label": "At the card (Recommended)", "description": "Marked" }, { "label": "At the end" },
        ] }] });
        let (point, said) = requested(QUESTION_TOOL, &input);
        assert_eq!((point.kind, said.as_deref()), (PointKind::Ask, Some("Where should a tap land?")));
        assert_eq!(point.choices[0], Choice { sub: Some("Marked".into()), pick: true, ..choice("At the card (Recommended)") });
        assert!(!point.choices[1].pick);
        let two = json!({ "questions": [input["questions"][0], input["questions"][0]] });
        assert!(requested(QUESTION_TOOL, &two).0.choices.is_empty());
    }

    #[test]
    fn a_permission_names_its_command_and_a_failure_its_two_ways_on() {
        let (point, _) = requested("Bash", &json!({ "command": "cargo test -p otto-daemon sessions" }));
        assert_eq!(point.command.as_deref(), Some("cargo test -p otto-daemon sessions"));
        assert_eq!(point.choices.iter().map(|choice| choice.label.as_str()).collect::<Vec<_>>(), [YES, NO]);
        let failed = failure("API Error: 529 overloaded_error");
        assert_eq!(failed.choices.iter().map(|choice| choice.label.as_str()).collect::<Vec<_>>(), [START_AGAIN, CLOSE]);
    }
}
