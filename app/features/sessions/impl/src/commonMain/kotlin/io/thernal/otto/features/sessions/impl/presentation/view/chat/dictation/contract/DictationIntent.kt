package io.thernal.otto.features.sessions.impl.presentation.view.chat.dictation.contract

sealed interface DictationIntent {
    data class Listen(
        val draft: String,
    ) : DictationIntent

    data object Stop : DictationIntent
}
