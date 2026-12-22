package io.thernal.otto.core.designsystem.components.loadbudget

import androidx.compose.runtime.Immutable

/** The words beside the three weights' hues. */
@Immutable
data class DsLoadLegend(
    val light: String,
    val normal: String,
    val heavy: String,
)
