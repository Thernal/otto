package io.thernal.otto.features.sessions.impl.presentation.view.closed

import io.thernal.otto.core.domain.safecall.safeCall
import io.thernal.otto.core.presentation.api.logic.Logic
import io.thernal.otto.core.presentation.api.store.scope.StoreScope
import io.thernal.otto.core.presentation.api.store.scope.launch
import io.thernal.otto.core.presentation.api.store.scope.setState
import io.thernal.otto.features.sessions.api.domain.model.ArchivedAgent
import io.thernal.otto.features.sessions.impl.domain.repository.SessionRepository
import io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper.toChatMessageItems
import io.thernal.otto.features.sessions.impl.presentation.view.closed.contract.ClosedChatIntent
import io.thernal.otto.features.sessions.impl.presentation.view.closed.contract.ClosedChatState
import kotlinx.collections.immutable.toImmutableList
import kotlinx.datetime.TimeZone

/** A closed agent's chat, read page by page from the archive of its computer (`archiveOpen`). */
internal class ClosedChatLogic(
    private val agent: ArchivedAgent,
    private val sessionRepository: SessionRepository,
    private val timeZone: () -> TimeZone = TimeZone::currentSystemDefault,
) : Logic<ClosedChatState, ClosedChatIntent, Nothing> {
    private typealias Scope = StoreScope<ClosedChatState, Nothing>

    override fun Scope.onStart() {
        read(before = null)
    }

    override fun Scope.onIntent(intent: ClosedChatIntent) {
        when (intent) {
            ClosedChatIntent.LoadEarlier -> state.before?.let { before -> read(before = before) }
            ClosedChatIntent.Reload -> read(before = null)
        }
    }

    private fun Scope.read(before: String?) {
        if (state.isLoading) {
            return
        }
        setState { copy(isLoading = true, problem = null) }
        launch {
            safeCall {
                sessionRepository.archivedHistory(macId = agent.macId, sessionId = agent.sessionId, before = before)
            }
                .onSuccess { page ->
                    val read = page.messages.toChatMessageItems(timeZone = timeZone())
                    setState {
                        val known = read.map { message -> message.id }.toSet()
                        copy(
                            messages = if (before == null) {
                                read.toImmutableList()
                            } else {
                                (read + messages.filterNot { message -> message.id in known }).toImmutableList()
                            },
                            before = page.before,
                            isLoaded = true,
                        )
                    }
                }
                .onFailure { error -> setState { copy(problem = error.message.orEmpty()) } }
            setState { copy(isLoading = false) }
        }
    }
}
