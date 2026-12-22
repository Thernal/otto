//! The text `tts` speaks: a message as it is said, not as it is written. Its markdown taken out, code blocks, links
//! and commit ids left out, a file named by its name, numbers in Azerbaijani words and the trade's English words as
//! they are said (a lexicon: these, then the owner's `~/.config/otto/lexicon.txt`), in Azerbaijani lower case.
//! The phone never sees it (`docs/protocol` → Principles).

use super::numbers;
use pulldown_cmark::{Event, Options, Parser, Tag, TagEnd};
use std::collections::HashMap;

/// About six minutes of speech: a longer message is read to the end of the sentence this reaches.
pub(super) const TEXT_LENGTH: usize = 6000;
/// MMS-TTS speaks a line at a time: a long sentence is cut on a comma or a space near this.
const LINE_LENGTH: usize = 300;
/// MMS-TTS's alphabet for Azerbaijani (`vocab.json`), with the space: anything else it drops.
const ALPHABET: &str = "abcdefghijklmnopqrstuvxyzçöüğışə ";
const SENTENCE_ENDS: &str = ".!?;:";
/// A name in a code span this long, of hex digits and with a digit, is a commit or an id: not read.
const ID_LENGTH: usize = 7;
/// An English word this short changes only when it is the whole word: `mac` is not the start of `macəra`.
const PREFIX_LENGTH: usize = 4;
/// The longest ending read after an English word: `commitlərin`.
const ENDING_LENGTH: usize = 6;
const EXTENSIONS: [&str; 20] = [
    "kt", "kts", "rs", "md", "json", "toml", "swift", "py", "sh", "yml", "yaml", "xml", "html", "js", "ts", "gradle",
    "txt", "png", "svg", "lock",
];
/// The English words a message to the owner is full of, as they are said, spelled in Azerbaijani.
const LEXICON: [(&str, &str); 93] = [
    ("agent", "eycent"), ("anthropic", "entropik"), ("api", "ey pi ay"), ("apk", "ey pi key"), ("app", "epp"),
    ("auto", "avto"), ("azure", "ejur"), ("backend", "bekend"), ("branch", "brenç"), ("bug", "baq"),
    ("build", "bild"), ("button", "batın"), ("cache", "keş"), ("cargo", "karqo"), ("chat", "çat"), ("check", "çek"),
    ("claude", "klod"), ("otto", "klodik"), ("cli", "si el ay"), ("commit", "kommit"), ("component", "kompounent"),
    ("compose", "kompouz"), ("daemon", "dimon"), ("database", "deytabeys"), ("debug", "dibaq"), ("deploy", "diploy"),
    ("design", "dizayn"), ("detekt", "ditekt"), ("device", "divays"), ("download", "daunlod"), ("emulator", "emulyator"),
    ("feature", "fiçer"), ("figma", "fiqma"), ("firebase", "fayrbeys"), ("fix", "fiks"), ("flow", "flou"),
    ("github", "githab"), ("gitlab", "gitleb"), ("google", "qugl"), ("gradle", "qreydl"), ("green", "qrin"),
    ("haiku", "hayku"), ("hook", "huk"), ("hub", "hab"), ("inbox", "inboks"), ("install", "instol"),
    ("ios", "ay o es"), ("iphone", "ayfon"), ("issue", "işyu"), ("json", "ceyson"), ("key", "ki"),
    ("layout", "leyaut"), ("logic", "locik"), ("mac", "mək"), ("macbook", "məkbuk"), ("macos", "mək o es"),
    ("main", "meyn"), ("mcp", "em si pi"), ("merge", "merc"), ("netbird", "netbörd"), ("notification", "notifikeyşn"),
    ("offline", "oflayn"), ("online", "onlayn"), ("phone", "foun"), ("pipeline", "paypleyn"), ("preview", "privyu"),
    ("pull", "pul"), ("push", "puş"), ("rebase", "ribeys"), ("release", "riliz"), ("repository", "repozitori"),
    ("review", "rivyu"), ("rust", "rast"), ("screen", "skrin"), ("scroll", "skrol"), ("session", "seşn"),
    ("skill", "skil"), ("slice", "slays"), ("snapshot", "snepşot"), ("sonnet", "sonet"), ("state", "steyt"),
    ("store", "stor"), ("swift", "svift"), ("tmux", "ti maks"), ("todo", "tudu"), ("tts", "ti ti es"),
    ("update", "apdeyt"), ("upload", "aplod"), ("vault", "volt"), ("view", "vyu"), ("whisper", "vispır"),
    ("workflow", "vorkflou"), ("xcode", "eks koud"),
];
/// The English names of the letters, for a short name in capitals: `PR` is `pi ar`.
const LETTERS: [&str; 26] = [
    "ey", "bi", "si", "di", "i", "ef", "ci", "eyç", "ay", "cey", "key", "el", "em", "en", "ou", "pi", "kyu", "ar", "es",
    "ti", "yu", "vi", "dabl yu", "eks", "vay", "zi",
];

