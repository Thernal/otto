package io.thernal.otto.features.sessions.impl.presentation.view.chat.reading

import io.thernal.otto.features.sessions.impl.domain.repository.ReadingRepository
import io.thernal.otto.features.sessions.impl.presentation.view.chat.reading.contract.ReadingEffect
import io.thernal.otto.features.sessions.impl.presentation.view.chat.reading.contract.ReadingIntent
import io.thernal.otto.features.sessions.impl.presentation.view.chat.reading.contract.ReadingState
import io.thernal.otto.core.domain.safecall.safeCall
import io.thernal.otto.core.presentation.api.logic.Logic
import io.thernal.otto.core.presentation.api.logic.phase.whileIn
import io.thernal.otto.core.presentation.api.store.scope.StoreScope
import io.thernal.otto.core.presentation.api.store.scope.setState

/**
 * Claude's messages read aloud: the session's Mac says one, the phone plays it. One at a time — another message stops
 * the one being read, and so does leaving the screen.
 */
internal class ReadingLogic(
    private val macId: String,
    private val sessionId: String,
    private val readingRepository: ReadingRepository,
) : Logic<ReadingState, ReadingIntent, ReadingEffect> {
    private typealias Scope = StoreScope<ReadingState, ReadingEffect>

    override fun Scope.onStart() {
        if (!readingRepository.isAvailable) {
            setState { ReadingState.Unavailable }
        }
        whileIn(phase = ReadingState.Reading::class, key = ReadingState.Reading::messageId) { reading ->
            safeCall {
                val speech = readingRepository.speech(
                    macId = macId,
                    sessionId = sessionId,
                    messageId = reading.messageId,
                )
                setState {
                    if (messageId == reading.messageId) {
                        copy(isPlaying = true)
                    } else {
                        this
                    }
                }
                readingRepository.play(speech = speech)
            }.onFailure { failure -> emit(ReadingEffect.Failed(reason = failure.message.orEmpty())) }
            // Another message asked for as this one ended keeps the phase: it is left as it is.
            setState {
                if (messageId == reading.messageId) {
                    ReadingState.Idle
                } else {
                    this
                }
            }
        }
    }

    override fun Scope.onIntent(intent: ReadingIntent) {
        when (intent) {
            is ReadingIntent.Read -> if (state != ReadingState.Unavailable) {
                setState { ReadingState.Reading(messageId = intent.messageId, isPlaying = false) }
            }

            ReadingIntent.Stop -> if (state is ReadingState.Reading) {
                setState { ReadingState.Idle }
            }
        }
    }
}
