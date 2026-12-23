package io.thernal.otto.features.otto.impl.presentation.view.otto

import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.toOttoPhase
import kotlin.time.Clock
import io.thernal.otto.core.designsystem.foundation.format.clock
import io.thernal.otto.core.domain.safecall.safeCall
import io.thernal.otto.core.presentation.api.logic.Logic
import io.thernal.otto.core.presentation.api.store.scope.StoreScope
import io.thernal.otto.core.presentation.api.store.scope.launch
import io.thernal.otto.core.presentation.api.store.scope.observe
import io.thernal.otto.core.presentation.api.store.scope.setState
import io.thernal.otto.core.presentation.api.string.ui
import io.thernal.otto.features.otto.impl.domain.repository.OttoRepository
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoEffect
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoIntent
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoState
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.toOttoMacItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.toOttoManagerItems
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.toOttoPlace
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoPlace
import io.thernal.otto.features.sessions.api.domain.repository.SessionSharedRepository
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.StringResource
import otto.features.otto.impl.generated.resources.Res
import otto.features.otto.impl.generated.resources.otto_not_run
import otto.features.otto.impl.generated.resources.otto_renew_sent
import otto.features.otto.impl.generated.resources.otto_stop_sent

/** Where Otto runs and what it is doing, every computer's Otto to choose from, and the commands to the one shown. */
internal class OttoLogic(
    private val ottoRepository: OttoRepository,
    private val sessionSharedRepository: SessionSharedRepository,
    private val timeZone: () -> TimeZone = TimeZone::currentSystemDefault,
    clock: Clock = Clock.System,
    private val ticks: Flow<Instant> = ticks(clock = clock),
) : Logic<OttoState, OttoIntent, OttoEffect> {
    private typealias Scope = StoreScope<OttoState, OttoEffect>

    override fun Scope.onStart() {
        observe(ottoRepository.assistant()) { assistant ->
            // Nothing heard yet is not nowhere: the phone may still be reading it.
            val place = assistant?.toOttoPlace() ?: state.place
            setState { copy(phase = assistant.toOttoPhase(), place = place) }
        }
        launch {
            delay(PlaceKnownWithin)
            setState { copy(place = place.takeIf { known -> known != OttoPlace.Unknown } ?: OttoPlace.Nowhere) }
        }
        observe(
            combine(ottoRepository.assistant(), sessionSharedRepository.macs(), ticks, ::Triple),
        ) { (assistant, macs, now) ->
            val otto = macs.firstOrNull { mac -> mac.id == assistant?.macId }
            setState { copy(mac = otto?.toOttoMacItem(now = now, timeZone = timeZone())) }
        }
        observe(
            combine(ottoRepository.managers(), sessionSharedRepository.macs(), ticks, ::Triple),
        ) { (managers, macs, now) ->
            setState { copy(managers = managers.toOttoManagerItems(macs = macs, now = now, timeZone = timeZone())) }
        }
    }

    override fun Scope.onIntent(intent: OttoIntent) {
        when (intent) {
            OttoIntent.Interrupt -> command(done = Res.string.otto_stop_sent) { ottoRepository.interrupt() }
            OttoIntent.Renew -> command(done = Res.string.otto_renew_sent) { ottoRepository.renew() }
            OttoIntent.OpenManagers -> setState { copy(isChoosingManager = true) }
            OttoIntent.CloseManagers -> setState { copy(isChoosingManager = false) }
            is OttoIntent.ChooseManager -> chooseManager(macId = intent.macId)
        }
    }

    private fun Scope.chooseManager(macId: String) {
        setState { copy(isChoosingManager = false) }
        if (state.managers.any { manager -> manager.macId == macId && manager.isCurrent }) {
            return
        }
        launch { val _ = safeCall { ottoRepository.chooseManager(macId = macId) } }
    }

    /** A command to Otto's computer: a line says it went, or that it did not. */
    private fun Scope.command(
        done: StringResource,
        run: suspend () -> Unit,
    ) {
        launch {
            safeCall { run() }
                .onSuccess { emit(OttoEffect.Message(text = done.ui(), isError = false)) }
                .onFailure { emit(OttoEffect.Message(Res.string.otto_not_run.ui())) }
        }
    }
}

internal fun ticks(clock: Clock): Flow<Instant> {
    return flow {
        while (true) {
            emit(clock.now())
            delay(TICK)
        }
    }
}

private val PlaceKnownWithin = 3.seconds
private val TICK = 30.seconds
