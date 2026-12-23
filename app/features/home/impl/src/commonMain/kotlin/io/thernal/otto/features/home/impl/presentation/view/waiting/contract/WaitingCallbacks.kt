package io.thernal.otto.features.home.impl.presentation.view.waiting.contract

import androidx.compose.runtime.Immutable

/** What leaves Waiting: an agent's group page, opened on it. */
@Immutable
data class WaitingCallbacks(
    val onAgent: (macId: String, sessionId: String) -> Unit,
    val onTerminal: (macId: String, path: String, title: String, sessionId: String) -> Unit,
)
