package io.thernal.otto.features.sessions.impl.presentation.view.chat.contract

import androidx.compose.runtime.Immutable

@Immutable
data class ChatCallbacks(
    val onBack: () -> Unit,
    val onParent: (String) -> Unit,
    val onNewAgent: (String?) -> Unit,
)
