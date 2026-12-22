package io.thernal.otto.core.platform.api.data

import io.thernal.otto.core.firebase.database.testing.FakeRealtimeDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive

class DatabaseServerClockTest {
    private val realtimeDatabase = FakeRealtimeDatabase()
    private val serverClock = DatabaseServerClock(
        realtimeDatabase = realtimeDatabase,
        clock = object : Clock {
            override fun now(): Instant {
                return Instant.fromEpochMilliseconds(DEVICE_NOW)
            }
        },
    )

    @Test
    fun `the server's offset corrects the device's clock`() = runTest {
        realtimeDatabase.set(".info/serverTimeOffset", JsonPrimitive(-90_000.0))

        assertEquals(DEVICE_NOW - 90_000, serverClock.now())
    }

    @Test
    fun `with no offset the device's time stands`() = runTest {
        assertEquals(DEVICE_NOW, serverClock.now())
    }
}

private const val DEVICE_NOW = 1_700_000_000_000L
