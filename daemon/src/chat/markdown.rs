//! Otto's markdown as the terminal shows it: headings, emphasis, code, lists, quotes, tables and links — styled,
//! without the markup, wrapped to the width.

use super::text::{Line, Span, Style, bold, dim, fg, wrap, width as text_width};
use crossterm::style::{Attribute, Color};
use pulldown_cmark::{Event, HeadingLevel, Options, Parser, Tag, TagEnd};

/// The colour of code, inline and in blocks.
pub const CODE: Color = Color::Cyan;
const LINK: Color = Color::Blue;

pub fn render(markdown: &str, width: usize) -> Vec<Line> {
    let mut renderer = Renderer::new(width.max(10));
    let options = Options::ENABLE_TABLES | Options::ENABLE_STRIKETHROUGH | Options::ENABLE_TASKLISTS;
    for event in Parser::new_ext(markdown, options) {
        renderer.event(event);
    }
    renderer.finish()
}

enum Container {
    Quote,
    List { next: Option<u64>, depth: usize },
    /// A list item: its marker, shown on its first row only.
    Item { marker: String, is_used: bool },
}

#[derive(Default)]
struct Table {
    rows: Vec<Vec<Vec<Span>>>,
    row: Vec<Vec<Span>>,
    cell: Vec<Span>,
    header_rows: usize,
}

struct Renderer {
    width: usize,
    lines: Vec<Line>,
    inline: Vec<Span>,
    styles: Vec<Style>,
    containers: Vec<Container>,
    /// A blank row goes before the next block.
    gap: bool,
    code: Option<String>,
    heading: Option<HeadingLevel>,
    link: Option<(String, usize)>,
    table: Option<Table>,
}

impl Renderer {
    fn new(width: usize) -> Self {
        Self {
            width,
            lines: Vec::new(),
            inline: Vec::new(),
            styles: Vec::new(),
            containers: Vec::new(),
            gap: false,
            code: None,
            heading: None,
            link: None,
            table: None,
        }
    }

    fn style(&self) -> Style {
        let mut style = Style::default();
        for layer in &self.styles {
            if layer.foreground_color.is_some() {
                style.foreground_color = layer.foreground_color;
            }
            style.attributes.extend(layer.attributes);
        }
        style
    }

    fn push_text(&mut self, text: &str) {
        let style = self.style();
        let span = Span::new(text, style);
        match &mut self.table {
            Some(table) => table.cell.push(span),
            None => self.inline.push(span),
        }
    }

    fn event(&mut self, event: Event) {
        match event {
            Event::Start(tag) => self.start(tag),
            Event::End(tag) => self.end(tag),
            Event::Text(text) => match &mut self.code {
                Some(code) => code.push_str(&text),
                None => self.push_text(&text),
            },
            Event::Code(code) => {
                self.styles.push(fg(CODE));
                self.push_text(&code);
                self.styles.pop();
            }
            Event::InlineMath(text) | Event::DisplayMath(text) => self.push_text(&text),
            Event::Html(html) | Event::InlineHtml(html) => {
                self.styles.push(dim());
                self.push_text(html.trim_end_matches('\n'));
                self.styles.pop();
            }
            Event::SoftBreak => self.push_text(" "),
            Event::HardBreak => self.push_text("\n"),
            Event::Rule => {
                self.flush();
                self.block_start();
                let rule = "─".repeat(self.width.saturating_sub(self.prefix_width()).min(40));
                self.emit(vec![Span::new(rule, dim())]);
                self.gap = true;
            }
            Event::TaskListMarker(checked) => {
                if let Some(Container::Item { marker, .. }) = self.containers.last_mut() {
                    *marker = if checked { "☑ " } else { "☐ " }.to_owned();
                }
            }
            Event::FootnoteReference(name) => self.push_text(&format!("[{name}]")),
        }
    }

