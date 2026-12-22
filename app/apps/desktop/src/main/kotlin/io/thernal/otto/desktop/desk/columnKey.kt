package io.thernal.otto.desktop.desk

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type

/** The column's own keys, with no modifier: ↑ ↓ move, ↩ opens, ← → fold and unfold. Whether [event] was one. */
internal fun columnKey(
    event: KeyEvent,
    navigator: DeskNavigator,
): Boolean {
    val isModified = event.isMetaPressed || event.isCtrlPressed || event.isAltPressed || event.isShiftPressed
    if (event.type != KeyEventType.KeyDown || isModified) {
        return false
    }
    when (event.key) {
        Key.DirectionUp -> navigator.move(-1)
        Key.DirectionDown -> navigator.move(1)
        Key.DirectionLeft -> navigator.foldCursor()
        Key.DirectionRight -> navigator.unfoldCursor()
        Key.Enter, Key.NumPadEnter -> navigator.cursor?.let(navigator::open)
        else -> return false
    }
    return true
}
