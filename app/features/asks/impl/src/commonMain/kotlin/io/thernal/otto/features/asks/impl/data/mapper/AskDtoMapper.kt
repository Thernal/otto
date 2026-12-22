package io.thernal.otto.features.asks.impl.data.mapper

import io.thernal.otto.features.asks.api.domain.model.Ask
import io.thernal.otto.features.asks.api.domain.model.AskKind
import io.thernal.otto.features.asks.api.domain.model.AskOption
import io.thernal.otto.features.asks.api.domain.model.AskQuestion
import io.thernal.otto.features.asks.api.domain.model.AskQuestionOption
import io.thernal.otto.core.protocol.AskDto
import io.thernal.otto.core.protocol.AskQuestionDto
import io.thernal.otto.core.protocol.AskKind as AskKindDto

internal fun AskDto.toAsk(id: String): Ask {
    return Ask(
        id = id,
        kind = when (kind) {
            AskKindDto.Permission -> AskKind.Permission
            AskKindDto.Choice -> AskKind.Choice
            AskKindDto.Text -> AskKind.Text
            AskKindDto.Question -> AskKind.Question
        },
        macId = macId,
        mac = mac,
        sessionId = sessionId,
        accountId = accountId,
        alias = alias,
        project = project,
        taskId = taskId,
        title = title,
        text = text,
        options = options.orEmpty().map { option -> AskOption(id = option.id, label = option.label) },
        questions = questions.orEmpty().map { question -> question.toAskQuestion() },
        createdAt = createdAt,
        expiresAt = expiresAt,
    )
}

private fun AskQuestionDto.toAskQuestion(): AskQuestion {
    return AskQuestion(
        question = question,
        header = header,
        options = options.map { option -> AskQuestionOption(label = option.label, description = option.description) },
        isMultiSelect = isMultiSelect,
    )
}