    fn start(&mut self, tag: Tag) {
        match tag {
            Tag::Paragraph => self.block_start(),
            Tag::Heading { level, .. } => {
                self.block_start();
                self.heading = Some(level);
                let mut style = bold();
                if level == HeadingLevel::H1 {
                    style.attributes.set(Attribute::Underlined);
                }
                self.styles.push(style);
            }
            Tag::BlockQuote(_) => {
                self.flush();
                self.block_start();
                self.containers.push(Container::Quote);
            }
            Tag::CodeBlock(_) => {
                self.flush();
                self.block_start();
                self.code = Some(String::new());
            }
            Tag::List(first) => {
                self.flush();
                let depth = self.containers.iter().filter(|container| matches!(container, Container::List { .. })).count();
                if depth == 0 {
                    self.block_start();
                }
                self.containers.push(Container::List { next: first, depth });
            }
            Tag::Item => {
                self.flush();
                let marker = match self.containers.last_mut() {
                    Some(Container::List { next: Some(number), .. }) => {
                        let marker = format!("{number}. ");
                        *number += 1;
                        marker
                    }
                    Some(Container::List { depth, .. }) => ["• ", "◦ ", "▪ "][*depth % 3].to_owned(),
                    _ => "• ".to_owned(),
                };
                self.containers.push(Container::Item { marker, is_used: false });
            }
            Tag::Emphasis => self.styles.push(super::text::with(Attribute::Italic)),
            Tag::Strong => self.styles.push(bold()),
            Tag::Strikethrough => self.styles.push(super::text::with(Attribute::CrossedOut)),
            Tag::Link { dest_url, .. } => {
                let mut style = fg(LINK);
                style.attributes.set(Attribute::Underlined);
                self.styles.push(style);
                self.link = Some((dest_url.to_string(), self.inline.len()));
            }
            Tag::Image { dest_url, .. } => {
                self.push_text("[image: ");
                self.link = Some((dest_url.to_string(), self.inline.len()));
            }
            Tag::Table(_) => {
                self.flush();
                self.block_start();
                self.table = Some(Table::default());
            }
            Tag::TableHead | Tag::TableRow => {}
            Tag::TableCell => {}
            _ => {}
        }
    }

    fn end(&mut self, tag: TagEnd) {
        match tag {
            TagEnd::Paragraph => {
                self.flush();
                self.gap = true;
            }
            TagEnd::Heading(_) => {
                self.flush();
                self.styles.pop();
                self.heading = None;
                self.gap = true;
            }
            TagEnd::BlockQuote(_) => {
                self.flush();
                self.containers.pop();
                self.gap = true;
            }
            TagEnd::CodeBlock => {
                let code = self.code.take().unwrap_or_default();
                for row in code.trim_end_matches('\n').split('\n') {
                    self.emit_code(row);
                }
                self.gap = true;
            }
            TagEnd::List(_) => {
                self.flush();
                let depth = match self.containers.pop() {
                    Some(Container::List { depth, .. }) => depth,
                    _ => 0,
                };
                if depth == 0 {
                    self.gap = true;
                }
            }
            TagEnd::Item => {
                self.flush();
                self.containers.pop();
            }
            TagEnd::Emphasis | TagEnd::Strong | TagEnd::Strikethrough => {
                self.styles.pop();
            }
            TagEnd::Link => {
                self.styles.pop();
                if let Some((url, from)) = self.link.take() {
                    let shown: String = self.inline[from.min(self.inline.len())..].iter().map(|span| span.text.as_str()).collect();
                    let bare = url.trim_start_matches("mailto:");
                    if !url.is_empty() && shown.trim() != bare && self.table.is_none() {
                        self.styles.push(dim());
                        self.push_text(&format!(" ({url})"));
                        self.styles.pop();
                    }
                }
            }
            TagEnd::Image => {
                self.link = None;
                self.push_text("]");
            }
            TagEnd::TableCell => {
                if let Some(table) = &mut self.table {
                    let cell = std::mem::take(&mut table.cell);
                    table.row.push(cell);
                }
            }
            TagEnd::TableHead | TagEnd::TableRow => {
                if let Some(table) = &mut self.table {
                    let row = std::mem::take(&mut table.row);
                    table.rows.push(row);
                    if tag == TagEnd::TableHead {
                        table.header_rows = table.rows.len();
                    }
                }
            }
            TagEnd::Table => {
                if let Some(table) = self.table.take() {
                    self.emit_table(table);
                }
                self.gap = true;
            }
            _ => {}
        }
    }

    /// A blank row before a block, unless it opens its list item or the message.
    fn block_start(&mut self) {
        if self.gap && !self.lines.is_empty() {
            let (_, rest) = self.prefixes();
            self.lines.push(Line::new(rest).trimmed());
        }
        self.gap = false;
    }

