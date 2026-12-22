//! Styled text for the terminal: spans of one style, lines of spans, wrapped by display width.

use crossterm::style::{Attribute, Color, ContentStyle};
use unicode_width::UnicodeWidthChar;

pub type Style = ContentStyle;

#[derive(Debug, Clone, PartialEq)]
pub struct Span {
    pub text: String,
    pub style: Style,
}

impl Span {
    pub fn new(text: impl Into<String>, style: Style) -> Self {
        Self { text: text.into(), style }
    }

    pub fn plain(text: impl Into<String>) -> Self {
        Self::new(text, Style::default())
    }
}

/// One row on the screen.
#[derive(Debug, Clone, Default, PartialEq)]
pub struct Line {
    pub spans: Vec<Span>,
}

impl Line {
    pub fn new(spans: Vec<Span>) -> Self {
        Self { spans }
    }

    #[cfg(test)]
    pub fn plain(text: impl Into<String>) -> Self {
        Self { spans: vec![Span::plain(text)] }
    }

    pub fn styled(text: impl Into<String>, style: Style) -> Self {
        Self { spans: vec![Span::new(text, style)] }
    }

    pub fn width(&self) -> usize {
        self.spans.iter().map(|span| width(&span.text)).sum()
    }

    /// The text without its styles.
    pub fn text(&self) -> String {
        self.spans.iter().map(|span| span.text.as_str()).collect()
    }

    /// The line as the terminal draws it: each span's style, reset after it.
    pub fn render(&self) -> String {
        let mut out = String::new();
        for span in self.spans.iter().filter(|span| !span.text.is_empty()) {
            if span.style == Style::default() {
                out.push_str(&span.text);
            } else {
                out.push_str(&span.style.apply(span.text.as_str()).to_string());
            }
        }
        out
    }

    /// Every span with `change` applied to its style.
    pub fn restyled(mut self, change: impl Fn(&mut Style)) -> Self {
        for span in &mut self.spans {
            change(&mut span.style);
        }
        self
    }
}

pub fn width(text: &str) -> usize {
    text.chars().map(char_width).sum()
}

pub fn char_width(c: char) -> usize {
    if c == '\t' { 4 } else { c.width().unwrap_or(0) }
}

pub fn fg(color: Color) -> Style {
    Style { foreground_color: Some(color), ..Style::default() }
}

pub fn with(attribute: Attribute) -> Style {
    let mut style = Style::default();
    style.attributes.set(attribute);
    style
}

pub fn dim() -> Style {
    with(Attribute::Dim)
}

pub fn bold() -> Style {
    with(Attribute::Bold)
}

/// `text` cut to `max` columns, with `…` when cut.
pub fn truncate(text: &str, max: usize) -> String {
    if width(text) <= max {
        return text.to_owned();
    }
    let mut out = String::new();
    let mut used = 0;
    for c in text.chars() {
        let w = char_width(c);
        if used + w + 1 > max {
            break;
        }
        out.push(c);
        used += w;
    }
    out.push('…');
    out
}

/// A word or the space before it, in its style.
enum Piece {
    Word(Vec<Span>),
    Space(Style),
    Break,
}

/// Splits spans into words, spaces and forced breaks (`\n`); a word may cross spans of different styles.
fn pieces(spans: &[Span]) -> Vec<Piece> {
    let mut pieces = Vec::new();
    let mut word: Vec<Span> = Vec::new();
    let flush = |word: &mut Vec<Span>, pieces: &mut Vec<Piece>| {
        if !word.is_empty() {
            pieces.push(Piece::Word(std::mem::take(word)));
        }
    };
    for span in spans {
        let mut part = String::new();
        for c in span.text.chars() {
            match c {
                ' ' | '\t' | '\n' => {
                    if !part.is_empty() {
                        word.push(Span::new(std::mem::take(&mut part), span.style));
                    }
                    flush(&mut word, &mut pieces);
                    pieces.push(if c == '\n' { Piece::Break } else { Piece::Space(span.style) });
                }
                c => part.push(c),
            }
        }
        if !part.is_empty() {
            word.push(Span::new(part, span.style));
        }
    }
    flush(&mut word, &mut pieces);
    pieces
}

