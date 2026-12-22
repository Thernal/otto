//! Device names (`docs/protocol` → Names): a default made from two fixed lists, and the rules a name keeps.

/// The longest name, in characters.
pub const MAX_LEN: usize = 40;

/// The protocol's lists, verbatim: a default name is the same kind on every side.
pub const ADJECTIVES: [&str; 65] = ["Quiet", "Brave", "Calm", "Bright", "Swift", "Gentle", "Bold", "Clever", "Eager", "Fierce", "Golden", "Happy", "Jolly", "Keen", "Lively", "Mellow", "Noble", "Patient", "Proud", "Rapid", "Silent", "Steady", "Sunny", "Tidy", "Warm", "Wise", "Witty", "Young", "Amber", "Azure", "Crimson", "Dusty", "Frosty", "Hidden", "Humble", "Icy", "Lucky", "Mighty", "Misty", "Nimble", "Plain", "Polite", "Rustic", "Sandy", "Shiny", "Silver", "Smooth", "Snowy", "Stormy", "Sturdy", "Tender", "Velvet", "Vivid", "Wandering", "Wild", "Windy", "Zesty", "Ancient", "Breezy", "Cosmic", "Daring", "Faithful", "Graceful", "Hasty", "Lunar"];
pub const NOUNS: [&str; 65] = ["Heron", "Falcon", "Otter", "Badger", "Beaver", "Bison", "Cedar", "Comet", "Coral", "Cricket", "Dolphin", "Eagle", "Ember", "Fern", "Finch", "Fox", "Glacier", "Harbor", "Hawk", "Hazel", "Island", "Jaguar", "Kestrel", "Lantern", "Lark", "Lynx", "Maple", "Meadow", "Meteor", "Moose", "Newt", "Orchid", "Osprey", "Panda", "Pebble", "Pine", "Plover", "Quail", "Rabbit", "Raven", "River", "Robin", "Sparrow", "Squirrel", "Summit", "Swan", "Thistle", "Tiger", "Tulip", "Valley", "Violet", "Walrus", "Willow", "Wolf", "Wren", "Yak", "Zebra", "Acorn", "Anchor", "Birch", "Breeze", "Canyon", "Dune", "Forest", "Marmot"];

/// A name that keeps the rules — trimmed, 1–40 characters, no control characters — or why not.
pub fn valid(name: &str) -> Result<String, String> {
    let name = name.trim();
    if name.is_empty() {
        return Err("a name cannot be empty".to_owned());
    }
    if name.chars().count() > MAX_LEN {
        return Err(format!("a name is at most {MAX_LEN} characters"));
    }
    if name.chars().any(char::is_control) {
        return Err("a name has no control characters".to_owned());
    }
    Ok(name.to_owned())
}

/// A default name — "Quiet Heron" — that no name in `taken` equals, compared without case; it draws again on a clash.
pub fn default_name(taken: &[String]) -> String {
    let mut name = String::new();
    // 4,225 kinds: a clash is a rarity; the bound only stops a list with every name taken.
    for _ in 0..100_000 {
        name = format!("{} {}", ADJECTIVES[rand::random_range(0..ADJECTIVES.len())], NOUNS[rand::random_range(0..NOUNS.len())]);
        if !taken.iter().any(|other| other.eq_ignore_ascii_case(&name)) {
            break;
        }
    }
    name
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn the_lists_have_no_word_twice_and_none_in_both() {
        let mut all: Vec<&str> = ADJECTIVES.iter().chain(NOUNS.iter()).copied().collect();
        all.sort_unstable();
        let count = all.len();
        all.dedup();
        assert_eq!(all.len(), count);
    }

    #[test]
    fn a_default_name_is_two_words_and_avoids_a_taken_one() {
        let name = default_name(&[]);
        let (first, second) = name.split_once(' ').unwrap();
        assert!(ADJECTIVES.contains(&first) && NOUNS.contains(&second), "{name}");
        // Every name but one taken: the draw lands on the free one.
        let taken: Vec<String> = ADJECTIVES
            .iter()
            .flat_map(|a| NOUNS.iter().map(move |n| format!("{a} {n}").to_lowercase()))
            .filter(|name| name != "quiet heron")
            .collect();
        assert_eq!(default_name(&taken), "Quiet Heron");
    }

    #[test]
    fn a_name_is_trimmed_and_kept_to_the_rules() {
        assert_eq!(valid("  Workshop \n").unwrap(), "Workshop");
        assert!(valid("   ").is_err());
        assert!(valid(&"x".repeat(41)).is_err());
        assert_eq!(valid(&"x".repeat(40)).unwrap().len(), 40);
        assert!(valid("a\u{7}b").is_err());
        assert!(valid("a\nb").is_err());
    }
}
