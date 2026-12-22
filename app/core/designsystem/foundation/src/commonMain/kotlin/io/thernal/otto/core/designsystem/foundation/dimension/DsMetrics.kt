package io.thernal.otto.core.designsystem.foundation.dimension

import androidx.compose.runtime.Immutable

/**
 * [tiltFan] turns the cards of a fanned hand; [opacityGhost] is a drawing behind live content; [opacityQuiet] is a
 * stale value (offline) and a disabled icon key.
 */
@Immutable
data class DsMetrics(
    val tiltFan: Float = 8f,
    val opacityGhost: Float = 0.22f,
    val opacityQuiet: Float = 0.48f,
)
