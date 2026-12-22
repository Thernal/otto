package io.thernal.otto.features.asks.api.domain.repository

import io.thernal.otto.features.asks.api.domain.model.Ask
import io.thernal.otto.features.asks.api.domain.model.AskDecision
import kotlinx.coroutines.flow.Flow

/** The Mac's asks and their answers: an answer is `false` when the ask is gone — answered elsewhere, or expired. */
interface AskSharedRepository {
    /**
     * The unanswered asks that have not expired, oldest first, now, on every change and as each expires; empty while
     * the phone may not read them.
     */
    fun asks(): Flow<List<Ask>>

    /** Throws when not sent. */
    suspend fun answer(
        askId: String,
        decision: AskDecision,
    ): Boolean

    suspend fun choose(
        askId: String,
        optionId: String,
    ): Boolean

    suspend fun reply(
        askId: String,
        text: String,
    ): Boolean

    /** A question ask's [answers], one per question in their order. */
    suspend fun answerQuestions(
        askId: String,
        answers: List<String>,
    ): Boolean

    /**
     * Waits for the Mac to take the answer given to this ask — it deletes the ask then: `true`; `false` once the ask
     * expired with the answer unread, its Mac off or offline.
     */
    suspend fun isTaken(askId: String): Boolean
}
