package io.thernal.otto.features.sessions.impl.presentation.view.newagent.folder

import io.thernal.otto.core.domain.safecall.safeCall
import io.thernal.otto.core.presentation.api.logic.Logic
import io.thernal.otto.core.presentation.api.store.scope.StoreScope
import io.thernal.otto.core.presentation.api.store.scope.launch
import io.thernal.otto.core.presentation.api.store.scope.setState
import io.thernal.otto.core.presentation.api.string.ui
import io.thernal.otto.features.sessions.impl.domain.repository.SessionRepository
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.folder.contract.NewAgentFoldersEffect
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.folder.contract.NewAgentFoldersIntent
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.folder.contract.NewAgentFoldersState
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.sessions_not_sent

/** Looks through a computer's folders a level at a time, and says which one the new agent works in. */
internal class NewAgentFoldersLogic(
    private val sessionRepository: SessionRepository,
) : Logic<NewAgentFoldersState, NewAgentFoldersIntent, NewAgentFoldersEffect> {
    private typealias Scope = StoreScope<NewAgentFoldersState, NewAgentFoldersEffect>

    private var asked: Asked? = null

    override fun Scope.onIntent(intent: NewAgentFoldersIntent) {
        when (intent) {
            is NewAgentFoldersIntent.Open -> {
                setState { NewAgentFoldersState(macId = intent.macId) }
                read(path = null)
            }

            is NewAgentFoldersIntent.Enter -> state.folders?.let { shown -> read(path = shown.path.child(intent.name)) }

            NewAgentFoldersIntent.Up -> {
                val parent = state.folders?.parent
                if (parent == null) {
                    close()
                } else {
                    read(path = parent)
                }
            }

            NewAgentFoldersIntent.Retry -> read(path = asked?.path)

            is NewAgentFoldersIntent.Name -> setState { copy(name = intent.text) }

            NewAgentFoldersIntent.Choose -> state.folders?.let { shown -> choose(path = shown.path, isNew = false) }

            NewAgentFoldersIntent.Create -> state.folders?.takeIf { state.canCreate }?.let { shown ->
                choose(path = shown.path.child(state.name.trim()), isNew = true)
            }

            NewAgentFoldersIntent.Close -> close()
        }
    }

    /** The last one asked for is shown, whichever answers first. */
    private fun Scope.read(path: String?) {
        val macId = state.macId ?: return
        val ask = Asked(path = path)
        asked = ask
        setState { copy(isReading = true, reason = null) }
        launch {
            val result = safeCall { sessionRepository.folders(macId = macId, path = path) }
            if (asked === ask) {
                result
                    .onSuccess { folders -> setState { copy(folders = folders, isReading = false) } }
                    .onFailure { error ->
                        val reason = error.message?.ui() ?: Res.string.sessions_not_sent.ui()
                        setState { copy(isReading = false, reason = reason) }
                    }
            }
        }
    }

    private fun Scope.choose(
        path: String,
        isNew: Boolean,
    ) {
        close()
        emit(NewAgentFoldersEffect.Chosen(path = path, isNew = isNew))
    }

    private fun Scope.close() {
        asked = null
        setState { NewAgentFoldersState() }
    }

    private class Asked(val path: String?)
}

private fun String.child(name: String): String {
    return trimEnd('/') + "/" + name
}
