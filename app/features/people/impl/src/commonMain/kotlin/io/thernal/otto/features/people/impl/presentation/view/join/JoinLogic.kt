package io.thernal.otto.features.people.impl.presentation.view.join

import com.composables.icons.lucide.Check
import io.thernal.otto.core.domain.safecall.safeCall
import io.thernal.otto.core.presentation.api.logic.Logic
import io.thernal.otto.core.presentation.api.store.scope.StoreScope
import io.thernal.otto.core.presentation.api.store.scope.launch
import io.thernal.otto.core.presentation.api.store.scope.observe
import io.thernal.otto.core.presentation.api.store.scope.setState
import io.thernal.otto.core.presentation.api.string.UiString
import io.thernal.otto.core.presentation.api.string.ui
import io.thernal.otto.core.protocol.DeviceNames
import io.thernal.otto.features.people.impl.domain.repository.PeopleRepository
import io.thernal.otto.features.people.impl.presentation.view.join.contract.JoinEffect
import io.thernal.otto.features.people.impl.presentation.view.join.contract.JoinIntent
import io.thernal.otto.features.people.impl.presentation.view.join.contract.JoinState
import io.thernal.otto.features.sessions.api.domain.repository.SessionSharedRepository
import kotlin.time.Clock
import kotlinx.collections.immutable.toImmutableList
import otto.features.people.impl.generated.resources.Res
import otto.features.people.impl.generated.resources.people_join_failed
import otto.features.people.impl.generated.resources.people_join_name_invalid
import otto.features.people.impl.generated.resources.people_join_offline

/** Takes another person's invitation on a computer of the owner's: the first one online, unless they choose. */
internal class JoinLogic(
    private val link: String,
    private val peopleRepository: PeopleRepository,
    private val sessionSharedRepository: SessionSharedRepository,
    private val clock: Clock = Clock.System,
) : Logic<JoinState, JoinIntent, JoinEffect> {
    private typealias Scope = StoreScope<JoinState, JoinEffect>

    override fun Scope.onStart() {
        observe(sessionSharedRepository.macs()) { macs ->
            val online = macs.filter { mac -> mac.isOnline(now = clock.now()) }
            setState {
                copy(
                    computers = online.toImmutableList(),
                    macId = macId?.takeIf { id -> online.any { mac -> mac.id == id } } ?: online.firstOrNull()?.id,
                )
            }
        }
    }

    override fun Scope.onIntent(intent: JoinIntent) {
        when (intent) {
            is JoinIntent.ChangeName -> if (intent.text.length <= DeviceNames.MAX_LENGTH) {
                setState { copy(name = intent.text) }
            }

            is JoinIntent.Choose -> setState { copy(macId = intent.macId) }

            JoinIntent.Join -> when {
                state.isJoining -> Unit
                DeviceNames.valid(state.name) == null -> message(text = Res.string.people_join_name_invalid.ui())
                state.macId == null -> message(text = Res.string.people_join_offline.ui())
                else -> emit(JoinEffect.Check)
            }

            JoinIntent.Confirmed -> join()
        }
    }

    private fun Scope.join() {
        val macId = state.macId ?: return
        val name = DeviceNames.valid(state.name) ?: return
        if (state.isJoining) {
            return
        }
        setState { copy(isJoining = true) }
        launch {
            safeCall { peopleRepository.join(macId = macId, link = link, name = name) }
                .onSuccess { joining -> setState { copy(joining = joining) } }
                .onFailure { message(text = Res.string.people_join_failed.ui()) }
            setState { copy(isJoining = false) }
        }
    }

    private fun Scope.message(text: UiString) {
        emit(JoinEffect.Message(text = text))
    }
}
