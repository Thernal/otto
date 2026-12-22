//! Numbers as they are said in Azerbaijani, for `tts`: MMS-TTS's alphabet has no digits, and a number read a digit at a
//! time is not how anyone says it.

const ONES: [&str; 10] = ["sıfır", "bir", "iki", "üç", "dörd", "beş", "altı", "yeddi", "səkkiz", "doqquz"];
const TENS: [&str; 10] = ["", "on", "iyirmi", "otuz", "qırx", "əlli", "altmış", "yetmiş", "səksən", "doxsan"];
const SCALES: [(u64, &str); 3] = [(1_000_000_000, "milyard"), (1_000_000, "milyon"), (1_000, "min")];
/// Past this a number is an id or a hash, read a digit at a time.
const LARGEST: u64 = 999_999_999_999;
/// What follows a number as `13-cü`: the ordinal's ending in each vowel harmony, short and long.
const ORDINAL_ENDINGS: [&str; 12] =
    ["cı", "ci", "cu", "cü", "ncı", "nci", "ncu", "ncü", "ıncı", "inci", "uncu", "üncü"];

/// `digits` — a run of digits with `.`, `,` or `:` between them — in words: `3.5` is `üç nöqtə beş`, `17:02` is
/// `on yeddi sıfır iki`. A part with a leading zero, or too long to be a quantity, goes a digit at a time.
pub(super) fn number(digits: &str) -> String {
    let mut words: Vec<String> = Vec::new();
    let mut part = String::new();
    for character in digits.chars().chain(std::iter::once(' ')) {
        if character.is_ascii_digit() {
            part.push(character);
            continue;
        }
        if !part.is_empty() {
            words.push(quantity(&part));
            part.clear();
        }
        match character {
            '.' => words.push("nöqtə".to_owned()),
            ',' => words.push("vergül".to_owned()),
            _ => {}
        }
    }
    words.join(" ")
}

/// `words` — a number said — with what was written after it: `13` and `cü` are `on üçüncü`, `5` and `də` `beşdə`.
pub(super) fn with_ending(words: &str, ending: &str) -> String {
    if ORDINAL_ENDINGS.contains(&ending) {
        return match words.rsplit_once(' ') {
            Some((first, last)) => format!("{first} {}", ordinal(last)),
            None => ordinal(words),
        };
    }
    format!("{words}{ending}")
}

fn quantity(digits: &str) -> String {
    match digits.parse::<u64>() {
        Ok(value) if value <= LARGEST && !(digits.len() > 1 && digits.starts_with('0')) => cardinal(value),
        _ => digits.chars().filter_map(|digit| digit.to_digit(10)).map(|digit| ONES[digit as usize]).collect::<Vec<_>>().join(" "),
    }
}

/// `1253` is `min iki yüz əlli üç`: no `bir` before `yüz` or `min`, as it is said.
fn cardinal(value: u64) -> String {
    if value == 0 {
        return ONES[0].to_owned();
    }
    let mut words = Vec::new();
    let mut rest = value;
    for (scale, name) in SCALES {
        let count = rest / scale;
        if count > 0 {
            if !(count == 1 && scale == 1_000) {
                words.push(below_thousand(count));
            }
            words.push(name.to_owned());
        }
        rest %= scale;
    }
    if rest > 0 {
        words.push(below_thousand(rest));
    }
    words.join(" ")
}

fn below_thousand(value: u64) -> String {
    let (hundreds, tens, ones) = ((value / 100) as usize, (value / 10 % 10) as usize, (value % 10) as usize);
    let mut words = Vec::new();
    if hundreds > 1 {
        words.push(ONES[hundreds]);
    }
    if hundreds > 0 {
        words.push("yüz");
    }
    if tens > 0 {
        words.push(TENS[tens]);
    }
    if ones > 0 {
        words.push(ONES[ones]);
    }
    words.join(" ")
}

/// The ordinal of a number's word, its ending in the word's vowel harmony: `üçüncü`, `ikinci`, `altıncı`.
fn ordinal(word: &str) -> String {
    let vowel = word.chars().rev().find(|character| "aıoueəiöü".contains(*character));
    let ending = match vowel {
        Some('a' | 'ı') => "ıncı",
        Some('o' | 'u') => "uncu",
        Some('ö' | 'ü') => "üncü",
        _ => "inci",
    };
    if word.ends_with(|character: char| "aıoueəiöü".contains(character)) {
        format!("{word}{}", ending.chars().skip(1).collect::<String>())
    } else {
        format!("{word}{ending}")
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn quantities_are_said_as_they_are_spoken() {
        assert_eq!(number("0"), "sıfır");
        assert_eq!(number("25"), "iyirmi beş");
        assert_eq!(number("100"), "yüz");
        assert_eq!(number("1253"), "min iki yüz əlli üç");
        assert_eq!(number("2026"), "iki min iyirmi altı");
        assert_eq!(number("1000000"), "bir milyon");
        assert_eq!(number("3400000017"), "üç milyard dörd yüz milyon on yeddi");
    }

    #[test]
    fn separators_and_leading_zeros() {
        assert_eq!(number("3.5"), "üç nöqtə beş");
        assert_eq!(number("0.1.0"), "sıfır nöqtə bir nöqtə sıfır");
        assert_eq!(number("2,5"), "iki vergül beş");
        assert_eq!(number("17:02"), "on yeddi sıfır iki");
        assert_eq!(number("007"), "sıfır sıfır yeddi");
        assert_eq!(number("12345678901234"), "bir iki üç dörd beş altı yeddi səkkiz doqquz sıfır bir iki üç dörd");
    }

    #[test]
    fn an_ending_joins_the_last_word_and_an_ordinal_takes_its_own() {
        assert_eq!(with_ending(&number("13"), "cü"), "on üçüncü");
        assert_eq!(with_ending(&number("2"), "nci"), "ikinci");
        assert_eq!(with_ending(&number("6"), "cı"), "altıncı");
        assert_eq!(with_ending(&number("9"), "cu"), "doqquzuncu");
        assert_eq!(with_ending(&number("40"), "cı"), "qırxıncı");
        assert_eq!(with_ending(&number("2026"), "cı"), "iki min iyirmi altıncı");
        assert_eq!(with_ending(&number("5"), "də"), "beşdə");
        assert_eq!(with_ending(&number("10"), "dan"), "ondan");
    }
}
