package io.thernal.otto.features.sessions.impl.presentation.view.chat.dictation.contract

sealed interface DictationEffect {
    data class Heard(
        val draft: String,
    ) : DictationEffect

    data object NothingHeard : DictationEffect

    data class Failed(
        val reason: String,
    ) : DictationEffect
}
