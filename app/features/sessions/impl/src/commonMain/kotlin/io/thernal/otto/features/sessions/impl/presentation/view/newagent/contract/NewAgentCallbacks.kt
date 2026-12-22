package io.thernal.otto.features.sessions.impl.presentation.view.newagent.contract

import androidx.compose.runtime.Immutable

@Immutable
data class NewAgentCallbacks(
    val onBack: () -> Unit,
)
