package io.thernal.otto.features.otto.impl.data.repository

import io.thernal.otto.core.domain.failure.Failure
import io.thernal.otto.core.firebase.database.testing.FakeRealtimeDatabase
import io.thernal.otto.core.protocol.ChatHistoryDto
import io.thernal.otto.core.protocol.ProtocolJson
import io.thernal.otto.core.storage.testing.FakeKeyValueStore
import io.thernal.otto.features.auth.api.domain.model.MacPin
import io.thernal.otto.features.auth.api.domain.repository.AuthSharedRepository
import io.thernal.otto.features.commands.api.domain.model.CommandName
import io.thernal.otto.features.commands.api.domain.model.CommandOutcome
import io.thernal.otto.features.commands.api.domain.repository.CommandSharedRepository
import io.thernal.otto.features.otto.impl.OttoFixtures
import io.thernal.otto.features.otto.impl.data.mapper.toOttoMessageEntity
import io.thernal.otto.features.otto.impl.data.source.FakeOttoDao
import io.thernal.otto.features.otto.impl.data.source.OttoLocalDataSource
import io.thernal.otto.features.otto.impl.data.source.OttoRemoteDataSourceImpl
import io.thernal.otto.features.otto.impl.domain.model.OttoActionBlock
import io.thernal.otto.features.otto.impl.domain.model.OttoActionOutcome
import io.thernal.otto.features.otto.impl.domain.model.OttoActionState
import io.thernal.otto.features.otto.impl.domain.model.OttoActionTrust
import io.thernal.otto.features.otto.impl.domain.model.OttoSayCommand
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

class OttoRepositoryImplActionsTest {
    private val realtimeDatabase = FakeRealtimeDatabase()
    private val ottoDao = FakeOttoDao()
    private var isScreenLockSet = true
    private val sent = mutableListOf<Triple<String, CommandName, JsonObject>>()
    private var outcome: CommandOutcome = CommandOutcome.Done(output = null)
    private var now = NOW
    private val pins = MutableStateFlow(
        mapOf(OttoFixtures.OTTO_MAC to OttoFixtures.pin(), OTHER_MAC to OttoFixtures.pin()),
    )
    private val ottoRepository = OttoRepositoryImpl(
        authSharedRepository = object : AuthSharedRepository {
            override suspend fun signOut() {}

            override fun pairedDeviceId(): Flow<String?> {
                return MutableStateFlow(DEVICE_ID)
            }

            override suspend fun sign(text: String): String {
                error("not signed in this test")
            }

            override fun macPins(): Flow<Map<String, MacPin>> {
                return pins
            }
        },
        commandSharedRepository = object : CommandSharedRepository {
            override suspend fun run(
                macId: String,
                name: CommandName,
                args: Map<String, String>,
            ): CommandOutcome {
                val json = JsonObject(args.mapValues { (_, value) -> JsonPrimitive(value) })
                return runJson(macId = macId, name = name, args = json)
            }

            override suspend fun runJson(
                macId: String,
                name: CommandName,
                args: JsonObject,
            ): CommandOutcome {
                sent += Triple(macId, name, args)
                return outcome
            }
        },
        ottoRemoteDataSource = OttoRemoteDataSourceImpl(realtimeDatabase = realtimeDatabase),
        ottoLocalDataSource = OttoLocalDataSource(keyValueStore = FakeKeyValueStore()),
        ottoDao = ottoDao,
        screenLock = { isScreenLockSet },
        signatureVerifier = OttoFixtures.verifier,
        uriReader = { error("no file is read in this test") },
        clock = object : Clock {
            override fun now(): Instant {
                return Instant.fromEpochMilliseconds(now)
            }
        },
    )

    @Test
    fun `a key's command goes to its own computer with its args`() = runTest {
        val command = OttoSayCommand(name = "agentAnswer", macId = OTHER_MAC, args = mapOf("choice" to "Yes"))

        ottoRepository.runSayCommand(command = command)

        val args = JsonObject(mapOf("choice" to JsonPrimitive("Yes")))
        assertEquals(listOf(Triple(OTHER_MAC, CommandName.AgentAnswer, args)), sent.toList())
    }

