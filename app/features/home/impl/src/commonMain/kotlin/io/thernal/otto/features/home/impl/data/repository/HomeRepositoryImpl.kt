package io.thernal.otto.features.home.impl.data.repository

import io.thernal.otto.core.storage.api.data.KeyValueStore
import io.thernal.otto.core.storage.api.data.booleanKey
import io.thernal.otto.core.storage.api.data.longKey
import io.thernal.otto.core.storage.api.data.stringKey
import io.thernal.otto.features.home.impl.domain.repository.HomeRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class HomeRepositoryImpl(
    private val keyValueStore: KeyValueStore,
) : HomeRepository {
    override suspend fun isOpenedBefore(): Boolean {
        return keyValueStore.get(Opened) == true
    }

    override suspend fun setOpened() {
        keyValueStore.set(key = Opened, value = true)
    }

    override fun folded(): Flow<Set<String>> {
        return keyValueStore.observe(Folded).map { stored -> stored.toKeys() }
    }

    override suspend fun toggleFold(key: String) {
        val keys = folded().first()
        val next = if (key in keys) {
            keys - key
        } else {
            keys + key
        }
        keyValueStore.set(key = Folded, value = next.joinToString(separator = SEPARATOR))
    }

    override suspend fun setFolded(
        keys: Set<String>,
        isFolded: Boolean,
    ) {
        val stored = folded().first()
        val next = if (isFolded) {
            stored + keys
        } else {
            stored - keys
        }
        keyValueStore.set(key = Folded, value = next.joinToString(separator = SEPARATOR))
    }

    override fun folderNames(): Flow<Map<String, String>> {
        return keyValueStore.observe(FolderNames).map { stored -> stored.toNames() }
    }

    override suspend fun setFolderName(
        key: String,
        name: String?,
    ) {
        val names = folderNames().first()
        val next = if (name == null) {
            names - key
        } else {
            names + (key to name)
        }
        val lines = next.map { (folder, shown) -> "$folder$NAME_SEPARATOR$shown" }
        keyValueStore.set(key = FolderNames, value = lines.joinToString(separator = SEPARATOR))
    }

    override fun seenEventAt(): Flow<Long> {
        return keyValueStore.observe(SeenEventAt).map { at -> at ?: 0L }
    }

    override suspend fun setSeenEventAt(at: Long) {
        keyValueStore.set(key = SeenEventAt, value = at)
    }

    private fun String?.toKeys(): Set<String> {
        return this?.split(SEPARATOR)?.filter { key -> key.isNotEmpty() }?.toSet().orEmpty()
    }

    /** A line per folder: its key, a tab, its name. A key holds no tab, a name no line break. */
    private fun String?.toNames(): Map<String, String> {
        return this?.split(SEPARATOR)
            ?.mapNotNull { line ->
                val at = line.indexOf(NAME_SEPARATOR)
                if (at <= 0) {
                    null
                } else {
                    line.substring(startIndex = 0, endIndex = at) to line.substring(startIndex = at + 1)
                }
            }
            ?.toMap()
            .orEmpty()
    }
}

private val Opened = booleanKey("home_opened")
private val Folded = stringKey("home_folded")
private val SeenEventAt = longKey("home_seen_event_at")
private val FolderNames = stringKey("home_folder_names")
private const val SEPARATOR = "\n"
private const val NAME_SEPARATOR = '\t'
