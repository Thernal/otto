package io.thernal.otto.features.sessions.impl.presentation.view.chat.dictation

import io.thernal.otto.features.sessions.impl.domain.repository.SpeechRepository
import io.thernal.otto.features.sessions.impl.presentation.view.chat.dictation.contract.DictationEffect
import io.thernal.otto.features.sessions.impl.presentation.view.chat.dictation.contract.DictationIntent
import io.thernal.otto.features.sessions.impl.presentation.view.chat.dictation.contract.DictationState
import io.thernal.otto.core.domain.failure.Failure
import io.thernal.otto.core.presentation.api.logic.Logic
import io.thernal.otto.core.presentation.api.logic.phase.whileIn
import io.thernal.otto.core.presentation.api.store.scope.StoreScope
import io.thernal.otto.core.presentation.api.store.scope.setState

/**
 * Speech to text into the composer: what is heard goes after the draft as it was, and is sent up as it is heard,
 * until a pause ends it or the user stops it. Stopped, the draft keeps what was heard so far.
 */
internal class DictationLogic(
    private val speechRepository: SpeechRepository,
) : Logic<DictationState, DictationIntent, DictationEffect> {
    private typealias Scope = StoreScope<DictationState, DictationEffect>

    override fun Scope.onStart() {
        if (!speechRepository.isAvailable) {
            setState { DictationState.Unavailable }
        }
        whileIn(DictationState.Listening::class) { listening ->
            var heard = ""
            try {
                speechRepository.listen().collect { speech ->
                    heard = speech.text
                    emit(DictationEffect.Heard(draft = joined(before = listening.before, heard = speech.text)))
                }
                if (heard.isBlank()) {
                    emit(DictationEffect.NothingHeard)
                }
            } catch (failure: Failure) {
                emit(DictationEffect.Failed(reason = failure.message.orEmpty()))
            }
            setState { DictationState.Idle }
        }
    }

    override fun Scope.onIntent(intent: DictationIntent) {
        when (intent) {
            is DictationIntent.Listen -> setState {
                if (this == DictationState.Idle) {
                    DictationState.Listening(before = intent.draft)
                } else {
                    this
                }
            }

            DictationIntent.Stop -> setState {
                if (this is DictationState.Listening) {
                    DictationState.Idle
                } else {
                    this
                }
            }
        }
    }

    private fun joined(
        before: String,
        heard: String,
    ): String {
        return listOf(before.trimEnd(), heard.trim()).filter(String::isNotEmpty).joinToString(separator = " ")
    }
}
