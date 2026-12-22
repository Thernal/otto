package io.thernal.otto.features.otto.impl.data.source

import io.thernal.otto.core.storage.api.data.KeyValueStore
import io.thernal.otto.core.storage.api.data.booleanKey
import io.thernal.otto.core.storage.api.data.longKey
import io.thernal.otto.core.storage.api.data.stringKey
import io.thernal.otto.features.otto.impl.data.mapper.toOttoProfile
import io.thernal.otto.features.otto.impl.data.mapper.toWire
import io.thernal.otto.features.otto.impl.domain.model.OttoProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** The profile whose chat is shown, the Mac Otto runs on, and whether the history on Otto's Mac was fetched. */
class OttoLocalDataSource(
    private val keyValueStore: KeyValueStore,
) {
    fun profile(): Flow<OttoProfile> {
        return keyValueStore.observe(Profile).map { wire -> wire.toOttoProfile() }
    }

    suspend fun setProfile(profile: OttoProfile) {
        keyValueStore.set(key = Profile, value = profile.toWire())
    }

    /** Kept for the notifications, which may come before the database is reachable. */
    fun keptOttoMacId(): Flow<String?> {
        return keyValueStore.observe(OttoMacId)
    }

    suspend fun ottoMacId(): String? {
        return keyValueStore.get(OttoMacId)
    }

    suspend fun setOttoMacId(macId: String) {
        keyValueStore.set(key = OttoMacId, value = macId)
    }

    suspend fun isHistoryFetched(): Boolean {
        return keyValueStore.get(HistoryFetched) == true
    }

    suspend fun setHistoryFetched() {
        keyValueStore.set(key = HistoryFetched, value = true)
    }

    /** The moment unread counting began — [now] the first time asked, so what came before is not unread. */
    suspend fun unreadSince(now: Long): Long {
        val since = keyValueStore.get(UnreadSince)
        if (since != null) {
            return since
        }
        keyValueStore.set(key = UnreadSince, value = now)
        return now
    }
}

// A new key: the one the mode filter used (`otto_mode`) is ignored, so the app opens on the personal chat.
private val Profile = stringKey("otto_profile")
private val HistoryFetched = booleanKey("otto_history_fetched")
private val OttoMacId = stringKey("otto_mac_id")
private val UnreadSince = longKey("otto_unread_since")
