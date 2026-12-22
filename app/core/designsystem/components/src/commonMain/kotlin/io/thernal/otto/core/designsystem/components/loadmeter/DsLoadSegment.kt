package io.thernal.otto.core.designsystem.components.loadmeter

import androidx.compose.runtime.Immutable

/** One holder's share of the budget. */
@Immutable
data class DsLoadSegment(
    val points: Int,
    val weight: DsLoadWeight,
)