    @Test
    fun `a command a key may not send is not sent`() = runTest {
        val command = OttoSayCommand(name = "deviceUnpair", macId = OTHER_MAC, args = emptyMap())

        assertFailsWith<Failure> { ottoRepository.runSayCommand(command = command) }

        assertTrue(sent.isEmpty())
    }

    @Test
    fun `a key's command the computer did not run throws`() = runTest {
        outcome = CommandOutcome.Unanswered
        val command = OttoSayCommand(name = "tell", macId = OTHER_MAC, args = emptyMap())

        assertFailsWith<Failure> { ottoRepository.runSayCommand(command = command) }
    }

    @Test
    fun `a card on the node is kept with its state and stays after the Mac sweeps the node`() = runTest {
        realtimeDatabase.set("actions/-a1", card(state = "open"))

        backgroundScope.launch { ottoRepository.sync() }
        runCurrent()
        realtimeDatabase.set("actions/-a1", card(state = "done", result = """{"exitCode":0,"output":"ok","at":9}"""))
        runCurrent()
        realtimeDatabase.remove("actions/-a1")
        runCurrent()

        val kept = ottoRepository.actions().first().single()
        assertEquals("-a1", kept.id)
        assertEquals(OttoActionState.Done, kept.state)
        assertEquals("ok", kept.result?.output)
    }

    @Test
    fun `the inbox message and the history entry of a card keep its id`() = runTest {
        realtimeDatabase.set("assistant", assistant())
        realtimeDatabase.set("inbox/$DEVICE_ID/-m1", inboxMessage(actionId = "-a1"))
        backgroundScope.launch { ottoRepository.sync() }
        runCurrent()
        val history = ProtocolJson.decodeFromString(deserializer = ChatHistoryDto.serializer(), string = HISTORY)
        ottoDao.insertMessages(history.messages.map { entry -> entry.toOttoMessageEntity() })

        val ids = ottoRepository.messages(limit = 10, taskId = null).first()
            .associate { message -> message.id to message.actionId }
        assertEquals("-a1", ids["1793100000123-0000"])
        assertEquals("-a2", ids["1-0000"])
    }

    @Test
    fun `Run signs the phone's own digest with the inputs and goes to the card's Mac`() = runTest {
        val action = OttoFixtures.action(macId = OTHER_MAC)

        val result = ottoRepository.runAction(action = action, inputs = mapOf("version" to "2.4.0", "notes" to "Fixes"))

        assertEquals(OttoActionOutcome.Taken, result)
        val (macId, name, args) = sent.single()
        assertEquals(OTHER_MAC, macId)
        assertEquals(CommandName.RunAction, name)
        assertEquals(JsonPrimitive(action.computedDigest), args["digest"])
        assertEquals(JsonPrimitive("-action"), args["actionId"])
        assertEquals(
            buildJsonObject {
                put("version", "2.4.0")
                put("notes", "Fixes")
            },
            args["inputs"],
        )
    }

    @Test
    fun `Run sends the digest of what the card is and not the field the node carries`() = runTest {
        val action = OttoFixtures.action().copy(computedDigest = "stale")

        ottoRepository.runAction(action = action, inputs = mapOf("version" to "2.4.0", "notes" to "Fixes"))

        assertEquals(JsonPrimitive(OttoFixtures.action().computedDigest), sent.single().third["digest"])
    }

    @Test
    fun `a card with no inputs is run without an inputs object`() = runTest {
        val action = OttoFixtures.action(inputs = emptyList(), run = OttoFixtures.tagRun().copy(args = emptyList()))

        ottoRepository.runAction(action = action, inputs = emptyMap())

        assertNull(sent.single().third["inputs"])
    }

    @Test
    fun `nothing is sent from a phone with no screen lock and the card goes once one is set`() = runTest {
        val action = OttoFixtures.action()
        isScreenLockSet = false

        assertFalse(ottoRepository.isScreenLockSet())
        val refused = ottoRepository.runAction(action = action, inputs = filled())
        assertEquals(OttoActionOutcome.Blocked(OttoActionBlock.NoScreenLock), refused)
        assertEquals(0, sent.size)

        isScreenLockSet = true
        assertEquals(OttoActionOutcome.Taken, ottoRepository.runAction(action = action, inputs = filled()))
        assertEquals(1, sent.size)
    }

