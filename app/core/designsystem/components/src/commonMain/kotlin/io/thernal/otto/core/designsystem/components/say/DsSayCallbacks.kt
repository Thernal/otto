package io.thernal.otto.core.designsystem.components.say

import androidx.compose.runtime.Immutable

@Immutable
data class DsSayCallbacks(
    val onToggle: () -> Unit,
    val onLink: () -> Unit = {},
)
