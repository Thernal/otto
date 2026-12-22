package io.thernal.otto.core.designsystem.components.choices

import androidx.compose.runtime.Immutable

/** [onEscape] is the head's key, which sends Esc to the screen that asks. */
@Immutable
data class DsChoicesCallbacks(
    val onSelect: (Int) -> Unit,
    val onEscape: () -> Unit = {},
)
