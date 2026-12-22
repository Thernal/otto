package io.thernal.otto.desktop.desk

import androidx.compose.ui.graphics.vector.ImageVector

/**
 * One thing the owner can do, as the menu bar, the ⌘K palette and the tray all show it. [reason] says why an entry is
 * off. A [chord] with [isSystemKey] is the system's: the macOS application menu binds it, so the menu bar leaves it
 * out. [menu] `null` keeps the entry out of the menu bar. [isDividedAbove] starts a new section of its menu.
 */
class DeskEntry(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val group: DeskGroup,
    val menu: DeskMenu?,
    val run: () -> Unit,
    val chord: DeskChord? = null,
    val isEnabled: Boolean = true,
    val reason: String? = null,
    val isSystemKey: Boolean = false,
    val isDividedAbove: Boolean = false,
) {
    /** The same entry on another [chord], running [run]. */
    fun on(
        chord: DeskChord? = this.chord,
        run: () -> Unit = this.run,
    ): DeskEntry {
        return DeskEntry(
            id = id,
            label = label,
            icon = icon,
            group = group,
            menu = menu,
            run = run,
            chord = chord,
            isEnabled = isEnabled,
            reason = reason,
            isSystemKey = isSystemKey,
            isDividedAbove = isDividedAbove,
        )
    }
}