    /// The prefix of a block's first row and of its other rows, from the quotes and items around it.
    fn prefixes(&self) -> (Vec<Span>, Vec<Span>) {
        let (mut first, mut rest) = (Vec::new(), Vec::new());
        for container in &self.containers {
            match container {
                Container::Quote => {
                    first.push(Span::new("│ ", dim()));
                    rest.push(Span::new("│ ", dim()));
                }
                Container::List { .. } => {}
                Container::Item { marker, is_used } => {
                    let blank = " ".repeat(text_width(marker));
                    first.push(Span::new(if *is_used { blank.clone() } else { marker.clone() }, dim()));
                    rest.push(Span::plain(blank));
                }
            }
        }
        (first, rest)
    }

    fn prefix_width(&self) -> usize {
        self.prefixes().1.iter().map(|span| text_width(&span.text)).sum()
    }

    fn mark_used(&mut self) {
        for container in &mut self.containers {
            if let Container::Item { is_used, .. } = container {
                *is_used = true;
            }
        }
    }

    /// Wraps the inline text gathered so far into rows.
    fn flush(&mut self) {
        if self.inline.is_empty() {
            return;
        }
        let spans = std::mem::take(&mut self.inline);
        self.block_start();
        let (first, rest) = self.prefixes();
        self.lines.extend(wrap(&spans, self.width, &first, &rest));
        self.mark_used();
    }

    fn emit(&mut self, spans: Vec<Span>) {
        let (mut first, _) = self.prefixes();
        first.extend(spans);
        self.lines.push(Line::new(first));
        self.mark_used();
    }

    /// A row of a code block: indented, in the code colour, cut by characters to the width.
    fn emit_code(&mut self, row: &str) {
        let (first, rest) = self.prefixes();
        let indent = Span::plain("  ");
        let mut first = first;
        first.push(indent.clone());
        let mut rest = rest;
        rest.push(indent);
        let row = row.replace('\t', "    ");
        let spans = [Span::new(row.clone(), fg(CODE))];
        // Spaces inside code are kept: wrap by characters, never by words.
        let available = self.width.saturating_sub(first.iter().map(|span| text_width(&span.text)).sum::<usize>()).max(1);
        let mut chunk = String::new();
        let mut used = 0;
        let mut rows: Vec<String> = Vec::new();
        for c in spans[0].text.chars() {
            let w = super::text::char_width(c);
            if used + w > available && !chunk.is_empty() {
                rows.push(std::mem::take(&mut chunk));
                used = 0;
            }
            chunk.push(c);
            used += w;
        }
        rows.push(chunk);
        for (index, part) in rows.into_iter().enumerate() {
            let mut line = if index == 0 { first.clone() } else { rest.clone() };
            line.push(Span::new(part, fg(CODE)));
            self.lines.push(Line::new(line));
        }
        self.mark_used();
    }

    /// A table: columns padded to their widest cell when it fits, else each row as `header: value` lines.
    fn emit_table(&mut self, table: Table) {
        let columns = table.rows.iter().map(Vec::len).max().unwrap_or(0);
        if columns == 0 {
            return;
        }
        let cell_width = |cell: &Vec<Span>| cell.iter().map(|span| text_width(&span.text)).sum::<usize>();
        let mut widths = vec![0; columns];
        for row in &table.rows {
            for (index, cell) in row.iter().enumerate() {
                widths[index] = widths[index].max(cell_width(cell));
            }
        }
        let total = widths.iter().sum::<usize>() + 3 * (columns - 1) + self.prefix_width();
        let header = |index: usize| table.rows.first().and_then(|row| row.get(index)).cloned().unwrap_or_default();
        if total <= self.width {
            for (number, row) in table.rows.iter().enumerate() {
                let mut spans = Vec::new();
                for (index, width) in widths.iter().enumerate() {
                    let cell = row.get(index).cloned().unwrap_or_default();
                    let pad = width - cell_width(&cell);
                    let is_header = number < table.header_rows;
                    spans.extend(cell.into_iter().map(|span| if is_header { restyle_bold(span) } else { span }));
                    if index + 1 < columns {
                        spans.push(Span::plain(" ".repeat(pad)));
                        spans.push(Span::new(" │ ", dim()));
                    }
                }
                self.emit(spans);
                if number + 1 == table.header_rows {
                    let rule = widths.iter().map(|width| "─".repeat(*width)).collect::<Vec<_>>().join("─┼─");
                    self.emit(vec![Span::new(rule, dim())]);
                }
            }
        } else {
            for (number, row) in table.rows.iter().enumerate().skip(table.header_rows) {
                if number > table.header_rows {
                    let (_, rest) = self.prefixes();
                    self.lines.push(Line::new(rest).trimmed());
                }
                for (index, cell) in row.iter().enumerate() {
                    let mut spans: Vec<Span> = header(index).into_iter().map(restyle_bold).collect();
                    if !spans.is_empty() {
                        spans.push(Span::new(": ", bold()));
                    }
                    spans.extend(cell.iter().cloned());
                    let (first, rest) = self.prefixes();
                    self.lines.extend(wrap(&spans, self.width, &first, &rest));
                    self.mark_used();
                }
            }
        }
    }

