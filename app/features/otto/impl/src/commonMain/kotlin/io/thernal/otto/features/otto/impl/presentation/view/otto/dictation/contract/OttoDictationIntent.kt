package io.thernal.otto.features.otto.impl.presentation.view.otto.dictation.contract

sealed interface OttoDictationIntent {
    data class Listen(
        val draft: String,
    ) : OttoDictationIntent

    data object Stop : OttoDictationIntent
}
