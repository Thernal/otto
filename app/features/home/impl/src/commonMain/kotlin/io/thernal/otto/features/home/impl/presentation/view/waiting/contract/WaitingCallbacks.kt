package io.thernal.otto.features.home.impl.presentation.view.waiting.contract

import androidx.compose.runtime.Immutable

/** What leaves Waiting: an agent's terminal, a file an agent handed over, a person's request. */
@Immutable
data class WaitingCallbacks(
    val onAgent: (macId: String, sessionId: String) -> Unit,
    val onFile: (fileId: String) -> Unit,
    val onRequest: (requestId: String) -> Unit,
)