pub(super) type Lexicon = HashMap<String, String>;

/// The built-in words and the owner's, `word = said` a line, `#` a comment; the owner's win.
pub(super) fn lexicon() -> Lexicon {
    let mut lexicon: Lexicon =
        LEXICON.iter().map(|(word, said)| ((*word).to_owned(), (*said).to_owned())).collect();
    let owner = std::fs::read_to_string(crate::paths::lexicon()).unwrap_or_default();
    for line in owner.lines().map(str::trim).filter(|line| !line.is_empty() && !line.starts_with('#')) {
        if let Some((word, said)) = line.split_once('=') {
            lexicon.insert(word.trim().to_lowercase(), lower(said.trim()));
        }
    }
    lexicon
}

/// `markdown` as it is said, at most [`TEXT_LENGTH`] characters: a sentence a line, with its punctuation.
pub(super) fn text(markdown: &str, lexicon: &Lexicon) -> String {
    let spoken = spoken(&readable(markdown), lexicon);
    let mut text = String::new();
    for line in spoken.lines() {
        if !text.is_empty() && text.chars().count() + line.chars().count() > TEXT_LENGTH {
            break;
        }
        text.push_str(line);
        text.push('\n');
    }
    text.trim_end().to_owned()
}

/// What MMS-TTS is given: `text` a sentence a line, no line much longer than [`LINE_LENGTH`], only its alphabet.
pub(super) fn lines(text: &str) -> Vec<String> {
    let mut lines = Vec::new();
    for sentence in text.split(|character| character == '\n' || SENTENCE_ENDS.contains(character)) {
        let mut line = String::new();
        for word in sentence.split(|character: char| character.is_whitespace() || character == ',') {
            let word: String = word.chars().map(|character| if character == 'w' { 'v' } else { character }).collect();
            let word: String = word.chars().filter(|character| ALPHABET.contains(*character)).collect();
            if word.is_empty() {
                continue;
            }
            if !line.is_empty() && line.chars().count() + word.chars().count() >= LINE_LENGTH {
                lines.push(std::mem::take(&mut line));
            }
            if !line.is_empty() {
                line.push(' ');
            }
            line.push_str(&word);
        }
        if !line.is_empty() {
            lines.push(line);
        }
    }
    lines
}

/// The words of `markdown` a listener needs: a block a line, ending as a sentence; code blocks, HTML, links' targets
/// and ids left out; a file in a code span by its name, without its folders or extension.
fn readable(markdown: &str) -> String {
    let mut text = String::new();
    let mut cells = 0;
    let mut in_code = false;
    let options = Options::ENABLE_TABLES | Options::ENABLE_STRIKETHROUGH | Options::ENABLE_TASKLISTS;
    for event in Parser::new_ext(markdown, options) {
        match event {
            Event::Start(Tag::CodeBlock(_)) => in_code = true,
            Event::End(TagEnd::CodeBlock) => in_code = false,
            _ if in_code => {}
            Event::Text(part) => {
                let words: Vec<&str> = part.split(' ').filter(|word| !is_link(word)).collect();
                text.push_str(&words.join(" "));
            }
            Event::Code(code) => text.push_str(&code_name(&code)),
            Event::SoftBreak => text.push(' '),
            Event::HardBreak => text.push('\n'),
            Event::Start(Tag::TableRow | Tag::TableHead) => cells = 0,
            Event::Start(Tag::TableCell) => {
                if cells > 0 {
                    text.push_str(", ");
                }
                cells += 1;
            }
            Event::End(
                TagEnd::Paragraph | TagEnd::Heading(_) | TagEnd::Item | TagEnd::TableHead | TagEnd::TableRow,
            ) => end_sentence(&mut text),
            _ => {}
        }
    }
    text
}

