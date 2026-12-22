package io.thernal.otto.core.designsystem.components.ot.terminal

/** How a terminal's character is drawn: what stands for it on the phone, and how many cells it takes. */
internal data class OtTerminalGlyph(
    val drawn: String,
    val cells: Int,
    /** The mono face has it, at one cell's width; another face's is fitted into its cells. */
    val isMono: Boolean,
)

/** The character [codePoint] as a terminal counts and the phone draws it; no cells for one that joins the one before. */
internal fun terminalGlyph(codePoint: Int): OtTerminalGlyph {
    val standIn = StandIns[codePoint]
    return when {
        standIn != null -> OtTerminalGlyph(drawn = standIn, cells = 1, isMono = true)

        codePoint in Joined -> OtTerminalGlyph(drawn = "", cells = 0, isMono = true)

        isMono(codePoint) -> OtTerminalGlyph(drawn = codePoint.asText(), cells = 1, isMono = true)

        isWide(codePoint) -> OtTerminalGlyph(drawn = codePoint.asText(), cells = 2, isMono = false)

        // Asked for as text: a phone would draw its emoji.
        codePoint in Symbols -> OtTerminalGlyph(drawn = codePoint.asText() + TEXT_STYLE, cells = 1, isMono = false)

        else -> OtTerminalGlyph(drawn = codePoint.asText(), cells = 1, isMono = false)
    }
}

/** The character that starts at [index], both halves of it. */
internal fun CharSequence.terminalCodePointAt(index: Int): Int {
    val first = this[index]
    val second = getOrNull(index + 1)
    return if (first.isHighSurrogate() && second != null && second.isLowSurrogate()) {
        val high = first.code - HIGH_FIRST
        val low = second.code - LOW_FIRST
        SUPPLEMENT + (high shl HALF_BITS) + low
    } else {
        first.code
    }
}

/** How many `Char`s [codePoint] is. */
internal fun terminalLength(codePoint: Int): Int = if (codePoint >= SUPPLEMENT) {
    2
} else {
    1
}

private fun Int.asText(): String = if (this >= SUPPLEMENT) {
    val rest = this - SUPPLEMENT
    charArrayOf(
        (HIGH_FIRST + (rest shr HALF_BITS)).toChar(),
        (LOW_FIRST + (rest and HALF_MASK)).toChar(),
    ).concatToString()
} else {
    toChar().toString()
}

private fun isMono(codePoint: Int): Boolean = MonoRanges.any { range -> codePoint in range }

private fun isWide(codePoint: Int): Boolean = WideRanges.any { range -> codePoint in range }

/** What the programs draw that a phone has no plain glyph for, as the nearest one the mono face has. */
private val StandIns = mapOf(
    '⏺'.code to "●",
    '⏵'.code to "▸",
    '⏷'.code to "▾",
    '⎿'.code to "└",
    '⏎'.code to "↵",
    '○'.code to "◯",
    '⏸'.code to "∥",
    // A phone draws these as emoji, some of them black on the dark theme.
    '✓'.code to "√",
    '✔'.code to "√",
    '☑'.code to "√",
    '☒'.code to "√",
    '✗'.code to "✕",
    '✘'.code to "✕",
    '✖'.code to "✕",
    '☐'.code to "□",
    '◻'.code to "□",
    '◼'.code to "■",
)

/** What JetBrains Mono, as it is cut for the app, has. */
private val MonoRanges = listOf(
    0x20..0x7E, 0xA0..0x131, 0x134..0x17F, 0x18F..0x18F, 0x218..0x21B, 0x259..0x259, 0x38E..0x3A1, 0x3A3..0x3CF,
    0x401..0x40C, 0x40E..0x44F, 0x451..0x45C, 0x1E80..0x1E85, 0x1EA0..0x1EF9, 0x2010..0x2010, 0x2013..0x2014,
    0x2018..0x201A, 0x201C..0x201E, 0x2020..0x2022, 0x2024..0x2024, 0x2026..0x2026, 0x2030..0x2030, 0x2032..0x2033,
    0x2039..0x203A, 0x2044..0x2044, 0x2190..0x2199, 0x21E7..0x21E7, 0x2211..0x2212, 0x221A..0x221A, 0x221E..0x221E,
    0x2248..0x2248, 0x2260..0x2261, 0x2264..0x2265, 0x2318..0x2318, 0x2325..0x2325, 0x2500..0x25A1, 0x25AA..0x25AB,
    0x25B2..0x25C7, 0x25CE..0x25CF, 0x25EF..0x25EF, 0x276E..0x2771,
)

/** Two cells wide: East Asian letters and what is an emoji by itself. */
private val WideRanges = listOf(
    0x1100..0x115F, 0x231A..0x231B, 0x23E9..0x23EC, 0x23F0..0x23F0, 0x23F3..0x23F3, 0x25FD..0x25FE, 0x2614..0x2615,
    0x2648..0x2653, 0x267F..0x267F, 0x2693..0x2693, 0x26A1..0x26A1, 0x26AA..0x26AB, 0x26BD..0x26BE, 0x26C4..0x26C5,
    0x26CE..0x26CE, 0x26D4..0x26D4, 0x26EA..0x26EA, 0x26F2..0x26F3, 0x26F5..0x26F5, 0x26FA..0x26FA, 0x26FD..0x26FD,
    0x2705..0x2705, 0x270A..0x270B, 0x2728..0x2728, 0x274C..0x274C, 0x274E..0x274E, 0x2753..0x2755, 0x2757..0x2757,
    0x2795..0x2797, 0x27B0..0x27B0, 0x27BF..0x27BF, 0x2B1B..0x2B1C, 0x2B50..0x2B50, 0x2B55..0x2B55, 0x2E80..0x303E,
    0x3041..0xA4CF, 0xA960..0xA97F, 0xAC00..0xD7A3, 0xF900..0xFAFF, 0xFE30..0xFE6F, 0xFF00..0xFF60, 0xFFE0..0xFFE6,
    0x1F1E6..0x1F1FF, 0x1F300..0x1F64F, 0x1F680..0x1F6FF, 0x1F7E0..0x1F7EB, 0x1F900..0x1F9FF, 0x1FA70..0x1FAFF,
    0x20000..0x3FFFD,
)

/** Marks put over the character before: accents, joiners, the choice between text and emoji. */
private val Joined = (0x300..0x36F).toSet() + (0x200B..0x200F) + (0xFE00..0xFE0F) + (0x1F3FB..0x1F3FF)

/** One cell each, and an emoji on a phone unless asked for as text. */
private val Symbols = 0x2300..0x27BF

private const val TEXT_STYLE = "\uFE0E"
private const val SUPPLEMENT = 0x10000
private const val HIGH_FIRST = 0xD800
private const val LOW_FIRST = 0xDC00
private const val HALF_BITS = 10
private const val HALF_MASK = 0x3FF
