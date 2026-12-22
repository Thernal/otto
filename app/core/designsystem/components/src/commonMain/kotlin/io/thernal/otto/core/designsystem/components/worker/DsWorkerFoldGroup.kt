package io.thernal.otto.core.designsystem.components.worker

import androidx.compose.runtime.Immutable
import io.thernal.otto.core.designsystem.components.state.DsState

/** How many of the workers folded into the last row are in a [state]. */
@Immutable
data class DsWorkerFoldGroup(
    val state: DsState,
    val count: Int,
)
