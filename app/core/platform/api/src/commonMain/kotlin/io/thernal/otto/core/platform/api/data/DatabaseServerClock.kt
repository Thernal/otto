package io.thernal.otto.core.platform.api.data

import io.thernal.otto.core.firebase.database.api.data.RealtimeDatabase
import io.thernal.otto.core.platform.api.domain.ServerClock
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull

/**
 * The device's clock corrected by `.info/serverTimeOffset`, which the database's SDK keeps; the device's own time
 * while that is not known.
 */
class DatabaseServerClock(
    private val realtimeDatabase: RealtimeDatabase,
    private val clock: Clock = Clock.System,
) : ServerClock {
    override suspend fun now(): Long {
        val offset = withTimeoutOrNull(OffsetWait) {
            realtimeDatabase.observe(path = OFFSET).catch { emit(null) }.firstOrNull()
        }
        val millis = (offset as? JsonPrimitive)?.doubleOrNull?.toLong() ?: 0L
        return clock.now().toEpochMilliseconds() + millis
    }
}

private val OffsetWait = 1.seconds

private const val OFFSET = ".info/serverTimeOffset"
