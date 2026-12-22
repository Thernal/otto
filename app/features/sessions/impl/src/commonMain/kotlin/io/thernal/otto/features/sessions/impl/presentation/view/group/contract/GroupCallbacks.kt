package io.thernal.otto.features.sessions.impl.presentation.view.group.contract

import androidx.compose.runtime.Immutable

/** What leaves the group's page: back, the shown agent's chat (to speak to it), a new agent in the group's folder. */
@Immutable
data class GroupCallbacks(
    val onBack: () -> Unit,
    val onChat: (sessionId: String) -> Unit,
    val onNewAgent: () -> Unit,
)
