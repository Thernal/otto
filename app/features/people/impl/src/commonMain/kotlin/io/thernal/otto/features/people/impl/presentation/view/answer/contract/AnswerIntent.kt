package io.thernal.otto.features.people.impl.presentation.view.answer.contract

import io.thernal.otto.features.people.api.domain.model.PersonRequest
import io.thernal.otto.features.people.impl.domain.model.RequestAnswer

sealed interface AnswerIntent {
    data object OpenProjects : AnswerIntent

    data object CloseProjects : AnswerIntent

    data class ChooseProject(val path: String) : AnswerIntent

    data object AllowOnce : AnswerIntent

    data object AskAlways : AnswerIntent

    data object CancelAlways : AnswerIntent

    data object AllowAlways : AnswerIntent

    data object Refuse : AnswerIntent

    /** The owner was checked: [answer] goes for [request], as it was shown to them. */
    data class Confirmed(
        val request: PersonRequest,
        val answer: RequestAnswer,
    ) : AnswerIntent
}
