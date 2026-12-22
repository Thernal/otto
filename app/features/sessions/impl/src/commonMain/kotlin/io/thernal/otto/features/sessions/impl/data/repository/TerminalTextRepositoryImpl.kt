package io.thernal.otto.features.sessions.impl.data.repository

import io.thernal.otto.core.storage.api.data.KeyValueStore
import io.thernal.otto.core.storage.api.data.stringKey
import io.thernal.otto.features.sessions.impl.domain.repository.TerminalTextRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class TerminalTextRepositoryImpl(
    private val keyValueStore: KeyValueStore,
) : TerminalTextRepository {
    override fun size(): Flow<Float?> {
        return keyValueStore.observe(Size).map { stored -> stored?.toFloatOrNull() }
    }

    override suspend fun setSize(size: Float) {
        keyValueStore.set(key = Size, value = size.toString())
    }
}

private val Size = stringKey("sessions_terminal_text_size")
