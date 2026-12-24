package io.thernal.otto.core.designsystem.components.ot.terminal

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.thernal.otto.core.designsystem.components.ot.ansiText
import io.thernal.otto.core.designsystem.foundation.ot.OtColors
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A frame read into its lines, with what was [typed] over it, and the lines over them ([past]), of [history] at first. */
internal class OtTerminalDrawing(
    val frame: OtTerminalFrame,
    val colors: OtColors,
    val rows: List<OtTerminalRow>,
    val typed: OtTerminalTyped,
    val past: OtTerminalPast,
    val history: OtTerminalLines?,
)

/** An [OtTerminalHistory] read into its lines. */
internal class OtTerminalLines(
    val cols: Int,
    val colors: OtColors,
    val rows: List<OtTerminalRow>,
)

/**
 * [frame] read off the main thread: until it is, the one before stays, and with it what was typed over that one, so
 * that a letter does not go out between the two. The first is read at once. [scroll] is told of each: another one is
 * another terminal's.
 */
@Composable
internal fun rememberTerminalDrawing(
    frame: OtTerminalFrame,
    typed: OtTerminalTyped,
    colors: OtColors,
    history: OtTerminalHistory?,
    scroll: OtTerminalScroll,
    reader: CoroutineDispatcher = Dispatchers.Default,
): OtTerminalDrawing {
    var drawing by remember(scroll) {
        val first = drawingOf(frame = frame, typed = typed, colors = colors, history = null, before = null)
        scroll.drawn(next = first, before = null)
        mutableStateOf(first)
    }
    // By itself: it is long, and a frame that comes meanwhile does not begin it anew.
    var lines by remember(scroll) { mutableStateOf<OtTerminalLines?>(null) }
    LaunchedEffect(scroll, history, colors) {
        lines = history?.let { known ->
            withContext(reader) {
                val rows = terminalRows(ansiText(text = known.text, colors = colors))
                OtTerminalLines(cols = known.cols, colors = colors, rows = rows)
            }
        }
    }
    val read = lines
    LaunchedEffect(scroll, frame, typed, colors, read) {
        val last = drawing
        val over = last.typedOver(frame = frame, typed = typed, colors = colors)
        if (over != null && (read == null || last.history === read)) {
            drawing = over
            return@LaunchedEffect
        }
        val next = withContext(reader) {
            drawingOf(frame = frame, typed = typed, colors = colors, history = read, before = last)
        }
        // Together: what is looked at stays in its place as the lines around it change.
        scroll.drawn(next = next, before = last)
        drawing = next
    }
    // A letter over the frame that is drawn shows at once.
    return drawing.typedOver(frame = frame, typed = typed, colors = colors) ?: drawing
}

/** This drawing with [typed] over it; `null` when [frame] is another one. */
private fun OtTerminalDrawing.typedOver(
    frame: OtTerminalFrame,
    typed: OtTerminalTyped,
    colors: OtColors,
): OtTerminalDrawing? {
    return if (this.frame == frame && this.colors == colors) {
        OtTerminalDrawing(frame = frame, colors = colors, rows = rows, typed = typed, past = past, history = history)
    } else {
        null
    }
}

private fun drawingOf(
    frame: OtTerminalFrame,
    typed: OtTerminalTyped,
    colors: OtColors,
    history: OtTerminalLines?,
    before: OtTerminalDrawing?,
): OtTerminalDrawing {
    val rows = terminalRows(ansiText(text = frame.text, colors = colors))
    val moving = movingLines(lines = rows, cursor = frame.cursor, rows = frame.rows)
    val known = before?.takeIf { last -> last.colors == colors && last.frame.cols == frame.cols }
    val past = known?.let { last ->
        val moved = linesMoved(before = last.rows, was = last.past.moving, after = rows, now = moving)
        last.past.after(before = last.rows, by = moved, moving = moving)
    } ?: OtTerminalPast(moving = moving)
    val fresh = history?.takeIf { lines ->
        lines !== known?.history && lines.cols == frame.cols && lines.colors == colors
    }
    return OtTerminalDrawing(
        frame = frame,
        colors = colors,
        rows = rows,
        typed = typed,
        past = fresh?.let { lines -> past.with(history = lines.rows, rows = rows) } ?: past,
        history = fresh ?: known?.history,
    )
}