/// Word-wraps `spans` to `width` columns: the first row starts with `first`, the rest with `rest`. A word wider
/// than a row is cut by characters; `\n` breaks the row.
pub fn wrap(spans: &[Span], width: usize, first: &[Span], rest: &[Span]) -> Vec<Line> {
    let prefix_width = |prefix: &[Span]| prefix.iter().map(|span| self::width(&span.text)).sum::<usize>();
    let mut lines = Vec::new();
    let mut line: Vec<Span> = first.to_vec();
    let mut used = prefix_width(first);
    let mut is_empty = true;
    let mut space: Option<Style> = None;
    let new_line = |lines: &mut Vec<Line>, line: &mut Vec<Span>, used: &mut usize, is_empty: &mut bool| {
        lines.push(Line::new(std::mem::replace(line, rest.to_vec())));
        *used = prefix_width(rest);
        *is_empty = true;
    };
    for piece in pieces(spans) {
        match piece {
            Piece::Break => {
                new_line(&mut lines, &mut line, &mut used, &mut is_empty);
                space = None;
            }
            Piece::Space(style) => {
                if !is_empty {
                    space = Some(space.unwrap_or(style));
                }
            }
            Piece::Word(word) => {
                let word_width: usize = word.iter().map(|span| self::width(&span.text)).sum();
                let gap = usize::from(space.is_some());
                if !is_empty && used + gap + word_width > width {
                    new_line(&mut lines, &mut line, &mut used, &mut is_empty);
                    space = None;
                }
                if let Some(style) = space.take() {
                    line.push(Span::new(" ", style));
                    used += 1;
                }
                for span in word {
                    if used + self::width(&span.text) <= width {
                        used += self::width(&span.text);
                        line.push(span);
                        continue;
                    }
                    // Wider than the row: cut it by characters.
                    let mut part = String::new();
                    for c in span.text.chars() {
                        let w = char_width(c);
                        if used + w > width && (used > prefix_width(rest) || !part.is_empty()) {
                            line.push(Span::new(std::mem::take(&mut part), span.style));
                            new_line(&mut lines, &mut line, &mut used, &mut is_empty);
                        }
                        part.push(c);
                        used += w;
                    }
                    if !part.is_empty() {
                        line.push(Span::new(part, span.style));
                    }
                }
                is_empty = false;
            }
        }
    }
    lines.push(Line::new(line));
    lines
}

#[cfg(test)]
mod tests {
    use super::*;

    fn texts(lines: &[Line]) -> Vec<String> {
        lines.iter().map(Line::text).collect()
    }

    #[test]
    fn words_wrap_at_the_width_with_the_prefixes() {
        let lines = wrap(&[Span::plain("one two three four")], 10, &[Span::plain("● ")], &[Span::plain("  ")]);
        assert_eq!(texts(&lines), ["● one two", "  three", "  four"]);
    }

    #[test]
    fn a_word_wider_than_the_row_is_cut() {
        let lines = wrap(&[Span::plain("abcdefghij")], 4, &[], &[]);
        assert_eq!(texts(&lines), ["abcd", "efgh", "ij"]);
    }

    #[test]
    fn a_word_keeps_its_styles_across_spans() {
        let spans = [Span::plain("x "), Span::new("bold", bold()), Span::plain("ing y")];
        let lines = wrap(&spans, 8, &[], &[]);
        assert_eq!(texts(&lines), ["x", "bolding", "y"]);
        assert_eq!(lines[1].spans.len(), 2);
    }

    #[test]
    fn a_newline_breaks_the_row() {
        assert_eq!(texts(&wrap(&[Span::plain("a\nb")], 10, &[], &[])), ["a", "b"]);
    }

    #[test]
    fn azerbaijani_letters_are_one_column_each() {
        assert_eq!(width("Gözləyən işlər"), 14);
        assert_eq!(truncate("Gözləyən işlər", 8), "Gözləyə…");
    }
}
