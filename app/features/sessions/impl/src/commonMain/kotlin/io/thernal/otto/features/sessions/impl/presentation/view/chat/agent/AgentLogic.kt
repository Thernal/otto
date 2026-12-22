package io.thernal.otto.features.sessions.impl.presentation.view.chat.agent

import io.thernal.otto.core.domain.safecall.safeCall
import io.thernal.otto.core.presentation.api.logic.Logic
import io.thernal.otto.core.presentation.api.store.scope.StoreScope
import io.thernal.otto.core.presentation.api.store.scope.launch
import io.thernal.otto.core.presentation.api.store.scope.observeWhileSubscribed
import io.thernal.otto.core.presentation.api.store.scope.setState
import io.thernal.otto.core.presentation.api.string.ui
import io.thernal.otto.features.commands.api.domain.model.CommandName
import io.thernal.otto.features.commands.api.domain.model.CommandOutcome
import io.thernal.otto.features.commands.api.domain.repository.CommandSharedRepository
import io.thernal.otto.features.sessions.api.domain.model.SessionState
import io.thernal.otto.features.sessions.impl.domain.repository.SessionRepository
import io.thernal.otto.features.sessions.impl.presentation.view.chat.agent.contract.AgentEffect
import io.thernal.otto.features.sessions.impl.presentation.view.chat.agent.contract.AgentIntent
import io.thernal.otto.features.sessions.impl.presentation.view.chat.agent.contract.AgentState
import io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper.toChatError
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatConfirm
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.sessions_not_sent
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest

/**
 * What is done to the agent itself, not said to it: its info, moving its work to another account, clearing and closing
 * it once confirmed, and its screen,
 * which its computer is asked to write for as long as it is stuck and the chat is shown. Closing keeps the agents it
 * started running unless the owner closes them too.
 */
internal class AgentLogic(
    private val macId: String,
    private val sessionId: String,
    private val sessionRepository: SessionRepository,
    private val commandSharedRepository: CommandSharedRepository,
) : Logic<AgentState, AgentIntent, AgentEffect> {
    private typealias Scope = StoreScope<AgentState, AgentEffect>

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun Scope.onStart() {
        val isStuck = sessionRepository.sessions()
            .map { sessions ->
                sessions.any { session ->
                    session.macId == macId && session.id == sessionId && session.state == SessionState.Stuck
                }
            }
            .distinctUntilChanged()
        val screen = isStuck.flatMapLatest { stuck ->
            if (stuck) {
                sessionRepository.screen(macId = macId, sessionId = sessionId)
            } else {
                flowOf(null)
            }
        }
        observeWhileSubscribed(screen) { written -> setState { copy(screen = written?.text) } }
        val watches = isStuck.transformLatest { stuck ->
            while (stuck) {
                emit(Unit)
                delay(WatchEvery)
            }
        }
        observeWhileSubscribed(watches) { watch() }
    }

    override fun Scope.onIntent(intent: AgentIntent) {
        when (intent) {
            AgentIntent.ShowInfo -> setState { copy(isInfoShown = true) }

            AgentIntent.HideInfo -> setState { copy(isInfoShown = false) }

            AgentIntent.ShowSubagents -> setState { copy(isSubagentsShown = true) }

            AgentIntent.HideSubagents -> setState { copy(isSubagentsShown = false) }

            is AgentIntent.Toggle -> setState {
                copy(
                    toggledPoint = if (toggledPoint == intent.point) {
                        null
                    } else {
                        intent.point
                    },
                )
            }

            is AgentIntent.Ask -> ask(intent.confirm)

            is AgentIntent.ChooseChildren -> setState { copy(isClosingChildren = intent.isClosing) }

            is AgentIntent.Move -> move(intent.account)

            AgentIntent.Confirm -> confirm()

            AgentIntent.Dismiss -> setState { copy(confirm = null) }
        }
    }

    /** Closing is asked about with what the folder holds now, once its computer says. */
    private fun Scope.ask(confirm: ChatConfirm) {
        setState { copy(confirm = confirm, isClosingChildren = false, gitStatus = null) }
        if (confirm != ChatConfirm.Close) {
            return
        }
        launch {
            // Not read is not told: the question says what stays all the same.
            safeCall {
                commandSharedRepository.run(
                    macId = macId,
                    name = CommandName.GitStatus,
                    args = mapOf(SESSION_ID to sessionId),
                )
            }
                .onSuccess { outcome ->
                    if (outcome is CommandOutcome.Done) {
                        setState { copy(gitStatus = outcome.output?.takeIf { line -> line.isNotBlank() }) }
                    }
                }
        }
    }

    /** A watch not sent is not told: the next one follows, and the point keeps the lines it came with. */
    private suspend fun watch() {
        val _ = safeCall {
            commandSharedRepository.run(
                macId = macId,
                name = CommandName.ScreenWatch,
                args = mapOf(SESSION_ID to sessionId, COLS to SCREEN_COLS, VIA to VIA_PHONE),
            )
        }
    }

    /** The agent writes its handover first, so this takes minutes: the chat stays open and says where the work goes. */
    private fun Scope.move(account: String) {
        if (state.isBusy) {
            return
        }
        setState { copy(isInfoShown = false, isBusy = true, movingTo = account) }
        launch {
            safeCall {
                sessionRepository.moveAgent(macId = macId, sessionId = sessionId, account = account)
            }
                .onSuccess { moved -> emit(AgentEffect.Moved(sessionId = moved)) }
                .onFailure { failure ->
                    emit(AgentEffect.Failed(reason = failure.message?.ui() ?: Res.string.sessions_not_sent.ui()))
                }
            setState { copy(isBusy = false, movingTo = null) }
        }
    }

    private fun Scope.confirm() {
        val confirm = state.confirm ?: return
        if (state.isBusy) {
            return
        }
        // Keeping them is what the computer does unless told otherwise.
        val args = buildMap {
            put(SESSION_ID, sessionId)
            if (confirm == ChatConfirm.Close && state.isClosingChildren) {
                put(CHILDREN, CHILDREN_CLOSE)
            }
        }
        setState { copy(confirm = null, isBusy = true) }
        val (name, done) = when (confirm) {
            ChatConfirm.Clear -> CommandName.AgentClear to AgentEffect.Cleared
            ChatConfirm.Close -> CommandName.AgentClose to AgentEffect.Closed
        }
        launch {
            safeCall {
                commandSharedRepository.run(macId = macId, name = name, args = args)
            }
                .onSuccess { outcome ->
                    val error = outcome.toChatError()
                    emit(
                        if (error == null) {
                            done
                        } else {
                            AgentEffect.Failed(reason = error)
                        },
                    )
                }
                .onFailure { emit(AgentEffect.Failed(reason = Res.string.sessions_not_sent.ui())) }
            setState { copy(isBusy = false) }
        }
    }
}

/** A watcher repeats itself this often; the computer stops writing 20 seconds after the last. */
private val WatchEvery = 10.seconds

private const val SESSION_ID = "sessionId"
private const val COLS = "cols"
private const val VIA = "via"
private const val VIA_PHONE = "phone"
private const val CHILDREN = "children"
private const val CHILDREN_CLOSE = "close"

/** The width a phone reads a pane at. */
private const val SCREEN_COLS = "60"
