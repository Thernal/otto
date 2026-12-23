package io.thernal.otto.features.commands.impl.data.repository

import io.thernal.otto.core.firebase.database.testing.FakeRealtimeDatabase
import io.thernal.otto.features.auth.api.domain.model.MacPin
import io.thernal.otto.features.auth.api.domain.repository.AuthSharedRepository
import io.thernal.otto.features.commands.api.domain.model.CommandName
import io.thernal.otto.features.commands.api.domain.model.CommandOutcome
import io.thernal.otto.features.commands.impl.data.source.CommandRemoteDataSourceImpl
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

class CommandRepositoryImplTest {
    private val realtimeDatabase = FakeRealtimeDatabase()
    private val signed = mutableListOf<String>()

    /** How long each signature takes, the first ones. */
    private val signing = ArrayDeque<Duration>()
    private val commandRepository = CommandRepositoryImpl(
        authSharedRepository = object : AuthSharedRepository {
            override suspend fun signOut() {}

            override fun pairedDeviceId(): Flow<String?> {
                return flowOf(DEVICE_ID)
            }

            override suspend fun sign(text: String): String {
                delay(signing.removeFirstOrNull() ?: Duration.ZERO)
                signed += text
                return SIGNATURE
            }

            override fun macPins(): Flow<Map<String, MacPin>> {
                return flowOf(emptyMap())
            }
        },
        commandRemoteDataSource = CommandRemoteDataSourceImpl(realtimeDatabase = realtimeDatabase),
        clock = object : Clock {
            override fun now(): Instant {
                return Instant.fromEpochMilliseconds(ISSUED_AT)
            }
        },
    )

    @Test
    fun `a command is signed and sent and ends with the Mac's result which is then removed`() = runTest {
        val outcome = async {
            commandRepository.run(macId = MAC_ID, name = CommandName.GitStatus, args = mapOf("sessionId" to "s1"))
        }
        runCurrent()

        assertEquals(
            listOf(
                """{"args":{"sessionId":"s1"},"deviceId":"$DEVICE_ID","expiresAt":1793000300000,""" +
                    """"issuedAt":1793000000000,"macId":"$MAC_ID","name":"gitStatus"}""",
            ),
            signed,
        )
        assertEquals(JsonPrimitive(SIGNATURE), realtimeDatabase.get("commands/$MAC_ID/$COMMAND_ID/signature"))

        realtimeDatabase.set("results/$COMMAND_ID", result(state = "running"))
        runCurrent()
        realtimeDatabase.set("results/$COMMAND_ID", result(state = "done", output = "main · clean"))

        assertEquals(CommandOutcome.Done(output = "main · clean", at = ISSUED_AT), outcome.await())
        assertNull(realtimeDatabase.get("results/$COMMAND_ID"))
    }

    @Test
    fun `a command no Mac takes is withdrawn and unanswered`() = runTest {
        val outcome = async { commandRepository.run(macId = MAC_ID, name = CommandName.MacStatus, args = emptyMap()) }
        runCurrent()

        advanceTimeBy(31.seconds)
        assertNull(realtimeDatabase.get("commands/$MAC_ID/$COMMAND_ID"))
        advanceTimeBy(5.seconds)

        assertEquals(CommandOutcome.Unanswered, outcome.await())
    }

    @Test
    fun `a command that ends at once is heard with no running before it`() = runTest {
        val outcome = async { commandRepository.run(macId = MAC_ID, name = CommandName.AgentInput, args = emptyMap()) }
        realtimeDatabase.set("results/$COMMAND_ID", result(state = "done"))

        assertEquals(CommandOutcome.Done(output = null, at = ISSUED_AT), outcome.await())
        assertNull(realtimeDatabase.get("results/$COMMAND_ID"))
    }

    @Test
    fun `commands go in the order they were given, none waiting for the end of another`() = runTest {
        signing += listOf(80.milliseconds, 5.milliseconds)
        listOf("a", "b", "c").forEach { text ->
            backgroundScope.launch {
                commandRepository.run(macId = MAC_ID, name = CommandName.AgentInput, args = mapOf("text" to text))
            }
        }
        advanceTimeBy(100.milliseconds)

        val written = realtimeDatabase.get("commands/$MAC_ID")?.jsonObject.orEmpty()
        val texts = written.entries.sortedBy { (id, _) -> id }.map { (_, command) ->
            command.jsonObject.getValue("args").jsonObject.getValue("text").jsonPrimitive.content
        }
        assertEquals(listOf("a", "b", "c"), texts)
    }

    @Test
    fun `a command the Mac took as it was withdrawn ends with its result`() = runTest {
        val outcome = async { commandRepository.run(macId = MAC_ID, name = CommandName.MacStatus, args = emptyMap()) }
        runCurrent()

        advanceTimeBy(31.seconds)
        realtimeDatabase.set("results/$COMMAND_ID", result(state = "running"))
        runCurrent()
        realtimeDatabase.set("results/$COMMAND_ID", result(state = "done", output = "up 3 days"))

        assertEquals(CommandOutcome.Done(output = "up 3 days", at = ISSUED_AT), outcome.await())
    }

    @Test
    fun `a command with a list in its args is signed and written with it nested`() = runTest {
        val args = buildJsonObject {
            put("askId", "-ask")
            put("answers", buildJsonArray { add("dev, prod") })
        }
        val outcome = async { commandRepository.runJson(macId = MAC_ID, name = CommandName.AskAnswer, args = args) }
        runCurrent()

        assertEquals(
            listOf(
                """{"args":{"answers":["dev, prod"],"askId":"-ask"},""" +
                    """"deviceId":"$DEVICE_ID","expiresAt":1793000300000,"issuedAt":1793000000000,""" +
                    """"macId":"$MAC_ID","name":"askAnswer"}""",
            ),
            signed,
        )
        assertEquals(args, realtimeDatabase.get("commands/$MAC_ID/$COMMAND_ID/args"))

        realtimeDatabase.set("results/$COMMAND_ID", result(state = "done"))
        assertEquals(CommandOutcome.Done(output = null, at = ISSUED_AT), outcome.await())
    }
}

private fun result(
    state: String,
    output: String? = null,
): JsonObject {
    return buildJsonObject {
        put("state", state)
        output?.let { put("output", it) }
        put("updatedAt", ISSUED_AT)
    }
}

private const val MAC_ID = "-mac"
private const val DEVICE_ID = "-device"
private const val COMMAND_ID = "-key00000001"
private const val SIGNATURE = "c2ln"
private const val ISSUED_AT = 1_793_000_000_000L
