package io.thernal.otto.core.designsystem.components.ot.terminal

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.AnnotatedString
import kotlin.math.abs

/**
 * What a terminal's program wrote before, its screen at the end, as its computer gave it once: [text] with its colours,
 * at [cols] wide. [lines]: how many were asked for.
 */
@Immutable
data class OtTerminalHistory(
    val text: String,
    val cols: Int,
    val lines: Int,
)

/**
 * The lines over a terminal's screen, for a swipe to go through. A program scrolls all its lines but its prompt:
 * [moving] is how many from the top. [older] are the known ones above them, from the top down. [first] numbers the first
 * moving line: a line keeps its number while it moves. [isWhole]: none is missing between them.
 */
@Immutable
internal data class OtTerminalPast(
    val moving: Int,
    val first: Int = 0,
    val older: List<OtTerminalRow> = emptyList(),
    val isWhole: Boolean = true,
) {
    /** The line [index] lines under the first moving one, of a frame of [rows]; `null` for one never seen. */
    fun line(
        index: Int,
        rows: List<OtTerminalRow>,
    ): OtTerminalRow? {
        return when {
            index < 0 -> older.getOrNull(older.size + index)
            index < moving -> rows.getOrNull(index)
            else -> null
        }
    }

    /**
     * After the text of [before] went [by] lines down (up when negative) and [moving] of its lines move now; `null`:
     * another text came, so all of it went up, and what was between them is not known.
     */
    fun after(
        before: List<OtTerminalRow>,
        by: Int?,
        moving: Int,
    ): OtTerminalPast {
        val down = by ?: -this.moving
        val goneUp = List((-down).coerceIn(0, this.moving)) { index -> before.getOrNull(index) ?: BlankTerminalRow }
        return OtTerminalPast(
            moving = moving,
            first = first - down,
            older = (older.dropLast(down.coerceAtLeast(0)) + goneUp).takeLast(KNOWN_MOST),
            isWhole = isWhole && by != null,
        )
    }

    /** With the lines above the frame of [rows] as [history] has them. */
    fun with(
        history: List<OtTerminalRow>,
        rows: List<OtTerminalRow>,
    ): OtTerminalPast {
        val text = history.map { row -> row.plain.trimEnd() }
        val screen = rows.take(moving).map { row -> row.plain.trimEnd() }
        // Written on since: the end of it is still the nearest there is.
        val above = placeOf(lines = screen, text = text, near = text.size) ?: (text.size - moving).coerceAtLeast(0)
        return copy(older = history.take(above).dropWhile { row -> row.plain.isBlank() }, isWhole = true)
    }
}

/** How many of [rows] lines from the top a program scrolls: those over the rule its prompt's box begins with, else all. */
internal fun movingLines(
    lines: List<OtTerminalRow>,
    cursor: OtTerminalFrame.Cursor?,
    rows: Int,
): Int {
    if (cursor == null) {
        return rows
    }
    val rule = (minOf(cursor.y, lines.lastIndex) downTo 0).firstOrNull { index -> lines[index].plain.isRule() }
    return rule?.takeIf { above -> above >= MOVING_LEAST } ?: rows
}

/**
 * How many lines down the first [was] of [before] are among the first [now] of [after]; negative when they went up,
 * `null` when it is another text.
 */
internal fun linesMoved(
    before: List<OtTerminalRow>,
    was: Int,
    after: List<OtTerminalRow>,
    now: Int,
): Int? {
    val old = before.take(was).map { row -> row.plain.trimEnd() }
    val new = after.take(now).map { row -> row.plain.trimEnd() }
    return placeOf(lines = old, text = new, near = 0)
}

/**
 * Where in [text] the first of [lines] is, before its start when negative: where the most of them are the same, half of
 * those written in both at least; the nearest to [near] among equals. `null` when they are not there.
 */
internal fun placeOf(
    lines: List<String>,
    text: List<String>,
    near: Int,
): Int? {
    var best: Int? = null
    var most = 0
    for (place in 1 - lines.size until text.size) {
        val same = sameAt(place = place, lines = lines, text = text)
        val isBetter = when {
            same < SAME_LEAST -> false
            same == most -> best?.let { known -> abs(place - near) < abs(known - near) } ?: true
            else -> same > most
        }
        if (isBetter) {
            best = place
            most = same
        }
    }
    return best
}

/** How many of [lines] are the same in [text] from [place] on; none when fewer than half of those written in both are. */
private fun sameAt(
    place: Int,
    lines: List<String>,
    text: List<String>,
): Int {
    var both = 0
    var same = 0
    for (index in maxOf(0, -place) until minOf(lines.size, text.size - place)) {
        val line = lines[index]
        if (line.isNotEmpty() && text[index + place].isNotEmpty()) {
            both++
            if (line == text[index + place]) {
                same++
            }
        }
    }
    return same.takeIf { it * 2 >= both } ?: 0
}

/** A line across, as a prompt's box begins with; a corner or a word on it may be there. */
private fun String.isRule(): Boolean {
    val drawn = trim()
    return drawn.length >= RULE_LEAST && drawn.count { char -> char == '─' || char == '━' } * 2 > drawn.length
}

internal val BlankTerminalRow = OtTerminalRow(
    plain = "",
    text = AnnotatedString(""),
    fitted = emptyList(),
    grounds = emptyList(),
)

private const val KNOWN_MOST = 3000
private const val MOVING_LEAST = 3
private const val SAME_LEAST = 2
private const val RULE_LEAST = 10
