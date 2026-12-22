package io.thernal.otto.features.home.impl.presentation.view.waiting.contract

import io.thernal.otto.features.home.impl.presentation.view.waiting.model.WaitingReply

sealed interface WaitingIntent {
    data class Answer(
        val askId: String,
        val reply: WaitingReply,
    ) : WaitingIntent

    data class Done(
        val key: String,
        val finishedAt: Long,
    ) : WaitingIntent
}
