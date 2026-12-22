package io.thernal.otto.core.designsystem.components.worker

import androidx.compose.runtime.Immutable

/**
 * What the desktop's wide worker row adds: the context ring ([contextFraction], read as [contextDescription]) and a
 * [stop] key that shows when the row is hovered or focused — its space is kept whether or not there is one.
 */
@Immutable
data class DsWorkerWide(
    val contextFraction: Float,
    val contextDescription: String,
    val stop: DsWorkerStop? = null,
)
