package io.thernal.otto.features.home.impl.data.repository

import io.thernal.otto.core.storage.api.data.KeyValueStore
import io.thernal.otto.core.storage.api.data.stringKey
import io.thernal.otto.features.home.impl.domain.repository.HomeRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class HomeRepositoryImpl(
    private val keyValueStore: KeyValueStore,
) : HomeRepository {
    override fun unfolded(): Flow<Set<String>> {
        return keyValueStore.observe(Unfolded).map { stored -> stored.toKeys() }
    }

    override suspend fun toggleFold(key: String) {
        val keys = unfolded().first()
        val next = if (key in keys) {
            keys - key
        } else {
            keys + key
        }
        keyValueStore.set(key = Unfolded, value = next.joinToString(separator = SEPARATOR))
    }

    private fun String?.toKeys(): Set<String> {
        return this?.split(SEPARATOR)?.filter { key -> key.isNotEmpty() }?.toSet().orEmpty()
    }
}

private val Unfolded = stringKey("home_unfolded")

private const val SEPARATOR = "\n"
