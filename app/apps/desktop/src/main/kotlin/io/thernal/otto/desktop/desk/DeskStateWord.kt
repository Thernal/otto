package io.thernal.otto.desktop.desk

import io.thernal.otto.core.designsystem.components.state.DsState

/** The spoken name of a glyph. */
internal fun DsState.word(): String = when (this) {
    DsState.Needs -> "Needs you"
    DsState.Working -> "Working"
    DsState.Pending -> "Pending"
    DsState.Queued -> "Queued"
    DsState.Idle -> "Idle"
    DsState.Done -> "Done"
    DsState.Finished -> "Finished"
    DsState.Failed -> "Failed"
    DsState.Offline -> "Offline"
    DsState.Stopped -> "Stopped"
}
