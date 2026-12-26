package io.thernal.otto.features.people.impl.presentation.view.person

import com.composables.icons.lucide.Check
import io.thernal.otto.core.domain.safecall.safeCall
import io.thernal.otto.core.presentation.api.logic.Logic
import io.thernal.otto.core.presentation.api.store.scope.StoreScope
import io.thernal.otto.core.presentation.api.store.scope.launch
import io.thernal.otto.core.presentation.api.store.scope.observe
import io.thernal.otto.core.presentation.api.store.scope.setState
import io.thernal.otto.core.presentation.api.string.ui
import io.thernal.otto.features.people.impl.domain.repository.PeopleRepository
import io.thernal.otto.features.people.impl.presentation.view.person.contract.PersonEffect
import io.thernal.otto.features.people.impl.presentation.view.person.contract.PersonIntent
import io.thernal.otto.features.people.impl.presentation.view.person.contract.PersonState
import io.thernal.otto.features.people.impl.presentation.view.person.mapper.toAskedItem
import kotlin.time.Clock
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.map
import kotlinx.datetime.TimeZone
import otto.features.people.impl.generated.resources.Res
import otto.features.people.impl.generated.resources.people_not_sent

/** A person: while they ask to join, the number to compare; once in, what they may always do and what they asked. */
internal class PersonLogic(
    private val personId: String,
    private val peopleRepository: PeopleRepository,
    private val clock: Clock = Clock.System,
    private val timeZone: TimeZone = TimeZone.currentSystemDefault(),
) : Logic<PersonState, PersonIntent, PersonEffect> {
    private typealias Scope = StoreScope<PersonState, PersonEffect>

    override fun Scope.onStart() {
        observe(peopleRepository.people()) { people ->
            val person = people.firstOrNull { person -> person.id == personId }
            val isGone = person == null && state.person != null
            setState { copy(isLoaded = true, person = person) }
            if (isGone) {
                emit(PersonEffect.Gone)
            }
        }
        observe(peopleRepository.requests()) { requests ->
            val asked = requests
                .filter { request -> request.personId == personId }
                .map { request -> request.toAskedItem(now = clock.now(), timeZone = timeZone) }
            setState { copy(asked = asked.toImmutableList()) }
        }
    }

    override fun Scope.onIntent(intent: PersonIntent) {
        when (intent) {
            PersonIntent.SameCode -> state.person?.let { person -> emit(PersonEffect.Check(person = person)) }

            is PersonIntent.Confirmed -> send { peopleRepository.add(person = intent.person) }

            PersonIntent.OtherCode -> remove()

            is PersonIntent.Stop -> state.person?.let { person ->
                send { peopleRepository.stop(person = person, command = intent.command) }
            }

            PersonIntent.AskRemove -> setState { copy(isRemoving = true) }

            PersonIntent.CancelRemove -> setState { copy(isRemoving = false) }

            PersonIntent.ConfirmRemove -> {
                setState { copy(isRemoving = false) }
                remove()
            }
        }
    }

    private fun Scope.remove() {
        state.person?.let { person -> send { peopleRepository.remove(person = person) } }
    }

    private fun Scope.send(act: suspend () -> Unit) {
        if (state.isSending) {
            return
        }
        setState { copy(isSending = true) }
        launch {
            safeCall { act() }.onFailure { emit(PersonEffect.Message(text = Res.string.people_not_sent.ui())) }
            setState { copy(isSending = false) }
        }
    }
}