    @Test
    fun `an expired card is not sent`() = runTest {
        now = EXPIRES_AT
        val action = OttoFixtures.action(expiresAt = EXPIRES_AT)

        val result = ottoRepository.runAction(action = action, inputs = filled())

        assertEquals(OttoActionOutcome.Blocked(OttoActionBlock.Expired), result)
        assertEquals(0, sent.size)
    }

    @Test
    fun `a card whose digest is not the phone's is not sent`() = runTest {
        val action = OttoFixtures.action(digest = "0".repeat(DIGEST_LENGTH))

        val result = ottoRepository.runAction(action = action, inputs = filled())

        assertEquals(OttoActionOutcome.Blocked(OttoActionBlock.DigestMismatch), result)
        assertEquals(0, sent.size)
    }

    @Test
    fun `a card changed after its digest was written is not sent`() = runTest {
        val honest = OttoFixtures.action()
        val action = honest.copy(run = honest.run.copy(cwd = "~/Documents"))

        val result = ottoRepository.runAction(action = action, inputs = filled())

        assertEquals(OttoActionOutcome.Blocked(OttoActionBlock.DigestMismatch), result)
    }

    @Test
    fun `a card that is not open is not sent`() = runTest {
        for (state in listOf(OttoActionState.Running, OttoActionState.Done, OttoActionState.Declined)) {
            val result = ottoRepository.runAction(action = OttoFixtures.action(state = state), inputs = filled())

            assertEquals(OttoActionOutcome.Blocked(OttoActionBlock.Closed), result, state.name)
        }
        assertEquals(0, sent.size)
    }

    @Test
    fun `inputs that are not as the card asks are not sent`() = runTest {
        val action = OttoFixtures.action()

        assertEquals(
            OttoActionOutcome.Blocked(OttoActionBlock.InvalidInput),
            ottoRepository.runAction(action = action, inputs = mapOf("version" to "2.4.0")),
        )
        assertEquals(
            OttoActionOutcome.Blocked(OttoActionBlock.InvalidInput),
            ottoRepository.runAction(action = action, inputs = mapOf("version" to "2.4.0", "notes" to "Other")),
        )
        val tooLong = mapOf("version" to "v".repeat(TEXT_OVER), "notes" to "Fixes")
        assertEquals(
            OttoActionOutcome.Blocked(OttoActionBlock.InvalidInput),
            ottoRepository.runAction(action = action, inputs = tooLong),
        )
        assertEquals(0, sent.size)
    }

    @Test
    fun `the Mac's refusal and its silence are told`() = runTest {
        outcome = CommandOutcome.Rejected(error = "the card is not the one the phone shows")
        assertEquals(
            OttoActionOutcome.Refused(error = "the card is not the one the phone shows"),
            ottoRepository.runAction(action = OttoFixtures.action(), inputs = filled()),
        )

        outcome = CommandOutcome.Unanswered
        assertEquals(
            OttoActionOutcome.Unanswered,
            ottoRepository.runAction(action = OttoFixtures.action(), inputs = filled()),
        )
    }

    @Test
    fun `each card is checked against the pin for its Mac and a new pin shows at once`() = runTest {
        realtimeDatabase.set("actions/-a1", card(state = "open", isSigned = true))
        realtimeDatabase.set("actions/-a2", card(state = "open", macId = OTHER_MAC, isSigned = true))
        realtimeDatabase.set("actions/-a3", card(state = "open"))
        pins.value = mapOf(MAC_ID to OttoFixtures.pin())
        backgroundScope.launch { ottoRepository.sync() }
        runCurrent()

        val trust = ottoRepository.actions().first().associate { action -> action.id to action.trust }
        assertEquals(OttoActionTrust.Verified, trust["-a1"])
        assertEquals(OttoActionTrust.NoPin, trust["-a2"])
        assertEquals(OttoActionTrust.Unsigned, trust["-a3"])

        pins.value = mapOf(MAC_ID to OttoFixtures.pin(kid = "other-keys"), OTHER_MAC to OttoFixtures.pin())
        val repinned = ottoRepository.actions().first().associate { action -> action.id to action.trust }
        assertEquals(OttoActionTrust.OtherKey, repinned["-a1"])
        assertEquals(OttoActionTrust.Verified, repinned["-a2"])
    }

