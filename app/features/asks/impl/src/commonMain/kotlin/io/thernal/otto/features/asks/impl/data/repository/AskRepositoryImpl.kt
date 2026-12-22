package io.thernal.otto.features.asks.impl.data.repository

import io.thernal.otto.features.asks.impl.data.mapper.toAsk
import io.thernal.otto.features.asks.impl.data.mapper.toOptionId
import io.thernal.otto.features.asks.impl.data.source.AskRemoteDataSource
import io.thernal.otto.features.asks.api.domain.model.Ask
import io.thernal.otto.features.asks.api.domain.model.AskDecision
import io.thernal.otto.features.asks.impl.domain.repository.AskRepository
import io.thernal.otto.features.commands.api.domain.model.CommandName
import io.thernal.otto.features.commands.api.domain.model.CommandOutcome
import io.thernal.otto.features.commands.api.domain.repository.CommandSharedRepository
import io.thernal.otto.core.domain.failure.Failure
import io.thernal.otto.core.domain.safecall.safeCall
import io.thernal.otto.core.firebase.database.api.data.DatabaseException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class AskRepositoryImpl(
    private val commandSharedRepository: CommandSharedRepository,
    private val askRemoteDataSource: AskRemoteDataSource,
    private val clock: Clock = Clock.System,
) : AskRepository {
    @OptIn(ExperimentalCoroutinesApi::class)
    override fun asks(): Flow<List<Ask>> {
        return askRemoteDataSource.asks()
            .map { asks ->
                asks.filterValues { ask -> ask.answer == null }
                    .map { (id, ask) -> ask.toAsk(id = id) }
                    .sortedBy { ask -> ask.createdAt }
            }
            .transformLatest { asks -> emitUnexpired(asks = asks) }
            .retryWhen { error, _ ->
                val isRetried = error !is DatabaseException || !error.isPermissionDenied
                if (isRetried) {
                    delay(RetryDelay)
                }
                isRetried
            }
            // Refused: the phone is no longer the owner's, and auth's device sync unpairs it.
            .catch { emit(emptyList()) }
    }

    override suspend fun answer(
        askId: String,
        decision: AskDecision,
    ): Boolean {
        return send(askId = askId, field = OPTION_ID, value = JsonPrimitive(decision.toOptionId()))
    }

    override suspend fun choose(
        askId: String,
        optionId: String,
    ): Boolean {
        return send(askId = askId, field = OPTION_ID, value = JsonPrimitive(optionId))
    }

    override suspend fun reply(
        askId: String,
        text: String,
    ): Boolean {
        return send(askId = askId, field = TEXT, value = JsonPrimitive(text))
    }

    override suspend fun answerQuestions(
        askId: String,
        answers: List<String>,
    ): Boolean {
        return send(askId = askId, field = ANSWERS, value = JsonArray(answers.map(::JsonPrimitive)))
    }

    override suspend fun find(askId: String): Ask? {
        return withTimeoutOrNull(FindWait) {
            safeCall { askRemoteDataSource.ask(askId = askId).first() }.getOrNull()
        }
            ?.toAsk(id = askId)
    }

    override suspend fun isTaken(askId: String): Boolean {
        val ask = askRemoteDataSource.ask(askId = askId)
        val expiresAt = ask.first()?.expiresAt ?: return true
        val left = (expiresAt - clock.now().toEpochMilliseconds()).milliseconds
        return withTimeoutOrNull(left) { ask.map { node -> node == null }.first { isGone -> isGone } } ?: false
    }

    /**
     * [asks] but the expired ones, again each time one expires: an ask the Mac could not delete as it expired — it was
     * offline — would take an answer nobody reads.
     */
    private suspend fun FlowCollector<List<Ask>>.emitUnexpired(asks: List<Ask>) {
        var open = asks
        while (true) {
            val now = clock.now().toEpochMilliseconds()
            open = open.filter { ask -> ask.expiresAt > now }
            emit(open)
            val next = open.minOfOrNull { ask -> ask.expiresAt } ?: return
            delay((next - now).milliseconds)
        }
    }

    /**
     * The answer as this device's signed command to the asking computer, which takes one from nowhere else; `false`
     * when the ask is answered already, or gone.
     */
    private suspend fun send(
        askId: String,
        field: String,
        value: JsonElement,
    ): Boolean {
        val asked = askRemoteDataSource.ask(askId = askId)
        val macId = asked.first()?.macId ?: return false
        val outcome = commandSharedRepository.runJson(
            macId = macId,
            name = CommandName.AskAnswer,
            args = JsonObject(mapOf(ASK_ID to JsonPrimitive(askId), field to value)),
        )
        val error = when (outcome) {
            is CommandOutcome.Done -> return true
            is CommandOutcome.Failed -> outcome.error
            is CommandOutcome.Rejected -> outcome.error
            CommandOutcome.Unanswered -> "The computer did not answer"
        }
        val isOpen = asked.first()?.let { ask -> ask.answer == null } ?: false
        if (outcome is CommandOutcome.Failed && !isOpen) {
            return false
        }
        throw Failure(message = error)
    }
}

private val RetryDelay = 30.seconds
private val FindWait = 5.seconds

private const val ASK_ID = "askId"
private const val OPTION_ID = "optionId"
private const val TEXT = "text"
private const val ANSWERS = "answers"
