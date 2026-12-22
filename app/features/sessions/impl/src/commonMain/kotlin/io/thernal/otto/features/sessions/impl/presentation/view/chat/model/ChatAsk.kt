package io.thernal.otto.features.sessions.impl.presentation.view.chat.model

import kotlinx.collections.immutable.ImmutableList

/** What the session waits for: [options] are a permission's or a choice's, [questions] a question's. */
data class ChatAsk(
    val id: String,
    val kind: ChatAskKind,
    val title: String,
    val text: String,
    val options: ImmutableList<ChatAskOption>,
    val questions: ImmutableList<ChatQuestion>,
)
