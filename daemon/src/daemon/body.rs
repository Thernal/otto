//! A push's body (`docs/protocol` → Push): what the notification shows before the app runs. Claude writes markdown,
//! which the app draws; a notification draws only text, so the body is the message made plain and cut on a word.

use pulldown_cmark::{Event, Options, Parser, Tag, TagEnd};

pub(super) const BODY_LENGTH: usize = 200;
/// A cut goes back to the last space only when one is this close: a long word or a path is cut where it is.
const WORD_LENGTH: usize = 30;

/// `markdown` as plain text, at most [`BODY_LENGTH`] characters.
pub(super) fn body(markdown: &str) -> String {
    cut(&plain(markdown))
}

/// `markdown` as a notification shows it: no markup, a list item as `• `, a table row's cells joined with ` · `, a
/// block per line and no blank ones.
pub(super) fn plain(markdown: &str) -> String {
    let mut text = String::new();
    let mut cells = 0;
    let options = Options::ENABLE_TABLES | Options::ENABLE_STRIKETHROUGH | Options::ENABLE_TASKLISTS;
    for event in Parser::new_ext(markdown, options) {
        match event {
            Event::Text(part) | Event::Code(part) | Event::InlineMath(part) | Event::DisplayMath(part) => {
                text.push_str(&part)
            }
            Event::Html(part) | Event::InlineHtml(part) => text.push_str(&part),
            Event::SoftBreak => text.push(' '),
            Event::HardBreak => text.push('\n'),
            Event::TaskListMarker(done) => text.push_str(if done { "☑ " } else { "☐ " }),
            Event::Start(Tag::List(_)) if !text.is_empty() && !text.ends_with('\n') => text.push('\n'),
            Event::Start(Tag::Item) => text.push_str("• "),
            Event::Start(Tag::TableRow | Tag::TableHead) => cells = 0,
            Event::Start(Tag::TableCell) => {
                if cells > 0 {
                    text.push_str(" · ");
                }
                cells += 1;
            }
            Event::End(
                TagEnd::Paragraph
                | TagEnd::Heading(_)
                | TagEnd::Item
                | TagEnd::CodeBlock
                | TagEnd::TableHead
                | TagEnd::TableRow
                | TagEnd::HtmlBlock,
            ) => text.push('\n'),
            _ => {}
        }
    }
    text.lines().map(str::trim_end).filter(|line| !line.trim().is_empty()).collect::<Vec<_>>().join("\n")
}

/// `text`'s first [`BODY_LENGTH`] characters, back to the last space when one is near, with `…` when that cut it.
pub(super) fn cut(text: &str) -> String {
    let text = text.trim();
    if text.chars().count() <= BODY_LENGTH {
        return text.to_owned();
    }
    let cut: String = text.chars().take(BODY_LENGTH).collect();
    let word = cut
        .rfind(char::is_whitespace)
        .filter(|&space| cut[space..].chars().count() <= WORD_LENGTH)
        .map_or(cut.as_str(), |space| &cut[..space]);
    format!("{}…", word.trim_end())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn markdown_is_taken_out() {
        let markdown = "## Done\n\nThe **rules** are `deployed`; see [the log](https://x.y).\n\n\
                        - one\n  - nested\n- [x] two\n\n\
                        | Case | Result |\n|---|---|\n| a | ok |\n\n```sh\ncargo test\n```\n";
        assert_eq!(
            plain(markdown),
            "Done\nThe rules are deployed; see the log.\n• one\n• nested\n• ☑ two\n\
             Case · Result\na · ok\ncargo test"
        );
    }

    #[test]
    fn plain_text_stays() {
        assert_eq!(plain("Claude needs your permission to use Bash"), "Claude needs your permission to use Bash");
        assert_eq!(plain("my_file_name.rs and 2 * 3 * 4"), "my_file_name.rs and 2 * 3 * 4");
    }

    #[test]
    fn a_long_body_is_cut_on_a_word() {
        let text = "word ".repeat(60);
        let body = cut(&text);
        assert!(body.ends_with("word…"), "{body}");
        assert!(body.chars().count() <= BODY_LENGTH + 1);
        let path = "x".repeat(300);
        assert_eq!(cut(&path).chars().count(), BODY_LENGTH + 1);
    }
}
