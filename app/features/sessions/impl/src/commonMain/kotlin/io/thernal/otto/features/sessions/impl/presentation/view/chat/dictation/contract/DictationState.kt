package io.thernal.otto.features.sessions.impl.presentation.view.chat.dictation.contract

/** [Listening.before] is the draft as it was when listening began: what is heard goes after it. */
sealed interface DictationState {
    data object Unavailable : DictationState

    data object Idle : DictationState

    data class Listening(
        val before: String,
    ) : DictationState
}
