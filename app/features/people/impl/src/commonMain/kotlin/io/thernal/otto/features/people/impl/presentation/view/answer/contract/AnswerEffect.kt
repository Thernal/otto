package io.thernal.otto.features.people.impl.presentation.view.answer.contract

import io.thernal.otto.core.presentation.api.string.UiString
import io.thernal.otto.features.people.api.domain.model.PersonRequest
import io.thernal.otto.features.people.impl.domain.model.RequestAnswer

sealed interface AnswerEffect {
    data class Message(val text: UiString) : AnswerEffect

    /** Allowing asks the phone's owner first; then the view sends `Confirmed`. */
    data class Check(
        val request: PersonRequest,
        val answer: RequestAnswer,
    ) : AnswerEffect

    data object Answered : AnswerEffect
}
