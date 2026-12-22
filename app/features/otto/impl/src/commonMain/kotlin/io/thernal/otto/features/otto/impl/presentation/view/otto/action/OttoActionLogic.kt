package io.thernal.otto.features.otto.impl.presentation.view.otto.action

import io.thernal.otto.features.otto.impl.presentation.view.otto.action.contract.OttoActionIntent
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.contract.OttoActionState
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.mapper.toOttoActionBlockItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.mapper.toOttoActionItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.mapper.toOttoActionOutcomeItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionBlockItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionOutcomeItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionSheetItem
import io.thernal.otto.core.domain.safecall.safeCall
import io.thernal.otto.core.presentation.api.logic.Logic
import io.thernal.otto.core.presentation.api.store.scope.StoreScope
import io.thernal.otto.core.presentation.api.store.scope.launch
import io.thernal.otto.core.presentation.api.store.scope.observe
import io.thernal.otto.core.presentation.api.store.scope.setState
import io.thernal.otto.features.otto.impl.domain.model.OttoAction
import io.thernal.otto.features.otto.impl.domain.model.OttoActionBlock
import io.thernal.otto.features.otto.impl.domain.model.OttoActionOutcome
import io.thernal.otto.features.otto.impl.domain.model.blockAt
import io.thernal.otto.features.otto.impl.domain.model.invalidInputIds
import io.thernal.otto.features.otto.impl.domain.repository.OttoRepository
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds

/**
 * The action cards, with the time an open one has left — an open one past its time is expired — and
 * the sheet that runs one. Run sends the card as it was when the sheet opened — one that changed since is not run —
 * with no prompt: the phone's secure lock screen is the requirement, and a phone with none says so on the card.
 */
internal class OttoActionLogic(
    private val ottoRepository: OttoRepository,
    private val isRunAvailable: Boolean,
    private val clock: Clock = Clock.System,
) : Logic<OttoActionState, OttoActionIntent, Nothing> {
    private typealias Scope = StoreScope<OttoActionState, Nothing>

    /** The cards as last shown: what Run signs is one of these, never a later read. */
    private val shown = MutableStateFlow<List<OttoAction>>(emptyList())

    override fun Scope.onStart() {
        val cards = combine(
            ottoRepository.actions(),
            ticks(),
        ) { actions, now ->
            // Read with the clock: a lock set in the settings shows within a tick.
            Shown(
                actions = actions,
                now = now,
                isScreenLockSet = ottoRepository.isScreenLockSet(),
            )
        }
        observe(cards) { (actions, now, isScreenLockSet) ->
            shown.value = actions
            setState {
                val items = actions.associate { action ->
                    action.id to action.toOttoActionItem(
                        now = now,
                        isRunAvailable = isRunAvailable,
                        isScreenLockSet = isScreenLockSet,
                    )
                }
                copy(cards = items.toImmutableMap())
            }
        }
    }

    override fun Scope.onIntent(intent: OttoActionIntent) {
        when (intent) {
            is OttoActionIntent.Open -> open(id = intent.id)
            OttoActionIntent.Close -> setState { copy(sheet = null) }
            is OttoActionIntent.Input -> input(inputId = intent.inputId, value = intent.value)
            OttoActionIntent.Run -> run()
            OttoActionIntent.Decline -> send { action, _ -> ottoRepository.declineAction(action = action) }
        }
    }

    /**
     * A card the phone cannot vouch for opens all the same, for its owner to read what it runs and decline it: its sheet
     * offers no Run, and a Run would be refused here and in the repository.
     */
    private fun Scope.open(id: String) {
        val action = shown.value.firstOrNull { card -> card.id == id } ?: return
        val block = action.blockAt(now = now())
        val isOpening = block == null || block == OttoActionBlock.Unverified
        if (!isRunAvailable || !isOpening) {
            return
        }
        if (block == null && !ottoRepository.isScreenLockSet()) {
            // Taken off since the last tick: the cards say so now, not a Run that does nothing.
            setState {
                val told = cards.mapValues { (_, card) -> card.copy(isScreenLockSet = false) }
                copy(cards = told.toImmutableMap())
            }
            return
        }
        setState {
            copy(
                sheet = OttoActionSheetItem(
                    actionId = id,
                    digest = action.computedDigest,
                    values = persistentMapOf(),
                    invalid = action.invalidInputIds(given = emptyMap()).toImmutableSet(),
                    isSending = false,
                    outcome = null,
                ),
            )
        }
    }

    private fun Scope.input(
        inputId: String,
        value: String,
    ) {
        val sheet = state.sheet ?: return
        val action = shown.value.firstOrNull { card -> card.id == sheet.actionId } ?: return
        val values = (sheet.values + (inputId to value)).toImmutableMap()
        setState {
            copy(
                sheet = sheet.copy(
                    values = values,
                    invalid = action.invalidInputIds(given = values).toImmutableSet(),
                    outcome = null,
                ),
            )
        }
    }

    private fun Scope.run() {
        val sheet = state.sheet ?: return
        if (sheet.isSending) {
            return
        }
        val action = shown.value.firstOrNull { card -> card.id == sheet.actionId }
        val block = when {
            action == null -> OttoActionBlockItem.Closed
            action.computedDigest != sheet.digest -> OttoActionBlockItem.Changed
            sheet.invalid.isNotEmpty() -> OttoActionBlockItem.InvalidInput
            else -> action.blockAt(now = now())?.toOttoActionBlockItem()
        }
        if (action == null || block != null) {
            val outcome = block?.let { reason -> OttoActionOutcomeItem.Blocked(reason = reason) }
            setState { copy(sheet = sheet.copy(outcome = outcome)) }
            return
        }
        send { shownAction, sheet -> ottoRepository.runAction(action = shownAction, inputs = sheet.values) }
    }

    private fun Scope.send(command: suspend (OttoAction, OttoActionSheetItem) -> OttoActionOutcome) {
        val opened = state.sheet?.takeUnless { sheet -> sheet.isSending } ?: return
        val action = shown.value.firstOrNull { card -> card.id == opened.actionId } ?: return
        setState { copy(sheet = opened.copy(isSending = true, outcome = null)) }
        launch {
            val outcome = safeCall { command(action, opened) }
                .map { result -> result.toOttoActionOutcomeItem() }
                .getOrDefault(OttoActionOutcomeItem.NotSent)
            setState {
                val sheet = sheet?.takeIf { current -> current.actionId == opened.actionId }
                copy(sheet = sheet?.copy(isSending = false, outcome = outcome))
            }
        }
    }

    private fun now(): Long {
        return clock.now().toEpochMilliseconds()
    }

    /** The clock, as the cards change and every few seconds: an open card runs out of time by itself. */
    private fun ticks(): Flow<Long> {
        return flow {
            while (true) {
                emit(now())
                delay(TICK)
            }
        }
    }
}

/** One reading of what the cards show by: the cards, the clock, the phone's lock screen. */
private data class Shown(
    val actions: List<OttoAction>,
    val now: Long,
    val isScreenLockSet: Boolean,
)

private val TICK = 15.seconds
