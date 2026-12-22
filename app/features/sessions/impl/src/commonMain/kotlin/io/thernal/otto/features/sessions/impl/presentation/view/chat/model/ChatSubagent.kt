package io.thernal.otto.features.sessions.impl.presentation.view.chat.model

import androidx.compose.runtime.Immutable
import io.thernal.otto.features.sessions.api.domain.model.SessionState

/** An agent the open one started: what it is doing, as its computer reports it, and its last [line] if it has one. */
@Immutable
data class ChatSubagent(
    val id: String,
    val name: String,
    val state: SessionState,
    val line: String?,
)
