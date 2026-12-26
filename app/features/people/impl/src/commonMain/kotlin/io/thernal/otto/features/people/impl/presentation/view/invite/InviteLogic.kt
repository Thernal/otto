package io.thernal.otto.features.people.impl.presentation.view.invite

import io.thernal.otto.core.domain.safecall.safeCall
import io.thernal.otto.core.presentation.api.logic.Logic
import io.thernal.otto.core.presentation.api.store.scope.StoreScope
import io.thernal.otto.core.presentation.api.store.scope.launch
import io.thernal.otto.core.presentation.api.store.scope.setState
import io.thernal.otto.core.presentation.api.string.load
import io.thernal.otto.features.people.impl.domain.repository.PeopleRepository
import io.thernal.otto.features.people.impl.presentation.view.invite.contract.InviteEffect
import io.thernal.otto.features.people.impl.presentation.view.invite.contract.InviteIntent
import io.thernal.otto.features.people.impl.presentation.view.invite.contract.InviteState
import io.thernal.otto.features.sessions.api.domain.repository.SessionSharedRepository
import kotlin.time.Clock
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.first

/** Opens an invitation on the computer that is online, and waits for the person who takes it. */
internal class InviteLogic(
    private val peopleRepository: PeopleRepository,
    private val sessionSharedRepository: SessionSharedRepository,
    private val clock: Clock = Clock.System,
) : Logic<InviteState, InviteIntent, InviteEffect> {
    private typealias Scope = StoreScope<InviteState, InviteEffect>

    override fun Scope.onStart() {
        launch { load() }
    }

    override fun Scope.onIntent(intent: InviteIntent) {
        when (intent) {
            is InviteIntent.Choose -> launch { invite(macId = intent.macId) }
            InviteIntent.Retry -> launch { load() }
        }
    }

    private suspend fun Scope.load() {
        setState { copy(hasFailed = false) }
        val macs = safeCall { sessionSharedRepository.macs().first() }.getOrNull().orEmpty()
        val online = macs.filter { mac -> mac.isOnline(now = clock.now()) }
        setState { copy(isLoaded = true, computers = online.toImmutableList(), hasFailed = online.isEmpty()) }
        online.singleOrNull()?.let { mac -> invite(macId = mac.id) }
    }

    private suspend fun Scope.invite(macId: String) {
        if (state.isInviting) {
            return
        }
        setState { copy(isInviting = true, hasFailed = false) }
        val invite = safeCall { peopleRepository.invite(macId = macId) }.getOrNull()
        setState { copy(isInviting = false, invite = invite, hasFailed = invite == null) }
        if (invite != null) {
            val _ = peopleRepository.people().first { people -> people.any { person -> person.id == invite.personId } }
            emit(InviteEffect.Claimed(personId = invite.personId))
        }
    }
}
