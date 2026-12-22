package io.thernal.otto.desktop.desk

import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import io.thernal.otto.core.daemon.HostOs

/**
 * The entry [event] presses, where no menu bar registers the accelerators (off macOS): the whole chord has to match and
 * the entry has to be on. The system keys count too, as there is no application menu to hold them.
 */
internal fun deskShortcut(
    event: KeyEvent,
    entries: List<DeskEntry>,
    os: HostOs = HostOs.current,
): DeskEntry? {
    if (event.type != KeyEventType.KeyDown || !event.isCommandPressed(os)) {
        return null
    }
    return entries.firstOrNull { entry ->
        val chord = entry.chord
        chord != null && entry.isEnabled && !chord.isControl && chord.key == event.key &&
            chord.isShift == event.isShiftPressed && chord.isAlt == event.isAltPressed
    }
}
