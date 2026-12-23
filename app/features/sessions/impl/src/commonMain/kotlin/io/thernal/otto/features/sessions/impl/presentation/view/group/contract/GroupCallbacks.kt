package io.thernal.otto.features.sessions.impl.presentation.view.group.contract

import androidx.compose.runtime.Immutable

/** What leaves the group's page: back, the chat of an agent that has no terminal here, a new agent in the shown one's folder. */
@Immutable
data class GroupCallbacks(
    val onBack: () -> Unit,
    val onChat: (sessionId: String) -> Unit,
    val onNewAgent: (folder: String?) -> Unit,
)
