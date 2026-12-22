package io.thernal.otto.core.protocol

import kotlin.random.Random

/**
 * A device's name as the protocol's Names section defines it: a string, trimmed, 1–40 characters, no control
 * characters. A default one is an adjective and a noun from the protocol's lists, carried verbatim.
 */
object DeviceNames {
    const val MAX_LENGTH: Int = 40

    private const val ATTEMPTS = 100

    internal val ADJECTIVES: List<String> = listOf(
        "Quiet", "Brave", "Calm", "Bright", "Swift", "Gentle", "Bold", "Clever", "Eager", "Fierce", "Golden",
        "Happy", "Jolly", "Keen", "Lively", "Mellow", "Noble", "Patient", "Proud", "Rapid", "Silent", "Steady",
        "Sunny", "Tidy", "Warm", "Wise", "Witty", "Young", "Amber", "Azure", "Crimson", "Dusty", "Frosty", "Hidden",
        "Humble", "Icy", "Lucky", "Mighty", "Misty", "Nimble", "Plain", "Polite", "Rustic", "Sandy", "Shiny",
        "Silver", "Smooth", "Snowy", "Stormy", "Sturdy", "Tender", "Velvet", "Vivid", "Wandering", "Wild", "Windy",
        "Zesty", "Ancient", "Breezy", "Cosmic", "Daring", "Faithful", "Graceful", "Hasty", "Lunar",
    )

    internal val NOUNS: List<String> = listOf(
        "Heron", "Falcon", "Otter", "Badger", "Beaver", "Bison", "Cedar", "Comet", "Coral", "Cricket", "Dolphin",
        "Eagle", "Ember", "Fern", "Finch", "Fox", "Glacier", "Harbor", "Hawk", "Hazel", "Island", "Jaguar",
        "Kestrel", "Lantern", "Lark", "Lynx", "Maple", "Meadow", "Meteor", "Moose", "Newt", "Orchid", "Osprey",
        "Panda", "Pebble", "Pine", "Plover", "Quail", "Rabbit", "Raven", "River", "Robin", "Sparrow", "Squirrel",
        "Summit", "Swan", "Thistle", "Tiger", "Tulip", "Valley", "Violet", "Walrus", "Willow", "Wolf", "Wren",
        "Yak", "Zebra", "Acorn", "Anchor", "Birch", "Breeze", "Canyon", "Dune", "Forest", "Marmot",
    )

    /** The name trimmed, or `null` when it breaks the rules. */
    fun valid(name: String): String? {
        val trimmed = name.trim()
        return trimmed.takeIf { text -> text.length in 1..MAX_LENGTH && text.none { char -> char.isISOControl() } }
    }

    /**
     * Two random words; drawn again while the result equals one of [taken], without case — the maker's duty in the
     * protocol. After [ATTEMPTS] clashes the last draw stands, so a full list cannot loop forever.
     */
    fun default(
        taken: Collection<String>,
        random: Random = Random.Default,
    ): String {
        val used = taken.mapTo(mutableSetOf()) { name -> name.trim().lowercase() }
        var name = draw(random)
        var attempt = 1
        while (name.lowercase() in used && attempt < ATTEMPTS) {
            name = draw(random)
            attempt++
        }
        return name
    }

    private fun draw(random: Random): String {
        return "${ADJECTIVES.random(random)} ${NOUNS.random(random)}"
    }
}
