package io.thernal.otto.features.sessions.impl.presentation.view.chat.reading.contract

sealed interface ReadingEffect {
    data class Failed(
        val reason: String,
    ) : ReadingEffect
}
