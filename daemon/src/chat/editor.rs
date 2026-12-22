//! The input box: a multi-line text with a cursor, laid out in rows of the box's width, and the lines sent before.

use super::text::char_width;

/// The rows the text takes in a box `width` columns wide, and where the cursor is on them.
pub struct Layout {
    /// Each row's characters, as `[start, end)` indexes into the text.
    pub rows: Vec<(usize, usize)>,
    pub cursor: (usize, usize),
}

#[derive(Default)]
pub struct Editor {
    text: Vec<char>,
    cursor: usize,
    /// The column the cursor keeps while it goes up and down.
    column: Option<usize>,
    history: Vec<String>,
    /// Where in the history Up has gone, and what was typed before it did.
    browsing: Option<(usize, String)>,
}

impl Editor {
    pub fn with_history(history: Vec<String>) -> Self {
        Self { history, ..Self::default() }
    }

    pub fn text(&self) -> String {
        self.text.iter().collect()
    }

    pub fn is_empty(&self) -> bool {
        self.text.is_empty()
    }

    pub fn set(&mut self, text: &str) {
        self.text = text.chars().collect();
        self.cursor = self.text.len();
        self.column = None;
    }

    /// The text, emptied, and kept in the history.
    pub fn take(&mut self) -> String {
        let text = self.text();
        self.set("");
        self.browsing = None;
        if !text.trim().is_empty() && self.history.last() != Some(&text) {
            self.history.push(text.clone());
        }
        text
    }

    pub fn clear(&mut self) {
        self.set("");
        self.browsing = None;
    }

    pub fn insert(&mut self, text: &str) {
        self.browsing = None;
        for c in text.chars().filter(|c| *c == '\n' || !c.is_control()) {
            self.text.insert(self.cursor, c);
            self.cursor += 1;
        }
        self.column = None;
    }

    pub fn backspace(&mut self) {
        if self.cursor > 0 {
            self.cursor -= 1;
            self.text.remove(self.cursor);
        }
        self.column = None;
    }

    pub fn delete(&mut self) {
        if self.cursor < self.text.len() {
            self.text.remove(self.cursor);
        }
        self.column = None;
    }

    pub fn left(&mut self) {
        self.cursor = self.cursor.saturating_sub(1);
        self.column = None;
    }

    pub fn right(&mut self) {
        self.cursor = (self.cursor + 1).min(self.text.len());
        self.column = None;
    }

    fn word_start(&self) -> usize {
        let mut at = self.cursor;
        while at > 0 && !self.text[at - 1].is_alphanumeric() {
            at -= 1;
        }
        while at > 0 && self.text[at - 1].is_alphanumeric() {
            at -= 1;
        }
        at
    }

    pub fn word_left(&mut self) {
        self.cursor = self.word_start();
        self.column = None;
    }

    pub fn word_right(&mut self) {
        let mut at = self.cursor;
        while at < self.text.len() && !self.text[at].is_alphanumeric() {
            at += 1;
        }
        while at < self.text.len() && self.text[at].is_alphanumeric() {
            at += 1;
        }
        self.cursor = at;
        self.column = None;
    }

    fn line_start(&self) -> usize {
        self.text[..self.cursor].iter().rposition(|c| *c == '\n').map_or(0, |at| at + 1)
    }

    fn line_end(&self) -> usize {
        self.text[self.cursor..].iter().position(|c| *c == '\n').map_or(self.text.len(), |at| self.cursor + at)
    }

    pub fn home(&mut self) {
        self.cursor = self.line_start();
        self.column = None;
    }

    pub fn end(&mut self) {
        self.cursor = self.line_end();
        self.column = None;
    }

    /// Ctrl-U: the line before the cursor goes; at a line's start, the newline before it.
    pub fn kill_before(&mut self) {
        let start = self.line_start();
        let start = if start == self.cursor { start.saturating_sub(1) } else { start };
        self.text.drain(start..self.cursor);
        self.cursor = start;
        self.column = None;
    }

    /// Ctrl-K: the line after the cursor goes; at a line's end, the newline after it.
    pub fn kill_after(&mut self) {
        let end = self.line_end();
        let end = if end == self.cursor { (end + 1).min(self.text.len()) } else { end };
        self.text.drain(self.cursor..end);
        self.column = None;
    }

    /// Ctrl-W, Alt-Backspace: the word before the cursor goes.
    pub fn kill_word(&mut self) {
        let start = self.word_start();
        self.text.drain(start..self.cursor);
        self.cursor = start;
        self.column = None;
    }

    /// The cursor one row up in a box `width` wide; `false` on the first row.
    pub fn up(&mut self, width: usize) -> bool {
        self.vertical(width, -1)
    }

    /// The cursor one row down; `false` on the last row.
    pub fn down(&mut self, width: usize) -> bool {
        self.vertical(width, 1)
    }

    fn vertical(&mut self, width: usize, step: isize) -> bool {
        let layout = self.layout(width);
        let (row, column) = layout.cursor;
        let Some(target) = row.checked_add_signed(step).filter(|row| *row < layout.rows.len()) else { return false };
        let column = *self.column.get_or_insert(column);
        let (start, end) = layout.rows[target];
        let mut at = start;
        let mut used = 0;
        while at < end && self.text[at] != '\n' && used + char_width(self.text[at]) <= column {
            used += char_width(self.text[at]);
            at += 1;
        }
        // The end of a row that wraps is the next row's start: stay on this one.
        if at == end && at > start && self.text[at - 1] != '\n' && target + 1 < layout.rows.len() {
            at -= 1;
        }
        self.cursor = at;
        true
    }

