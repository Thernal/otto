package io.thernal.otto.desktop.desk

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyShortcut
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.nativeKeyCode
import io.thernal.otto.core.daemon.HostOs

/**
 * A shortcut: the [key] with the system's command key — ⌘ on a Mac, Ctrl elsewhere — and optionally Shift and Option
 * (Alt). [isControl] takes the Control key of a Mac in its place, Alt elsewhere. Written as the system writes it by
 * [label].
 */
data class DeskChord(
    val key: Key,
    val isShift: Boolean = false,
    val isAlt: Boolean = false,
    val isControl: Boolean = false,
) {
    /** What the menu bar registers. */
    fun shortcut(os: HostOs = HostOs.current): KeyShortcut {
        val isMac = os == HostOs.MacOs
        return KeyShortcut(
            key = key,
            meta = isMac && !isControl,
            ctrl = isMac == isControl,
            shift = isShift,
            alt = isAlt || (isControl && !isMac),
        )
    }

    /** The command key first, then Option or Alt and Shift, then the key: `⌘⇧M`, `Ctrl+Shift+M`. */
    fun label(os: HostOs = HostOs.current): String = if (os == HostOs.MacOs) {
        (if (isControl) "⌃" else "⌘") + (if (isAlt) "⌥" else "") + (if (isShift) "⇧" else "") + keyName(os)
    } else {
        listOfNotNull(
            if (isControl) "Alt" else "Ctrl",
            "Alt".takeIf { isAlt },
            "Shift".takeIf { isShift },
            keyName(os),
        ).joinToString("+")
    }

    private fun keyName(os: HostOs): String = when (key) {
        Key.Backslash -> "\\"
        Key.LeftBracket -> "["
        Key.RightBracket -> "]"
        Key.Period -> "."
        Key.Comma -> ","
        Key.Equals -> "+"
        Key.Minus -> "−"
        Key.Enter -> enterName(os)
        Key.DirectionRight -> "→"
        Key.DirectionLeft -> "←"
        else -> key.nativeKeyCode.toChar().uppercase()
    }
}

/** The Enter key's name. */
internal fun enterName(os: HostOs = HostOs.current): String = if (os == HostOs.MacOs) "↵" else "Enter"

/** Whether the system's command key is down. */
internal fun KeyEvent.isCommandPressed(os: HostOs = HostOs.current): Boolean =
    if (os == HostOs.MacOs) isMetaPressed else isCtrlPressed
