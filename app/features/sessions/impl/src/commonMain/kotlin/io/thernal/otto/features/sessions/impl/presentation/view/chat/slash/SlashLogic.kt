package io.thernal.otto.features.sessions.impl.presentation.view.chat.slash

import io.thernal.otto.core.domain.safecall.safeCall
import io.thernal.otto.core.presentation.api.logic.Logic
import io.thernal.otto.core.presentation.api.store.scope.StoreScope
import io.thernal.otto.core.presentation.api.store.scope.launch
import io.thernal.otto.core.presentation.api.store.scope.setState
import io.thernal.otto.features.sessions.impl.domain.repository.SlashCommandRepository
import io.thernal.otto.features.sessions.impl.presentation.view.chat.slash.contract.SlashEffect
import io.thernal.otto.features.sessions.impl.presentation.view.chat.slash.contract.SlashIntent
import io.thernal.otto.features.sessions.impl.presentation.view.chat.slash.contract.SlashState
import kotlinx.collections.immutable.toImmutableList

/**
 * The session's slash commands, read once `/` is first typed — what the phone read before at once, then the
 * computer's — and asked again at the next `/` when the computer did not answer. One chosen goes into the draft, a
 * space after it when it takes more.
 */
internal class SlashLogic(
    private val macId: String,
    private val sessionId: String,
    private val slashCommandRepository: SlashCommandRepository,
) : Logic<SlashState, SlashIntent, SlashEffect> {
    private typealias Scope = StoreScope<SlashState, SlashEffect>

    override fun Scope.onIntent(intent: SlashIntent) {
        when (intent) {
            SlashIntent.Ask -> ask()
            is SlashIntent.Choose -> choose(name = intent.name)
        }
    }

    private fun Scope.ask() {
        if (state.isAsked) {
            return
        }
        setState { copy(isAsked = true) }
        launch {
            val read = safeCall {
                slashCommandRepository.slashCommands(macId = macId, sessionId = sessionId).collect { menu ->
                    setState { copy(commands = menu.toImmutableList()) }
                }
            }
            if (read.isFailure) {
                setState { copy(isAsked = false) }
            }
        }
    }

    private fun Scope.choose(name: String) {
        val command = state.commands.firstOrNull { command -> command.name == name } ?: return
        val typed = "/" + command.name
        emit(
            SlashEffect.Chosen(
                draft = if (command.args != null) {
                    "$typed "
                } else {
                    typed
                },
            ),
        )
    }
}
