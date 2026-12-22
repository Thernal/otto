package io.thernal.otto.features.sessions.impl.presentation.view.chat.model

import io.thernal.otto.features.sessions.impl.domain.model.HistoryVia

/**
 * [time]: `11:44`, in the phone's time zone. [delivery]: a message sent from the phone the transcript lacks yet.
 * [reading]: one of Claude's that can be read aloud, `null` for the rest.
 */
data class ChatMessageItem(
    val id: String,
    val role: ChatRole,
    val text: String,
    val time: String,
    val delivery: ChatDelivery? = null,
    val reading: ChatReading? = null,
    val via: HistoryVia? = null,
)
