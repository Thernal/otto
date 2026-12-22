package io.thernal.otto.features.asks.impl.data.repository

import io.thernal.otto.features.asks.impl.data.source.AskRemoteDataSourceImpl
import io.thernal.otto.features.asks.api.domain.model.AskDecision
import io.thernal.otto.features.asks.api.domain.model.AskKind
import io.thernal.otto.features.asks.api.domain.model.AskOption
import io.thernal.otto.features.asks.api.domain.model.AskQuestion
import io.thernal.otto.features.asks.api.domain.model.AskQuestionOption
import io.thernal.otto.features.commands.api.domain.model.CommandName
import io.thernal.otto.features.commands.api.domain.model.CommandOutcome
import io.thernal.otto.features.commands.api.domain.repository.CommandSharedRepository
import io.thernal.otto.core.domain.failure.Failure
import io.thernal.otto.core.firebase.database.testing.FakeRealtimeDatabase
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

class AskRepositoryImplTest {
    private val realtimeDatabase = FakeRealtimeDatabase()
    private var outcome: CommandOutcome = CommandOutcome.Done(output = null)
    private val sent = mutableListOf<Triple<String, CommandName, JsonObject>>()
    private val askRepository = AskRepositoryImpl(
        commandSharedRepository = object : CommandSharedRepository {
            override suspend fun run(
                macId: String,
                name: CommandName,
                args: Map<String, String>,
            ): CommandOutcome {
                error("an answer's args are not all strings")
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
        askRemoteDataSource = AskRemoteDataSourceImpl(realtimeDatabase = realtimeDatabase),
        clock = object : Clock {
            override fun now(): Instant {
                return Instant.fromEpochMilliseconds(NOW)
            }
        },
    )

    @Test
    fun `an answer is a signed command to the asking computer`() = runTest {
        realtimeDatabase.set("asks/$ASK_ID", ask(title = "Bash", createdAt = CREATED_AT))

        assertTrue(askRepository.answer(askId = ASK_ID, decision = AskDecision.Allow))
        assertTrue(askRepository.choose(askId = ASK_ID, optionId = "retry"))
        assertTrue(askRepository.reply(askId = ASK_ID, text = "Go on with the tests."))
        assertTrue(askRepository.answerQuestions(askId = ASK_ID, answers = listOf("Only the branch", "dev, prod")))

        val answers = JsonArray(listOf(JsonPrimitive("Only the branch"), JsonPrimitive("dev, prod")))
        assertEquals(
            listOf(
                "optionId" to JsonPrimitive("allow"),
                "optionId" to JsonPrimitive("retry"),
                "text" to JsonPrimitive("Go on with the tests."),
                "answers" to answers,
            ).map { field ->
                Triple("-mac", CommandName.AskAnswer, JsonObject(mapOf("askId" to JsonPrimitive(ASK_ID), field)))
            },
            sent,
        )
        assertNull(realtimeDatabase.get("asks/$ASK_ID/answer"))
    }

    @Test
    fun `an ask answered already or gone takes no answer`() = runTest {
        assertFalse(askRepository.answer(askId = ASK_ID, decision = AskDecision.Deny))
        assertTrue(sent.isEmpty())

        realtimeDatabase.set("asks/$ASK_ID", ask(title = "Bash", createdAt = CREATED_AT, isAnswered = true))
        outcome = CommandOutcome.Failed(error = "the ask was answered already, or ended")
        assertFalse(askRepository.answer(askId = ASK_ID, decision = AskDecision.Deny))
    }

    @Test
    fun `an answer the computer did not take says why`() = runTest {
        realtimeDatabase.set("asks/$ASK_ID", ask(title = "Bash", createdAt = CREATED_AT))
        outcome = CommandOutcome.Rejected(error = "the device is not paired at this computer")
        val refused = assertFailsWith<Failure> { askRepository.answer(askId = ASK_ID, decision = AskDecision.Allow) }
        assertEquals("the device is not paired at this computer", refused.message)

        outcome = CommandOutcome.Unanswered
        assertFailsWith<Failure> { askRepository.answer(askId = ASK_ID, decision = AskDecision.Allow) }
    }

    @Test
    fun `a question ask carries Claude's questions`() = runTest {
        realtimeDatabase.set(
            "asks/-q",
            buildJsonObject {
                put("kind", "question")
                put("macId", "-mac")
                put("mac", "home-mac")
                put("sessionId", "s1")
                put("accountId", "a1")
                put("alias", "personal")
                put("project", "otto")
                put("title", "Release")
                put("text", "Tag the release?")
                putJsonArray("questions") {
                    addJsonObject {
                        put("question", "Tag the release?")
                        put("header", "Release")
                        putJsonArray("options") {
                            addJsonObject {
                                put("label", "Tag it")
                                put("description", "and push")
                            }
                            addJsonObject { put("label", "Only the branch") }
                        }
                        put("multiSelect", true)
                    }
                }
                put("createdAt", CREATED_AT)
                put("expiresAt", CREATED_AT + 600_000)
            },
        )

        val ask = askRepository.asks().first().single()

        assertEquals(AskKind.Question, ask.kind)
        assertEquals(
            listOf(
                AskQuestion(
                    question = "Tag the release?",
                    header = "Release",
                    options = listOf(
                        AskQuestionOption(label = "Tag it", description = "and push"),
                        AskQuestionOption(label = "Only the branch", description = null),
                    ),
                    isMultiSelect = true,
                ),
            ),
            ask.questions,
        )
    }

    @Test
    fun `an ask carries the task it belongs to`() = runTest {
        realtimeDatabase.set("asks/-t", ask(title = "Bash", createdAt = CREATED_AT, taskId = "task-1"))
        realtimeDatabase.set("asks/-n", ask(title = "Edit", createdAt = CREATED_AT + 1))

        val asks = askRepository.asks().first().associateBy { ask -> ask.title }

        assertEquals("task-1", asks.getValue("Bash").taskId)
        assertNull(asks.getValue("Edit").taskId)
    }

    @Test
    fun `the open asks are the unanswered ones and the oldest is first`() = runTest {
        realtimeDatabase.set("asks/-new", ask(title = "Allow Bash?", createdAt = CREATED_AT + 1))
        realtimeDatabase.set("asks/-old", ask(title = "Retry?", createdAt = CREATED_AT))
        realtimeDatabase.set("asks/-answered", ask(title = "Allow Edit?", createdAt = CREATED_AT, isAnswered = true))

        val asks = askRepository.asks().first()

        assertEquals(listOf("-old", "-new"), asks.map { ask -> ask.id })
        assertEquals(listOf(AskOption(id = "retry", label = "Retry")), asks.first().options)
    }

    @Test
    fun `an expired ask is not open though the Mac left it`() = runTest {
        realtimeDatabase.set("asks/-open", ask(title = "Allow Bash?", createdAt = CREATED_AT))
        realtimeDatabase.set("asks/-expired", ask(title = "Retry?", createdAt = NOW - 600_000))

        assertEquals(listOf("-open"), askRepository.asks().first().map { ask -> ask.id })
    }

    @Test
    fun `an answer is taken once the Mac deletes its ask`() = runTest {
        realtimeDatabase.set("asks/$ASK_ID", ask(title = "Done", createdAt = CREATED_AT))
        val taken = async { askRepository.isTaken(askId = ASK_ID) }
        runCurrent()
        realtimeDatabase.remove("asks/$ASK_ID")

        assertTrue(taken.await())
    }

    @Test
    fun `an answer the Mac never read is not taken once its ask expires`() = runTest {
        realtimeDatabase.set("asks/$ASK_ID", ask(title = "Done", createdAt = CREATED_AT))

        assertFalse(askRepository.isTaken(askId = ASK_ID))
    }
}

private fun ask(
    title: String,
    createdAt: Long,
    isAnswered: Boolean = false,
    taskId: String? = null,
): JsonObject {
    return buildJsonObject {
        put("kind", "choice")
        put("macId", "-mac")
        put("mac", "home-mac")
        put("sessionId", "s1")
        put("accountId", "a1")
        put("alias", "personal")
        put("project", "otto")
        taskId?.let { id -> put("taskId", id) }
        put("title", title)
        put("text", "The session stopped.")
        putJsonArray("options") {
            addJsonObject {
                put("id", "retry")
                put("label", "Retry")
            }
        }
        put("createdAt", createdAt)
        put("expiresAt", createdAt + 600_000)
        if (isAnswered) {
            putJsonObject("answer") {
                put("deviceId", DEVICE_ID)
                put("optionId", "retry")
                put("answeredAt", createdAt)
            }
        }
    }
}

private const val ASK_ID = "-ask"
private const val DEVICE_ID = "-device"
private const val CREATED_AT = 1_793_000_000_000L
private const val NOW = CREATED_AT + 1_000
