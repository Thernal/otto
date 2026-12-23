package io.thernal.otto.core.designsystem.components.ot.terminal

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.AnnotatedString

/**
 * The lines a terminal's text went past, so that a swipe back finds them before its computer draws them again.
 * A program scrolls all its lines but its prompt: [moving] is how many from the top. [older] are the known ones above
 * them, [newer] those below, each from the top down. [first] numbers the first moving line: a line keeps its number
 * while it moves.
 */
@Immutable
internal data class OtTerminalPast(
    val moving: Int,
    val first: Int = 0,
    val older: List<OtTerminalRow> = emptyList(),
    val newer: List<OtTerminalRow> = emptyList(),
) {
    /** The line [index] lines under the first moving one, of a frame of [rows]; `null` for one never seen. */
    fun line(
        index: Int,
        rows: List<OtTerminalRow>,
    ): OtTerminalRow? {
        return when {
            index < 0 -> older.getOrNull(older.size + index)
            index < moving -> rows.getOrNull(index)
            else -> newer.getOrNull(index - moving)
        }
    }

    /** After the text of [before] went [by] lines down (up when negative) and [moving] of its lines move now. */
    fun after(
        before: List<OtTerminalRow>,
        by: Int,
        moving: Int,
    ): OtTerminalPast {
        val lines = List(this.moving) { index -> before.getOrNull(index) ?: BlankTerminalRow }
        val goneUp = lines.take((-by).coerceAtLeast(0))
        val goneDown = lines.drop((moving - by).coerceAtLeast(0))
        val cameDown = by.coerceAtLeast(0)
        val cameUp = (moving - (this.moving + by)).coerceAtLeast(0)
        return OtTerminalPast(
            moving = moving,
            first = first - by,
            older = (older.dropLast(cameDown) + goneUp).takeLast(KNOWN_MOST),
            newer = (goneDown + newer.drop(cameUp)).take(KNOWN_MOST),
        )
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
    var best: Int? = null
    var most = 0
    // The nearest first, so that among equals it wins.
    for (way in 0 until maxOf(old.size, new.size)) {
        for (by in setOf(way, -way)) {
            val (both, same) = compared(old = old, new = new, by = by)
            if (same > most && same >= SAME_LEAST && same * 2 >= both) {
                best = by
                most = same
            }
        }
    }
    return best
}

/** Of the lines written in both when [new] is [by] lines further down than [old]: how many, and how many the same. */
private fun compared(
    old: List<String>,
    new: List<String>,
    by: Int,
): Pair<Int, Int> {
    var both = 0
    var same = 0
    for (index in maxOf(0, -by) until minOf(old.size, new.size - by)) {
        val line = old[index]
        if (line.isNotEmpty() && new[index + by].isNotEmpty()) {
            both++
            if (line == new[index + by]) {
                same++
            }
        }
    }
    return both to same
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

private const val KNOWN_MOST = 500
private const val MOVING_LEAST = 3
private const val SAME_LEAST = 2
private const val RULE_LEAST = 10
