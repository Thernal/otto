package io.thernal.otto.core.designsystem.components.ot.terminal

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput

/**
 * A swipe as steps of the wheel: the finger's way is kept until it makes a step of [ROWS_PER_STEP] lines, so the text
 * moves about as far as the finger. Down shows older lines: its steps are negative.
 */
@Composable
internal fun rememberTerminalWheel(
    rowHeight: Float,
    onScroll: (steps: Int) -> Unit,
): ScrollableState {
    val currentOnScroll by rememberUpdatedState(onScroll)
    val step by rememberUpdatedState(rowHeight * ROWS_PER_STEP)
    var travelled by remember { mutableFloatStateOf(0f) }
    return rememberScrollableState { delta ->
        travelled += delta
        val steps = (travelled / step).toInt()
        if (steps != 0) {
            travelled -= steps * step
            currentOnScroll(-steps)
        }
        delta
    }
}

/** Two fingers change the text's size: [onZoom] for every move of theirs, [onEnd] once when they leave. */
internal fun Modifier.terminalPinch(
    onZoom: (by: Float) -> Unit,
    onEnd: () -> Unit,
): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var isPinched = false
        do {
            // Before what is under it, so two fingers never scroll or select.
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (event.changes.count { change -> change.pressed } > 1) {
                isPinched = true
                onZoom(event.calculateZoom())
                event.changes.forEach { change -> change.consume() }
            }
        } while (event.changes.any { change -> change.pressed })
        if (isPinched) {
            onEnd()
        }
    }
}

private const val ROWS_PER_STEP = 3
