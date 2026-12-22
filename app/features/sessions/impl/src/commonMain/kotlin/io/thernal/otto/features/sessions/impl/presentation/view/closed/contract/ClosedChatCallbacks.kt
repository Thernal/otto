package io.thernal.otto.features.sessions.impl.presentation.view.closed.contract

import androidx.compose.runtime.Immutable

@Immutable
data class ClosedChatCallbacks(
    val onBack: () -> Unit,
    val onReopen: () -> Unit,
)
