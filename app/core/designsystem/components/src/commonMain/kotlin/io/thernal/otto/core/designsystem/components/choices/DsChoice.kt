package io.thernal.otto.core.designsystem.components.choices

import androidx.compose.runtime.Immutable

/** One answer: its [text], a line under it ([detail]), and whether it is Otto's pick. */
@Immutable
data class DsChoice(
    val text: String,
    val detail: String? = null,
    val isPick: Boolean = false,
)
