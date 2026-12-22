package io.thernal.otto.features.otto.impl.presentation.view.otto.dictation.contract

sealed interface OttoDictationEffect {
    /** The draft with what is heard so far after it. */
    data class Heard(
        val draft: String,
    ) : OttoDictationEffect

    data object NothingHeard : OttoDictationEffect

    data class Failed(
        val reason: String,
    ) : OttoDictationEffect
}