    fn finish(mut self) -> Vec<Line> {
        self.flush();
        while self.lines.last().is_some_and(|line| line.text().trim().is_empty()) {
            self.lines.pop();
        }
        self.lines
    }
}

fn restyle_bold(mut span: Span) -> Span {
    span.style.attributes.set(Attribute::Bold);
    span
}

impl Line {
    /// The line without trailing blank spans: a blank row inside a list carries no spaces.
    fn trimmed(mut self) -> Self {
        while self.spans.last().is_some_and(|span| span.text.trim().is_empty() && span.text != "│ ") {
            self.spans.pop();
        }
        if let Some(last) = self.spans.last_mut() {
            last.text = last.text.trim_end().to_owned();
        }
        self
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn texts(markdown: &str, width: usize) -> Vec<String> {
        render(markdown, width).iter().map(Line::text).collect()
    }

    #[test]
    fn paragraphs_are_wrapped_and_apart() {
        assert_eq!(texts("one two three\n\nfour", 9), ["one two", "three", "", "four"]);
    }

    #[test]
    fn markup_goes_and_styles_stay() {
        let lines = render("a **bold** and `code`", 40);
        assert_eq!(lines[0].text(), "a bold and code");
        assert!(lines[0].spans.iter().any(|span| span.text == "bold" && span.style.attributes.has(Attribute::Bold)));
        assert!(lines[0].spans.iter().any(|span| span.text == "code" && span.style.foreground_color == Some(CODE)));
    }

    #[test]
    fn a_tight_list_has_no_blank_rows_and_hangs_its_lines() {
        assert_eq!(texts("Today:\n- first thing to do\n- second\n  - nested", 15), [
            "Today:",
            "",
            "• first thing",
            "  to do",
            "• second",
            "  ◦ nested",
        ]);
    }

    #[test]
    fn ordered_lists_count() {
        assert_eq!(texts("3. three\n4. four", 20), ["3. three", "4. four"]);
    }

    #[test]
    fn code_blocks_keep_their_spaces() {
        assert_eq!(texts("```sh\nls  -la\n```\nafter", 20), ["  ls  -la", "", "after"]);
    }

    #[test]
    fn a_link_shows_its_address_unless_it_is_the_text() {
        assert_eq!(texts("[docs](https://x.io) and <https://y.io>", 60), ["docs (https://x.io) and https://y.io"]);
    }

    #[test]
    fn a_table_is_aligned_when_it_fits() {
        assert_eq!(texts("| a | bb |\n|---|---|\n| ccc | d |", 40), ["a   │ bb", "────┼───", "ccc │ d"]);
    }

    #[test]
    fn a_table_too_wide_becomes_lines() {
        assert_eq!(texts("| name | what |\n|---|---|\n| x | a long cell |\n| y | z |", 12), [
            "name: x",
            "what: a long",
            "cell",
            "",
            "name: y",
            "what: z",
        ]);
    }

    #[test]
    fn quotes_carry_their_bar() {
        assert_eq!(texts("> quoted text here", 10), ["│ quoted", "│ text", "│ here"]);
    }

    #[test]
    fn headings_lose_their_hashes() {
        assert_eq!(texts("## Plan\nsteps", 20), ["Plan", "", "steps"]);
    }
}
