package io.thernal.otto.features.sessions.impl.presentation.view.chat.model

import kotlinx.collections.immutable.ImmutableList

data class ChatQuestion(
    val question: String,
    val header: String?,
    val options: ImmutableList<ChatQuestionOption>,
    val isMultiSelect: Boolean,
)
