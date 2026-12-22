package io.thernal.otto.features.sessions.impl.presentation.view.chat.reading.contract

/** [Reading.isPlaying]: the Mac's speech came and plays; before, the Mac is saying it. */
sealed interface ReadingState {
    data object Unavailable : ReadingState

    data object Idle : ReadingState

    data class Reading(
        val messageId: String,
        val isPlaying: Boolean,
    ) : ReadingState
}