fn end_sentence(text: &mut String) {
    if text.trim().is_empty() || text.ends_with('\n') {
        return;
    }
    text.truncate(text.trim_end().len());
    if !text.ends_with(|character| SENTENCE_ENDS.contains(character)) {
        text.push('.');
    }
    text.push('\n');
}

fn is_link(word: &str) -> bool {
    word.contains("://") || word.starts_with("www.")
}

/// A code span as it is said: a path by its file's name, an extension and a line number dropped, an id not at all.
fn code_name(code: &str) -> String {
    let code = code.trim();
    let is_id = code.len() >= ID_LENGTH
        && code.chars().all(|character| character.is_ascii_hexdigit())
        && code.chars().any(|character| character.is_ascii_digit());
    if is_id || is_link(code) || code.contains(char::is_whitespace) && code.contains('/') {
        return String::new();
    }
    let name = code.rsplit('/').next().unwrap_or(code);
    let name = name.split(':').next().unwrap_or(name);
    match name.rsplit_once('.') {
        Some((stem, extension)) if !stem.is_empty() && EXTENSIONS.contains(&extension) => stem.to_owned(),
        _ => name.to_owned(),
    }
}

/// `text` in words: numbers said, English words as they are said, names split where their capitals are, in lower
/// case; a sentence's end kept where a space follows it, any other mark a space.
fn spoken(text: &str, lexicon: &Lexicon) -> String {
    let characters: Vec<char> = text.chars().collect();
    let mut out = String::new();
    let mut index = 0;
    let at = |index: usize| characters.get(index).copied();
    let take_while = |index: &mut usize, keep: &dyn Fn(char, Option<char>) -> bool| {
        let start = *index;
        while let Some(character) = at(*index)
            && keep(character, at(*index + 1))
        {
            *index += 1;
        }
        characters[start..*index].iter().collect::<String>()
    };
    while let Some(character) = at(index) {
        if character.is_ascii_digit() {
            let digits = take_while(&mut index, &|character, next| {
                character.is_ascii_digit() || ".,:".contains(character) && next.is_some_and(|next| next.is_ascii_digit())
            });
            let mut words = numbers::number(&digits);
            if at(index).is_some_and(is_joiner) && at(index + 1).is_some_and(char::is_alphabetic) {
                index += 1;
                let ending = take_while(&mut index, &|character, _| character.is_alphabetic());
                words = numbers::with_ending(&words, &lower(&ending));
            } else if at(index) == Some('%') {
                index += 1;
                words.push_str(" faiz");
            }
            push_word(&mut out, &words);
        } else if character.is_alphabetic() {
            let word = take_while(&mut index, &|character, _| character.is_alphabetic());
            let mut said = say(&word, lexicon);
            // `Mac-da`, `push'u`: the ending goes on the word as it is said.
            if at(index).is_some_and(is_joiner) && at(index + 1).is_some_and(char::is_alphabetic) {
                index += 1;
                said.push_str(&lower(&take_while(&mut index, &|character, _| character.is_alphabetic())));
            }
            push_word(&mut out, &said);
        } else {
            index += 1;
            let ends = SENTENCE_ENDS.contains(character) || character == ',';
            if character == '\n' {
                out.push('\n');
            } else if ends && at(index).is_none_or(char::is_whitespace) {
                out.push(character);
            } else if character == '%' {
                push_word(&mut out, "faiz");
            } else if character == '&' {
                push_word(&mut out, "və");
            } else {
                out.push(' ');
            }
        }
    }
    out.lines().map(|line| line.split_whitespace().collect::<Vec<_>>().join(" ")).filter(|line| !line.is_empty())
        .map(|line| line.replace(" .", ".").replace(" ,", ","))
        .collect::<Vec<_>>()
        .join("\n")
}

fn is_joiner(character: char) -> bool {
    matches!(character, '-' | '\'' | '’')
}

fn push_word(out: &mut String, word: &str) {
    if !out.is_empty() && !out.ends_with(['\n', ' ']) {
        out.push(' ');
    }
    out.push_str(word);
}

