package io.thernal.otto.features.sessions.impl.data.repository

import io.thernal.otto.features.sessions.api.domain.model.AgentScreen
import io.thernal.otto.features.sessions.impl.domain.repository.LastScreenRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

class LastScreenRepositoryImpl : LastScreenRepository {
    /** By session, the last seen last. */
    private val screens = MutableStateFlow<Map<String, AgentScreen>>(emptyMap())
    private val size = MutableStateFlow<Pair<Int, Int>?>(null)

    override fun screen(sessionId: String): AgentScreen? {
        return screens.value[sessionId]
    }

    override fun keep(screen: AgentScreen) {
        screens.update { kept ->
            (kept - screen.sessionId).toList().takeLast(KEPT_MOST - 1).toMap() + (screen.sessionId to screen)
        }
    }

    override fun size(): Pair<Int, Int>? {
        return size.value
    }

    override fun keepSize(
        cols: Int,
        rows: Int,
    ) {
        size.value = cols to rows
    }
}

/** A frame is 32 KB at most. */
private const val KEPT_MOST = 24