    /// Up on the first row: the line sent before.
    pub fn history_back(&mut self) -> bool {
        let index = match &self.browsing {
            Some((index, _)) if *index == 0 => return false,
            Some((index, _)) => index - 1,
            None if self.history.is_empty() => return false,
            None => self.history.len() - 1,
        };
        let draft = self.browsing.take().map_or_else(|| self.text(), |(_, draft)| draft);
        self.browsing = Some((index, draft));
        let text = self.history[index].clone();
        self.set(&text);
        true
    }

    /// Down on the last row: the next line in the history, then what was typed.
    pub fn history_forward(&mut self) -> bool {
        let Some((index, draft)) = self.browsing.take() else { return false };
        if index + 1 < self.history.len() {
            self.browsing = Some((index + 1, draft));
            let text = self.history[index + 1].clone();
            self.set(&text);
        } else {
            self.set(&draft);
        }
        true
    }

    /// Whether Up has gone into the history and the text is a line sent before.
    pub fn is_browsing(&self) -> bool {
        self.browsing.is_some()
    }

    pub fn history(&self) -> &[String] {
        &self.history
    }

    /// The text in rows of `width` columns, broken at newlines and where a row is full.
    pub fn layout(&self, width: usize) -> Layout {
        let width = width.max(2);
        let mut rows = Vec::new();
        let mut start = 0;
        let mut used = 0;
        let mut cursor = None;
        for (at, c) in self.text.iter().enumerate() {
            if at == self.cursor {
                cursor = Some((rows.len(), used));
            }
            if *c == '\n' {
                rows.push((start, at + 1));
                start = at + 1;
                used = 0;
                continue;
            }
            let w = char_width(*c);
            if used + w > width {
                rows.push((start, at));
                start = at;
                used = 0;
                if at == self.cursor {
                    cursor = Some((rows.len(), 0));
                }
            }
            used += w;
        }
        // The cursor at the end of a full row goes to the start of the next one.
        let cursor = cursor.unwrap_or_else(|| if used >= width { (rows.len() + 1, 0) } else { (rows.len(), used) });
        rows.push((start, self.text.len()));
        if cursor.0 >= rows.len() {
            rows.push((self.text.len(), self.text.len()));
        }
        Layout { rows, cursor }
    }

    /// A row's characters, without its newline.
    pub fn row_text(&self, (start, end): (usize, usize)) -> String {
        self.text[start..end].iter().filter(|c| **c != '\n').collect()
    }

    /// Whether the cursor sits right after a `\` — Enter then makes a new line instead of sending.
    pub fn ends_with_backslash(&self) -> bool {
        self.cursor > 0 && self.text[self.cursor - 1] == '\\'
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn rows(editor: &Editor, width: usize) -> Vec<String> {
        let layout = editor.layout(width);
        layout.rows.iter().map(|row| editor.row_text(*row)).collect()
    }

    #[test]
    fn text_breaks_at_newlines_and_full_rows() {
        let mut editor = Editor::default();
        editor.insert("abcdef\ngh");
        assert_eq!(rows(&editor, 4), ["abcd", "ef", "gh"]);
        assert_eq!(editor.layout(4).cursor, (2, 2));
    }

    #[test]
    fn the_cursor_after_a_full_row_starts_the_next() {
        let mut editor = Editor::default();
        editor.insert("abcd");
        let layout = editor.layout(4);
        assert_eq!(layout.cursor, (1, 0));
        assert_eq!(layout.rows.len(), 2);
    }

    #[test]
    fn up_and_down_keep_the_column() {
        let mut editor = Editor::default();
        editor.insert("hello\nhi\nworld");
        assert!(editor.up(20));
        assert_eq!(editor.layout(20).cursor, (1, 2));
        assert!(editor.up(20));
        assert_eq!(editor.layout(20).cursor, (0, 5));
        assert!(!editor.up(20));
    }

    #[test]
    fn words_and_lines_are_killed() {
        let mut editor = Editor::default();
        editor.insert("git push origin");
        editor.kill_word();
        assert_eq!(editor.text(), "git push ");
        editor.home();
        editor.kill_after();
        assert_eq!(editor.text(), "");
    }

    #[test]
    fn history_goes_back_and_returns_to_the_draft() {
        let mut editor = Editor::with_history(vec!["first".into(), "second".into()]);
        editor.insert("draft");
        assert!(editor.history_back());
        assert_eq!(editor.text(), "second");
        assert!(editor.history_back());
        assert_eq!(editor.text(), "first");
        assert!(!editor.history_back());
        assert!(editor.history_forward());
        assert!(editor.history_forward());
        assert_eq!(editor.text(), "draft");
    }

    #[test]
    fn azerbaijani_words_move_as_words() {
        let mut editor = Editor::default();
        editor.insert("günü planla");
        editor.word_left();
        editor.word_left();
        assert_eq!(editor.layout(40).cursor, (0, 0));
        editor.word_right();
        assert_eq!(editor.layout(40).cursor, (0, 4));
    }
}