/// One word as it is said: the lexicon's, a short name in capitals letter by letter, a name in parts at its capitals
/// (`ChatThread`), an English word with an Azerbaijani ending (`commitlər`); else the word in lower case.
fn say(word: &str, lexicon: &Lexicon) -> String {
    let key = word.to_lowercase();
    if let Some(said) = lexicon.get(&key) {
        return said.clone();
    }
    let length = word.chars().count();
    if (2..=4).contains(&length) && word.chars().all(|character| character.is_ascii_uppercase()) {
        let letters = word.chars().map(|character| LETTERS[(character as u8 - b'A') as usize]);
        return letters.collect::<Vec<_>>().join(" ");
    }
    let parts = camel_parts(word);
    if parts.len() > 1 {
        return parts.iter().map(|part| say(part, lexicon)).collect::<Vec<_>>().join(" ");
    }
    let prefix = lexicon
        .iter()
        .filter(|(english, _)| english.chars().count() >= PREFIX_LENGTH && key.starts_with(english.as_str()))
        .filter(|(english, _)| (1..=ENDING_LENGTH).contains(&(key.chars().count() - english.chars().count())))
        .max_by_key(|(english, _)| english.len());
    match prefix {
        Some((english, said)) => {
            let ending: String = word.chars().skip(english.chars().count()).collect();
            format!("{said}{}", lower(&ending))
        }
        None => lower(word),
    }
}

/// `ChatThread` → `Chat`, `Thread`; `HTTPClient` → `HTTP`, `Client`; a word without inner capitals stays whole.
fn camel_parts(word: &str) -> Vec<String> {
    let characters: Vec<char> = word.chars().collect();
    let mut parts = Vec::new();
    let mut part = String::new();
    for (index, &character) in characters.iter().enumerate() {
        let previous = index.checked_sub(1).map(|previous| characters[previous]);
        let next = characters.get(index + 1);
        let starts = character.is_uppercase()
            && previous.is_some_and(|previous| {
                previous.is_lowercase() || previous.is_uppercase() && next.is_some_and(|next| next.is_lowercase())
            });
        if starts && !part.is_empty() {
            parts.push(std::mem::take(&mut part));
        }
        part.push(character);
    }
    parts.push(part);
    parts
}

/// Lower case as Azerbaijani writes it: `I` is `ı`, `İ` is `i`.
fn lower(text: &str) -> String {
    text.chars()
        .map(|character| match character {
            'I' => "ı".to_owned(),
            'İ' => "i".to_owned(),
            character => character.to_lowercase().collect(),
        })
        .collect()
}

#[cfg(test)]
mod tests {
    use super::*;

    fn said(markdown: &str) -> String {
        text(markdown, &LEXICON.iter().map(|(word, said)| ((*word).to_owned(), (*said).to_owned())).collect())
    }

    #[test]
    fn markdown_is_said_a_sentence_a_line() {
        let markdown = "## Hazırdır\n\nTestlər **keçdi**, bax [log](https://x.y/z).\n\n\
                        - birinci\n- ikinci\n\n| Hal | Nəticə |\n|---|---|\n| a | ok |\n\n```sh\ncargo test\n```\n\nSon.";
        assert_eq!(said(markdown), "hazırdır.\ntestlər keçdi, bax log.\nbirinci.\nikinci.\nhal, nəticə.\na, ok.\nson.");
    }

    #[test]
    fn code_spans_are_said_by_their_names() {
        assert_eq!(said("Dəyişdi: `features/sessions/impl/ChatThread.kt:42`."), "dəyişdi: çat thread.");
        assert_eq!(said("Commit `d5df4ed` push olundu."), "kommit puş olundu.");
    }

    #[test]
    fn numbers_and_english_words_are_said() {
        assert_eq!(said("13-cü build 25% sürətli."), "on üçüncü bild iyirmi beş faiz sürətli.");
        assert_eq!(said("Mac-da 3 commitlər, PR açıq."), "məkda üç kommitlər, pi ar açıq.");
        assert_eq!(said("İndi İŞIQ var."), "indi işıq var.");
        assert_eq!(said("Claude & Otto"), "klod və klodik.");
    }

    #[test]
    fn a_long_message_is_cut_at_a_sentence() {
        let markdown = "Bir cümlə burada.\n\n".repeat(1000);
        let text = said(&markdown);
        assert!(text.chars().count() <= TEXT_LENGTH, "{}", text.chars().count());
        assert!(text.ends_with("burada."));
    }

    #[test]
    fn mms_lines_hold_only_its_alphabet() {
        let said = lines("salam, dünya! yeni wifi.\nikinci sətir: hazır");
        assert_eq!(said, ["salam dünya", "yeni vifi", "ikinci sətir", "hazır"]);
        let long = lines(&"söz ".repeat(200));
        assert!(long.len() > 1 && long.iter().all(|line| line.chars().count() < LINE_LENGTH));
    }
}
