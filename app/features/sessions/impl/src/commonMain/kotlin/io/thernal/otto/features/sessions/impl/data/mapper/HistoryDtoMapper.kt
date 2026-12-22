package io.thernal.otto.features.sessions.impl.data.mapper

import io.thernal.otto.features.sessions.impl.data.model.HistoryDto
import io.thernal.otto.features.sessions.impl.domain.model.HistoryMessage
import io.thernal.otto.features.sessions.impl.domain.model.HistoryPage
import io.thernal.otto.features.sessions.impl.domain.model.HistoryRole
import io.thernal.otto.features.sessions.impl.domain.model.HistoryVia

internal fun HistoryDto.toHistoryPage(): HistoryPage {
    return HistoryPage(
        messages = messages.mapNotNull { message ->
            val role = when (message.role) {
                "user" -> HistoryRole.User
                "assistant" -> HistoryRole.Assistant
                "tool" -> HistoryRole.Tool
                "command" -> HistoryRole.Command
                else -> return@mapNotNull null
            }
            val via = when (message.via) {
                "otto" -> HistoryVia.Otto
                "direct" -> HistoryVia.Direct
                else -> null
            }
            HistoryMessage(id = message.id, role = role, text = message.text, at = message.at, via = via)
        },
        before = before,
    )
}
