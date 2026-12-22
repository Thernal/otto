package io.thernal.otto.desktop.desk

import io.thernal.otto.core.designsystem.components.state.DsState

/** Otto's own state: the chat's head glyph, the Stop key, and the line the narrow layout docks. */
data class DeskOtto(
    val state: DsState,
    val description: String,
    val canStop: Boolean,
    val line: String,
    val age: String,
) {
    /** Why Stop is off, or `null` while there is a turn to stop. */
    val stopReason: String?
        get() = when {
            canStop -> null
            state == DsState.Offline -> "Can't stop — the computer is offline"
            state == DsState.Needs -> "Nothing to stop — Otto is waiting for you"
            else -> "Nothing to stop — Otto is idle"
        }
}
