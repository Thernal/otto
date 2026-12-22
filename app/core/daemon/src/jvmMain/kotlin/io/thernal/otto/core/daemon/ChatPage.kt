package io.thernal.otto.core.daemon

import kotlinx.serialization.Serializable

/** One page of the chat's archive (the `ottoHistory` command), oldest first; [before] names the next, older page. */
@Serializable
data class ChatPage(
    val messages: List<ChatEntry>,
    val before: String? = null,
)
