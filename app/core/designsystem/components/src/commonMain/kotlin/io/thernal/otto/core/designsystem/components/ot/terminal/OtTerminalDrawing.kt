package io.thernal.otto.core.designsystem.components.ot.terminal

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import io.thernal.otto.core.designsystem.components.ot.ansiText
import io.thernal.otto.core.designsystem.foundation.ot.OtColors
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A frame read into its lines, with what was [typed] over it, and the lines its text went [past]. [moved]: how many
 * lines down the text of the one before is in it, `null` when it was another text.
 */
internal class OtTerminalDrawing(
    val frame: OtTerminalFrame,
    val colors: OtColors,
    val rows: List<OtTerminalRow>,
    val typed: OtTerminalTyped,
    val past: OtTerminalPast,
    val moved: Int?,
)

/**
 * [frame] read off the main thread: until it is, the one before stays, and with it what was typed over that one, so
 * that a letter does not go out between the two. The first is read at once. [onMoved]: the text went that far, with the
 * drawing that shows it.
 */
@Composable
internal fun rememberTerminalDrawing(
    frame: OtTerminalFrame,
    typed: OtTerminalTyped,
    colors: OtColors,
    onMoved: (lines: Int?) -> Unit,
    reader: CoroutineDispatcher = Dispatchers.Default,
): OtTerminalDrawing {
    var drawing by remember { mutableStateOf(drawingOf(frame = frame, typed = typed, colors = colors, before = null)) }
    val currentOnMoved by rememberUpdatedState(onMoved)
    LaunchedEffect(frame, typed, colors) {
        val last = drawing
        val over = last.typedOver(frame = frame, typed = typed, colors = colors)
        if (over != null) {
            drawing = over
            return@LaunchedEffect
        }
        val next = withContext(reader) { drawingOf(frame = frame, typed = typed, colors = colors, before = last) }
        drawing = next
        currentOnMoved(next.moved)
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
        OtTerminalDrawing(frame = frame, colors = colors, rows = rows, typed = typed, past = past, moved = moved)
    } else {
        null
    }
}

private fun drawingOf(
    frame: OtTerminalFrame,
    typed: OtTerminalTyped,
    colors: OtColors,
    before: OtTerminalDrawing?,
): OtTerminalDrawing {
    val rows = terminalRows(ansiText(text = frame.text, colors = colors))
    val moving = movingLines(lines = rows, cursor = frame.cursor, rows = frame.rows)
    val known = before?.takeIf { last -> last.colors == colors && last.frame.cols == frame.cols }
    val moved = known?.let { last ->
        linesMoved(before = last.rows, was = last.past.moving, after = rows, now = moving)
    }
    val past = if (known != null && moved != null) {
        known.past.after(before = known.rows, by = moved, moving = moving)
    } else {
        OtTerminalPast(moving = moving)
    }
    return OtTerminalDrawing(frame = frame, colors = colors, rows = rows, typed = typed, past = past, moved = moved)
}
