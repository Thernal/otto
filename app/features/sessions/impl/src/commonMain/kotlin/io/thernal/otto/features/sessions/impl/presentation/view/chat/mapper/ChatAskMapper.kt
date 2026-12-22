package io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper

import io.thernal.otto.features.asks.api.domain.model.Ask
import io.thernal.otto.features.asks.api.domain.model.AskKind
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatAsk
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatAskKind
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatAskOption
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatQuestion
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatQuestionOption
import kotlinx.collections.immutable.toImmutableList

internal fun Ask.toChatAsk(): ChatAsk {
    return ChatAsk(
        id = id,
        kind = when (kind) {
            AskKind.Permission -> ChatAskKind.Permission
            AskKind.Choice -> ChatAskKind.Choice
            AskKind.Text -> ChatAskKind.Reply
            AskKind.Question -> ChatAskKind.Question
        },
        title = title,
        text = text,
        options = options.map { option -> ChatAskOption(id = option.id, label = option.label) }.toImmutableList(),
        questions = questions.map { question ->
            ChatQuestion(
                question = question.question,
                header = question.header,
                options = question.options
                    .map { option -> ChatQuestionOption(label = option.label, description = option.description) }
                    .toImmutableList(),
                isMultiSelect = question.isMultiSelect,
            )
        }
            .toImmutableList(),
    )
}
