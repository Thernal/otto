package io.thernal.otto.features.sessions.impl.presentation.view.chat.model

import androidx.compose.runtime.Immutable

/** Another account of the agent's computer; [used] of its fuller window, in percent, `null` before its first report. */
@Immutable
data class ChatAccount(
    val name: String,
    val used: Int?,
)
