package io.thernal.otto.features.home.impl

import io.thernal.otto.features.asks.api.domain.model.Ask
import io.thernal.otto.features.asks.api.domain.model.AskDecision
import io.thernal.otto.features.asks.api.domain.repository.AskSharedRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** Asks as the test sets them; every answer is kept in [sent] and takes its ask away. */
internal class FakeAskSharedRepository : AskSharedRepository {
    val asks = MutableStateFlow<List<Ask>>(emptyList())
    val sent = mutableListOf<String>()

    override fun asks(): Flow<List<Ask>> = asks

    override suspend fun answer(
        askId: String,
        decision: AskDecision,
    ): Boolean {
        return take(askId = askId, what = decision.name)
    }

    override suspend fun choose(
        askId: String,
        optionId: String,
    ): Boolean {
        return take(askId = askId, what = optionId)
    }

    override suspend fun reply(
        askId: String,
        text: String,
    ): Boolean {
        return take(askId = askId, what = text)
    }

    override suspend fun answerQuestions(
        askId: String,
        answers: List<String>,
    ): Boolean {
        return take(askId = askId, what = answers.joinToString())
    }

    override suspend fun isTaken(askId: String): Boolean = true

    private fun take(
        askId: String,
        what: String,
    ): Boolean {
        sent += "$askId:$what"
        asks.value = asks.value.filterNot { ask -> ask.id == askId }
        return true
    }
}