    @Test
    fun `a card the phone cannot vouch for is not sent whatever trust it shows`() = runTest {
        val verified = OttoFixtures.action()
        val cards = listOf(
            verified.copy(kid = null, signature = null),
            verified.copy(signature = "forged"),
            verified.copy(title = "Tag another release", signature = "forged"),
            verified.copy(kid = "other-keys"),
            OttoFixtures.action(macId = "unpinned-mac"),
        )

        for (card in cards) {
            val result = ottoRepository.runAction(action = card, inputs = filled())

            assertEquals(OttoActionOutcome.Blocked(OttoActionBlock.Unverified), result, card.toString())
        }
        pins.value = emptyMap()
        assertEquals(
            OttoActionOutcome.Blocked(OttoActionBlock.Unverified),
            ottoRepository.runAction(action = verified, inputs = filled()),
        )
        assertEquals(0, sent.size)
    }

    @Test
    fun `Decline closes an open card on its Mac and nothing else`() = runTest {
        val action = OttoFixtures.action(macId = OTHER_MAC)

        assertEquals(OttoActionOutcome.Taken, ottoRepository.declineAction(action = action))
        assertEquals(
            OttoActionOutcome.Blocked(OttoActionBlock.Closed),
            ottoRepository.declineAction(action = OttoFixtures.action(state = OttoActionState.Done)),
        )
        val (macId, name, args) = sent.single()
        assertEquals(OTHER_MAC, macId)
        assertEquals(CommandName.DeclineAction, name)
        assertEquals(1, args.size)
    }

    private fun filled(): Map<String, String> {
        return mapOf("version" to "2.4.0", "notes" to "Fixes")
    }

    private fun card(
        state: String,
        result: String? = null,
        macId: String = MAC_ID,
        isSigned: Boolean = false,
    ): JsonElement {
        val resultField = result?.let { json -> ""","result":$json""" }.orEmpty()
        val keysField = if (isSigned) {
            ""","kid":"${OttoFixtures.KID}","signature":"${OttoFixtures.SIGNATURE}""""
        } else {
            ""
        }
        return ProtocolJson.parseToJsonElement(
            """{"macId":"$macId","mac":"MacBook Pro","title":"Disk report","purpose":"p","kind":"command",""" +
                """"run":{"program":"/usr/bin/df","cwd":"~"},"digest":"d","state":"$state"$resultField,""" +
                """"createdAt":1,"expiresAt":2,"updatedAt":3$keysField}""",
        )
    }

    private fun assistant(): JsonObject {
        return buildJsonObject {
            put("macId", MAC_ID)
            put("mac", "MacBook Pro")
            put("alias", "personal")
            put("state", "idle")
            put("updatedAt", 1)
        }
    }

    private fun inboxMessage(actionId: String): JsonObject {
        return buildJsonObject {
            put("kind", "otto")
            put("macId", MAC_ID)
            put("mac", "MacBook Pro")
            put("sessionId", "o1")
            put("accountId", "")
            put("alias", "personal")
            put("project", "Otto")
            put("title", "Otto")
            put("text", "Card: Disk report — run on MacBook Pro")
            put("messageId", "1793100000123-0000")
            put("role", "event")
            put("taskId", "task-1")
            put("actionId", actionId)
            put("createdAt", 1)
        }
    }
}

private const val NOW = 1_000L
private const val EXPIRES_AT = 5_000L
private const val DEVICE_ID = "d1"
private const val MAC_ID = "m1"
private const val OTHER_MAC = "other-mac"
private const val DIGEST_LENGTH = 64
private const val TEXT_OVER = 2_001
private const val HISTORY =
    """{"messages":[{"id":"1-0000","role":"event","text":"Card","actionId":"-a2","at":1}]}"""
