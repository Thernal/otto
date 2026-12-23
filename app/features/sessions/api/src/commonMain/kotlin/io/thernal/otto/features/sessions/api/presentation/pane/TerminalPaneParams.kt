package io.thernal.otto.features.sessions.api.presentation.pane

import androidx.compose.runtime.Immutable

/** The session [sessionId] of the computer [macId], whose terminal the pane shows; [onSpeak] opens where one speaks to it. */
@Immutable
data class TerminalPaneParams(
    val macId: String,
    val sessionId: String,
    val onSpeak: () -> Unit,
)
