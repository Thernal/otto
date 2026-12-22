package io.thernal.otto.features.sessions.impl.presentation.view.chat.reading.contract

sealed interface ReadingIntent {
    data class Read(
        val messageId: String,
    ) : ReadingIntent

    data object Stop : ReadingIntent
}
