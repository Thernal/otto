package io.thernal.otto.core.designsystem.components.ot.terminal

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Where a terminal that runs elsewhere is looked at: at its end, which it follows, or at a line further up, which stays in
 * its place whatever is written under it. A swipe moves this alone, through the lines that are known here; its computer
 * is told nothing. Only a program that gives none of its lines ([isTold]) scrolls there, and shows it in its frames.
 */
@Stable
class OtTerminalScroll {
    /** The number of the line at the top, a part of it included; `null` at the end. */
    private var top by mutableStateOf<Float?>(null)
    private var past by mutableStateOf(OtTerminalPast(moving = 0))
    internal var lineHeight: Float = 1f

    /** How many of the moving lines are over the part in sight: those the keyboard pushed out. */
    internal var hidden: Int = 0
    internal var isTold: Boolean = false
    internal var onTold: (lines: Int) -> Unit = {}

    /** Less than a line, so not told yet. */
    private var rest = 0f

    /** Where it was before [reveal] moved it, and where that left it. */
    private var revealed: Pair<Float?, Float?>? = null

    val isAtEnd: Boolean get() = top == null

    internal val state = ScrollableState { delta -> turn(lines = delta / lineHeight) * lineHeight }

    /** How many known lines are over the part in sight. */
    internal val left: Float get() = past.older.size + hidden - shift(past)

    fun toEnd() {
        top = null
    }

    /** [lines] toward older ones, or back when negative; how far it went. */
    internal fun turn(lines: Float): Float {
        if (isTold) {
            rest += lines
            val whole = rest.toInt()
            if (whole != 0) {
                rest -= whole
                onTold(-whole)
            }
            return lines
        }
        val from = shift(past)
        val to = (from + lines).coerceIn(0f, (past.older.size + hidden).toFloat())
        top = if (to == 0f) {
            null
        } else {
            past.first - to
        }
        return to - from
    }

    /** Goes up as far as the line numbered [line] needs to be in sight; [conceal] goes back. */
    internal fun reveal(line: Int) {
        val from = past.first - shift(past)
        val to = (line - hidden - REVEALED_UNDER).toFloat()
        if (isTold || to >= from) {
            return
        }
        val before = revealed.let { last ->
            if (last == null) {
                top
            } else {
                last.first
            }
        }
        turn(lines = from - to)
        revealed = before to top
    }

    /** Back from where [reveal] went, unless it was scrolled since. */
    internal fun conceal() {
        revealed?.let { (before, after) ->
            if (top == after) {
                top = before
            }
        }
        revealed = null
    }

    /** The number of the line [y] pixels under the top of the first moving one, as scrolled; `null` for one that does not move. */
    internal fun lineAt(y: Float): Int? {
        if (y < 0f || y >= past.moving * lineHeight) {
            return null
        }
        return past.first + floor(y / lineHeight - shift(past)).toInt()
    }

    /** The lines in sight and some around them, as many as there are. */
    internal fun sight(drawing: OtTerminalDrawing): OtTerminalSight {
        val lines = lines(drawing.past)
        val first = maxOf(lines.first - AROUND, -drawing.past.older.size)
        val last = minOf(lines.last + AROUND, drawing.past.moving - 1)
        return OtTerminalSight(
            first = drawing.past.first + first,
            rows = (first..last).map { index ->
                drawing.past.line(index = index, rows = drawing.rows)?.plain?.trimEnd().orEmpty()
            },
        )
    }

    /** [next] is drawn from now on. What came anew over the end may have more or fewer lines: the one looked at stays. */
    internal fun drawn(
        next: OtTerminalDrawing,
        before: OtTerminalDrawing?,
    ) {
        val at = top
        if (at != null && before != null && next.history !== before.history) {
            val line = floor(at).toInt() + hidden
            val seen = before.textFrom(line = line, lines = SEEN)
            val last = next.past.first + next.past.moving
            val from = next.past.first - next.past.older.size
            val text = next.textFrom(line = from, lines = last - from)
            placeOf(lines = seen, text = text, near = line - from)?.let { place -> top = at + (from + place - line) }
        }
        past = next.past
        if (shift(past) == 0f) {
            top = null
        }
    }

    /** How far down the text is drawn, in lines. */
    internal fun shift(past: OtTerminalPast): Float {
        val at = top ?: return 0f
        return (past.first - at).coerceIn(0f, (past.older.size + hidden).toFloat())
    }

    /** The lines in sight, by their place under the first moving one. */
    internal fun lines(past: OtTerminalPast): IntRange {
        val shift = shift(past)
        if (shift == 0f) {
            return 0 until past.moving
        }
        val whole = floor(shift).toInt()
        return maxOf(-whole - 1, -past.older.size) until past.moving - whole
    }

    /** Where the first of [lines] is drawn, in pixels: whole ones, so that a line looks the same wherever it is. */
    internal fun offset(
        past: OtTerminalPast,
        lines: IntRange,
    ): Int = ((lines.first + shift(past)) * lineHeight).roundToInt()

    private fun OtTerminalDrawing.textFrom(
        line: Int,
        lines: Int,
    ): List<String> = List(lines.coerceAtLeast(0)) { index ->
        past.line(index = line + index - past.first, rows = rows)?.plain?.trimEnd().orEmpty()
    }
}

/** So many of the lines in sight are looked for when the ones above the screen come anew. */
private const val SEEN = 20

/** A line that is broken over the edge of what is in sight is known by its other rows. */
private const val AROUND = 30

/** So many lines are over a revealed one. */
private const val REVEALED_UNDER = 3
