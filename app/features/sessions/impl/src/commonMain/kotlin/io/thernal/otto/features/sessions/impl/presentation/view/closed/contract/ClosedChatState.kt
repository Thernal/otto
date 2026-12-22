package io.thernal.otto.features.sessions.impl.presentation.view.closed.contract

import androidx.compose.runtime.Immutable
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatMessageItem
import io.thernal.otto.features.sessions.impl.presentation.view.closed.model.ClosedChatHead
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/** [before] is where the older messages go on, `null` at the start; [problem] why the chat could not be read. */
@Immutable
data class ClosedChatState(
    val head: ClosedChatHead,
    val messages: ImmutableList<ChatMessageItem> = persistentListOf(),
    val before: String? = null,
    val isLoaded: Boolean = false,
    val isLoading: Boolean = false,
    val problem: String? = null,
)
