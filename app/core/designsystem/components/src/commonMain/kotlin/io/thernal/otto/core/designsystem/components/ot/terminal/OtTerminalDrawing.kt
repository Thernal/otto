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

/** A frame read into its lines, with what was [typed] over it. */
internal class OtTerminalDrawing(
    val frame: OtTerminalFrame,
    val colors: OtColors,
    val rows: List<OtTerminalRow>,
    val typed: OtTerminalTyped,
)

/**
 * [frame] read off the main thread: until it is, the one before stays, and with it what was typed over that one, so
 * that a letter does not go out between the two. The first is read at once.
 */
@Composable
internal fun rememberTerminalDrawing(
    frame: OtTerminalFrame,
    typed: OtTerminalTyped,
    colors: OtColors,
    reader: CoroutineDispatcher = Dispatchers.Default,
): OtTerminalDrawing {
    var drawing by remember { mutableStateOf(drawingOf(frame = frame, typed = typed, colors = colors)) }
    LaunchedEffect(frame, typed, colors) {
        val last = drawing
        drawing = last.typedOver(frame = frame, typed = typed, colors = colors)
            ?: withContext(reader) { drawingOf(frame = frame, typed = typed, colors = colors) }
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
        OtTerminalDrawing(frame = frame, colors = colors, rows = rows, typed = typed)
    } else {
        null
    }
}

private fun drawingOf(
    frame: OtTerminalFrame,
    typed: OtTerminalTyped,
    colors: OtColors,
): OtTerminalDrawing {
    val rows = terminalRows(ansiText(text = frame.text, colors = colors))
    return OtTerminalDrawing(frame = frame, colors = colors, rows = rows, typed = typed)
}
