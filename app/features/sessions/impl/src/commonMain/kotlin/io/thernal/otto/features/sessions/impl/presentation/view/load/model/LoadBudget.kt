package io.thernal.otto.features.sessions.impl.presentation.view.load.model

import androidx.compose.runtime.Immutable
import io.thernal.otto.core.designsystem.components.loadmeter.DsLoadSegment
import kotlinx.collections.immutable.ImmutableList

/** What the agents hold of the budget. */
@Immutable
data class LoadBudget(
    val used: Int,
    val budget: Int,
    val segments: ImmutableList<DsLoadSegment>,
)
