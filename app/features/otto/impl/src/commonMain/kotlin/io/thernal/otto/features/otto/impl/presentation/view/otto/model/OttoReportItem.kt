package io.thernal.otto.features.otto.impl.presentation.view.otto.model

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList

/** A worker's report: the [state] it ended in, what it asks, what changed and how it was checked. */
@Immutable
data class OttoReportItem(
    val state: String,
    val question: String?,
    val changed: ImmutableList<String>,
    val verified: String?,
)
