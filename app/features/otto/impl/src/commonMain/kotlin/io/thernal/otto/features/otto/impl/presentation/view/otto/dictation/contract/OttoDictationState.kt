package io.thernal.otto.features.otto.impl.presentation.view.otto.dictation.contract

/** [Listening.before] is the draft as it was when listening began: what is heard goes after it. */
sealed interface OttoDictationState {
    data object Unavailable : OttoDictationState

    data object Idle : OttoDictationState

    data class Listening(
        val before: String,
    ) : OttoDictationState
}
