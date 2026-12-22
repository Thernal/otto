package io.thernal.otto.features.sessions.impl.data.repository

import dev.mokkery.mock
import io.thernal.otto.core.firebase.database.testing.FakeRealtimeDatabase
import io.thernal.otto.features.commands.api.domain.repository.CommandSharedRepository
import io.thernal.otto.features.sessions.api.domain.model.ResourceHolder
import io.thernal.otto.features.sessions.impl.data.source.FakeHistoryLocalDataSource
import io.thernal.otto.features.sessions.impl.data.source.SessionRemoteDataSourceImpl
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class SessionRepositoryImplTest {
    private val realtimeDatabase = FakeRealtimeDatabase()
    private val sessionRepository = SessionRepositoryImpl(
        sessionRemoteDataSource = SessionRemoteDataSourceImpl(realtimeDatabase = realtimeDatabase),
        commandSharedRepository = mock<CommandSharedRepository>(),
        historyLocalDataSource = FakeHistoryLocalDataSource(),
    )

    @Test
    fun `resources are read from every Mac that has the node`() = runTest {
        realtimeDatabase.set(
            "resources/mac-b",
            buildJsonObject {
                putJsonObject("build") {
                    put("waiting", 2)
                }
                put("updatedAt", 2)
            },
        )
        realtimeDatabase.set(
            "resources/mac-a",
            buildJsonObject {
                putJsonObject("android") {
                    putJsonObject("holder") {
                        put("taskId", "-t1")
                        put("label", "Shopfront")
                    }
                    put("since", 1)
                    put("waiting", 1)
                }
                put("updatedAt", 1)
            },
        )

        val resources = sessionRepository.resources().first()

        assertEquals(listOf("mac-a", "mac-b"), resources.map { machine -> machine.macId })
        assertEquals(ResourceHolder(taskId = "-t1", label = "Shopfront"), resources[0].android.holder)
        assertEquals(1, resources[0].android.waiting)
        assertEquals(null, resources[0].ios.holder)
        assertEquals(2, resources[1].build.waiting)
    }

    @Test
    fun `a screen refused at first is read once the rules allow it`() = runTest {
        realtimeDatabase.deny("screens")
        val seen = mutableListOf<String?>()
        backgroundScope.launch {
            sessionRepository.screen(macId = "mac-a", sessionId = "s1").collect { screen -> seen += screen?.text }
        }
        runCurrent()

        realtimeDatabase.allow("screens")
        realtimeDatabase.set(
            "screens/mac-a/s1",
            buildJsonObject {
                put("text", "$ make")
                put("cols", 60)
                put("rows", 1)
                put("at", 1)
            },
        )
        advanceTimeBy(31.seconds)
        runCurrent()

        assertEquals("$ make", seen.last())
    }

    @Test
    fun `no node reads as no Mac`() = runTest {
        assertEquals(emptyList(), sessionRepository.resources().first())
    }
}
