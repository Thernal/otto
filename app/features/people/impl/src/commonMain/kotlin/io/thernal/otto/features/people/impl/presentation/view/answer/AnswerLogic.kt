package io.thernal.otto.features.people.impl.presentation.view.answer

import com.composables.icons.lucide.Check
import io.thernal.otto.core.domain.safecall.safeCall
import io.thernal.otto.core.presentation.api.logic.Logic
import io.thernal.otto.core.presentation.api.store.scope.StoreScope
import io.thernal.otto.core.presentation.api.store.scope.launch
import io.thernal.otto.core.presentation.api.store.scope.observe
import io.thernal.otto.core.presentation.api.store.scope.setState
import io.thernal.otto.core.presentation.api.string.ui
import io.thernal.otto.features.people.api.domain.model.PersonRequest
import io.thernal.otto.features.people.api.domain.model.PersonRequestState
import io.thernal.otto.features.people.impl.domain.model.RequestAnswer
import io.thernal.otto.features.people.impl.domain.repository.PeopleRepository
import io.thernal.otto.features.people.impl.presentation.view.answer.contract.AnswerEffect
import io.thernal.otto.features.people.impl.presentation.view.answer.contract.AnswerIntent
import io.thernal.otto.features.people.impl.presentation.view.answer.contract.AnswerState
import kotlinx.collections.immutable.toImmutableList
import otto.features.people.impl.generated.resources.Res
import otto.features.people.impl.generated.resources.people_not_sent

/**
 * One request of a person's agent. The project offered is the one its values name, when the computer has it, else the
 * one the command went to last; with neither the owner chooses.
 */
internal class AnswerLogic(
    private val requestId: String,
    private val peopleRepository: PeopleRepository,
) : Logic<AnswerState, AnswerIntent, AnswerEffect> {
    private typealias Scope = StoreScope<AnswerState, AnswerEffect>

    private var areProjectsAsked = false

    override fun Scope.onStart() {
        observe(peopleRepository.requests()) { requests ->
            val request = requests.firstOrNull { request -> request.id == requestId }
            setState { copy(isLoaded = true, request = request) }
            if (request?.state == PersonRequestState.Asks && !areProjectsAsked) {
                areProjectsAsked = true
                loadProjects(request = request, last = requests.lastPath(request = request))
            }
        }
    }

    override fun Scope.onIntent(intent: AnswerIntent) {
        when (intent) {
            AnswerIntent.OpenProjects -> openProjects()

            AnswerIntent.CloseProjects -> setState { copy(isChoosing = false) }

            is AnswerIntent.ChooseProject -> setState { copy(path = intent.path, isChoosing = false) }

            AnswerIntent.AllowOnce -> check(answer = RequestAnswer.Once)

            AnswerIntent.AskAlways -> if (state.path == null) {
                openProjects()
            } else {
                setState { copy(isAskingAlways = true) }
            }

            AnswerIntent.CancelAlways -> setState { copy(isAskingAlways = false) }

            AnswerIntent.AllowAlways -> {
                setState { copy(isAskingAlways = false) }
                check(answer = RequestAnswer.Always)
            }

            AnswerIntent.Refuse -> state.request?.let { request -> send(request = request, answer = RequestAnswer.No) }

            is AnswerIntent.Confirmed -> send(request = intent.request, answer = intent.answer)
        }
    }

    private fun Scope.loadProjects(
        request: PersonRequest,
        last: String?,
    ) {
        launch {
            safeCall { peopleRepository.projects(macId = request.macId) }
                .onSuccess { projects ->
                    val named = projects.firstOrNull { project ->
                        request.params.values.any { value -> value.equals(other = project.name, ignoreCase = true) }
                    }
                    setState {
                        copy(projects = projects.toImmutableList(), path = path ?: named?.path ?: last)
                    }
                }
                .onFailure {
                    areProjectsAsked = false
                    setState { copy(path = path ?: last) }
                }
        }
    }

    /** The computer that did not answer before is asked again. */
    private fun Scope.openProjects() {
        val request = state.request ?: return
        setState { copy(isChoosing = true) }
        if (state.projects.isEmpty() && !areProjectsAsked) {
            areProjectsAsked = true
            loadProjects(request = request, last = null)
        }
    }

    private fun Scope.check(answer: RequestAnswer) {
        val request = state.request ?: return
        if (state.isSending) {
            return
        }
        if (state.path == null) {
            openProjects()
        } else {
            emit(AnswerEffect.Check(request = request, answer = answer))
        }
    }

    private fun Scope.send(
        request: PersonRequest,
        answer: RequestAnswer,
    ) {
        if (state.isSending) {
            return
        }
        setState { copy(isSending = true) }
        val path = state.path.takeIf { answer != RequestAnswer.No }
        launch {
            safeCall { peopleRepository.answer(request = request, answer = answer, path = path) }
                .onSuccess { emit(AnswerEffect.Answered) }
                .onFailure { emit(AnswerEffect.Message(text = Res.string.people_not_sent.ui())) }
            setState { copy(isSending = false) }
        }
    }

    private fun List<PersonRequest>.lastPath(request: PersonRequest): String? {
        return firstOrNull { past ->
            past.path != null && past.command == request.command && past.macId == request.macId &&
                past.personId == request.personId
        }?.path
    }
}
