package io.thernal.otto.core.designsystem.components.ot.terminal

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput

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
