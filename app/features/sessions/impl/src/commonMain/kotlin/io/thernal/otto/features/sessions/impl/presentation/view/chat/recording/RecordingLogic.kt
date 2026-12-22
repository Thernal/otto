package io.thernal.otto.features.sessions.impl.presentation.view.chat.recording

import io.thernal.otto.features.sessions.impl.domain.repository.RecordingRepository
import io.thernal.otto.features.sessions.impl.presentation.view.chat.recording.contract.RecordingEffect
import io.thernal.otto.features.sessions.impl.presentation.view.chat.recording.contract.RecordingIntent
import io.thernal.otto.features.sessions.impl.presentation.view.chat.recording.contract.RecordingState
import io.thernal.otto.core.domain.failure.Failure
import io.thernal.otto.core.domain.safecall.safeCall
import io.thernal.otto.core.presentation.api.logic.Logic
import io.thernal.otto.core.presentation.api.logic.phase.whileIn
import io.thernal.otto.core.presentation.api.store.scope.StoreScope
import io.thernal.otto.core.presentation.api.store.scope.setState
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.minutes

/**
 * A long message spoken for the session's Mac to write down: recorded until the user stops it — at most 5 minutes —
 * then the Mac's text goes after the draft as it was. Dropped, or the screen gone while recording, nothing is kept.
 */
internal class RecordingLogic(
    private val macId: String,
    private val sessionId: String,
    private val recordingRepository: RecordingRepository,
) : Logic<RecordingState, RecordingIntent, RecordingEffect> {
    private typealias Scope = StoreScope<RecordingState, RecordingEffect>

    override fun Scope.onStart() {
        if (!recordingRepository.isAvailable) {
            setState { RecordingState.Unavailable }
        }
        val store = this
        whileIn(RecordingState.Recording::class) {
            try {
                delay(MaxLength)
                setState { RecordingState.Transcribing(before = before) }
            } finally {
                // Still recording as the work stops: the screen is gone.
                if (store.state is RecordingState.Recording) {
                    recordingRepository.cancel()
                }
            }
        }
        whileIn(RecordingState.Transcribing::class) { transcribing ->
            safeCall { recordingRepository.transcribe(macId = macId, sessionId = sessionId) }
                .onSuccess { text ->
                    emit(RecordingEffect.Written(draft = joined(before = transcribing.before, written = text)))
                }
                .onFailure { failure -> emit(RecordingEffect.Failed(reason = failure.message.orEmpty())) }
            setState { RecordingState.Idle }
        }
    }

    override fun Scope.onIntent(intent: RecordingIntent) {
        when (intent) {
            is RecordingIntent.Record -> record(draft = intent.draft)

            RecordingIntent.Finish -> setState {
                if (this is RecordingState.Recording) {
                    RecordingState.Transcribing(before = before)
                } else {
                    this
                }
            }

            RecordingIntent.Drop -> if (state is RecordingState.Recording) {
                recordingRepository.cancel()
                setState { RecordingState.Idle }
            }
        }
    }

    private fun Scope.record(draft: String) {
        if (state != RecordingState.Idle) {
            return
        }
        try {
            recordingRepository.start()
            setState { RecordingState.Recording(before = draft) }
        } catch (failure: Failure) {
            emit(RecordingEffect.Failed(reason = failure.message.orEmpty()))
        }
    }

    private fun joined(
        before: String,
        written: String,
    ): String {
        return listOf(before.trimEnd(), written.trim()).filter(String::isNotEmpty).joinToString(separator = " ")
    }
}

private val MaxLength = 5.minutes
